<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('sailor_recruitment_applications', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('employer', 180);
            $table->string('role', 180);
            $table->string('department', 100)->nullable();
            $table->string('channel', 120)->nullable();
            $table->string('vessel', 180)->nullable();
            $table->string('status', 40);
            $table->string('status_basis', 40)->default('user_reported');
            $table->boolean('ai_context_allowed')->default(false);
            $table->string('external_reference', 255)->nullable();
            $table->text('evidence_url')->nullable();
            $table->timestamp('last_evidence_at')->nullable();
            $table->text('next_action')->nullable();
            $table->timestamp('next_action_at')->nullable();
            $table->text('notes')->nullable();
            $table->char('identity_hash', 64)->unique();
            $table->timestamps();
            $table->index(['status', 'next_action_at']);
            $table->index(['employer', 'role']);
        });

        Schema::create('sailor_recruitment_events', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->uuid('application_id');
            $table->string('event_type', 60);
            $table->string('status', 40)->nullable();
            $table->string('source_type', 40)->default('user_reported');
            $table->string('source_reference', 512)->nullable();
            $table->json('details')->nullable();
            $table->timestamp('occurred_at');
            $table->timestamps();
            $table->foreign('application_id')->references('id')->on('sailor_recruitment_applications')->restrictOnDelete();
            $table->index(['application_id', 'occurred_at']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_recruitment_events');
        Schema::dropIfExists('sailor_recruitment_applications');
    }
};
