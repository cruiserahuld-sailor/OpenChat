<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('sailor_job_sources', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('source_set', 120)->default('official-cruise');
            $table->string('employer', 180);
            $table->string('source_type', 40)->default('official_careers');
            $table->text('source_url');
            $table->char('source_url_hash', 64)->unique();
            $table->boolean('active')->default(true);
            $table->unsignedSmallInteger('max_pages')->default(20);
            $table->timestamp('last_checked_at')->nullable();
            $table->unsignedSmallInteger('last_http_status')->nullable();
            $table->text('last_error')->nullable();
            $table->timestamps();
            $table->index(['source_set', 'active']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_job_sources');
    }
};
