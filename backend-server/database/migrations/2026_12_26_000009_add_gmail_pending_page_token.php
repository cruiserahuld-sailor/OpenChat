<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('sailor_gmail_connections', function (Blueprint $table) {
            $table->text('pending_page_token')->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('sailor_gmail_connections', function (Blueprint $table) {
            $table->dropColumn('pending_page_token');
        });
    }
};
