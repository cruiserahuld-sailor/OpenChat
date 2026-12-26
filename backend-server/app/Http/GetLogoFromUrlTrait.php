<?php

namespace App\Http;

use GuzzleHttp\Client;
use Throwable;
use Illuminate\Support\Facades\Storage;

trait GetLogoFromUrlTrait
{
    private const MAX_LOGO_BYTES = 1048576;

    protected function makeLogoClient(): Client
    {
        return new Client([
            'timeout' => 5,
            'connect_timeout' => 3,
            'allow_redirects' => false,
            'verify' => true,
            'http_errors' => false,
        ]);
    }

    public function getLogo($url): ?string
    {
        if (!is_string($url) || strlen($url) > 2048) {
            return null;
        }

        $parts = parse_url($url);
        if (!$parts
            || strtolower((string) ($parts['scheme'] ?? '')) !== 'https'
            || empty($parts['host'])
            || isset($parts['user'])
            || isset($parts['pass'])
            || (isset($parts['port']) && (int) $parts['port'] !== 443)) {
            return null;
        }

        $domain = strtolower(rtrim((string) $parts['host'], '.'));
        if (filter_var($domain, FILTER_VALIDATE_IP)
            || !preg_match('/^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/i', $domain)) {
            return null;
        }

        try {
            // Only the validated hostname is sent to the fixed logo provider.
            // Stream and cap the response so an upstream cannot exhaust memory.
            $response = $this->makeLogoClient()->get(
                'https://logo.clearbit.com/' . rawurlencode($domain),
                ['stream' => true]
            );

            if ($response->getStatusCode() !== 200
                || !str_starts_with(strtolower($response->getHeaderLine('Content-Type')), 'image/png')) {
                return null;
            }

            $contentLength = $response->getHeaderLine('Content-Length');
            if ($contentLength !== '' && (!ctype_digit($contentLength) || (int) $contentLength > self::MAX_LOGO_BYTES)) {
                return null;
            }

            $body = $response->getBody();
            $logoBytes = '';
            while (!$body->eof() && strlen($logoBytes) <= self::MAX_LOGO_BYTES) {
                $remaining = self::MAX_LOGO_BYTES + 1 - strlen($logoBytes);
                $chunk = $body->read(min(8192, $remaining));
                if ($chunk === '') {
                    break;
                }
                $logoBytes .= $chunk;
            }

            if (!$body->eof()
                || strlen($logoBytes) > self::MAX_LOGO_BYTES
                || !str_starts_with($logoBytes, "\x89PNG\r\n\x1a\n")) {
                return null;
            }

            $logoName = md5($domain) . '.png';
            return Storage::disk('public')->put($logoName, $logoBytes) ? $logoName : null;
        } catch (Throwable $error) {
            return null;
        }
    }
}
