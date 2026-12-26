<?php

namespace App\Console\Commands;

use App\Models\SailorJobLead;
use App\Models\SailorJobSource;
use App\Support\PostingIntegrityGuard;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Str;
use DOMDocument;
use DOMXPath;

class ScanSailorJobSources extends Command
{
    protected $signature = 'sailor:jobs:scan {--source-set=official-cruise}';
    protected $description = 'Scan allowlisted official cruise career pages for shipboard JobPosting structured data';

    private const USER_AGENT = 'SailorOneJobDiscovery/1.0 (+official-career-page-monitor)';

    public function handle(): int
    {
        $sourceSet = (string) $this->option('source-set');
        $runId = (string) Str::uuid();
        $started = now();
        DB::table('sailor_job_scan_runs')->insert([
            'id' => $runId, 'source_set' => $sourceSet, 'status' => 'running',
            'started_at' => $started, 'created_at' => $started, 'updated_at' => $started,
        ]);

        $checked = $found = $new = $updated = 0;
        $failedSources = 0;
        $errors = [];
        foreach (SailorJobSource::query()->where('source_set', $sourceSet)->where('active', true)->orderBy('employer')->get() as $source) {
            $checked++;
            try {
                $result = $this->scanSource($source);
                $found += $result['found'];
                $new += $result['new'];
                $updated += $result['updated'];
                $pageErrors = $result['page_errors'] ?? [];
                $pageErrorMessage = $pageErrors
                    ? Str::limit(implode("\n", $pageErrors), 1800)
                    : null;
                if ($pageErrorMessage !== null) {
                    $errors[] = $source->employer . ': ' . $pageErrorMessage;
                    $this->warn($source->employer . ': ' . $pageErrorMessage);
                }
                $source->forceFill([
                    'last_checked_at' => now(),
                    'last_http_status' => $result['http_status'],
                    'last_error' => $pageErrorMessage,
                ])->save();
            } catch (\Throwable $error) {
                $failedSources++;
                $message = Str::limit($error->getMessage(), 1800);
                $errors[] = $source->employer . ': ' . $message;
                $source->forceFill([
                    'last_checked_at' => now(),
                    'last_error' => $message,
                ])->save();
                $this->warn($source->employer . ': ' . $message);
            }
        }

        $status = $checked === 0
            ? 'no_sources'
            : ($failedSources === $checked ? 'failed' : (count($errors) ? 'partial' : 'success'));
        DB::table('sailor_job_scan_runs')->where('id', $runId)->update([
            'status' => $status,
            'sources_checked' => $checked,
            'jobs_found' => $found,
            'new_jobs' => $new,
            'updated_jobs' => $updated,
            'summary' => $checked . ' official sources checked; ' . $found . ' eligible shipboard postings found.',
            'error_message' => $errors ? implode("\n", $errors) : null,
            'finished_at' => now(),
            'updated_at' => now(),
        ]);

        $this->info("Sailor One scan {$status}: {$checked} sources, {$found} eligible postings, {$new} new, {$updated} refreshed.");
        return in_array($status, ['success', 'no_sources'], true) ? self::SUCCESS : self::FAILURE;
    }

