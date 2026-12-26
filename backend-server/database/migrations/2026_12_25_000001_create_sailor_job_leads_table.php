<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('sailor_job_leads', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('company', 180);
            $table->string('role', 180);
            $table->string('department', 120)->nullable();
            $table->string('cruise_line', 180)->nullable();
            $table->string('location', 180)->nullable();
            $table->text('source_url');
            $table->char('source_url_hash', 64)->unique();
            $table->text('apply_url')->nullable();
            $table->string('employment_type', 80)->nullable();
            $table->string('compensation', 120)->nullable();
            $table->string('currency', 8)->nullable();
            $table->string('status', 32)->default('discovered');
            $table->json('requirements')->nullable();
            $table->text('notes')->nullable();
            $table->timestamp('last_verified_at')->nullable();
            $table->timestamps();
            $table->index(['status', 'created_at']);
        });

        Schema::create('sailor_action_requests', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('action_type', 64);
            $table->string('status', 24)->default('pending_approval');
            $table->json('input');
            $table->json('result')->nullable();
            $table->text('failure_reason')->nullable();
            $table->timestamp('approved_at')->nullable();
            $table->timestamp('executed_at')->nullable();
            $table->timestamps();
            $table->index(['status', 'created_at']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_action_requests');
        Schema::dropIfExists('sailor_job_leads');
    }
};
