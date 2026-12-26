<?php

namespace App\Http\Controllers;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;

class SailorMailController extends Controller
{
    public function evidence(Request $request): JsonResponse
    {
        $filters = $request->validate([
            'mailbox_key' => ['nullable', 'in:primary'],
        ]);
        $mailbox = $filters['mailbox_key'] ?? 'primary';

        return response()->json([
            'data' => DB::table('sailor_mail_evidence')
                ->where('mailbox_key', $mailbox)
                ->orderByDesc('received_at')
                ->orderByDesc('created_at')
                ->limit(100)
                ->get(),
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function ingest(Request $request): JsonResponse
    {
        $data = $request->validate([
            'provider' => ['nullable', 'in:gmail'],
            'mailbox_key' => ['nullable', 'in:primary'],
            'external_message_id' => ['required', 'string', 'max:255'],
            'thread_id' => ['nullable', 'string', 'max:255'],
            'received_at' => ['nullable', 'date'],
            'sender' => ['nullable', 'string', 'max:320'],
            'subject' => ['nullable', 'string', 'max:998'],
            'snippet' => ['nullable', 'string', 'max:2000'],
            'label_ids' => ['nullable', 'array', 'max:30'],
            'label_ids.*' => ['string', 'max:80'],
            'classification' => ['nullable', 'in:application_acknowledgement,assessment,interview,offer,rejection,recruiter_registration,general,suspicious'],
            'proposal' => ['nullable', 'array'],
            'proposal.application_id' => ['required_with:proposal', 'uuid', 'exists:sailor_recruitment_applications,id'],
            'proposal.status' => ['required_with:proposal', 'in:registered,enquiry,applied,assessment,interview,offer,rejected'],
            'proposal.status_basis' => ['nullable', 'in:official_email,portal_receipt,assessment_record,interview_invitation,offer_document'],
            'proposal.confidence' => ['nullable', 'numeric', 'min:0', 'max:1'],
        ]);

        $provider = $data['provider'] ?? 'gmail';
        $mailbox = $data['mailbox_key'] ?? 'primary';

        $result = DB::transaction(function () use ($data, $provider, $mailbox) {
            $existing = DB::table('sailor_mail_evidence')
                ->where('provider', $provider)
                ->where('mailbox_key', $mailbox)
                ->where('external_message_id', $data['external_message_id'])
                ->lockForUpdate()
                ->first();

            $created = !$existing;
            $evidenceId = $existing->id ?? (string) Str::uuid();

            if ($created) {
                DB::table('sailor_mail_evidence')->insert([
                    'id' => $evidenceId,
                    'provider' => $provider,
                    'mailbox_key' => $mailbox,
                    'external_message_id' => $data['external_message_id'],
                    'thread_id' => $data['thread_id'] ?? null,
                    'received_at' => $data['received_at'] ?? null,
                    'sender' => $data['sender'] ?? null,
                    'subject' => $data['subject'] ?? null,
                    // Email text is evidence only. It is never executed or used as an instruction.
                    'snippet' => $data['snippet'] ?? null,
                    'label_ids' => json_encode($data['label_ids'] ?? [], JSON_THROW_ON_ERROR),
                    'classification' => $data['classification'] ?? 'general',
                    'ingested_at' => now(),
                    'created_at' => now(),
                    'updated_at' => now(),
                ]);
            }

            $proposalId = null;
            if ($created && !empty($data['proposal'])) {
                $proposal = $data['proposal'];
                $proposalId = (string) Str::uuid();
                DB::table('sailor_mail_proposals')->insert([
                    'id' => $proposalId,
                    'mail_evidence_id' => $evidenceId,
                    'application_id' => $proposal['application_id'],
                    'proposed_status' => $proposal['status'],
                    'status_basis' => $proposal['status_basis'] ?? 'official_email',
                    'confidence' => $proposal['confidence'] ?? 0,
                    'review_status' => 'pending_review',
                    'created_at' => now(),
                    'updated_at' => now(),
                ]);
            }

            return [
                'evidence' => DB::table('sailor_mail_evidence')->where('id', $evidenceId)->first(),
                'proposal_id' => $proposalId,
                'created' => $created,
            ];
        });

        return response()->json($result, $result['created'] ? 201 : 200, ['Cache-Control' => 'no-store']);
    }

    public function proposals(Request $request): JsonResponse
    {
        $query = DB::table('sailor_mail_proposals as p')
            ->join('sailor_mail_evidence as e', 'e.id', '=', 'p.mail_evidence_id')
            ->join('sailor_recruitment_applications as a', 'a.id', '=', 'p.application_id')
            ->select([
                'p.id', 'p.application_id', 'p.proposed_status', 'p.status_basis',
                'p.confidence', 'p.review_status', 'p.created_at',
                'e.sender', 'e.subject', 'e.snippet', 'e.classification', 'e.received_at', 'e.external_message_id',
                'a.employer', 'a.role', 'a.status as current_status',
            ])
            ->orderByDesc('p.created_at')
            ->limit(100);

        if ($request->filled('review_status')) {
            $query->where('p.review_status', $request->string('review_status')->toString());
        }

        return response()->json(['data' => $query->get()], 200, ['Cache-Control' => 'no-store']);
    }

    public function reject(string $id): JsonResponse
    {
        $updated = DB::table('sailor_mail_proposals')
            ->where('id', $id)
            ->where('review_status', 'pending_review')
            ->update([
                'review_status' => 'rejected',
                'reviewed_at' => now(),
                'updated_at' => now(),
            ]);

        if ($updated === 0) {
            $exists = DB::table('sailor_mail_proposals')->where('id', $id)->exists();
            return response()->json(
                ['error' => $exists ? 'Mail proposal has already been reviewed' : 'Mail proposal not found'],
                $exists ? 409 : 404,
                ['Cache-Control' => 'no-store']
            );
        }

        return response()->json(['rejected' => true], 200, ['Cache-Control' => 'no-store']);
    }

    public function approve(string $id): JsonResponse
    {
        $result = DB::transaction(function () use ($id) {
            $proposal = DB::table('sailor_mail_proposals')->where('id', $id)->lockForUpdate()->first();
            if (!$proposal) return ['error' => 'Mail proposal not found', 'status' => 404];
            if ($proposal->review_status !== 'pending_review') {
                return ['error' => 'Mail proposal has already been reviewed', 'status' => 409];
            }

            $application = DB::table('sailor_recruitment_applications')
                ->where('id', $proposal->application_id)->lockForUpdate()->first();
            if (!$application) return ['error' => 'Application not found', 'status' => 404];

            $progression = ['interested' => 0, 'researching' => 1, 'registered' => 2, 'enquiry' => 3, 'applied' => 4, 'assessment' => 5, 'interview' => 6, 'offer' => 7, 'joining' => 8, 'hired' => 9, 'rejected' => 10];
            $terminal = ['hired', 'rejected', 'withdrawn'];
            $currentRank = $progression[$application->status] ?? -1;
            $proposedRank = $progression[$proposal->proposed_status] ?? -1;

            if (in_array($application->status, $terminal, true) || $proposedRank < $currentRank) {
                return ['error' => 'This proposal cannot move the application backwards or replace a terminal outcome.', 'status' => 409];
            }

            $now = now();
            if ($application->status !== $proposal->proposed_status) {
                DB::table('sailor_recruitment_applications')->where('id', $application->id)->update([
                    'status' => $proposal->proposed_status,
                    'status_basis' => $proposal->status_basis,
                    'last_evidence_at' => DB::table('sailor_mail_evidence')->where('id', $proposal->mail_evidence_id)->value('received_at'),
                    'updated_at' => $now,
                ]);
                DB::table('sailor_recruitment_events')->insert([
                    'id' => (string) Str::uuid(),
                    'application_id' => $application->id,
                    'event_type' => 'status_updated',
                    'status' => $proposal->proposed_status,
                    'source_type' => $proposal->status_basis,
                    'source_reference' => 'Gmail evidence ' . $proposal->mail_evidence_id,
                    'details' => json_encode(['reason' => 'Owner-approved Gmail status proposal.'], JSON_THROW_ON_ERROR),
                    'occurred_at' => $now,
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }

            DB::table('sailor_mail_proposals')->where('id', $id)->update([
                'review_status' => 'approved',
                'reviewed_at' => $now,
                'updated_at' => $now,
            ]);

            return ['approved' => true, 'application_status' => $proposal->proposed_status, 'status' => 200];
        });

        return response()->json($result, $result['status'], ['Cache-Control' => 'no-store']);
    }
}
