<?php

use App\Http\Api\Controllers\MessageController;
use App\Http\Controllers\SailorAiController;
use App\Http\Controllers\SailorExecutionController;
use App\Http\Controllers\SailorGmailOAuthController;
use App\Http\Controllers\SailorMemoryController;
use App\Http\Controllers\SailorMailController;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Route;

Route::post('chat/search', [MessageController::class, 'sendSearchRequest']);
Route::get('chat/init', [MessageController::class, 'initChat']);
Route::post('chat/send', [MessageController::class, 'sendChat']);

// Google redirects here after consent. One-use state is validated and consumed server-side.
Route::get('sailor/v1/mobile/mail/oauth/callback', [SailorGmailOAuthController::class, 'callback'])
    ->middleware('throttle:10,1');

// Existing private server-to-server endpoints remain protected by the server-only execution token.
Route::prefix('sailor/v1')->middleware(['sailor.execution', 'throttle:30,1'])->group(function () {
    Route::get('/jobs', [SailorExecutionController::class, 'jobs']);
    Route::post('/jobs', [SailorExecutionController::class, 'storeJob']);
    Route::get('/actions/pending', [SailorExecutionController::class, 'pendingActions']);
    Route::post('/actions/application-pack', [SailorExecutionController::class, 'requestApplicationPack']);
    Route::post('/actions/{id}/approve', [SailorExecutionController::class, 'approveAction']);
    Route::post('/actions/{id}/reject', [SailorExecutionController::class, 'rejectAction']);

    Route::get('/memory', [SailorMemoryController::class, 'memories']);
    Route::post('/memory/upsert', [SailorMemoryController::class, 'upsertMemory']);
    Route::post('/memory/{id}/archive', [SailorMemoryController::class, 'archiveMemory']);
    Route::get('/memory/{id}/history', [SailorMemoryController::class, 'memoryHistory']);
    Route::get('/applications', [SailorMemoryController::class, 'applications']);
    Route::get('/applications/{id}/events', [SailorMemoryController::class, 'applicationEvents']);
    Route::post('/applications/upsert', [SailorMemoryController::class, 'upsertApplication']);

    Route::get('/ai/providers', [SailorMemoryController::class, 'providerStates']);
    Route::post('/ai/providers/{provider}/success', [SailorMemoryController::class, 'providerSuccess']);
    Route::post('/ai/providers/{provider}/failure', [SailorMemoryController::class, 'providerFailure']);
    Route::post('/ai/usage', [SailorMemoryController::class, 'recordUsage']);
    Route::post('/ai/respond', [SailorAiController::class, 'respond']);

    Route::get('/mail/evidence', [SailorMailController::class, 'evidence']);
    Route::post('/mail/evidence', [SailorMailController::class, 'ingest']);
    Route::get('/mail/proposals', [SailorMailController::class, 'proposals']);
    Route::post('/mail/proposals/{id}/approve', [SailorMailController::class, 'approve']);
    Route::post('/mail/proposals/{id}/reject', [SailorMailController::class, 'reject']);
});

// Mobile API: Firebase ID token + configured single-owner UID are required.
Route::prefix('sailor/v1/mobile')->middleware(['sailor.firebase.owner', 'throttle:30,1'])->group(function () {
    Route::get('/session', function (Request $request) {
        return response()->json([
            'authenticated' => true,
            'owner_uid' => $request->attributes->get('sailor_owner_uid'),
        ], 200, ['Cache-Control' => 'no-store']);
    });

    Route::get('/jobs', [SailorExecutionController::class, 'jobs']);
    Route::get('/actions/pending', [SailorExecutionController::class, 'pendingActions']);
    Route::post('/actions/application-pack', [SailorExecutionController::class, 'requestApplicationPack']);
    Route::post('/actions/{id}/approve', [SailorExecutionController::class, 'approveAction']);
    Route::post('/actions/{id}/reject', [SailorExecutionController::class, 'rejectAction']);

    Route::get('/memory', [SailorMemoryController::class, 'memories']);
    Route::post('/memory/upsert', [SailorMemoryController::class, 'upsertMemory']);
    Route::post('/memory/{id}/archive', [SailorMemoryController::class, 'archiveMemory']);
    Route::get('/memory/{id}/history', [SailorMemoryController::class, 'memoryHistory']);
    Route::get('/applications', [SailorMemoryController::class, 'applications']);
    Route::get('/applications/{id}/events', [SailorMemoryController::class, 'applicationEvents']);
    Route::post('/applications/upsert', [SailorMemoryController::class, 'upsertApplication']);

    Route::get('/ai/providers', [SailorMemoryController::class, 'providerStates']);
    Route::post('/ai/providers/{provider}/success', [SailorMemoryController::class, 'providerSuccess']);
    Route::post('/ai/providers/{provider}/failure', [SailorMemoryController::class, 'providerFailure']);
    Route::post('/ai/usage', [SailorMemoryController::class, 'recordUsage']);
    Route::post('/ai/respond', [SailorAiController::class, 'respond']);

    Route::get('/mail/evidence', [SailorMailController::class, 'evidence']);
    Route::post('/mail/evidence', [SailorMailController::class, 'ingest']);
    Route::get('/mail/proposals', [SailorMailController::class, 'proposals']);
    Route::post('/mail/proposals/{id}/approve', [SailorMailController::class, 'approve']);
    Route::post('/mail/proposals/{id}/reject', [SailorMailController::class, 'reject']);
    Route::get('/mail/oauth/start', [SailorGmailOAuthController::class, 'start']);
    Route::get('/mail/oauth/status', [SailorGmailOAuthController::class, 'status']);
    Route::post('/mail/oauth/sync', [SailorGmailOAuthController::class, 'sync'])->middleware('throttle:5,1');
    Route::delete('/mail/oauth', [SailorGmailOAuthController::class, 'disconnect']);
});
