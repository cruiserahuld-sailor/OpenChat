<?php

namespace Tests\Feature;

use App\Models\SailorJobSource;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Http;
use Tests\TestCase;

class SailorJobDiscoveryCommandTest extends TestCase
{
    use RefreshDatabase;

    public function test_daily_scanner_saves_shipboard_postings_and_preserves_existing_pipeline_status(): void
    {
        SailorJobSource::create([
            'source_set' => 'official-cruise',
            'employer' => 'Example Cruise Line',
            'source_type' => 'official_careers',
            'source_url' => 'https://careers.example.com/ship/',
            'source_url_hash' => hash('sha256', 'https://careers.example.com/ship/'),
            'active' => true,
            'max_pages' => 10,
        ]);

        $posting = [
            '@context' => 'https://schema.org',
            '@type' => 'JobPosting',
            'title' => 'Guest Services Officer',
            'description' => 'Join our onboard cruise ship team supporting guest services and front desk operations.',
            'url' => 'https://careers.example.com/ship/jobs/guest-services-officer',
            'employmentType' => 'CONTRACTOR',
            'hiringOrganization' => ['name' => 'Example Cruise Line'],
            'jobLocation' => ['address' => ['addressLocality' => 'At Sea']],
        ];
        $html = '<html><head><script type="application/ld+json">'
            . json_encode($posting, JSON_THROW_ON_ERROR)
            . '</script></head><body></body></html>';

        Http::fake(['careers.example.com/ship/*' => Http::response($html, 200)]);

        $this->artisan('sailor:jobs:scan', ['--source-set' => 'official-cruise'])->assertExitCode(0);
        $this->assertDatabaseHas('sailor_job_leads', [
            'company' => 'Example Cruise Line',
            'role' => 'Guest Services Officer',
            'department' => 'Hotel / Guest Services',
            'status' => 'discovered',
        ]);
        $this->assertDatabaseHas('sailor_job_scan_runs', [
            'source_set' => 'official-cruise',
            'status' => 'success',
            'sources_checked' => 1,
            'jobs_found' => 1,
            'new_jobs' => 1,
        ]);

        $lead = \App\Models\SailorJobLead::firstOrFail();
        $lead->update(['status' => 'shortlisted']);
        $this->artisan('sailor:jobs:scan', ['--source-set' => 'official-cruise'])->assertExitCode(0);

        $this->assertSame(1, \App\Models\SailorJobLead::count());
        $this->assertSame('shortlisted', $lead->fresh()->status);
        $this->assertDatabaseCount('sailor_job_scan_runs', 2);
    }

    public function test_scanner_rejects_non_https_sources(): void
    {
        SailorJobSource::create([
            'source_set' => 'official-cruise',
            'employer' => 'Unsafe Source',
            'source_type' => 'official_careers',
            'source_url' => 'http://careers.example.com/jobs',
            'source_url_hash' => hash('sha256', 'http://careers.example.com/jobs'),
            'active' => true,
            'max_pages' => 5,
        ]);

        $this->artisan('sailor:jobs:scan', ['--source-set' => 'official-cruise'])->assertExitCode(1);
        $this->assertDatabaseHas('sailor_job_scan_runs', [
            'source_set' => 'official-cruise',
            'status' => 'failed',
            'sources_checked' => 1,
        ]);
    }
}