    private function scanSource(SailorJobSource $source): array
    {
        $root = $this->safeUrl($source->source_url);
        $host = strtolower((string) parse_url($root, PHP_URL_HOST));
        $queue = [$root];
        $seen = [];
        $found = $new = $updated = 0;
        $firstStatus = null;
        $pageErrors = [];
        $maxPages = max(1, min(40, (int) $source->max_pages));

        while ($queue && count($seen) < $maxPages) {
            $url = array_shift($queue);
            if (isset($seen[$url])) continue;
            $seen[$url] = true;

            $response = Http::timeout(15)
                ->withOptions(['allow_redirects' => false, 'verify' => true])
                ->withHeaders(['User-Agent' => self::USER_AGENT, 'Accept' => 'text/html,application/xhtml+xml'])
                ->get($url);
            if ($firstStatus === null) $firstStatus = $response->status();
            if (!$response->successful()) {
                if ($url === $root) throw new \RuntimeException('Source returned HTTP ' . $response->status());
                $pageErrors[] = $url . ' returned HTTP ' . $response->status();
                continue;
            }

            $html = (string) $response->body();
            foreach ($this->jobPostings($html) as $posting) {
                $integrity = (new PostingIntegrityGuard())->inspect($posting);
                $safePosting = $posting;
                $safePosting['description'] = $integrity['description'];
                if (!$this->isRelevantShipboardRole($safePosting)) continue;
                $canonical = $this->canonicalJobUrl((string) ($posting['url'] ?? $url), $url, $host);
                if (!$canonical) continue;
                $title = Str::limit(trim(strip_tags((string) ($posting['title'] ?? ''))), 180, '');
                if ($title === '') continue;
                $company = trim((string) data_get($posting, 'hiringOrganization.name', '')) ?: $source->employer;
                $description = $integrity['description'];
                $requirements = $this->extractRequirements($description);
                $hash = hash('sha256', Str::lower($canonical) . '|' . Str::lower($title));
                $existing = SailorJobLead::query()->where('source_url_hash', $hash)->first();
                SailorJobLead::updateOrCreate(
                    ['source_url_hash' => $hash],
                    [
                        'company' => Str::limit($company, 180, ''),
                        'role' => $title,
                        'department' => $this->departmentFor($title . ' ' . $description),
                        'cruise_line' => $source->employer,
                        'location' => $this->jobLocation($posting),
                        'source_url' => $canonical,
                        'apply_url' => $canonical,
                        'employment_type' => $this->employmentType($posting['employmentType'] ?? null),
                        'compensation' => $this->salaryText($posting['baseSalary'] ?? null),
                        'currency' => data_get($posting, 'baseSalary.currency'),
                        'status' => $existing->status ?? 'discovered',
                        'requirements' => $requirements,
                        'notes' => Str::limit($description, 4500, ''),
                        'integrity_flags' => $integrity['flags'],
                        'source_payload' => json_encode($posting, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE),
                        'last_verified_at' => now(),
                    ]
                );
                $found++;
                $existing ? $updated++ : $new++;
            }

            foreach ($this->sameHostJobLinks($html, $url, $host) as $link) {
                if (!isset($seen[$link]) && !in_array($link, $queue, true) && count($seen) + count($queue) < $maxPages) {
                    $queue[] = $link;
                }
            }
        }

        return [
            'found' => $found,
            'new' => $new,
            'updated' => $updated,
            'http_status' => $firstStatus,
            'page_errors' => $pageErrors,
        ];
    }

    private function safeUrl(string $url): string
    {
        $parts = parse_url($url);
        if (!$parts || strtolower((string) ($parts['scheme'] ?? '')) !== 'https'
            || empty($parts['host']) || isset($parts['user']) || isset($parts['pass'])
            || (isset($parts['port']) && (int) $parts['port'] !== 443)) {
            throw new \\RuntimeException('Only credential-free HTTPS source URLs on the default port are permitted.');
        }
        return $url;
    }

    private function jobPostings(string $html): array
    {
        $results = [];
        preg_match_all('~<script\\b([^>]*)>(.*?)</script>~is', $html, $scripts, PREG_SET_ORDER);
        foreach ($scripts as $script) {
            if (stripos($script[1], 'application/ld+json') === false) continue;
            $json = json_decode(trim($script[2]), true);
            if (!is_array($json)) continue;
            $this->collectJobPosting($json, $results);
        }
        return $results;
    }

    private function collectJobPosting(array $node, array &$results): void
    {
        $type = $node['@type'] ?? null;
        if (is_array($type) ? in_array('JobPosting', $type, true) : $type === 'JobPosting') {
            $results[] = $node;
        }
        foreach (($node['@graph'] ?? []) as $child) if (is_array($child)) $this->collectJobPosting($child, $results);
        foreach (($node['itemListElement'] ?? []) as $child) {
            if (is_array($child)) $this->collectJobPosting($child['item'] ?? $child, $results);
        }
    }

    private function sameHostJobLinks(string $html, string $baseUrl, string $host): array
    {
        $dom = new DOMDocument();
        $previous = libxml_use_internal_errors(true);
        $dom->loadHTML($html, LIBXML_NONET | LIBXML_NOERROR | LIBXML_NOWARNING);
        libxml_clear_errors();
        libxml_use_internal_errors($previous);
        $xpath = new DOMXPath($dom);
        $links = [];
        foreach ($xpath->query('//a[@href]') as $anchor) {
            $href = trim((string) $anchor->getAttribute('href'));
            if ($href === '' || preg_match('/^(mailto:|tel:|javascript:|#)/i', $href)) continue;
            $absolute = $this->resolveUrl($href, $baseUrl);
            if (!$absolute || strtolower((string) parse_url($absolute, PHP_URL_HOST)) !== $host) continue;
            $path = strtolower((string) parse_url($absolute, PHP_URL_PATH));
            if (!preg_match('/(job|career|vacan|position|shipboard|crew|opportunit|requisition)/', $path)) continue;
            $links[$absolute] = true;
            if (count($links) >= 40) break;
        }
        return array_keys($links);
    }

