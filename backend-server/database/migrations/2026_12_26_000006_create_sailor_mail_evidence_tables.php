<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('sailor_mail_evidence', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('provider', 24)->default('gmail');
            $table->string('mailbox_key', 180);
            $table->string('external_message_id', 255);
            $table->string('thread_id', 255)->nullable();
            $table->timestamp('received_at')->nullable();
            $table->string('sender', 320)->nullable();
            $table->string('subject', 998)->nullable();
            $table->text('snippet')->nullable();
            $table->json('label_ids')->nullable();
            $table->string('classification', 48)->default('general');
            $table->timestamp('ingested_at');
            $table->timestamps();
            $table->unique(['provider', 'mailbox_key', 'external_message_id'], 'sailor_mail_evidence_identity_unique');
            $table->index(['mailbox_key', 'received_at']);
        });

        Schema::create('sailor_mail_proposals', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->foreignUuid('mail_evidence_id')->constrained('sailor_mail_evidence')->restrictOnDelete();
            $table->foreignUuid('application_id')->constrained('sailor_recruitment_applications')->restrictOnDelete();
            $table->string('proposed_status', 24);
            $table->string('status_basis', 40)->default('official_email');
            $table->decimal('confidence', 4, 3)->default(0);
            $table->string('review_status', 24)->default('pending_review');
            $table->timestamp('reviewed_at')->nullable();
            $table->timestamps();
            $table->unique(['mail_evidence_id', 'application_id'], 'sailor_mail_proposal_identity_unique');
            $table->index(['review_status', 'created_at']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('sailor_mail_proposals');
        Schema::dropIfExists('sailor_mail_evidence');
    }
};
