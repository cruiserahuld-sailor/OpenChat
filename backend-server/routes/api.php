<?php

use App\Http\Api\Controllers\MessageController;
use App\Http\Controllers\SailorExecutionController;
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
    Route::post('/actions/{id}/reject', [SailorExecutionController::class, 'rejectAction']);\n\n    // Durable memory and recruitment history stay independent of AI providers.\n    Route::get('/memory', [SailorMemoryController::class, 'memories']);\n    Route::post('/memory/upsert', [SailorMemoryController::class, 'upsertMemory']);\n    Route::post('/memory/{id}/archive', [SailorMemoryController::class, 'archiveMemory']);\n    Route::get('/applications', [SailorMemoryController::class, 'applications']);\n    Route::post('/applications/upsert', [SailorMemoryController::class, 'upsertApplication']);\n\n    // Provider health and usage telemetry only; credentials never enter these endpoints.\n    Route::get('/ai/providers', [SailorMemoryController::class, 'providerStates']);\n    Route::post('/ai/providers/{provider}/success', [SailorMemoryController::class, 'providerSuccess']);\n    Route::post('/ai/providers/{provider}/failure', [SailorMemoryController::class, 'providerFailure']);\n    Route::post('/ai/usage', [SailorMemoryController::class, 'recordUsage']);
});
