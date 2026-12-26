<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('sailor_gmail_connections', function (Blueprint $table) {
            $table->uuid('sync_lock_token')->nullable();
            $table->timestamp('sync_lock_expires_at')->nullable()->index();
        });
    }

    public function down(): void
    {
        Schema::table('sailor_gmail_connections', function (Blueprint $table) {
            $table->dropIndex(['sync_lock_expires_at']);
            $table->dropColumn(['sync_lock_token', 'sync_lock_expires_at']);
        });
    }
};