    private function resolveUrl(string $href, string $base): ?string
    {
        if (str_starts_with($href, '//')) $href = 'https:' . $href;
        elseif (!preg_match('/^https:\/\//i', $href)) {
            $parts = parse_url($base);
            if (str_starts_with($href, '/')) $href = 'https://' . $parts['host'] . $href;
            else $href = 'https://' . $parts['host'] . rtrim(dirname($parts['path'] ?? '/'), '/') . '/' . $href;
        }
        $parts = parse_url($href);
        if (!$parts || strtolower((string) ($parts['scheme'] ?? '')) !== 'https'
            || empty($parts['host']) || isset($parts['user']) || isset($parts['pass'])
            || (isset($parts['port']) && (int) $parts['port'] !== 443)) {
            return null;
        }
        return $href;
    }

    private function canonicalJobUrl(string $candidate, string $pageUrl, string $host): ?string
    {
        $url = $this->resolveUrl($candidate, $pageUrl);
        if (!$url || strtolower((string) parse_url($url, PHP_URL_HOST)) !== $host) return null;
        return strtok($url, '#');
    }

    private function isRelevantShipboardRole(array $posting): bool
    {
        $title = Str::lower((string) ($posting['title'] ?? ''));
        $description = Str::lower(strip_tags((string) ($posting['description'] ?? '')));
        $text = $title . ' ' . $description;
        $shipboard = preg_match('/\b(onboard|on-board|shipboard|ship-based|at sea|cruise ship|vessel|seafarer|crew member|life at sea)\b/', $text);
        $role = preg_match('/\b(guest services?|front desk|reception|guest relations?|purser|cruise ambassador|shore excursions?|retail|sales associates?|jewell?ery|watch|art sales|gallery|reservations?|passenger services?|guest experience|hotel operations|concierge|customer service)\b/', $title);
        $remote = preg_match('/\b(remote|work from home|shore-based|shore side|land-based|office-based)\b/', $text);
        return (bool) ($shipboard && $role && !$remote);
    }

    private function departmentFor(string $text): string
    {
        $text = Str::lower($text);
        if (preg_match('/retail|sales associate|jewell?ery|watch|art sales|gallery/', $text)) return 'Onboard Retail';
        if (preg_match('/shore excursion/', $text)) return 'Shore Excursions';
        if (preg_match('/reservation/', $text)) return 'Reservations';
        if (preg_match('/guest service|front desk|reception|guest relation|purser|concierge|hotel operations/', $text)) return 'Hotel / Guest Services';
        return 'Shipboard Passenger Services';
    }

    private function jobLocation(array $posting): ?string
    {
        $locations = data_get($posting, 'jobLocation');
        if (is_array($locations) && array_is_list($locations)) $locations = $locations[0] ?? [];
        $address = is_array($locations) ? ($locations['address'] ?? []) : [];
        $parts = array_filter([
            is_array($address) ? ($address['addressLocality'] ?? null) : null,
            is_array($address) ? ($address['addressRegion'] ?? null) : null,
            is_array($address) ? ($address['addressCountry'] ?? null) : null,
        ]);
        return $parts ? implode(', ', $parts) : 'Shipboard / vessel assignment';
    }

    private function employmentType($value): ?string
    {
        if (is_array($value)) $value = implode(', ', $value);
        return $value ? Str::limit((string) $value, 80, '') : null;
    }

    private function salaryText($salary): ?string
    {
        if (!is_array($salary)) return null;
        $value = data_get($salary, 'value');
        if (is_array($value)) {
            $min = $value['minValue'] ?? null;
            $max = $value['maxValue'] ?? null;
            if ($min !== null || $max !== null) return trim((string) $min . ' - ' . (string) $max, ' -');
        }
        return $value === null ? null : (string) $value;
    }

    private function extractRequirements(string $description): array
    {
        $plain = preg_replace('/\s+/', ' ', strip_tags($description));
        $matches = [];
        foreach (['English', 'customer service', 'hospitality', 'sales', 'passport', 'visa', 'experience', 'training', 'certification'] as $term) {
            if (stripos($plain, $term) !== false) $matches[] = $term . ' mentioned in job description';
        }
        return array_slice($matches, 0, 12);
    }
}
