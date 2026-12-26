<?php

namespace Tests\Feature;

use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Http;
use App\Services\Sailor\FreeAiRouter;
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


    public function test_memory_changes_are_kept_in_append_only_history(): void
    {
        $first = $this->postJson('/api/sailor/v1/memory/upsert', [
            'memory_key' => 'profile.next_action',
            'category' => 'career',
            'content' => ['action' => 'Check recruiter inbox'],
        ])->assertOk();

        $id = $first->json('data.id');

        $this->postJson('/api/sailor/v1/memory/upsert', [
            'memory_key' => 'profile.next_action',
            'category' => 'career',
            'content' => ['action' => 'Prepare for interview'],
        ])->assertOk();

        $history = $this->getJson('/api/sailor/v1/memory/' . $id . '/history')->assertOk();
        $this->assertCount(2, $history->json('data'));
        $this->assertSame('updated', $history->json('data.0.event_type'));
        $this->assertSame('created', $history->json('data.1.event_type'));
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



    public function test_router_fails_over_after_free_provider_quota_exhaustion(): void
    {
        config(['sailor_ai.providers' => [
            'primary_test' => [
                'enabled' => true, 'free_confirmed' => true, 'driver' => 'gemini',
                'model' => 'gemini-test', 'api_key' => 'test-only', 
                'base_url' => 'https://generativelanguage.googleapis.com/v1beta', 'priority' => 1,
            ],
            'fallback_test' => [
                'enabled' => true, 'free_confirmed' => true, 'driver' => 'openai_compatible',
                'model' => 'fallback-test', 'api_key' => 'test-only',
                'base_url' => 'https://fallback.example/v1', 'priority' => 2,
            ],
        ]]);

        Http::fake([
            'generativelanguage.googleapis.com/*' => Http::response(['error' => ['message' => 'quota exceeded']], 429),
            'fallback.example/*' => Http::response([
                'choices' => [['message' => ['content' => 'Fallback succeeded using the same Sailor One memory.']]],
            ], 200),
        ]);

        $result = app(FreeAiRouter::class)->respond('Test failover', 'unit_test');

        $this->assertSame('fallback_test', $result['provider']);
        $this->assertTrue($result['fallback_used']);
        $this->assertDatabaseHas('sailor_ai_provider_states', [
            'provider' => 'primary_test',
            'model' => 'gemini-test',
            'state' => 'quota_exhausted',
        ]);
        $this->assertDatabaseHas('sailor_ai_usage_events', [
            'provider' => 'fallback_test',
            'outcome' => 'success',
            'estimated_cost' => 0,
        ]);
    }


 
    public function test_stale_application_sync_cannot_regress_a_recorded_status(): void
    {
        $base = ['employer' => 'MSC Cruises', 'role' => 'Cruise Ambassador', 'status_basis' => 'user_reported'];
        $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, ['status' => 'applied']))
            ->assertOk()->assertJsonPath('data.status', 'applied');
        $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, ['status' => 'interested', 'notes' => 'Stale import']))
            ->assertOk()->assertJsonPath('data.status', 'applied');
        $this->assertSame(1, DB::table('sailor_recruitment_applications')->count());
        $this->assertSame(2, DB::table('sailor_recruitment_events')->count());
        $latest = DB::table('sailor_recruitment_events')->orderByDesc('created_at')->first();
        $this->assertStringContainsString('status_preserved_against_regression', $latest->details);
    }

    public function test_terminal_application_outcome_requires_explicit_correction_to_change(): void
    {
        $base = ['employer' => 'Example Cruise Line', 'role' => 'Guest Services', 'status_basis' => 'user_reported'];
        $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, ['status' => 'rejected']))
            ->assertOk()->assertJsonPath('data.status', 'rejected');
        $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, ['status' => 'applied']))
            ->assertOk()->assertJsonPath('data.status', 'rejected');
        $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, [
            'status' => 'applied', 'event_type' => 'status_corrected',
            'event_source_reference' => 'User explicitly corrected the record.',
        ]))->assertOk()->assertJsonPath('data.status', 'applied');
    }


    public function test_application_event_history_exposes_status_changes_and_evidence_source(): void
    {
        $base = [
            'employer' => 'MSC Cruises',
            'role' => 'Cruise Ambassador',
            'status_basis' => 'user_reported',
        ];

        $created = $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, [
            'status' => 'applied',
            'notes' => 'Submission reported by the user.',
        ]))->assertOk();

        $applicationId = $created->json('data.id');

        $this->postJson('/api/sailor/v1/applications/upsert', array_merge($base, [
            'status' => 'interview',
            'status_basis' => 'interview_invitation',
            'last_evidence_at' => '2026-12-25T10:00:00Z',
            'event_source_reference' => 'Recruitment email evidence reference',
        ]))->assertOk()->assertJsonPath('data.status', 'interview');

        $history = $this->getJson('/api/sailor/v1/applications/' . $applicationId . '/events')
            ->assertOk()
            ->assertHeader('Cache-Control', 'no-store, private');

        $this->assertCount(2, $history->json('data'));
        $this->assertSame('status_updated', $history->json('data.0.event_type'));
        $this->assertSame('interview', $history->json('data.0.status'));
        $this->assertSame('interview_invitation', $history->json('data.0.source_type'));
        $this->assertSame('Recruitment email evidence reference', $history->json('data.0.source_reference'));
        $this->assertSame('record_created', $history->json('data.1.event_type'));
    }

    public function test_application_event_history_returns_not_found_for_unknown_application(): void
    {
        $unknownId = (string) \Illuminate\Support\Str::uuid();
        $this->getJson('/api/sailor/v1/applications/' . $unknownId . '/events')
            ->assertNotFound()
            ->assertJsonPath('error', 'Application not found');
    }

    public function test_ai_context_includes_only_explicitly_shared_application_records(): void
    {
        $this->postJson('/api/sailor/v1/applications/upsert', [
            'employer' => 'MSC Cruises',
            'role' => 'Cruise Ambassador',
            'status' => 'applied',
            'status_basis' => 'user_reported',
            'notes' => 'ATS receipt pending.',
            'ai_context_allowed' => true,
        ])->assertOk();

        $router = \Mockery::mock(FreeAiRouter::class);
        $router->shouldReceive('respond')
            ->once()
            ->withArgs(function ($prompt, $task) {
                return str_contains($prompt, 'MSC Cruises')
                    && str_contains($prompt, 'Cruise Ambassador')
                    && $task === 'general';
            })
            ->andReturn([
                'text' => 'Your MSC Cruise Ambassador application is recorded as user-reported Applied.',
                'provider' => 'test',
                'model' => 'fake',
                'fallback_used' => false,
                'memory_source' => 'sailor_one_database',
            ]);
        $this->app->instance(FreeAiRouter::class, $router);

        $this->postJson('/api/sailor/v1/ai/respond', [
            'prompt' => 'What applications do I have?',
        ])->assertOk()->assertJsonPath('application_records_used', 1);
    }

    public function test_new_memory_is_not_shared_with_ai_without_explicit_opt_in(): void
    {
        $this->postJson('/api/sailor/v1/memory/upsert', [
            'memory_key' => 'private.passport_note',
            'category' => 'private',
            'content' => ['note' => 'must stay private'],
            'source_type' => 'user_reported',
        ])->assertOk()->assertJsonPath('data.ai_context_allowed', 0);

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
