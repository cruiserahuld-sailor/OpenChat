<?php

use App\Http\Api\Controllers\MessageController;
use App\Http\Controllers\SailorExecutionController;
use App\Http\Controllers\SailorAssistantController;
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
    Route::post('/assistant/chat', [SailorAssistantController::class, 'chat']);
    Route::get('/jobs', [SailorExecutionController::class, 'jobs']);
    Route::post('/jobs', [SailorExecutionController::class, 'storeJob']);
    Route::get('/actions/pending', [SailorExecutionController::class, 'pendingActions']);
    Route::post('/actions/application-pack', [SailorExecutionController::class, 'requestApplicationPack']);
    Route::post('/actions/{id}/approve', [SailorExecutionController::class, 'approveAction']);
    Route::post('/actions/{id}/reject', [SailorExecutionController::class, 'rejectAction']);
});
