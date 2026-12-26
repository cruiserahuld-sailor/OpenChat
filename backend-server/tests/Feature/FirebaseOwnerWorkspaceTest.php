<?php

namespace Tests\Feature;

use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Http;
use Tests\TestCase;

class FirebaseOwnerWorkspaceTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();

        config([
            'firebase_auth.project_id' => 'sailor-one',
            'firebase_auth.owner_uid' => 'rahul-owner-uid',
        ]);
    }

    public function test_allowlisted_owner_can_upsert_and_read_an_application_without_creating_duplicates(): void
    {
        $this->authenticateAs('rahul-owner-uid');

        $payload = [
            'employer' => 'MSC Cruises',
            'role' => 'Cruise Ambassador',
            'department' => 'Guest Experience',
            'channel' => 'Official careers portal',
            'status' => 'applied',
            'status_basis' => 'user_reported',
            'next_action' => 'Wait for acknowledgement',
            'notes' => 'Submitted by the candidate; acknowledgement pending.',
        ];

        $first = $this->postJson('/api/sailor/v1/mobile/applications/upsert', $payload)
            ->assertOk()
            ->assertJsonPath('data.employer', 'MSC Cruises')
            ->assertJsonPath('data.role', 'Cruise Ambassador')
            ->assertJsonPath('data.status', 'applied')
            ->json('data.id');

        $second = $this->postJson('/api/sailor/v1/mobile/applications/upsert', $payload)
            ->assertOk()
            ->json('data.id');

        $this->assertSame($first, $second);
        $this->assertDatabaseCount('sailor_recruitment_applications', 1);
        $this->assertDatabaseCount('sailor_recruitment_events', 1);

        $this->getJson('/api/sailor/v1/mobile/applications')
            ->assertOk()
            ->assertJsonCount(1, 'data')
            ->assertJsonPath('data.0.id', $first);
    }

    public function test_a_different_firebase_uid_cannot_read_or_write_the_owner_workspace(): void
    {
        $this->authenticateAs('not-the-owner');

        $this->getJson('/api/sailor/v1/mobile/applications')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/memory')->assertUnauthorized();

        $this->postJson('/api/sailor/v1/mobile/applications/upsert', [
            'employer' => 'Untrusted employer',
            'role' => 'Untrusted role',
            'status' => 'interested',
        ])->assertUnauthorized();

        $this->assertDatabaseCount('sailor_recruitment_applications', 0);
    }

    public function test_owner_memory_updates_preserve_history_and_do_not_enable_ai_sharing_by_default(): void
    {
        $this->authenticateAs('rahul-owner-uid');

        $payload = [
            'memory_key' => 'candidate.availability',
            'category' => 'career',
            'content' => ['joining_window' => 'February 2027 onward'],
            'source_type' => 'user_confirmed',
        ];

        $this->postJson('/api/sailor/v1/mobile/memory/upsert', $payload)
            ->assertOk()
            ->assertJsonPath('data.ai_context_allowed', 0);

        $payload['content'] = ['joining_window' => 'March 2027 onward'];

        $this->postJson('/api/sailor/v1/mobile/memory/upsert', $payload)
            ->assertOk()
            ->assertJsonPath('data.ai_context_allowed', 0);

        $this->getJson('/api/sailor/v1/mobile/memory')
            ->assertOk()
            ->assertJsonCount(1, 'data');

        $this->assertDatabaseCount('sailor_memory_entries', 1);
        $this->assertDatabaseCount('sailor_memory_events', 2);
    }

    public function test_mobile_mail_evidence_and_proposal_routes_require_the_allowlisted_firebase_owner(): void
    {
        $proposalId = '00000000-0000-4000-8000-000000000001';

        $this->getJson('/api/sailor/v1/mobile/mail/evidence')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/mail/proposals')->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/evidence', [
            'external_message_id' => 'unauthorized-mobile-message',
        ])->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/proposals/' . $proposalId . '/approve')->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/proposals/' . $proposalId . '/reject')->assertUnauthorized();

        $this->authenticateAs('not-the-owner');
        $this->getJson('/api/sailor/v1/mobile/mail/evidence')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/mail/proposals')->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/evidence', [
            'external_message_id' => 'wrong-owner-mobile-message',
        ])->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/proposals/' . $proposalId . '/approve')->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/proposals/' . $proposalId . '/reject')->assertUnauthorized();

        $this->assertDatabaseCount('sailor_mail_evidence', 0);
        $this->assertDatabaseCount('sailor_mail_proposals', 0);
    }

    public function test_allowlisted_firebase_owner_can_read_and_ingest_mobile_mail_evidence(): void
    {
        $this->authenticateAs('rahul-owner-uid');

        $this->postJson('/api/sailor/v1/mobile/mail/evidence', [
            'provider' => 'gmail',
            'mailbox_key' => 'primary',
            'external_message_id' => 'owner-mobile-message',
            'sender' => 'recruitment@example.com',
            'subject' => 'Application received',
            'snippet' => 'Application acknowledgement received.',
        ])->assertCreated()
            ->assertJsonPath('created', true);

        $this->getJson('/api/sailor/v1/mobile/mail/evidence')
            ->assertOk()
            ->assertJsonCount(1, 'data')
            ->assertJsonPath('data.0.external_message_id', 'owner-mobile-message');

        $this->getJson('/api/sailor/v1/mobile/mail/proposals')
            ->assertOk()
            ->assertJsonCount(0, 'data');
    }

    private function authenticateAs(string $uid): void
    {
        [$token, $certificate] = $this->signedToken($uid);

        Http::fake([
            'www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com'
                => Http::response(['workspace-test-key' => $certificate], 200),
        ]);

        $this->withHeader('Authorization', 'Bearer ' . $token);
    }

    private function signedToken(string $uid): array
    {
        $privateKey = openssl_pkey_new([
            'private_key_bits' => 2048,
            'private_key_type' => OPENSSL_KEYTYPE_RSA,
        ]);
        $this->assertNotFalse($privateKey);

        $csr = openssl_csr_new(['commonName' => 'Sailor One Workspace Test'], $privateKey);
        $this->assertNotFalse($csr);
        $certificateResource = openssl_csr_sign($csr, null, $privateKey, 1);
        $this->assertNotFalse($certificateResource);

        $certificate = '';
        $this->assertTrue(openssl_x509_export($certificateResource, $certificate));

        $now = time();
        $header = ['alg' => 'RS256', 'kid' => 'workspace-test-key', 'typ' => 'JWT'];
        $claims = [
            'iss' => 'https://securetoken.google.com/sailor-one',
            'aud' => 'sailor-one',
            'sub' => $uid,
            'iat' => $now,
            'exp' => $now + 3600,
            'auth_time' => $now,
        ];

        $encodedHeader = $this->base64UrlEncode(json_encode($header));
        $encodedClaims = $this->base64UrlEncode(json_encode($claims));
        $signingInput = $encodedHeader . '.' . $encodedClaims;
        $signature = '';
        $this->assertTrue(openssl_sign($signingInput, $signature, $privateKey, OPENSSL_ALGO_SHA256));

        return [$signingInput . '.' . $this->base64UrlEncode($signature), $certificate];
    }

    private function base64UrlEncode(string $value): string
    {
        return rtrim(strtr(base64_encode($value), '+/', '-_'), '=');
    }
}
