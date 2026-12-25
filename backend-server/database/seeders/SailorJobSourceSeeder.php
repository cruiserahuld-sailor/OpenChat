<?php

namespace Database\Seeders;

use App\Models\SailorJobSource;
use Illuminate\Database\Seeder;
use Illuminate\Support\Str;

class SailorJobSourceSeeder extends Seeder
{
    public function run(): void
    {
        $sources = [
            ['employer' => 'Royal Caribbean Group', 'source_url' => 'https://careers.royalcaribbeangroup.com/ship/'],
            ['employer' => 'MSC Cruises / Explora Journeys', 'source_url' => 'https://careers.msccruises.com/gb/en'],
            ['employer' => 'Carnival Cruise Line', 'source_url' => 'https://jobs.carnival.com/'],
        ];

        foreach ($sources as $source) {
            $url = $source['source_url'];
            SailorJobSource::updateOrCreate(
                ['source_url_hash' => hash('sha256', Str::lower(trim($url)))],
                [
                    'source_set' => 'official-cruise',
                    'employer' => $source['employer'],
                    'source_type' => 'official_careers',
                    'source_url' => $url,
                    'active' => true,
                    'max_pages' => 20,
                ]
            );
        }
    }
}
