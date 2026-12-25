<?php

namespace App\\Http\\Controllers;

use Illuminate\\Http\\JsonResponse;
use Illuminate\\Http\\Request;
use Illuminate\\Support\\Facades\\Http;

class SailorAssistantController extends Controller
{
    public function chat(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'message' => ['required', 'string', 'min:1', 'max:2000'],
            'history' => ['sometimes', 'array', 'max:12'],
            'history.*.role' => ['required', 'in:user,model'],
            'history.*.text' => ['required', 'string', 'max:2000'],
        ]);

        $apiKey = (string) config('openchat.gemini_api_key', '');
        $model = (string) config('openchat.gemini_model', 'gemini-3-flash-preview');
        if ($apiKey === '') {
            return response()->json(['error' => 'AI is not configured on this server yet.'], 503);
        }

        $system = implode("\n", [
            'You are Sailor One, a precise personal cruise-career assistant for one candidate in Mumbai, India.',
            'Goal: help the candidate secure a legitimate cruise ship role and join as soon as possible.',
            'Priorities: Hotel Department (Guest Services, Front Desk, Purser) and onboard retail (Harding+, Starboard, Effy, Park West).',
            'Earliest joining availability: February 2027 onward.',
            'Never invent vacancies, recruiter verification, application submissions, acknowledgements, salary terms or regulatory requirements.',
            'Prioritise official employer portals. Recruitment/placement fees must be zero. Flag suspicious requests for money.',
            'Ask concise follow-up questions when key facts are missing. Help track employer, role, status, dates, next action and evidence.',
            'Do not request or process passport numbers, CDC numbers, OTPs, bank details or identity-document scans.',
            'Be clear that rules, fees, visas, medical and training requirements must be checked against current official sources.',
            'Do not claim to submit applications, contact recruiters or change external accounts. Only prepare drafts and recommendations.',
        ]);

        $contents = [];
        foreach (($validated['history'] ?? []) as $turn) {
            $contents[] = [
                'role' => $turn['role'],
                'parts' => [['text' => $turn['text']]],
            ];
        }
        $contents[] = ['role' => 'user', 'parts' => [['text' => $validated['message']]]];

        try {
            $response = Http::timeout(45)
                ->acceptJson()
                ->withHeaders(['x-goog-api-key' => $apiKey])
                ->post('https://generativelanguage.googleapis.com/v1beta/models/' . rawurlencode($model) . ':generateContent', [
                    'systemInstruction' => ['parts' => [['text' => $system]]],
                    'contents' => $contents,
                    'generationConfig' => ['temperature' => 0.35, 'maxOutputTokens' => 900],
                ]);

            if (!$response->successful()) {
                return response()->json(['error' => 'The AI provider is temporarily unavailable. Please try again later.'], 502);
            }

            $reply = trim((string) data_get($response->json(), 'candidates.0.content.parts.0.text', ''));
            if ($reply === '') {
                return response()->json(['error' => 'The AI returned an empty response. Please try again.'], 502);
            }

            return response()->json(['reply' => $reply, 'model' => $model]);
        } catch (\\Throwable $e) {
            report($e);
            return response()->json(['error' => 'Could not reach the AI service. Please try again later.'], 502);
        }
    }
}
