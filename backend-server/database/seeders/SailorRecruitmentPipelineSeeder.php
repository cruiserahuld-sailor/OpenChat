<?php

namespace Database\Seeders;

use Illuminate\Database\Seeder;

/**
 * Personal recruitment records must never be committed as public demo fixtures.
 *
 * Real applications are created only through the authenticated, owner-scoped
 * API or the user's local device. This seeder intentionally imports no records.
 */
class SailorRecruitmentPipelineSeeder extends Seeder
{
    public function run(): void
    {
        // Intentionally empty. Never seed a candidate's private application history.
    }
}
