<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        // Durable memory belongs to Sailor One, never to an individual model provider.
        Schema::create('sailor_memory_entries', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('owner_key', 80)->default('primary');
            $table->string('memory_key', 180);
            $table->string('category', 64);
            $table->json('content');
            $table->string('source_type', 48)->default('user_confirmed');
            $table->string('source_reference', 512)->nullable();
            $table->decimal('confidence', 4, 3)->default(1.000);
            $table->boolean('active')->default(true);\n            $table->boolean('ai_context_allowed')->default(false);
            $table->timestamp('verified_at')->nullable();
            $table->timestamps();
            $table->unique(['owner_key', 'memory_key']);
            $table->index(['owner_key', 'category', 'active']);
        });

        // Provider health stores routing state only. Never store API keys or OAuth tokens here.
        Schema::create('sailor_ai_provider_states', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('provider', 80);
            $table->string('model', 160)->default('default');
            $table->string('state', 32)->default('available');
            $table->string('last_error_code', 80)->nullable();
            $table->timestamp('cooldown_until')->nullable();
            $table->timestamp('quota_resets_at')->nullable();
            $table->timestamp('last_success_at')->nullable();
            $table->timestamp('last_failure_at')->nullable();
            $table->unsignedInteger('consecutive_failures')->default(0);
            $table->timestamps();
            $table->unique(['provider', 'model']);
            $table->index(['state', 'cooldown_until']);
        });

        // Usage telemetry supports quota-aware failover and a hard zero-spend policy.
        Schema::create('sailor_ai_usage_events', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('task_type', 80);
            $table->string('provider', 80);
            $table->string('model', 160)->nullable();
            $table->string('outcome', 32);
            $table->unsignedInteger('input_tokens')->nullable();
            $table->unsignedInteger('output_tokens')->nullable();
            $table->unsignedInteger('latency_ms')->nullable();
            $table->boolean('free_tier')->default(true);
            $table->decimal('estimated_cost', 12, 6)->default(0);
            $table->string('failure_code', 80)->nullable();
            $table->timestamp('occurred_at');
            $table->timestamps();
            $table->index(['provider', 'occurred_at']);
            $table->index(['task_type', 'occurred_at']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_ai_usage_events');
        Schema::dropIfExists('sailor_ai_provider_states');
        Schema::dropIfExists('sailor_memory_entries');
    }
};
