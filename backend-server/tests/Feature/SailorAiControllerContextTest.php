<?php

namespace Tests\Feature;

use App\Http\Controllers\SailorAiController;
use App\Services\Sailor\FreeAiRouter;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;
use Mockery;
use Tests\TestCase;

class SailorAiControllerContextTest extends TestCase
{
    use RefreshDatabase;

    public function test_only_explicitly_ai_approved_memory_and_application_records_enter_provider_prompt(): void
    {
        $this->insertMemory('allowed.memory', ['note' => 'approved reference'], true);
        $this->insertMemory('private.memory', ['note' => 'must remain private'], false);
        $this->insertApplication('Allowed Cruise Line', 'Guest Services Associate', true);
        $this->insertApplication('Private Cruise Line', 'Retail Associate', false);

        $router = Mockery::mock(FreeAiRouter::class);
        $router->shouldReceive('respond')->once()->withArgs(function (string $prompt, string $taskType) {
            $start = strpos($prompt, 'Persistent Sailor One memory (JSON): ');
            $end = strpos($prompt, "\n\nUser request:", $start);
            $this->assertNotFalse($start);
            $this->assertNotFalse($end);
            $contextJson = substr($prompt, $start + strlen('Persistent Sailor One memory (JSON): '), $end - ($start + strlen('Persistent Sailor One memory (JSON): ')));
            $context = json_decode($contextJson, true);

            $this->assertSame('general', $taskType);
            $this->assertSame('allowed.memory', $context['profile_memory'][0]['key']);
            $this->assertCount(1, $context['profile_memory']);
            $this->assertSame('Allowed Cruise Line', $context['recruitment_pipeline'][0]['employer']);
            $this->assertCount(1, $context['recruitment_pipeline']);
            $this->assertStringNotContainsString('must remain private', $prompt);
            $this->assertStringNotContainsString('Private Cruise Line', $prompt);
            return true;
        })->andReturn([
            'text' => 'Context permission test passed.',
            'provider' => 'test',
            'model' => 'test-model',
            'fallback_used' => false,
            'memory_source' => 'sailor_one_database',
        ]);

        $response = app(SailorAiController::class)->respond(
            Request::create('/api/sailor/v1/mobile/ai/respond', 'POST', ['prompt' => 'Summarise my approved context.']),
            $router
        );

        $this->assertSame(200, $response->getStatusCode());
        $this->assertSame('no-store', $response->headers->get('Cache-Control'));
    }

    public function test_provider_context_is_bounded_to_configured_character_limit(): void
    {
        config(['sailor_ai.context_char_limit' => 2000]);

        for ($i = 0; $i < 12; $i++) {
            $this->insertApplication('Cruise Line ' . $i, 'Guest Services', true, str_repeat('Context note ', 80));
        }

        $router = Mockery::mock(FreeAiRouter::class);
        $router->shouldReceive('respond')->once()->withArgs(function (string $prompt, string $taskType) {
            $start = strpos($prompt, 'Persistent Sailor One memory (JSON): ');
            $end = strpos($prompt, "\n\nUser request:", $start);
            $contextJson = substr($prompt, $start + strlen('Persistent Sailor One memory (JSON): '), $end - ($start + strlen('Persistent Sailor One memory (JSON): ')));
            $this->assertLessThanOrEqual(2000, mb_strlen($contextJson));
            return true;
        })->andReturn([
            'text' => 'Bounded context test passed.',
            'provider' => 'test',
            'model' => 'test-model',
            'fallback_used' => false,
            'memory_source' => 'sailor_one_database',
        ]);

        $response = app(SailorAiController::class)->respond(
            Request::create('/api/sailor/v1/mobile/ai/respond', 'POST', ['prompt' => 'Continue.']),
            $router
        );

        $this->assertSame(200, $response->getStatusCode());
        $this->assertSame('no-store', $response->headers->get('Cache-Control'));
    }

    private function insertMemory(string $key, array $content, bool $allowed): void
    {
        DB::table('sailor_memory_entries')->insert([
            'id' => (string) Str::uuid(),
            'owner_key' => 'primary',
            'memory_key' => $key,
            'category' => 'career',
            'content' => json_encode($content),
            'source_type' => 'user_confirmed',
            'confidence' => 1.000,
            'active' => true,
            'ai_context_allowed' => $allowed,
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }

    private function insertApplication(string $employer, string $role, bool $allowed, string $notes = ''): void
    {
        DB::table('sailor_recruitment_applications')->insert([
            'id' => (string) Str::uuid(),
            'employer' => $employer,
            'role' => $role,
            'status' => 'applied',
            'status_basis' => 'user_reported',
            'ai_context_allowed' => $allowed,
            'identity_hash' => hash('sha256', Str::uuid()->toString()),
            'notes' => $notes,
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }
}
