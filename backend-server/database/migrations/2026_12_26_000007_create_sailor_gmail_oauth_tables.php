<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('sailor_gmail_oauth_states', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('state_hash', 64)->unique();
            $table->string('owner_uid', 128);
            $table->timestamp('expires_at');
            $table->timestamp('consumed_at')->nullable();
            $table->timestamps();
            $table->index(['owner_uid', 'expires_at']);
        });

        Schema::create('sailor_gmail_connections', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('owner_uid', 128)->unique();
            $table->string('mailbox_email', 320);
            $table->text('refresh_token_encrypted');
            $table->string('granted_scope', 512);
            $table->string('connection_status', 32)->default('connected');
            $table->timestamp('connected_at');
            $table->timestamps();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_gmail_connections');
        Schema::dropIfExists('sailor_gmail_oauth_states');
    }
};
