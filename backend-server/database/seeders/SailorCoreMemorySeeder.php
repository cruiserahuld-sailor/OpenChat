<?php

namespace Database\Seeders;

use Illuminate\Database\Seeder;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;

class SailorCoreMemorySeeder extends Seeder
{
    public function run(): void
    {
        $memories = [
            ['profile.location', 'profile', ['city' => 'Mumbai', 'country' => 'India'], 'user_reported'],
            ['profile.target_departments', 'preferences', ['primary' => 'Cruise ship Hotel Department', 'roles' => ['Guest Services', 'Front Desk', 'Purser'], 'secondary' => 'Onboard Retail'], 'user_confirmed'],
            ['profile.joining_window', 'preferences', ['earliest_availability' => 'February 2027', 'primary_target' => 'February-April 2027', 'buffer' => 'May-July 2027'], 'user_confirmed'],
            ['profile.employment_history', 'career', ['Spacez Hospitality and Foods Pvt Ltd' => 'Property Onboarding Associate, October-November 2026', 'Shreeyaa Developers' => 'December 2024-September 2026', 'Elements' => 'Overlapping engagement, December 2025-May 2026; disclose accurately and verify exclusivity'], 'user_reported'],
            ['profile.education', 'career', ['qualification' => 'BA IDOL', 'progress' => 'Three papers completed; degree not completed'], 'user_reported'],
            ['profile.career_gap', 'career', ['period' => '2018-2024', 'context' => 'Study and caregiving'], 'user_reported'],
            ['profile.cruise_recruitment_rules', 'preferences', ['shipboard_only' => true, 'exclude_land_roles' => true, 'zero_recruitment_fee' => true, 'verify_RPSL_DGS_CDC_STCW_medical_visa' => true, 'separate_statutory_fees_from_agency_or_training_charges' => true], 'user_confirmed'],
            ['profile.ai_operating_policy', 'preferences', ['maximum_total_spend_in_INR' => 0, 'no_paid_API_fallback' => true, 'provider_failover' => true, 'permanent_memory_independent_of_model' => true, 'preserve_evidence_and_uncertainty' => true], 'user_confirmed'],
            ['profile.application_handling', 'preferences', ['never_duplicate_submitted_applications' => true, 'distinguish_enquiry_acknowledgement_assessment_interview_offer' => true, 'do_not_invent_status' => true, 'Gmail_read_only_initially' => true], 'user_confirmed'],
        ];

        foreach ($memories as [$key, $category, $content, $source]) {
            $existing = DB::table('sailor_memory_entries')
                ->where('owner_key', 'primary')->where('memory_key', $key)->first();
            $now = now();
            DB::table('sailor_memory_entries')->updateOrInsert(
                ['owner_key' => 'primary', 'memory_key' => $key],
                [
                    'id' => $existing->id ?? (string) Str::uuid(),
                    'category' => $category,
                    'content' => json_encode($content, JSON_THROW_ON_ERROR),
                    'source_type' => $source,
                    'source_reference' => 'User-provided Sailor One project profile, 25-26 Dec 2026',
                    'confidence' => 1.000,
                    'active' => true,
                    'ai_context_allowed' => true,
                    'verified_at' => null,
                    'created_at' => $existing->created_at ?? $now,
                    'updated_at' => $now,
                ]
            );
        }
    }
}
