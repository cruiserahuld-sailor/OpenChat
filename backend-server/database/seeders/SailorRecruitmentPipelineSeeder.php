<?php

namespace Database\Seeders;

use Illuminate\Database\Seeder;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;

class SailorRecruitmentPipelineSeeder extends Seeder
{
    public function run(): void
    {
        // Evidence labels deliberately distinguish a confirmed submission from an enquiry or profile receipt.
        $records = [
            ['Royal Caribbean International', 'Guest Services', 'Hotel', 'SeaTrack', 'applied', 'portal_receipt', 'Receipt/acknowledgement confirmed; awaiting screening update.', 'Monitor recruitment email and application portal.'],
            ['Royal Caribbean International', 'Shore Excursions', 'Shore Excursions', 'SeaTrack', 'applied', 'portal_receipt', 'Receipt/acknowledgement confirmed; awaiting screening update.', 'Monitor recruitment email and application portal.'],
            ['MSC Cruises', 'Bike Leader', 'Onboard Activities', 'MSC Careers', 'applied', 'portal_receipt', 'Application received and under review.', 'Monitor application status; do not submit a duplicate.'],
            ['MSC Cruises', 'Assistant Bike Leader', 'Onboard Activities', 'MSC Careers', 'applied', 'portal_receipt', 'Application received and under review.', 'Monitor application status; do not submit a duplicate.'],
            ['MSC Cruises', 'Cruise Ambassador', 'Guest Services', 'MSC Careers', 'applied', 'user_reported', 'User reports submission on 25 Dec 2026 using a CV prepared with Claude; ATS acknowledgement not yet verified.', 'Wait for ATS receipt or screening update; do not reapply.'],
            ['Explora Journeys', 'Assistant Retail Manager', 'Retail', 'Recruitment acknowledgement', 'applied', 'official_email', 'Acknowledgement received; application under review.', 'Monitor recruiter email.'],
            ['Costa Cruises', 'Shop Supervisor', 'Retail', 'Cruise Careers', 'applied', 'portal_receipt', 'Application confirmation received through Cruise Careers.', 'Monitor application status.'],
            ['Harding+', 'Retail opportunity', 'Retail', 'Harding+ portal', 'assessment', 'assessment_record', 'Application under review; Big5 assessment completed 25 Dec 2026.', 'Await assessment/recruiter outcome.'],
            ['EFFY', 'Retail Assistant Manager', 'Retail', 'Harding+ / EFFY assessment', 'assessment', 'assessment_record', 'Application completed and assessment completed 25 Dec 2026.', 'Await assessment result and recruiter update.'],
            ['CSSI', 'Recruitment assessment', 'Recruitment partner', 'CSSI', 'assessment', 'user_reported', 'CSSI assessment completion reported; specific employer vacancy not established.', 'Keep assessment record; do not treat as an employer offer.'],
            ['Kamaxi', 'Skills assessment', 'Recruitment partner', 'Kamaxi', 'assessment', 'official_email', 'Skills assessment requested; completion/result pending.', 'Complete or follow up on the requested assessment.'],
            ['Crystal', 'Cruise employment enquiry', 'Unspecified', 'Crystal recruitment', 'enquiry', 'official_email', 'Enquiry acknowledgement only; not a submitted application.', 'Wait for a suitable vacancy or recruiter response.'],
            ['Park West', 'Onboard Art Associate', 'Retail', 'Recruiter ATS', 'applied', 'user_reported', 'Recruiter provided ATS instructions; user replied that submission was completed. ATS acceptance remains unverified.', 'Verify ATS acceptance; do not claim confirmed receipt yet.'],
            ['Viking Ocean & Expedition', 'Guest Services', 'Hotel', 'Air Borne email', 'enquiry', 'user_reported', 'Email sent to Air Borne on 24 Dec 2026; recruiter out of office through 27 Dec 2026.', 'Follow up after recruiter returns, if no response.'],
            ['Heinemann', 'General Applications APAC profile', 'Retail', 'Heinemann careers', 'registered', 'portal_receipt', 'General profile receipt only; not a specific shipboard vacancy application.', 'Monitor profile/recruitment updates.'],
            ['ROHI', 'Cruise recruitment opportunity', 'Unspecified', 'ROHI interview', 'interview', 'official_email', 'Interview scheduled for 10 May 2027 at 10:00 IST via Teams.', 'Prepare for the scheduled interview.'],
            ['Air Borne', 'Recruitment registration', 'Recruitment partner', 'Air Borne registration', 'registered', 'user_reported', 'Registration recorded; no employer application inferred.', 'Monitor matching shipboard vacancies.'],
            ['Holland America Line / Seabourn', 'Talent profile', 'Hotel / Retail', 'Careers talent profile', 'registered', 'portal_receipt', 'Talent profile created; no specific vacancy application inferred.', 'Monitor matching shipboard vacancies.'],
            ['Clarendon', 'Cruise employment enquiry', 'Unspecified', 'Recruitment enquiry', 'enquiry', 'user_reported', 'Enquiry recorded; application status not confirmed.', 'Await recruiter response.'],
            ['Cordelia Cruises', 'Cruise employment enquiry', 'Unspecified', 'Recruitment enquiry', 'enquiry', 'user_reported', 'Enquiry recorded; application status not confirmed.', 'Await recruiter response.'],
            ['Viking', 'Cruise employment enquiry', 'Unspecified', 'Recruitment enquiry', 'enquiry', 'user_reported', 'Enquiry recorded; separate from the Air Borne Guest Services email.', 'Await recruiter response.'],
            ['Ocean K', 'Cruise employment enquiry', 'Unspecified', 'Recruitment enquiry', 'enquiry', 'user_reported', 'Enquiry recorded; application status not confirmed.', 'Await recruiter response.'],
            ['Starboard', 'Onboard retail opportunities', 'Retail', 'Official careers research', 'researching', 'user_reported', 'Researching/pending; no submitted application established.', 'Check official onboard retail vacancies and application route.'],
            ['Margaritaville at Sea', 'Shipboard application', 'Unspecified', 'Employer forms', 'applied', 'user_reported', 'Application forms reported submitted.', 'Monitor confirmation and recruitment updates.'],
        ];

        foreach ($records as [$employer, $role, $department, $channel, $status, $basis, $notes, $nextAction]) {
            $identity = hash('sha256', mb_strtolower(trim($employer)) . '|' . mb_strtolower(trim($role)) . '|');
            $existing = DB::table('sailor_recruitment_applications')->where('identity_hash', $identity)->first();
            $id = $existing->id ?? (string) Str::uuid();
            $now = now();
            DB::table('sailor_recruitment_applications')->updateOrInsert(
                ['identity_hash' => $identity],
                [
                    'id' => $id,
                    'employer' => $employer,
                    'role' => $role,
                    'department' => $department,
                    'channel' => $channel,
                    'status' => $status,
                    'status_basis' => $basis,
                    'ai_context_allowed' => true,
                    'notes' => $notes,
                    'next_action' => $nextAction,
                    'updated_at' => $now,
                    'created_at' => $existing->created_at ?? $now,
                ]
            );
            if (!$existing) {
                DB::table('sailor_recruitment_events')->insert([
                    'id' => (string) Str::uuid(),
                    'application_id' => $id,
                    'event_type' => 'pipeline_imported',
                    'status' => $status,
                    'source_type' => $basis,
                    'source_reference' => 'Project recruitment tracker snapshot; 25-26 Dec 2026',
                    'details' => json_encode(['note' => $notes], JSON_THROW_ON_ERROR),
                    'occurred_at' => $now,
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }
        }
    }
}
