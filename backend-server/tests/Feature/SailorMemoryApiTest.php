<?php

namespace Tests\Feature;

use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

class SailorMemoryApiTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();
        config(['openchat.execution_token' => str_repeat('s', 48)]);
        $this->withHeader('Authorization', 'Bearer ' . str_repeat('s', 48));
    }

    public function test_memory_is_persisted_independently_of_ai_provider(): void
    {
        $response = $this->postJson('/api/sailor/v1/memory/upsert', [
            'memory_key' => 'profile.joining_window',
            'category' => 'profile',
            'content' => ['earliest_joining' => 'February 2027'],
            'source_type' => 'user_confirmed',
            'confidence' => 1,
        ]);

        $response->assertOk()->assertJsonPath('data.memory_key', 'profile.joining_window');
        $this->assertDatabaseHas('sailor_memory_entries', [
            'memory_key' => 'profile.joining_window',
            'owner_key' => 'primary',
            'active' => 1,
        ]);
    }

    public function test_provider_quota_exhaustion_is_recorded_for_failover(): void
    {
        $response = $this->postJson('/api/sailor/v1/ai/providers/gemini/failure', [
            'model' => 'gemini-free-tier',
            'error_code' => 'quota_exhausted',
        ]);

        $response->assertOk()->assertJsonPath('state', 'quota_exhausted');
        $this->assertDatabaseHas('sailor_ai_provider_states', [
            'provider' => 'gemini',
            'model' => 'gemini-free-tier',
            'state' => 'quota_exhausted',
            'last_error_code' => 'quota_exhausted',
        ]);
    }


    public function test_new_memory_is_not_shared_with_ai_without_explicit_opt_in(): void
    {
        $this->postJson('/api/sailor/v1/memory/upsert', [
            'memory_key' => 'private.passport_note',
            'category' => 'private',
            'content' => ['note' => 'must stay private'],
            'source_type' => 'user_reported',
        ])->assertOk()->assertJsonPath('data.ai_context_allowed', false);

        $this->assertDatabaseHas('sailor_memory_entries', [
            'memory_key' => 'private.passport_note',
            'ai_context_allowed' => 0,
        ]);
    }

    public function test_ai_endpoint_fails_closed_when_no_free_provider_is_enabled(): void
    {
        config(['sailor_ai.providers' => []]);

        $this->postJson('/api/sailor/v1/ai/respond', [
            'prompt' => 'Summarize my next action.',
        ])->assertStatus(503)->assertJsonPath('error', 'ai_unavailable');
    }

    public function test_recruitment_upsert_does_not_duplicate_the_same_employer_role_vessel(): void
    {
        $payload = [
            'employer' => 'MSC Cruises',
            'role' => 'Cruise Ambassador',
            'department' => 'Guest Services',
            'status' => 'applied',
            'status_basis' => 'user_reported',
            'notes' => 'User-reported submission; ATS receipt pending.',
        ];

        $this->postJson('/api/sailor/v1/applications/upsert', $payload)->assertOk();
        $this->postJson('/api/sailor/v1/applications/upsert', $payload)->assertOk();

        $this->assertSame(1, DB::table('sailor_recruitment_applications')->count());
        $this->assertSame(1, DB::table('sailor_recruitment_events')->count());
    }
}
