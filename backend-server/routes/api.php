<?php

use App\Http\Api\Controllers\MessageController;
use App\Http\Controllers\SailorExecutionController;
use App\Http\Controllers\SailorMemoryController;
use Illuminate\Support\Facades\Route;

/*
|----------------------------------------------------------------------
| API Routes
|----------------------------------------------------------------------
*/

Route::post('chat/search', [MessageController::class, 'sendSearchRequest']);
Route::get('chat/init', [MessageController::class, 'initChat']);
Route::post('chat/send', [MessageController::class, 'sendChat']);

Route::prefix('sailor/v1')->middleware(['sailor.execution', 'throttle:30,1'])->group(function () {
    Route::get('/jobs', [SailorExecutionController::class, 'jobs']);
    Route::post('/jobs', [SailorExecutionController::class, 'storeJob']);
    Route::get('/actions/pending', [SailorExecutionController::class, 'pendingActions']);
    Route::post('/actions/application-pack', [SailorExecutionController::class, 'requestApplicationPack']);
    Route::post('/actions/{id}/approve', [SailorExecutionController::class, 'approveAction']);
    Route::post('/actions/{id}/reject', [SailorExecutionController::class, 'rejectAction']);

    // Durable memory and recruitment history stay independent of AI providers.
    Route::get('/memory', [SailorMemoryController::class, 'memories']);
    Route::post('/memory/upsert', [SailorMemoryController::class, 'upsertMemory']);
    Route::post('/memory/{id}/archive', [SailorMemoryController::class, 'archiveMemory']);
    Route::get('/applications', [SailorMemoryController::class, 'applications']);
    Route::post('/applications/upsert', [SailorMemoryController::class, 'upsertApplication']);

    // Provider health and usage telemetry only; credentials never enter these endpoints.
    Route::get('/ai/providers', [SailorMemoryController::class, 'providerStates']);
    Route::post('/ai/providers/{provider}/success', [SailorMemoryController::class, 'providerSuccess']);
    Route::post('/ai/providers/{provider}/failure', [SailorMemoryController::class, 'providerFailure']);
    Route::post('/ai/usage', [SailorMemoryController::class, 'recordUsage']);\n    Route::post('/ai/respond', [SailorAiController::class, 'respond']);
});
