<?php

namespace App\Http\Controllers;

use App\Models\SailorActionRequest;
use App\Models\SailorJobLead;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Illuminate\Support\Str;
use Illuminate\Validation\Rule;

class SailorExecutionController extends Controller
{
    public function jobs(): JsonResponse
    {
        $latestScan = Schema::hasTable('sailor_job_scan_runs')
            ? DB::table('sailor_job_scan_runs')->orderByDesc('started_at')->first()
            : null;

        return response()->json([
            'data' => SailorJobLead::query()->latest()->limit(100)->get(),
            'latest_scan' => $latestScan,
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function storeJob(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'company' => ['required', 'string', 'max:180'],
            'role' => ['required', 'string', 'max:180'],
            'department' => ['nullable', 'string', 'max:120'],
            'cruise_line' => ['nullable', 'string', 'max:180'],
            'location' => ['nullable', 'string', 'max:180'],
            'source_url' => ['required', 'url', 'max:2048'],
            'apply_url' => ['nullable', 'url', 'max:2048'],
            'employment_type' => ['nullable', 'string', 'max:80'],
            'compensation' => ['nullable', 'string', 'max:120'],
            'currency' => ['nullable', 'string', 'max:8'],
            'status' => ['nullable', Rule::in(['discovered', 'shortlisted', 'applied', 'interview', 'offer', 'rejected', 'withdrawn'])],
            'requirements' => ['nullable', 'array', 'max:40'],
            'requirements.*' => ['string', 'max:500'],
            'notes' => ['nullable', 'string', 'max:5000'],
            'last_verified_at' => ['nullable', 'date'],
        ]);

        foreach (['source_url', 'apply_url'] as $urlField) {
            if (!empty($validated[$urlField]) && strtolower((string) parse_url($validated[$urlField], PHP_URL_SCHEME)) !== 'https') {
                return response()->json(['error' => $urlField . ' must use HTTPS.'], 422);
            }
        }

        $validated['source_url_hash'] = hash(
            'sha256',
            Str::lower(trim($validated['source_url'])) . '|' . Str::lower(trim($validated['role']))
        );

        $lead = SailorJobLead::updateOrCreate(
            ['source_url_hash' => $validated['source_url_hash']],
            $validated
        )->refresh();

        return response()->json(['data' => $lead], $lead->wasRecentlyCreated ? 201 : 200);
    }

    public function pendingActions(): JsonResponse
    {
        $actions = SailorActionRequest::query()
            ->where('status', 'pending_approval')
            ->latest()
            ->limit(50)
            ->get();

        $actions->each(function (SailorActionRequest $action): void {
            $job = $action->action_type === 'prepare_application_pack'
                ? SailorJobLead::query()->find($action->input['job_lead_id'] ?? null)
                : null;

            // Candidate profile and motivation are needed only by the executor,
            // never by the queue list UI.
            $action->makeHidden(['input', 'result', 'failure_reason']);
            $action->setAttribute('job', $job ? [
                'company' => $job->company,
                'role' => $job->role,
                'cruise_line' => $job->cruise_line,
                'source_url' => $job->source_url,
            ] : null);
        });

        return response()->json([
            'data' => $actions,
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function requestApplicationPack(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'job_lead_id' => ['required', 'uuid', 'exists:sailor_job_leads,id'],
            'candidate_profile' => ['required', 'string', 'min:30', 'max:5000'],
            'relevant_experience' => ['required', 'string', 'min:10', 'max:3000'],
            'motivation' => ['required', 'string', 'min:10', 'max:2000'],
        ]);

        $action = SailorActionRequest::create([
            'action_type' => 'prepare_application_pack',
            'status' => 'pending_approval',
            'input' => $validated,
        ]);

        return response()->json([
            'data' => $action,
            'message' => 'Application pack is queued. Explicit approval is required before generation.',
        ], 201);
    }

    public function approveAction(string $id): JsonResponse
    {
        $action = SailorActionRequest::query()->findOrFail($id);

        if ($action->status !== 'pending_approval') {
            return response()->json(['error' => 'Only pending actions can be approved.'], 409);
        }

        if ($action->action_type !== 'prepare_application_pack') {
            return response()->json(['error' => 'This action type has no registered executor.'], 422);
        }

        $result = DB::transaction(function () use ($action) {
            $locked = SailorActionRequest::query()->lockForUpdate()->findOrFail($action->id);
            if ($locked->status !== 'pending_approval') return null;

            $lead = SailorJobLead::query()->findOrFail($locked->input['job_lead_id']);
            $profile = trim($locked->input['candidate_profile']);
            $experience = trim($locked->input['relevant_experience']);
            $motivation = trim($locked->input['motivation']);

            $coverLetter = "Dear Hiring Team,\n\n"
                . "I am applying for the {$lead->role} opportunity with {$lead->company}.\n\n"
                . "Candidate profile (provided facts):\n{$profile}\n\n"
                . "Relevant experience (provided facts):\n{$experience}\n\n"
                . "Motivation for this role:\n{$motivation}\n\n"
                . "I would welcome the opportunity to discuss how my experience aligns with your requirements. "
                . "Thank you for your time and consideration.\n\nKind regards,\n[Your name]";

            $pack = [
                'job_lead_id' => $lead->id,
                'company' => $lead->company,
                'role' => $lead->role,
                'cover_letter_draft' => $coverLetter,
                'candidate_profile_used_verbatim' => true,
                'submission_status' => 'not_submitted',
                'next_step' => 'Review the draft and tailor it to the official job description. No email or application was sent.',
                'generated_at' => now()->toISOString(),
            ];

            $locked->status = 'executed';
            $locked->approved_at = now();
            $locked->executed_at = now();
            $locked->result = $pack;
            $locked->save();

            return $pack;
        });

        if ($result === null) return response()->json(['error' => 'This action was already processed.'], 409);
        return response()->json(['data' => $action->fresh(), 'result' => $result]);
    }

    public function rejectAction(string $id): JsonResponse
    {
        $rejected = DB::transaction(function () use ($id) {
            $action = SailorActionRequest::query()->lockForUpdate()->findOrFail($id);
            if ($action->status !== 'pending_approval') {
                return null;
            }

            $action->status = 'rejected';
            $action->save();
            return $action;
        });

        if ($rejected === null) {
            return response()->json(['error' => 'Only pending actions can be rejected.'], 409);
        }

        return response()->json(['data' => $rejected]);
    }
}
