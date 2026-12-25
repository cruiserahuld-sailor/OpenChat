<?php

namespace Tests\Feature;

use Database\Seeders\SailorRecruitmentPipelineSeeder;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Tests\TestCase;

class SailorRecruitmentPipelineSeederTest extends TestCase
{
    protected function setUp(): void
    {
        parent::setUp();

        config([
            'database.default' => 'sqlite',
            'database.connections.sqlite' => [
                'driver' => 'sqlite',
                'database' => ':memory:',
                'prefix' => '',
                'foreign_key_constraints' => true,
            ],
        ]);
        DB::purge('sqlite');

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
        });
    }

    public function test_public_seeder_does_not_import_personal_application_records(): void
    {
        (new SailorRecruitmentPipelineSeeder())->run();

        $this->assertSame(0, DB::table('sailor_recruitment_applications')->count());
        $this->assertSame(0, DB::table('sailor_recruitment_events')->count());
    }

    public function test_running_personal_data_seeder_is_safe_and_idempotent(): void
    {
        $this->assertSame(0, DB::table('sailor_recruitment_applications')->count());

        (new SailorRecruitmentPipelineSeeder())->run();
        (new SailorRecruitmentPipelineSeeder())->run();

        $this->assertSame(0, DB::table('sailor_recruitment_applications')->count());
        $this->assertSame(0, DB::table('sailor_recruitment_events')->count());
    }
}
