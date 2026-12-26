<?php

namespace Database\Seeders;

use Illuminate\Database\Seeder;

/**
 * Personal memory is owner data, not source-controlled demo content.
 *
 * Memory must be created through the authenticated memory API after explicit
 * user action. This seeder intentionally writes no personal profile data.
 */
class SailorCoreMemorySeeder extends Seeder
{
    public function run(): void
    {
        // Intentionally empty. Never seed personal profile or employment data.
    }
}
