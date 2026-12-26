<?php

namespace Tests\Feature;

use App\Http\Controllers\SailorGmailOAuthController;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Crypt;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Http;
use Tests\TestCase;

class SailorGmailOAuthTest extends TestCase
{
    use RefreshDatabase;

    private const OWNER = 'firebase-owner-uid';
    private const SCOPE = 'https://www.googleapis.com/auth/gmail.readonly';

    protected function setUp(): void
    {
        parent::setUp();
        config([
            'services.google_gmail.client_id' => 'test-client-id',
            'services.google_gmail.client_secret' => 'test-client-secret',
            'services.google_gmail.redirect_uri' => 'https://sailor.example.test/api/sailor/v1/mobile/mail/oauth/callback',
            'firebase_auth.owner_uid' => self::OWNER,
        ]);
    }

    private function ownerRequest(): Request
    {
        $request = Request::create('/api/sailor/v1/mobile/mail/oauth/start', 'GET');
        $request->attributes->set('sailor_owner_uid', self::OWNER);
        return $request;
    }

    private function start(): array
    {
        $response = app(SailorGmailOAuthController::class)->start($this->ownerRequest());
        $this->assertSame(200, $response->getStatusCode());
        return json_decode($response->getContent(), true, 512, JSON_THROW_ON_ERROR);
    }

    private function callGoogleCallback(string $state, string $code = 'authorization-code')
    {
        $request = Request::create('/api/sailor/v1/mobile/mail/oauth/callback', 'GET', [
            'state' => $state,
            'code' => $code,
        ]);
        return app(SailorGmailOAuthController::class)->callback($request);
    }

    public function test_start_creates_short_lived_hashed_owner_bound_state_and_requests_only_readonly_scope(): void
    {
        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);

