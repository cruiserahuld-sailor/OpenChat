<?php

namespace Tests\Feature;

use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Http;
use Tests\TestCase;

class FirebaseOwnerAuthenticationTest extends TestCase
{
    protected function setUp(): void
    {
        parent::setUp();

        config([
            'firebase_auth.project_id' => 'sailor-one',
            'firebase_auth.owner_uid' => 'rahul-owner-uid',
        ]);
        Cache::flush();
    }

    public function test_mobile_session_rejects_missing_and_malformed_tokens(): void
    {
        $this->getJson('/api/sailor/v1/mobile/session')->assertUnauthorized();

        $this->withHeader('Authorization', 'Bearer not.a.valid.firebase.token')
            ->getJson('/api/sailor/v1/mobile/session')
            ->assertUnauthorized();
    }

    public function test_mobile_session_rejects_tokens_for_a_different_firebase_uid(): void
    {
        [$token, $certificate] = $this->signedToken('another-user');
        Http::fake([
            'www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com'
                => Http::response(['test-key' => $certificate], 200),
        ]);

        $this->withHeader('Authorization', 'Bearer ' . $token)
            ->getJson('/api/sailor/v1/mobile/session')
            ->assertUnauthorized();
    }

    public function test_mobile_session_rejects_a_token_that_is_not_yet_valid(): void
    {
        [$token, $certificate] = $this->signedToken('rahul-owner-uid', time() + 120);
        Http::fake([
            'www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com'
                => Http::response(['test-key' => $certificate], 200),
        ]);

        $this->withHeader('Authorization', 'Bearer ' . $token)
            ->getJson('/api/sailor/v1/mobile/session')
            ->assertUnauthorized();
    }

    public function test_mobile_session_accepts_a_valid_signed_token_for_the_allowlisted_owner(): void
    {
        [$token, $certificate] = $this->signedToken('rahul-owner-uid');
        Http::fake([
            'www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com'
                => Http::response(['test-key' => $certificate], 200),
        ]);

        $this->withHeader('Authorization', 'Bearer ' . $token)
            ->getJson('/api/sailor/v1/mobile/session')
            ->assertOk()
            ->assertJsonPath('authenticated', true)
            ->assertJsonPath('owner_uid', 'rahul-owner-uid');
    }

    public function test_mobile_workspace_data_routes_reject_requests_without_firebase_owner_authentication(): void
    {
        $this->getJson('/api/sailor/v1/mobile/jobs')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/memory')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/applications')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/ai/providers')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/mail/evidence')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/mail/proposals')->assertUnauthorized();
        $this->getJson('/api/sailor/v1/mobile/mail/oauth/status')->assertUnauthorized();

        $this->postJson('/api/sailor/v1/mobile/ai/respond', ['prompt' => 'test'])
            ->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/memory/upsert', [])
            ->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/applications/upsert', [])
            ->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/evidence', [
            'external_message_id' => 'unauthorized-mobile-message',
        ])->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/proposals/' . (string) \Illuminate\Support\Str::uuid() . '/approve')
            ->assertUnauthorized();
        $this->postJson('/api/sailor/v1/mobile/mail/proposals/' . (string) \Illuminate\Support\Str::uuid() . '/reject')
            ->assertUnauthorized();
    }

    public function test_mobile_session_fails_closed_when_owner_allowlist_is_not_configured(): void
    {
        config(['firebase_auth.owner_uid' => '']);

        $this->withHeader('Authorization', 'Bearer any.token.value')
            ->getJson('/api/sailor/v1/mobile/session')
            ->assertUnauthorized();
    }

    private function signedToken(string $uid, ?int $notBefore = null): array
    {
        $privateKey = openssl_pkey_new([
            'private_key_bits' => 2048,
            'private_key_type' => OPENSSL_KEYTYPE_RSA,
        ]);
        $this->assertNotFalse($privateKey);

        $csr = openssl_csr_new(['commonName' => 'Sailor One Test'], $privateKey);
        $this->assertNotFalse($csr);
        $certificateResource = openssl_csr_sign($csr, null, $privateKey, 1);
        $this->assertNotFalse($certificateResource);

        $certificate = '';
        $this->assertTrue(openssl_x509_export($certificateResource, $certificate));

        $now = time();
        $header = ['alg' => 'RS256', 'kid' => 'test-key', 'typ' => 'JWT'];
        $claims = [
            'iss' => 'https://securetoken.google.com/sailor-one',
            'aud' => 'sailor-one',
            'sub' => $uid,
            'nbf' => $notBefore ?? $now,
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
