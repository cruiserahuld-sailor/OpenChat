<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('sailor_memory_events', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->uuid('memory_entry_id');
            $table->string('event_type', 40);
            $table->json('previous_content')->nullable();
            $table->json('current_content')->nullable();
            $table->string('source_type', 48)->default('user_reported');
            $table->string('source_reference', 512)->nullable();
            $table->timestamp('occurred_at');
            $table->timestamps();
            $table->foreign('memory_entry_id')->references('id')->on('sailor_memory_entries')->cascadeOnDelete();
            $table->index(['memory_entry_id', 'occurred_at']);
        });

        Schema::create('sailor_job_scan_runs', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('source_set', 120);
            $table->string('status', 24)->default('queued');
            $table->unsignedInteger('sources_checked')->default(0);
            $table->unsignedInteger('jobs_found')->default(0);
            $table->unsignedInteger('new_jobs')->default(0);
            $table->unsignedInteger('updated_jobs')->default(0);
            $table->unsignedInteger('expired_jobs')->default(0);
            $table->text('summary')->nullable();
            $table->text('error_message')->nullable();
            $table->timestamp('started_at')->nullable();
            $table->timestamp('finished_at')->nullable();
            $table->timestamps();
            $table->index(['status', 'started_at']);
            $table->index(['source_set', 'created_at']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_job_scan_runs');
        Schema::dropIfExists('sailor_memory_events');
    }
};
