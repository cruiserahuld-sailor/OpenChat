<?php

namespace App\Http\Controllers;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Crypt;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Str;
use Illuminate\Support\Carbon;
use Throwable;

class SailorGmailOAuthController extends Controller
{
    private const SCOPE = 'https://www.googleapis.com/auth/gmail.readonly';
    private const AUTHORIZE_URL = 'https://accounts.google.com/o/oauth2/v2/auth';
    private const TOKEN_URL = 'https://oauth2.googleapis.com/token';
    private const PROFILE_URL = 'https://gmail.googleapis.com/gmail/v1/users/me/profile';

    public function start(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        $clientId = (string) config('services.google_gmail.client_id', '');
        $redirectUri = (string) config('services.google_gmail.redirect_uri', '');

        if ($ownerUid === '' || $clientId === '' || $redirectUri === '' || !str_starts_with($redirectUri, 'https://')) {
            return $this->error('Gmail OAuth is not configured for a secure HTTPS callback.', 503);
        }

        // Bound storage growth from one-use OAuth states without touching live attempts.
        DB::table('sailor_gmail_oauth_states')->where('expires_at', '<=', now())->delete();

        $state = Str::random(64);
        DB::table('sailor_gmail_oauth_states')->insert([
            'id' => (string) Str::uuid(),
            'state_hash' => hash('sha256', $state),
            'owner_uid' => $ownerUid,
            'expires_at' => now()->addMinutes(10),
            'created_at' => now(),
            'updated_at' => now(),
        ]);

        $query = http_build_query([
            'client_id' => $clientId,
            'redirect_uri' => $redirectUri,
            'response_type' => 'code',
            'scope' => self::SCOPE,
            'access_type' => 'offline',
            'prompt' => 'consent',
            'include_granted_scopes' => 'false',
            'state' => $state,
        ], '', '&', PHP_QUERY_RFC3986);

        return response()->json([
            'authorization_url' => self::AUTHORIZE_URL . '?' . $query,
            'expires_in_seconds' => 600,
            'scope' => self::SCOPE,
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function callback(Request $request): JsonResponse
    {
        $state = (string) $request->query('state', '');
        $code = (string) $request->query('code', '');
        if ($state === '' || strlen($state) > 256) {
            return $this->error('Gmail authorization state is missing or invalid.', 400);
        }

        $stateRow = DB::transaction(function () use ($state) {
            $row = DB::table('sailor_gmail_oauth_states')
                ->where('state_hash', hash('sha256', $state))
                ->first();

            if (!$row || $row->consumed_at !== null || now()->greaterThanOrEqualTo($row->expires_at)) {
                return null;
            }

            // Conditional update makes state consumption one-use even where row locks are unsupported.
            $consumed = DB::table('sailor_gmail_oauth_states')
                ->where('id', $row->id)
                ->whereNull('consumed_at')
                ->where('expires_at', '>', now())
                ->update([
                    'consumed_at' => now(),
                    'updated_at' => now(),
                ]);

            return $consumed === 1 ? $row : null;
        });

        if (!$stateRow) {
            return $this->error('Gmail authorization state is invalid, expired, or already used.', 400);
        }

        $configuredOwnerUid = (string) config('firebase_auth.owner_uid', '');
        if ($configuredOwnerUid === '' || !hash_equals($configuredOwnerUid, (string) $stateRow->owner_uid)) {
            return $this->error('Gmail authorization owner no longer matches the configured account.', 403);
        }

        // Consume valid state even when the owner denies consent or Google omits a code.
        if ($code === '' || strlen($code) > 4096 || $request->filled('error')) {
            return $this->error('Gmail authorization was not completed.', 400);
        }

        $clientId = (string) config('services.google_gmail.client_id', '');
        $clientSecret = (string) config('services.google_gmail.client_secret', '');
        $redirectUri = (string) config('services.google_gmail.redirect_uri', '');
        if ($clientId === '' || $clientSecret === '' || $redirectUri === '' || !str_starts_with($redirectUri, 'https://')) {
            return $this->error('Gmail OAuth server configuration is incomplete.', 503);
        }

        $callbackLockToken = null;
        $callbackConnectionId = null;

        try {
            $tokenResponse = Http::asForm()->acceptJson()->timeout(10)->post(self::TOKEN_URL, [
                'code' => $code,
                'client_id' => $clientId,
                'client_secret' => $clientSecret,
                'redirect_uri' => $redirectUri,
                'grant_type' => 'authorization_code',
            ]);

            if (!$tokenResponse->successful()) {
                return $this->error('Google token exchange failed. Start a new connection attempt.', 502);
            }

            $tokens = $tokenResponse->json();
            $accessToken = is_array($tokens) ? (string) ($tokens['access_token'] ?? '') : '';
            $refreshToken = is_array($tokens) ? (string) ($tokens['refresh_token'] ?? '') : '';
            $scope = is_array($tokens) ? (string) ($tokens['scope'] ?? '') : '';
            $grantedScopes = preg_split('/\s+/', trim($scope)) ?: [];

            if ($accessToken === '' || $refreshToken === '' || !in_array(self::SCOPE, $grantedScopes, true)) {
                return $this->error('Google did not grant the required read-only scope and offline refresh access. No connection was saved.', 403);
            }

            $profileResponse = Http::withToken($accessToken)->acceptJson()->timeout(10)->get(self::PROFILE_URL);
            if (!$profileResponse->successful()) {
                return $this->error('The authorized Gmail mailbox could not be verified.', 502);
            }

            $email = strtolower(trim((string) $profileResponse->json('emailAddress', '')));
            if ($email === '' || strlen($email) > 320 || !filter_var($email, FILTER_VALIDATE_EMAIL)) {
                return $this->error('Google returned an invalid mailbox identity.', 502);
            }

            $existingConnection = DB::table('sailor_gmail_connections')
                ->where('owner_uid', $stateRow->owner_uid)
                ->first();

            if ($existingConnection) {
                $existingMailbox = strtolower(trim((string) $existingConnection->mailbox_email));
                if (!hash_equals($existingMailbox, $email)) {
                    return $this->error(
                        'This Sailor One profile is already bound to a different Gmail mailbox. The mailbox must be migrated explicitly before switching accounts.',
                        409
                    );
                }

                if (($existingConnection->connection_status ?? '') === 'revocation_pending') {
                    return $this->error(
                        'Google grant revocation is still pending. Retry disconnect before reconnecting this mailbox.',
                        409
                    );
                }

                if (
                    !empty($existingConnection->sync_lock_token)
                    && !empty($existingConnection->sync_lock_expires_at)
                    && now()->lt($existingConnection->sync_lock_expires_at)
                ) {
                    return $this->error('A Gmail sync is in progress. Finish it before reconnecting.', 409);
                }
            }

            $callbackLockToken = (string) Str::uuid();
            if ($existingConnection) {
                // Reuse the same atomic lease as sync/disconnect. A read-then-check
                // permits a disconnect to begin between the check and token replacement.
                $lockAcquired = DB::table('sailor_gmail_connections')
                    ->where('id', $existingConnection->id)
                    ->where(function ($query) {
                        $query->whereNull('sync_lock_expires_at')
                            ->orWhere('sync_lock_expires_at', '<=', now());
                    })
                    ->update([
                        'sync_lock_token' => $callbackLockToken,
                        'sync_lock_expires_at' => now()->addMinutes(15),
                        'updated_at' => now(),
                    ]);

                if ($lockAcquired !== 1) {
                    return $this->error('A Gmail sync or disconnect is in progress. Finish it before reconnecting.', 409);
                }

                $callbackConnectionId = $existingConnection->id;
                $updated = DB::table('sailor_gmail_connections')
                    ->where('id', $callbackConnectionId)
                    ->where('sync_lock_token', $callbackLockToken)
                    ->update([
                        'mailbox_email' => $email,
                        'refresh_token_encrypted' => Crypt::encryptString($refreshToken),
                        'granted_scope' => self::SCOPE,
                        'connection_status' => 'connected',
                        'connected_at' => now(),
                        'updated_at' => now(),
                    ]);

                if ($updated !== 1) {
                    return $this->error('Gmail connection changed during authorization. Start a new connection attempt.', 409);
                }
            } else {
                // The unique owner_uid constraint makes simultaneous first-time callbacks
                // fail closed: only one may create the mailbox row.
                $callbackConnectionId = (string) Str::uuid();
                $inserted = DB::table('sailor_gmail_connections')->insertOrIgnore([
                    'id' => $callbackConnectionId,
                    'owner_uid' => $stateRow->owner_uid,
                    'mailbox_email' => $email,
                    'refresh_token_encrypted' => Crypt::encryptString($refreshToken),
                    'granted_scope' => self::SCOPE,
                    'connection_status' => 'connected',
                    'connected_at' => now(),
                    'sync_lock_token' => $callbackLockToken,
                    'sync_lock_expires_at' => now()->addMinutes(15),
                    'created_at' => now(),
                    'updated_at' => now(),
                ]);

                if ($inserted !== 1) {
                    $callbackConnectionId = null;
                    $callbackLockToken = null;
                    return $this->error('A Gmail connection was created by another authorization attempt. Check status before retrying.', 409);
                }
            }

            return response()->json([
                'connected' => true,
                'mailbox' => $email,
                'scope' => self::SCOPE,
                'sync_enabled' => true,
                'message' => 'Gmail connected with read-only access. Recent inbox sync is available through the authenticated mobile endpoint.',
            ], 200, ['Cache-Control' => 'no-store']);
        } catch (Throwable $error) {
            report($error);
            return $this->error('Gmail connection could not be completed. Start a new attempt.', 502);
        } finally {
            if ($callbackLockToken !== null && $callbackConnectionId !== null) {
                DB::table('sailor_gmail_connections')
                    ->where('id', $callbackConnectionId)
                    ->where('sync_lock_token', $callbackLockToken)
                    ->update([
                        'sync_lock_token' => null,
                        'sync_lock_expires_at' => null,
                        'updated_at' => now(),
                    ]);
            }
        }
    }

    public function status(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        $connection = DB::table('sailor_gmail_connections')->where('owner_uid', $ownerUid)->first();

        return response()->json([
            'connected' => (bool) ($connection && $connection->connection_status === 'connected'),
            'mailbox' => $connection?->mailbox_email,
            'scope' => $connection?->granted_scope,
            'sync_enabled' => (bool) ($connection && $connection->connection_status === 'connected'),
            'last_synced_at' => $connection?->last_synced_at,
            'last_history_id' => $connection?->last_history_id,
            'status' => $connection?->connection_status ?? 'disconnected',
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function sync(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        $connection = DB::table('sailor_gmail_connections')->where('owner_uid', $ownerUid)->first();

        if (!$connection || $connection->connection_status !== 'connected') {
            return $this->error('Gmail is not connected. Reconnect before syncing.', 409);
        }
        if (!hash_equals(self::SCOPE, (string) $connection->granted_scope)) {
            return $this->error('Stored Gmail permission is not read-only. Disconnect and reconnect safely.', 403);
        }

        // Only one sync may advance this mailbox's durable page cursor at a time.
        // The lease expires automatically if a worker dies before releasing it.
        $syncLockToken = (string) Str::uuid();
        $lockAcquired = DB::table('sailor_gmail_connections')
            ->where('id', $connection->id)
            ->where(function ($query) {
                $query->whereNull('sync_lock_expires_at')
                    ->orWhere('sync_lock_expires_at', '<=', now());
            })
            ->update([
                'sync_lock_token' => $syncLockToken,
                'sync_lock_expires_at' => now()->addMinutes(15),
                'updated_at' => now(),
            ]);

        if ($lockAcquired !== 1) {
            return $this->error('A Gmail sync is already in progress. Wait for it to finish before retrying.', 409);
        }

        try {
            $refreshResponse = Http::asForm()->acceptJson()->timeout(10)->post(self::TOKEN_URL, [
                'client_id' => (string) config('services.google_gmail.client_id', ''),
                'client_secret' => (string) config('services.google_gmail.client_secret', ''),
                'refresh_token' => Crypt::decryptString($connection->refresh_token_encrypted),
                'grant_type' => 'refresh_token',
            ]);

            if (!$refreshResponse->successful()) {
                DB::table('sailor_gmail_connections')->where('id', $connection->id)->update([
                    'connection_status' => 'reconnect_required',
                    'updated_at' => now(),
                ]);
                return $this->error('Google rejected the refresh token. Reconnect Gmail to continue.', 409);
            }

            $accessToken = (string) $refreshResponse->json('access_token', '');
            if ($accessToken === '') {
                return $this->error('Google returned no access token. Try reconnecting Gmail.', 502);
            }

            $listParams = [
                'maxResults' => 50,
                'q' => 'newer_than:30d category:primary {application interview assessment offer recruitment recruiter cruise}',
            ];
            $resumePageToken = is_string($connection->pending_page_token ?? null)
                ? $connection->pending_page_token
                : '';
            if ($resumePageToken !== '') {
                $listParams['pageToken'] = $resumePageToken;
            }

            $listResponse = Http::withToken($accessToken)->acceptJson()->timeout(15)->get(
                'https://gmail.googleapis.com/gmail/v1/users/me/messages',
                $listParams
            );
            if (!$listResponse->successful()) {
                // Gmail page tokens can expire. Clearing only the continuation cursor is safe:
                // the history checkpoint remains unchanged and the next sync restarts idempotently.
                if ($resumePageToken !== '' && $listResponse->status() === 400) {
                    DB::table('sailor_gmail_connections')->where('id', $connection->id)->update([
                        'pending_page_token' => null,
                        'updated_at' => now(),
                    ]);
                    return $this->error('Gmail continuation expired. The next sync will safely restart from the first page.', 409);
                }
                return $this->error('Gmail could not list recent messages. No sync checkpoint was advanced.', 502);
            }

            $messages = $listResponse->json('messages', []);
            if (!is_array($messages)) {
                return $this->error('Gmail returned an invalid message list.', 502);
            }

            $inserted = 0;
            $failed = 0;
            $scanned = 0;
            foreach (array_slice($messages, 0, 50) as $item) {
                $messageId = is_array($item) ? (string) ($item['id'] ?? '') : '';
                if ($messageId === '' || strlen($messageId) > 255) {
                    $failed++;
                    continue;
                }

                $url = 'https://gmail.googleapis.com/gmail/v1/users/me/messages/' . rawurlencode($messageId)
                    . '?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date';
                $messageResponse = Http::withToken($accessToken)->acceptJson()->timeout(10)->get($url);
                if (!$messageResponse->successful()) {
                    $failed++;
                    continue;
                }

                $message = $messageResponse->json();
                if (!is_array($message)) {
                    $failed++;
                    continue;
                }

                $headers = [];
                foreach (($message['payload']['headers'] ?? []) as $header) {
                    if (is_array($header) && isset($header['name'])) {
                        $headers[strtolower((string) $header['name'])] = (string) ($header['value'] ?? '');
                    }
                }

                $receivedAt = null;
                $internalDate = filter_var($message['internalDate'] ?? null, FILTER_VALIDATE_INT);
                if ($internalDate !== false && $internalDate > 0) {
                    $receivedAt = Carbon::createFromTimestamp((int) floor($internalDate / 1000), 'UTC')->toDateTimeString();
                } elseif (!empty($headers['date'])) {
                    try {
                        $receivedAt = Carbon::parse($headers['date'])->utc()->toDateTimeString();
                    } catch (Throwable $ignored) {
                        $receivedAt = null;
                    }
                }

                $subject = mb_substr(trim($headers['subject'] ?? ''), 0, 998);
                $sender = mb_substr(trim($headers['from'] ?? ''), 0, 320);
                $snippet = mb_substr((string) ($message['snippet'] ?? ''), 0, 2000);
                $labels = array_values(array_filter($message['labelIds'] ?? [], 'is_string'));
                $classification = $this->classify($subject, $snippet);

                $newEvidence = DB::table('sailor_mail_evidence')->insertOrIgnore([
                    'id' => (string) Str::uuid(),
                    'provider' => 'gmail',
                    'mailbox_key' => 'primary',
                    'external_message_id' => $messageId,
                    'thread_id' => mb_substr((string) ($message['threadId'] ?? ''), 0, 255) ?: null,
                    'received_at' => $receivedAt,
                    'sender' => $sender ?: null,
                    'subject' => $subject ?: null,
                    // Gmail snippets are untrusted evidence and are never interpreted as instructions.
                    'snippet' => $snippet ?: null,
                    'label_ids' => json_encode(array_slice($labels, 0, 30), JSON_THROW_ON_ERROR),
                    'classification' => $classification,
                    'ingested_at' => now(),
                    'created_at' => now(),
                    'updated_at' => now(),
                ]);
                $inserted += $newEvidence;
                if ($newEvidence === 1) {
                    $evidenceId = DB::table('sailor_mail_evidence')
                        ->where('provider', 'gmail')
                        ->where('mailbox_key', 'primary')
                        ->where('external_message_id', $messageId)
                        ->value('id');
                    if (is_string($evidenceId)) {
                        $this->createStatusProposal($evidenceId, $sender, $subject, $snippet, $classification);
                    }
                }
                $scanned++;
            }

            $nextPageToken = $listResponse->json('nextPageToken');
            if ($nextPageToken !== null && (!is_string($nextPageToken) || $nextPageToken === '' || strlen($nextPageToken) > 8192)) {
                return $this->error('Gmail returned an invalid continuation token. The sync checkpoint was preserved.', 502);
            }
            $hasMore = is_string($nextPageToken) && $nextPageToken !== '';
            if ($failed > 0) {
                // Keep the current page token so a retry reprocesses this page, not a later one.
                // Already inserted evidence is idempotent.
                return response()->json([
                    'synced' => true,
                    'mailbox' => $connection->mailbox_email,
                    'scanned' => $scanned,
                    'inserted' => $inserted,
                    'failed' => $failed,
                    'partial' => true,
                    'next_page_available' => $resumePageToken !== '' || $hasMore,
                    'message' => 'This page was only partially processed. Its continuation position and the history checkpoint were preserved; retry safely.',
                ], 200, ['Cache-Control' => 'no-store']);
            }

            if ($hasMore) {
                DB::table('sailor_gmail_connections')->where('id', $connection->id)->update([
                    'pending_page_token' => $nextPageToken,
                    'updated_at' => now(),
                ]);
                return response()->json([
                    'synced' => true,
                    'mailbox' => $connection->mailbox_email,
                    'scanned' => $scanned,
                    'inserted' => $inserted,
                    'failed' => 0,
                    'partial' => true,
                    'next_page_available' => true,
                    'message' => 'This page was processed. The next Gmail page is queued for the next sync; the history checkpoint remains unchanged.',
                ], 200, ['Cache-Control' => 'no-store']);
            }

            $profileResponse = Http::withToken($accessToken)->acceptJson()->timeout(10)->get(self::PROFILE_URL);
            if (!$profileResponse->successful()) {
                return $this->error('Messages were checked, but Gmail sync checkpoint could not be verified. Retry safely.', 502);
            }

            DB::table('sailor_gmail_connections')->where('id', $connection->id)->update([
                'last_history_id' => (string) $profileResponse->json('historyId', $connection->last_history_id),
                'last_synced_at' => now(),
                'pending_page_token' => null,
                'updated_at' => now(),
            ]);

            return response()->json([
                'synced' => true,
                'mailbox' => $connection->mailbox_email,
                'scanned' => $scanned,
                'inserted' => $inserted,
                'failed' => 0,
                'partial' => false,
                'next_page_available' => false,
                'message' => 'Recent message metadata and bounded snippets were read. No attachments or message modifications were requested.',
            ], 200, ['Cache-Control' => 'no-store']);
        } catch (Throwable $error) {
            if (app()->environment('testing')) {
                throw $error;
            }
            report($error);
            return $this->error('Gmail sync failed safely. Existing evidence and sync checkpoint were preserved.', 502);
        } finally {
            DB::table('sailor_gmail_connections')
                ->where('id', $connection->id)
                ->where('sync_lock_token', $syncLockToken)
                ->update([
                    'sync_lock_token' => null,
                    'sync_lock_expires_at' => null,
                    'updated_at' => now(),
                ]);
        }
    }

    private function createStatusProposal(string $evidenceId, string $sender, string $subject, string $snippet, string $classification): void
    {
        $statusMap = [
            'application_acknowledgement' => ['applied', 'official_email'],
            'assessment' => ['assessment', 'assessment_record'],
            'interview' => ['interview', 'interview_invitation'],
            'offer' => ['offer', 'offer_document'],
            'rejection' => ['rejected', 'official_email'],
        ];
        if (!isset($statusMap[$classification])) {
            return;
        }

        $combined = mb_strtolower($sender . ' ' . $subject . ' ' . $snippet);
        $applications = DB::table('sailor_recruitment_applications')
            ->select(['id', 'employer', 'role', 'status'])
            ->get();
        $candidates = [];

        foreach ($applications as $application) {
            $employerKey = preg_replace('/[^a-z0-9]/', '', mb_strtolower((string) $application->employer));
            $aliases = [
                'royalcaribbean' => ['royalcaribbean', 'rclcruises'],
                'msccruises' => ['msccruises'],
                'explorajourneys' => ['explorajourneys', 'explora'],
                'costacruises' => ['costacruises'],
                'effyjewelry' => ['effyjewelry', 'effy'],
                'parkwestgallery' => ['parkwestgallery', 'parkwest'],
                'hardingbrothers' => ['hardingbrothers', 'hardingplus', 'harding'],
                'margaritavilleatsea' => ['margaritavilleatsea', 'margaritaville'],
                'crystalcruises' => ['crystalcruises'],
                'viking' => ['vikingcruises', 'viking'],
            ];
            $employerAliases = $aliases[$employerKey] ?? (strlen($employerKey) >= 6 ? [$employerKey] : []);
            $matched = false;
            foreach ($employerAliases as $alias) {
                if ($alias !== '' && str_contains(preg_replace('/[^a-z0-9]/', '', $combined), $alias)) {
                    $matched = true;
                    break;
                }
            }
            if ($matched) {
                $candidates[] = $application;
            }
        }

        if (count($candidates) > 1) {
            $roleMatches = [];
            foreach ($candidates as $candidate) {
                $tokens = preg_split('/[^a-z0-9]+/', mb_strtolower((string) $candidate->role)) ?: [];
                $tokens = array_values(array_filter($tokens, static function ($token) {
                    return strlen($token) >= 4 && !in_array($token, [
                        'assistant', 'associate', 'department', 'shipboard', 'onboard', 'cruise',
                        'staff', 'officer', 'brand', 'sales', 'role',
                    ], true);
                }));
                $matches = 0;
                foreach ($tokens as $token) {
                    if (str_contains($combined, $token)) $matches++;
                }
                if (count($tokens) > 0 && $matches >= min(2, count($tokens))) {
                    $roleMatches[] = $candidate;
                }
            }
            $candidates = $roleMatches;
        }

        if (count($candidates) !== 1) {
            return;
        }

        $application = $candidates[0];
        $progression = [
            'interested' => 0, 'researching' => 1, 'registered' => 2, 'enquiry' => 3,
            'applied' => 4, 'assessment' => 5, 'interview' => 6, 'offer' => 7,
            'joining' => 8, 'hired' => 9, 'rejected' => 10,
        ];
        $terminal = ['hired', 'rejected', 'withdrawn'];
        $proposedStatus = $statusMap[$classification][0];
        if (in_array($application->status, $terminal, true)
            || ($progression[$proposedStatus] ?? -1) <= ($progression[$application->status] ?? -1)) {
            return;
        }

        DB::table('sailor_mail_proposals')->insertOrIgnore([
            'id' => (string) Str::uuid(),
            'mail_evidence_id' => $evidenceId,
            'application_id' => $application->id,
            'proposed_status' => $proposedStatus,
            'status_basis' => $statusMap[$classification][1],
            'confidence' => 0.920,
            'review_status' => 'pending_review',
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }

    private function classify(string $subject, string $snippet): string
    {
        $text = mb_strtolower($subject . ' ' . $snippet);
        if (preg_match('/\b(interview|meeting invitation|interview slot)\b/', $text)) return 'interview';
        if (preg_match('/\b(assessment|online test|psychometric)\b/', $text)) return 'assessment';
        if (preg_match('/\b(offer letter|employment offer|joining instructions)\b/', $text)) return 'offer';
        if (preg_match('/\b(regret to inform|not be progressing|unsuccessful|rejection)\b/', $text)) return 'rejection';
        if (preg_match('/\b(application received|application submitted|thank you for applying)\b/', $text)) return 'application_acknowledgement';
        if (preg_match('/\b(recruiter registration|candidate registration|profile registered)\b/', $text)) return 'recruiter_registration';
        return 'general';
    }

    public function disconnect(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        $connection = DB::table('sailor_gmail_connections')->where('owner_uid', $ownerUid)->first();

        if (!$connection) {
            return response()->json(['disconnected' => true], 200, ['Cache-Control' => 'no-store']);
        }

        // Acquire the same atomic lease used by sync. A read-then-check would
        // allow a new sync to start between the check and Google's revoke request.
        $disconnectLockToken = (string) Str::uuid();
        $lockAcquired = DB::table('sailor_gmail_connections')
            ->where('id', $connection->id)
            ->where(function ($query) {
                $query->whereNull('sync_lock_expires_at')
                    ->orWhere('sync_lock_expires_at', '<=', now());
            })
            ->update([
                'sync_lock_token' => $disconnectLockToken,
                'sync_lock_expires_at' => now()->addMinutes(15),
                'updated_at' => now(),
            ]);

        if ($lockAcquired !== 1) {
            return $this->error('A Gmail sync or disconnect is already in progress. Wait before retrying.', 409);
        }

        // Disable local synchronization immediately, but attempt Google's OAuth
        // revocation endpoint before discarding the only server-side refresh token.
        // If Google is unreachable, retain the encrypted token in a non-syncable
        // state so the owner can retry revocation instead of silently leaking a grant.
        $refreshToken = '';
        $tokenReadable = true;
        try {
            $refreshToken = Crypt::decryptString((string) $connection->refresh_token_encrypted);
        } catch (Throwable $error) {
            report($error);
            $tokenReadable = false;
        }

        $revoked = $tokenReadable && $refreshToken === '';
        if ($tokenReadable && $refreshToken !== '') {
            try {
                $revokeResponse = Http::asForm()->acceptJson()->timeout(10)->post(
                    'https://oauth2.googleapis.com/revoke',
                    ['token' => $refreshToken]
                );
                $revoked = $revokeResponse->successful();
            } catch (Throwable $error) {
                report($error);
                $revoked = false;
            }
        }

        $updated = DB::table('sailor_gmail_connections')
            ->where('id', $connection->id)
            ->where('sync_lock_token', $disconnectLockToken)
            ->update([
                'refresh_token_encrypted' => $revoked ? Crypt::encryptString('') : $connection->refresh_token_encrypted,
                'connection_status' => $revoked ? 'disconnected' : 'revocation_pending',
                'pending_page_token' => null,
                'sync_lock_token' => null,
                'sync_lock_expires_at' => null,
                'updated_at' => now(),
            ]);

        if ($updated !== 1) {
            return $this->error('Gmail connection changed during disconnect. Retry after checking its status.', 409);
        }

        if (!$revoked) {
            return response()->json([
                'disconnected' => true,
                'google_revocation_confirmed' => false,
                'revocation_pending' => true,
                'message' => 'Local Gmail sync is disabled, but Google could not confirm grant revocation. Retry disconnect or revoke Sailor One access in your Google Account security settings.',
            ], 202, ['Cache-Control' => 'no-store']);
        }

        return response()->json([
            'disconnected' => true,
            'google_revocation_confirmed' => true,
            'revocation_pending' => false,
        ], 200, ['Cache-Control' => 'no-store']);
    }

    private function error(string $message, int $status): JsonResponse
    {
        return response()->json(['error' => $message], $status, ['Cache-Control' => 'no-store']);
    }
}
