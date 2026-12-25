<?php

namespace App\Http\Controllers;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;

class SailorMemoryController extends Controller
{
    public function memories(Request $request): JsonResponse
    {
        $query = DB::table('sailor_memory_entries')->where('owner_key', 'primary')->where('active', true);
        if ($request->filled('category')) {
            $query->where('category', $request->string('category')->toString());
        }
        if ($request->filled('q')) {
            $term = '%' . addcslashes($request->string('q')->toString(), '%_') . '%';
            $query->where(fn ($builder) => $builder->where('memory_key', 'like', $term)->orWhere('content', 'like', $term));
        }
        return response()->json(['data' => $query->orderByDesc('updated_at')->limit(200)->get()]);
    }

    public function upsertMemory(Request $request): JsonResponse
    {
        $data = $request->validate([
            'memory_key' => ['required', 'string', 'max:180'],
            'category' => ['required', 'string', 'max:64'],
            'content' => ['required', 'array'],
            'source_type' => ['nullable', 'in:user_confirmed,user_reported,email,official_source,derived'],
            'source_reference' => ['nullable', 'string', 'max:512'],
            'confidence' => ['nullable', 'numeric', 'min:0', 'max:1'],
            'verified_at' => ['nullable', 'date'],
            'ai_context_allowed' => ['nullable', 'boolean'],
        ]);

        $record = DB::transaction(function () use ($data) {
            $now = now();
            $existing = DB::table('sailor_memory_entries')
                ->where('owner_key', 'primary')->where('memory_key', $data['memory_key'])->lockForUpdate()->first();
            $id = $existing->id ?? (string) Str::uuid();
            $newContent = json_encode($data['content'], JSON_THROW_ON_ERROR);
            $oldContent = $existing->content ?? null;
            $eventType = $existing ? 'updated' : 'created';

            DB::table('sailor_memory_entries')->updateOrInsert(
                ['owner_key' => 'primary', 'memory_key' => $data['memory_key']],
                [
                    'id' => $id,
                    'category' => $data['category'],
                    'content' => $newContent,
                    'source_type' => $data['source_type'] ?? 'user_reported',
                    'source_reference' => $data['source_reference'] ?? null,
                    'confidence' => $data['confidence'] ?? 1.0,
                    'active' => true,
                    'ai_context_allowed' => $data['ai_context_allowed'] ?? ($existing->ai_context_allowed ?? false),
                    'verified_at' => $data['verified_at'] ?? null,
                    'created_at' => $existing->created_at ?? $now,
                    'updated_at' => $now,
                ]
            );

            if (!$existing || $oldContent !== $newContent) {
                DB::table('sailor_memory_events')->insert([
                    'id' => (string) Str::uuid(),
                    'memory_entry_id' => $id,
                    'event_type' => $eventType,
                    'previous_content' => $oldContent,
                    'current_content' => $newContent,
                    'source_type' => $data['source_type'] ?? 'user_reported',
                    'source_reference' => $data['source_reference'] ?? null,
                    'occurred_at' => $now,
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }

            return DB::table('sailor_memory_entries')->where('id', $id)->first();
        });

        return response()->json(['data' => $record]);
    }

    public function memoryHistory(string $id): JsonResponse
    {
        $exists = DB::table('sailor_memory_entries')
            ->where('id', $id)->where('owner_key', 'primary')->exists();
        if (!$exists) {
            return response()->json(['error' => 'Memory entry not found'], 404);
        }

        return response()->json([
            'data' => DB::table('sailor_memory_events')
                ->where('memory_entry_id', $id)
                ->orderByDesc('occurred_at')
                ->limit(100)
                ->get(),
        ]);
    }

    public function archiveMemory(string $id): JsonResponse
    {
        $archived = DB::transaction(function () use ($id) {
            $entry = DB::table('sailor_memory_entries')
                ->where('id', $id)->where('owner_key', 'primary')->lockForUpdate()->first();
            if (!$entry) return false;

            DB::table('sailor_memory_events')->insert([
                'id' => (string) Str::uuid(),
                'memory_entry_id' => $id,
                'event_type' => 'archived',
                'previous_content' => $entry->content,
                'current_content' => null,
                'source_type' => 'user_reported',
                'source_reference' => null,
                'occurred_at' => now(),
                'created_at' => now(),
                'updated_at' => now(),
            ]);
            DB::table('sailor_memory_entries')->where('id', $id)
                ->update(['active' => false, 'updated_at' => now()]);
            return true;
        });

        return $archived
            ? response()->json(['archived' => true])
            : response()->json(['error' => 'Memory entry not found'], 404);
    }


    public function applicationEvents(string $id): JsonResponse
    {
        $exists = DB::table('sailor_recruitment_applications')->where('id', $id)->exists();
        if (!$exists) {
            return response()->json(['error' => 'Application not found'], 404);
        }

        return response()->json([
            'data' => DB::table('sailor_recruitment_events')
                ->where('application_id', $id)
                ->orderByDesc('occurred_at')
                ->orderByDesc('created_at')
                ->limit(200)
                ->get(),
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function applications(): JsonResponse
    {
        return response()->json(['data' => DB::table('sailor_recruitment_applications')->orderByDesc('updated_at')->limit(250)->get()]);
    }

    public function upsertApplication(Request $request): JsonResponse
    {
        $data = $request->validate([
            'employer' => ['required', 'string', 'max:180'],
            'role' => ['required', 'string', 'max:180'],
            'department' => ['nullable', 'string', 'max:100'],
            'channel' => ['nullable', 'string', 'max:120'],
            'vessel' => ['nullable', 'string', 'max:180'],
            'status' => ['required', 'in:interested,researching,registered,enquiry,applied,assessment,interview,offer,joining,hired,rejected,withdrawn'],
            'status_basis' => ['nullable', 'in:official_email,user_reported,portal_receipt,assessment_record,interview_invitation,offer_document,derived'],
            'ai_context_allowed' => ['nullable', 'boolean'],
            'external_reference' => ['nullable', 'string', 'max:255'],
            'evidence_url' => ['nullable', 'url', 'max:2048'],
            'last_evidence_at' => ['nullable', 'date'],
            'next_action' => ['nullable', 'string', 'max:1000'],
            'next_action_at' => ['nullable', 'date'],
            'notes' => ['nullable', 'string', 'max:5000'],
            'event_type' => ['nullable', 'in:status_corrected,evidence_added,note_updated'],
            'event_source_reference' => ['nullable', 'string', 'max:512'],
        ]);

        $identityBasis = !empty($data['external_reference'])
            ? 'external:' . mb_strtolower(trim($data['external_reference']))
            : 'role:' . mb_strtolower(trim($data['employer'])) . '|' . mb_strtolower(trim($data['role'])) . '|' . mb_strtolower(trim($data['vessel'] ?? ''));
        $identity = hash('sha256', $identityBasis);

        $record = DB::transaction(function () use ($data, $identity) {
            $existing = DB::table('sailor_recruitment_applications')
                ->where('identity_hash', $identity)->lockForUpdate()->first();
            $id = $existing->id ?? (string) Str::uuid();
            $oldStatus = $existing->status ?? null;
            $requestedStatus = $data['status'];
            $progression = ['interested' => 0, 'researching' => 1, 'registered' => 2, 'enquiry' => 3, 'applied' => 4, 'assessment' => 5, 'interview' => 6, 'offer' => 7, 'joining' => 8, 'hired' => 9];
            $terminalStatuses = ['hired', 'rejected', 'withdrawn'];
            $explicitCorrection = ($data['event_type'] ?? null) === 'status_corrected';
            $effectiveStatus = $requestedStatus;

            // Stale imports cannot move an application backwards; terminal outcomes require an explicit correction.
            if ($oldStatus !== null && !$explicitCorrection) {
                if (in_array($oldStatus, $terminalStatuses, true)) {
                    $effectiveStatus = $oldStatus;
                } elseif (isset($progression[$oldStatus], $progression[$requestedStatus])
                    && $progression[$requestedStatus] < $progression[$oldStatus]) {
                    $effectiveStatus = $oldStatus;
                }
            }

            $now = now();
            $record = collect($data)->except(['event_type', 'event_source_reference'])->all();
            $record['status'] = $effectiveStatus;
            $record['identity_hash'] = $identity;
            $record['ai_context_allowed'] = $data['ai_context_allowed'] ?? ($existing->ai_context_allowed ?? false);
            $record['updated_at'] = $now;
            if (!$existing) $record['created_at'] = $now;
            DB::table('sailor_recruitment_applications')->updateOrInsert(
                ['identity_hash' => $identity], array_merge(['id' => $id], $record)
            );

            // Preserve an audit event even when a stale requested status is deliberately rejected.
            if (!$existing || $oldStatus !== $effectiveStatus || $requestedStatus !== $effectiveStatus
                || !empty($data['event_type']) || !empty($data['evidence_url'])) {
                DB::table('sailor_recruitment_events')->insert([
                    'id' => (string) Str::uuid(),
                    'application_id' => $id,
                    'event_type' => $data['event_type'] ?? ($oldStatus === null ? 'record_created' : ($oldStatus !== $effectiveStatus ? 'status_updated' : 'evidence_added')),
                    'status' => $effectiveStatus,
                    'source_type' => $data['status_basis'] ?? 'user_reported',
                    'source_reference' => $data['event_source_reference'] ?? $data['evidence_url'] ?? null,
                    'details' => json_encode(['previous_status' => $oldStatus, 'requested_status' => $requestedStatus, 'status_preserved_against_regression' => $requestedStatus !== $effectiveStatus], JSON_THROW_ON_ERROR),
                    'occurred_at' => $data['last_evidence_at'] ?? $now,
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }
            return DB::table('sailor_recruitment_applications')->where('id', $id)->first();
        });
        return response()->json(['data' => $record]);
    }

    public function providerStates(): JsonResponse
    {
        return response()->json(['data' => DB::table('sailor_ai_provider_states')->orderBy('provider')->orderBy('model')->get()]);
    }

    public function providerSuccess(string $provider, Request $request): JsonResponse
    {
        $data = $request->validate(['model' => ['nullable', 'string', 'max:160']]);
        $model = $data['model'] ?? 'default';
        $now = now();
        $existing = DB::table('sailor_ai_provider_states')->where('provider', $provider)->where('model', $model)->first();
        DB::table('sailor_ai_provider_states')->updateOrInsert(
            ['provider' => $provider, 'model' => $model],
            [
                'id' => $existing->id ?? (string) Str::uuid(),
                'state' => 'available',
                'last_error_code' => null,
                'cooldown_until' => null,
                'consecutive_failures' => 0,
                'last_success_at' => $now,
                'created_at' => $existing->created_at ?? $now,
                'updated_at' => $now,
            ]
        );
        return response()->json(['provider' => $provider, 'state' => 'available']);
    }

    public function providerFailure(string $provider, Request $request): JsonResponse
    {
        $data = $request->validate([
            'model' => ['nullable', 'string', 'max:160'],
            'error_code' => ['required', 'in:quota_exhausted,rate_limited,timeout,provider_unavailable,invalid_response,unknown'],
            'cooldown_minutes' => ['nullable', 'integer', 'min:1', 'max:1440'],
        ]);
        $model = $data['model'] ?? 'default';
        $current = DB::table('sailor_ai_provider_states')->where('provider', $provider)->where('model', $model)->first();
        $minutes = $data['cooldown_minutes'] ?? ($data['error_code'] === 'quota_exhausted' ? 360 : 5);
        $now = now();
        DB::table('sailor_ai_provider_states')->updateOrInsert(
            ['provider' => $provider, 'model' => $model],
            [
                'id' => $current->id ?? (string) Str::uuid(),
                'state' => $data['error_code'] === 'quota_exhausted' ? 'quota_exhausted' : 'cooldown',
                'last_error_code' => $data['error_code'],
                'cooldown_until' => $now->copy()->addMinutes($minutes),
                'last_failure_at' => $now,
                'consecutive_failures' => ($current->consecutive_failures ?? 0) + 1,
                'created_at' => $current->created_at ?? $now,
                'updated_at' => $now,
            ]
        );
        return response()->json([
            'provider' => $provider,
            'model' => $model,
            'state' => $data['error_code'] === 'quota_exhausted' ? 'quota_exhausted' : 'cooldown',
            'retry_after_minutes' => $minutes,
        ]);
    }

    public function recordUsage(Request $request): JsonResponse
    {
        $data = $request->validate([
            'task_type' => ['required', 'string', 'max:80'],
            'provider' => ['required', 'string', 'max:80'],
            'model' => ['nullable', 'string', 'max:160'],
            'outcome' => ['required', 'in:success,quota_exhausted,rate_limited,timeout,error'],
            'input_tokens' => ['nullable', 'integer', 'min:0'],
            'output_tokens' => ['nullable', 'integer', 'min:0'],
            'latency_ms' => ['nullable', 'integer', 'min:0'],
            'failure_code' => ['nullable', 'string', 'max:80'],
        ]);
        $id = (string) Str::uuid();
        DB::table('sailor_ai_usage_events')->insert(array_merge($data, [
            'id' => $id,
            'free_tier' => true,
            'estimated_cost' => 0,
            'occurred_at' => now(),
            'created_at' => now(),
            'updated_at' => now(),
        ]));
        return response()->json(['id' => $id, 'recorded' => true], 201);
    }
}
