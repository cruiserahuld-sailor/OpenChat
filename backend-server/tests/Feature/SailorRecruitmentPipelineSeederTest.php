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

    public function test_reseeding_never_overwrites_application_status_or_history(): void
    {
        $seeder = new SailorRecruitmentPipelineSeeder();
        $seeder->run();

        $application = DB::table('sailor_recruitment_applications')
            ->where('employer', 'MSC Cruises')
            ->where('role', 'Cruise Ambassador')
            ->first();

        $this->assertNotNull($application);
        $initialEvents = DB::table('sailor_recruitment_events')
            ->where('application_id', $application->id)
            ->count();
        $this->assertSame(1, $initialEvents);

        DB::table('sailor_recruitment_applications')
            ->where('id', $application->id)
            ->update([
                'status' => 'interview',
                'status_basis' => 'official_email',
                'notes' => 'New verified recruiter update.',
                'next_action' => 'Prepare for interview.',
                'ai_context_allowed' => false,
            ]);

        $seeder->run();

        $preserved = DB::table('sailor_recruitment_applications')->find($application->id);
        $this->assertSame('interview', $preserved->status);
        $this->assertSame('official_email', $preserved->status_basis);
        $this->assertSame('New verified recruiter update.', $preserved->notes);
        $this->assertSame('Prepare for interview.', $preserved->next_action);
        $this->assertSame(0, (int) $preserved->ai_context_allowed);
        $this->assertSame(
            $initialEvents,
            DB::table('sailor_recruitment_events')->where('application_id', $application->id)->count()
        );
    }

    public function test_application_cannot_be_deleted_while_history_exists(): void
    {
        (new SailorRecruitmentPipelineSeeder())->run();
        $application = DB::table('sailor_recruitment_applications')->first();

        $this->expectException(\Illuminate\Database\QueryException::class);
        DB::table('sailor_recruitment_applications')->where('id', $application->id)->delete();
    }
}