        $this->assertSame(self::SCOPE, $query['scope']);
        $this->assertSame('code', $query['response_type']);
        $this->assertSame('offline', $query['access_type']);
        $this->assertSame('consent', $query['prompt']);
        $this->assertSame(600, $payload['expires_in_seconds']);
        $this->assertNotEmpty($query['state']);
        $this->assertNotSame($query['state'], DB::table('sailor_gmail_oauth_states')->value('state_hash'));
        $this->assertSame(hash('sha256', $query['state']), DB::table('sailor_gmail_oauth_states')->value('state_hash'));
        $this->assertSame(self::OWNER, DB::table('sailor_gmail_oauth_states')->value('owner_uid'));
    }

    public function test_callback_consumes_state_once_verifies_mailbox_and_encrypts_refresh_token(): void
    {
        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);

        Http::fake([
            'oauth2.googleapis.com/token' => Http::response([
                'access_token' => 'short-lived-access-token',
                'refresh_token' => 'private-refresh-token',
                'scope' => self::SCOPE,
                'token_type' => 'Bearer',
                'expires_in' => 3600,
            ], 200),
            'gmail.googleapis.com/gmail/v1/users/me/profile' => Http::response([
                'emailAddress' => 'Rahul.Example@gmail.com',
                'messagesTotal' => 12,
            ], 200),
        ]);

        $response = $this->callGoogleCallback($query['state']);
        $this->assertSame(200, $response->getStatusCode());
        $body = json_decode($response->getContent(), true, 512, JSON_THROW_ON_ERROR);
        $this->assertTrue($body['connected']);
        $this->assertSame('rahul.example@gmail.com', $body['mailbox']);
        $this->assertTrue($body['sync_enabled']);

        $connection = DB::table('sailor_gmail_connections')->where('owner_uid', self::OWNER)->first();
        $this->assertNotNull($connection);
        $this->assertNotSame('private-refresh-token', $connection->refresh_token_encrypted);
        $this->assertSame('private-refresh-token', Crypt::decryptString($connection->refresh_token_encrypted));
        $this->assertSame(self::SCOPE, $connection->granted_scope);
        $this->assertNotNull(DB::table('sailor_gmail_oauth_states')->value('consumed_at'));

        $replay = $this->callGoogleCallback($query['state']);
        $this->assertSame(400, $replay->getStatusCode());
        $this->assertSame(1, DB::table('sailor_gmail_connections')->count());
    }

    public function test_callback_cannot_overwrite_refresh_token_while_google_revocation_is_pending(): void
    {
        $this->connectedMailbox();
        DB::table('sailor_gmail_connections')->update(['connection_status' => 'revocation_pending']);
        $originalRefreshToken = DB::table('sailor_gmail_connections')->value('refresh_token_encrypted');

        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);
        Http::fake([
            'oauth2.googleapis.com/token' => Http::response([
                'access_token' => 'short-lived-access-token',
                'refresh_token' => 'replacement-refresh-token',
                'scope' => self::SCOPE,
            ], 200),
            'gmail.googleapis.com/gmail/v1/users/me/profile' => Http::response([
                'emailAddress' => 'rahul@example.com',
            ], 200),
        ]);

        $response = $this->callGoogleCallback($query['state']);

        $this->assertSame(409, $response->getStatusCode());
        $connection = DB::table('sailor_gmail_connections')->first();
        $this->assertSame('revocation_pending', $connection->connection_status);
        $this->assertSame($originalRefreshToken, $connection->refresh_token_encrypted);
    }

    public function test_callback_rejects_switching_to_a_different_mailbox_without_overwriting_existing_identity(): void
    {
        $this->connectedMailbox();
        $originalRefreshToken = DB::table('sailor_gmail_connections')->value('refresh_token_encrypted');

        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);
        Http::fake([
            'oauth2.googleapis.com/token' => Http::response([
                'access_token' => 'short-lived-access-token',
                'refresh_token' => 'replacement-refresh-token',
                'scope' => self::SCOPE,
            ], 200),
            'gmail.googleapis.com/gmail/v1/users/me/profile' => Http::response([
                'emailAddress' => 'different-mailbox@example.com',
            ], 200),
        ]);

        $response = $this->callGoogleCallback($query['state']);

        $this->assertSame(409, $response->getStatusCode());
        $connection = DB::table('sailor_gmail_connections')->first();
        $this->assertSame('rahul@example.com', $connection->mailbox_email);
        $this->assertSame($originalRefreshToken, $connection->refresh_token_encrypted);
        $this->assertSame('connected', $connection->connection_status);
    }

    public function test_callback_cannot_replace_tokens_while_sync_or_disconnect_holds_the_connection_lease(): void
    {
        $this->connectedMailbox();
        DB::table('sailor_gmail_connections')->update([
            'sync_lock_token' => 'active-operation',
            'sync_lock_expires_at' => now()->addMinutes(5),
        ]);
        $originalToken = DB::table('sailor_gmail_connections')->value('refresh_token_encrypted');

        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);
        Http::fake([
            'oauth2.googleapis.com/token' => Http::response([
                'access_token' => 'short-lived-access-token',
                'refresh_token' => 'replacement-refresh-token',
                'scope' => self::SCOPE,
            ], 200),
            'gmail.googleapis.com/gmail/v1/users/me/profile' => Http::response([
                'emailAddress' => 'rahul@example.com',
            ], 200),
        ]);

        $response = $this->callGoogleCallback($query['state']);

        $this->assertSame(409, $response->getStatusCode());
        $connection = DB::table('sailor_gmail_connections')->first();
        $this->assertSame('active-operation', $connection->sync_lock_token);
        $this->assertSame($originalToken, $connection->refresh_token_encrypted);
    }

    public function test_callback_rejects_grants_without_exact_gmail_readonly_scope(): void
    {
        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);

        Http::fake([
            'oauth2.googleapis.com/token' => Http::response([
                'access_token' => 'access-token',
                'refresh_token' => 'refresh-token',
                'scope' => 'https://www.googleapis.com/auth/gmail.modify',
            ], 200),
        ]);

        $response = $this->callGoogleCallback($query['state']);
        $this->assertSame(403, $response->getStatusCode());
        $this->assertSame(0, DB::table('sailor_gmail_connections')->count());
    }

    public function test_denied_consent_consumes_state_and_cannot_be_replayed(): void
    {
        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);
        $request = Request::create('/api/sailor/v1/mobile/mail/oauth/callback', 'GET', [
            'state' => $query['state'],
            'error' => 'access_denied',
        ]);

        $response = app(SailorGmailOAuthController::class)->callback($request);
        $this->assertSame(400, $response->getStatusCode());
        $this->assertNotNull(DB::table('sailor_gmail_oauth_states')->value('consumed_at'));

        $replay = $this->callGoogleCallback($query['state']);
        $this->assertSame(400, $replay->getStatusCode());
    }

    public function test_callback_rejects_state_if_configured_owner_has_changed(): void
    {
        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);
        config(['firebase_auth.owner_uid' => 'different-owner']);

        Http::fake();
        $response = $this->callGoogleCallback($query['state']);
        $this->assertSame(403, $response->getStatusCode());
        $this->assertSame(0, DB::table('sailor_gmail_connections')->count());
        Http::assertNothingSent();
    }

    public function test_callback_rejects_expired_or_unknown_state_before_token_exchange(): void
    {
        $payload = $this->start();
        parse_str((string) parse_url($payload['authorization_url'], PHP_URL_QUERY), $query);
        DB::table('sailor_gmail_oauth_states')->update(['expires_at' => now()->subMinute()]);

        Http::fake();
        $response = $this->callGoogleCallback($query['state']);
        $this->assertSame(400, $response->getStatusCode());
        Http::assertNothingSent();
    }

    private function connectedMailbox(): void
    {
        DB::table('sailor_gmail_connections')->insert([
            'id' => (string) \Illuminate\Support\Str::uuid(),
            'owner_uid' => self::OWNER,
            'mailbox_email' => 'rahul@example.com',
            'refresh_token_encrypted' => Crypt::encryptString('refresh-token'),
            'granted_scope' => self::SCOPE,
            'connection_status' => 'connected',
            'connected_at' => now(),
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }

    public function test_sync_reads_bounded_metadata_and_creates_only_strong_duplicate_safe_application_proposals(): void
    {
        $this->connectedMailbox();
        $applicationId = (string) \Illuminate\Support\Str::uuid();
        DB::table('sailor_recruitment_applications')->insert([
            'id' => $applicationId,
            'employer' => 'MSC Cruises',
            'role' => 'Guest Service Agent',
            'status' => 'registered',
            'status_basis' => 'user_reported',
            'identity_hash' => hash('sha256', $applicationId),
            'created_at' => now(),
            'updated_at' => now(),
        ]);
        $otherApplicationId = (string) \Illuminate\Support\Str::uuid();
        DB::table('sailor_recruitment_applications')->insert([
            'id' => $otherApplicationId,
            'employer' => 'MSC Cruises',
            'role' => 'Bike Leader',
            'status' => 'registered',
            'status_basis' => 'user_reported',
            'identity_hash' => hash('sha256', $otherApplicationId),
            'created_at' => now(),
            'updated_at' => now(),
        ]);
        Http::fakeSequence()
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push(['messages' => [['id' => 'gmail-message-001']], 'resultSizeEstimate' => 1], 200)
            ->push([
                'id' => 'gmail-message-001',
                'threadId' => 'gmail-thread-001',
                'internalDate' => '1798281000000',
                'snippet' => 'Your application has been received.',
                'labelIds' => ['INBOX', 'UNREAD'],
                'payload' => ['headers' => [
                    ['name' => 'From', 'value' => 'recruitment@msccruises.com'],
                    ['name' => 'Subject', 'value' => 'MSC Cruises - Guest Service Agent - Application received'],
                ]],
            ], 200)
            ->push(['emailAddress' => 'rahul@example.com', 'historyId' => '987654'], 200)
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push(['messages' => [['id' => 'gmail-message-001']], 'resultSizeEstimate' => 1], 200)
            ->push([
                'id' => 'gmail-message-001',
                'threadId' => 'gmail-thread-001',
                'internalDate' => '1798281000000',
                'snippet' => 'Your application has been received.',
                'labelIds' => ['INBOX', 'UNREAD'],
                'payload' => ['headers' => [
                    ['name' => 'From', 'value' => 'recruitment@example.com'],
                    ['name' => 'Subject', 'value' => 'Application received'],
                ]],
            ], 200)
            ->push(['emailAddress' => 'rahul@example.com', 'historyId' => '987654'], 200);

        $controller = app(SailorGmailOAuthController::class);
        $first = $controller->sync($this->ownerRequest());
        $this->assertSame(200, $first->getStatusCode());
        $firstBody = json_decode($first->getContent(), true, 512, JSON_THROW_ON_ERROR);
        $this->assertSame(1, $firstBody['scanned']);
        $this->assertSame(1, $firstBody['inserted']);
        $this->assertFalse($firstBody['partial']);

        $second = $controller->sync($this->ownerRequest());
        $secondBody = json_decode($second->getContent(), true, 512, JSON_THROW_ON_ERROR);
        $this->assertSame(0, $secondBody['inserted']);
        $this->assertSame(1, DB::table('sailor_mail_evidence')->count());
        $this->assertSame('application_acknowledgement', DB::table('sailor_mail_evidence')->value('classification'));
        $this->assertSame(1, DB::table('sailor_mail_proposals')->count());
        $proposal = DB::table('sailor_mail_proposals')->first();
        $this->assertSame($applicationId, $proposal->application_id);
        $this->assertSame('applied', $proposal->proposed_status);
        $this->assertSame('pending_review', $proposal->review_status);
        $this->assertSame('registered', DB::table('sailor_recruitment_applications')->where('id', $applicationId)->value('status'));
        $this->assertSame('registered', DB::table('sailor_recruitment_applications')->where('id', $otherApplicationId)->value('status'));
        $this->assertSame('987654', DB::table('sailor_gmail_connections')->value('last_history_id'));
        $this->assertNotNull(DB::table('sailor_gmail_connections')->value('last_synced_at'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('sync_lock_token'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('sync_lock_expires_at'));

        Http::assertSent(fn ($request) => str_contains($request->url(), 'format=metadata'));
        Http::assertNotSent(fn ($request) => str_contains($request->url(), '/attachments/'));
    }

    public function test_sync_rejects_a_concurrent_request_while_an_unexpired_sync_lease_exists(): void
    {
        $this->connectedMailbox();
        DB::table('sailor_gmail_connections')->update([
            'sync_lock_token' => 'another-active-sync',
            'sync_lock_expires_at' => now()->addMinutes(5),
        ]);

        Http::fake();
        $response = app(SailorGmailOAuthController::class)->sync($this->ownerRequest());

        $this->assertSame(409, $response->getStatusCode());
        $this->assertStringContainsString('already in progress', mb_strtolower($response->getContent()));
        Http::assertNothingSent();
        $this->assertSame('another-active-sync', DB::table('sailor_gmail_connections')->value('sync_lock_token'));
    }

    public function test_sync_does_not_advance_checkpoint_when_a_message_metadata_fetch_fails(): void
    {
        $this->connectedMailbox();
        $previousSync = now()->subHour()->toDateTimeString();
        DB::table('sailor_gmail_connections')->update([
            'last_history_id' => 'previous-history-id',
            'last_synced_at' => $previousSync,
        ]);

        Http::fakeSequence()
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push(['messages' => [['id' => 'message-failed']], 'resultSizeEstimate' => 1], 200)
            ->push(['error' => 'temporary_failure'], 503);

        $response = app(SailorGmailOAuthController::class)->sync($this->ownerRequest());
        $body = json_decode($response->getContent(), true, 512, JSON_THROW_ON_ERROR);

        $this->assertSame(200, $response->getStatusCode());
        $this->assertTrue($body['partial']);
        $this->assertSame(1, $body['failed']);
        $this->assertFalse($body['next_page_available']);
        $this->assertSame('previous-history-id', DB::table('sailor_gmail_connections')->value('last_history_id'));
        $this->assertSame($previousSync, DB::table('sailor_gmail_connections')->value('last_synced_at'));
        $this->assertSame(0, DB::table('sailor_mail_evidence')->count());
        $this->assertNull(DB::table('sailor_gmail_connections')->value('sync_lock_token'));
        Http::assertNotSent(fn ($request) => str_contains($request->url(), '/profile'));
    }

    public function test_sync_persists_and_resumes_gmail_page_token_before_advancing_checkpoint(): void
    {
        $this->connectedMailbox();
        Http::fakeSequence()
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push([
                'messages' => [],
                'nextPageToken' => 'next-page-token',
                'resultSizeEstimate' => 51,
            ], 200)
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push(['messages' => [], 'resultSizeEstimate' => 51], 200)
            ->push(['emailAddress' => 'rahul@example.com', 'historyId' => 'final-history-id'], 200);

        $controller = app(SailorGmailOAuthController::class);
        $first = $controller->sync($this->ownerRequest());
        $firstBody = json_decode($first->getContent(), true, 512, JSON_THROW_ON_ERROR);

        $this->assertSame(200, $first->getStatusCode());
        $this->assertTrue($firstBody['partial']);
        $this->assertTrue($firstBody['next_page_available']);
        $this->assertSame('next-page-token', DB::table('sailor_gmail_connections')->value('pending_page_token'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('last_history_id'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('last_synced_at'));

        $second = $controller->sync($this->ownerRequest());
        $secondBody = json_decode($second->getContent(), true, 512, JSON_THROW_ON_ERROR);

        $this->assertSame(200, $second->getStatusCode());
        $this->assertFalse($secondBody['partial']);
        $this->assertFalse($secondBody['next_page_available']);
        $this->assertSame('final-history-id', DB::table('sailor_gmail_connections')->value('last_history_id'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('pending_page_token'));
        $this->assertNotNull(DB::table('sailor_gmail_connections')->value('last_synced_at'));
        Http::assertSent(fn ($request) => str_contains($request->url(), 'pageToken=next-page-token'));
        Http::assertSent(fn ($request) => str_contains($request->url(), '/profile'));
    }

    public function test_sync_keeps_current_continuation_token_when_a_page_message_fails(): void
    {
        $this->connectedMailbox();
        DB::table('sailor_gmail_connections')->update(['pending_page_token' => 'resume-this-page']);
        Http::fakeSequence()
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push(['messages' => [['id' => 'message-failed']], 'resultSizeEstimate' => 1], 200)
            ->push(['error' => 'temporary_failure'], 503);

        $response = app(SailorGmailOAuthController::class)->sync($this->ownerRequest());
        $body = json_decode($response->getContent(), true, 512, JSON_THROW_ON_ERROR);

        $this->assertSame(200, $response->getStatusCode());
        $this->assertTrue($body['partial']);
        $this->assertTrue($body['next_page_available']);
        $this->assertSame('resume-this-page', DB::table('sailor_gmail_connections')->value('pending_page_token'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('last_history_id'));
        Http::assertNotSent(fn ($request) => str_contains($request->url(), '/profile'));
    }

    public function test_expired_gmail_page_token_is_cleared_without_advancing_history_checkpoint(): void
    {
        $this->connectedMailbox();
        DB::table('sailor_gmail_connections')->update([
            'last_history_id' => 'prior-history-id',
            'pending_page_token' => 'expired-page-token',
        ]);
        Http::fakeSequence()
            ->push(['access_token' => 'ephemeral-access-token'], 200)
            ->push(['error' => ['message' => 'Invalid page token']], 400);

        $response = app(SailorGmailOAuthController::class)->sync($this->ownerRequest());
        $body = json_decode($response->getContent(), true, 512, JSON_THROW_ON_ERROR);

        $this->assertSame(409, $response->getStatusCode());
        $this->assertStringContainsString('restart', mb_strtolower($body['message']));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('pending_page_token'));
        $this->assertSame('prior-history-id', DB::table('sailor_gmail_connections')->value('last_history_id'));
        Http::assertNotSent(fn ($request) => str_contains($request->url(), '/profile'));
    }

    public function test_invalid_refresh_token_requires_reconnection_without_advancing_sync(): void
    {
        $this->connectedMailbox();
        Http::fake([
            'oauth2.googleapis.com/token' => Http::response(['error' => 'invalid_grant'], 400),
        ]);

        $response = app(SailorGmailOAuthController::class)->sync($this->ownerRequest());
        $this->assertSame(409, $response->getStatusCode());
        $this->assertSame('reconnect_required', DB::table('sailor_gmail_connections')->value('connection_status'));
        $this->assertNull(DB::table('sailor_gmail_connections')->value('last_synced_at'));
        $this->assertSame(0, DB::table('sailor_mail_evidence')->count());
    }

    public function test_disconnect_does_not_claim_revocation_when_stored_token_cannot_be_decrypted(): void
    {
        $this->connectedMailbox();
        DB::table('sailor_gmail_connections')->update(['refresh_token_encrypted' => 'unreadable-ciphertext']);

        Http::fake();
        $response = app(SailorGmailOAuthController::class)->disconnect($this->ownerRequest());

        $this->assertSame(202, $response->getStatusCode());
        $connection = DB::table('sailor_gmail_connections')->first();
        $this->assertSame('revocation_pending', $connection->connection_status);
        $this->assertSame('unreadable-ciphertext', $connection->refresh_token_encrypted);
        Http::assertNothingSent();
    }

    public function test_disconnect_retries_google_revocation_without_reenabling_local_sync(): void
    {
        $this->connectedMailbox();
        $encryptedToken = DB::table('sailor_gmail_connections')->value('refresh_token_encrypted');

        Http::fake([
            'oauth2.googleapis.com/revoke' => Http::response(['error' => 'temporarily_unavailable'], 503),
        ]);

        $response = app(SailorGmailOAuthController::class)->disconnect($this->ownerRequest());

        $this->assertSame(202, $response->getStatusCode());
        $body = json_decode($response->getContent(), true, 512, JSON_THROW_ON_ERROR);
        $this->assertTrue($body['disconnected']);
        $this->assertFalse($body['google_revocation_confirmed']);
        $connection = DB::table('sailor_gmail_connections')->first();
        $this->assertSame('revocation_pending', $connection->connection_status);
        $this->assertSame($encryptedToken, $connection->refresh_token_encrypted);
        $this->assertNull($connection->pending_page_token);
        Http::assertSent(fn ($request) => str_contains($request->url(), '/revoke')
            && $request['token'] === 'refresh-token');

        Http::fake([
            'oauth2.googleapis.com/revoke' => Http::response([], 200),
        ]);
        $retry = app(SailorGmailOAuthController::class)->disconnect($this->ownerRequest());
        $this->assertSame(200, $retry->getStatusCode());
        $this->assertSame('disconnected', DB::table('sailor_gmail_connections')->value('connection_status'));
        $this->assertSame('', Crypt::decryptString(DB::table('sailor_gmail_connections')->value('refresh_token_encrypted')));
    }

    public function test_status_and_disconnect_are_scoped_to_authenticated_owner(): void
    {
        DB::table('sailor_gmail_connections')->insert([
            'id' => (string) \Illuminate\Support\Str::uuid(),
            'owner_uid' => self::OWNER,
            'mailbox_email' => 'rahul@example.com',
            'refresh_token_encrypted' => Crypt::encryptString('secret-refresh-token'),
            'granted_scope' => self::SCOPE,
            'connection_status' => 'connected',
            'connected_at' => now(),
            'created_at' => now(),
            'updated_at' => now(),
        ]);

        $controller = app(SailorGmailOAuthController::class);
        $status = json_decode($controller->status($this->ownerRequest())->getContent(), true);
        $this->assertTrue($status['connected']);
        $this->assertSame('rahul@example.com', $status['mailbox']);
        $this->assertTrue($status['sync_enabled']);

        DB::table('sailor_gmail_connections')->update([
            'sync_lock_token' => 'active-sync',
            'sync_lock_expires_at' => now()->addMinutes(5),
        ]);
        Http::fake();
        $blockedDisconnect = $controller->disconnect($this->ownerRequest());
        Http::assertNothingSent();
        $this->assertSame(409, $blockedDisconnect->getStatusCode());
        $this->assertSame('connected', DB::table('sailor_gmail_connections')->value('connection_status'));

        DB::table('sailor_gmail_connections')->update([
            'sync_lock_token' => null,
            'sync_lock_expires_at' => null,
        ]);
        Http::fake([
            'oauth2.googleapis.com/revoke' => Http::response([], 200),
        ]);
        $disconnectResponse = $controller->disconnect($this->ownerRequest());
        $this->assertSame(200, $disconnectResponse->getStatusCode());
        $disconnectBody = json_decode($disconnectResponse->getContent(), true, 512, JSON_THROW_ON_ERROR);
        $this->assertTrue($disconnectBody['google_revocation_confirmed']);
        $disconnected = DB::table('sailor_gmail_connections')->where('owner_uid', self::OWNER)->first();
        $this->assertNotNull($disconnected);
        $this->assertSame('disconnected', $disconnected->connection_status);
        $this->assertSame('', Crypt::decryptString($disconnected->refresh_token_encrypted));
        $this->assertNull($disconnected->pending_page_token);
        Http::assertSent(fn ($request) => str_contains($request->url(), '/revoke')
            && $request['token'] === 'secret-refresh-token');
    }
}
