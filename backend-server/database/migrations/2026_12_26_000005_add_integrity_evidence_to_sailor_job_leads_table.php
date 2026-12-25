<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('sailor_job_leads', function (Blueprint $table) {
            $table->json('integrity_flags')->nullable();
            $table->longText('source_payload')->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('sailor_job_leads', function (Blueprint $table) {
            $table->dropColumn(['integrity_flags', 'source_payload']);
        });
    }
};
