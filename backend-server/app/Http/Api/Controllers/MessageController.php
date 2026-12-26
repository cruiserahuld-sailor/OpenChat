<?php

namespace App\Http\Api\Controllers;

use App\Http\Controllers\Controller;
use App\Http\Responses\ChatbotResponse;
use App\Models\Chatbot;
use App\Models\ChatHistory;
use Ramsey\Uuid\Uuid;
use Exception;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\DB;

class MessageController extends Controller
{
    public function sendSearchRequest(Request $request): JsonResponse
    {
        try {
            $this->validate($request, [
                'message' => 'required|string|max:255',
            ]);

            $botToken = $request->header('X-Bot-Token');
            /** @var Chatbot $bot */
            $bot = Chatbot::where('token', $botToken)->first();

            if (!$bot) {
                return response()->json([
                    'ai_response' => "The provided bot token is invalid, make sure your connected bot is active."
                ]);
            }

            $message = $request->input('message');

            $response = Http::timeout(200)->post('http://llm-server:3000/api/chat', [
                'question' => $message,
                'namespace' => $bot->getId()->toString(),
                'mode' => "assistant",
                'initial_prompt' => $bot->getPromptMessage(),
            ]);

            $botResponse = new ChatbotResponse($response->json());

            return response()->json([
                'ai_response' => $botResponse->getBotReply()
            ]);
        } catch (Exception $exception) {
            return response()->json([
                'ai_response' => "Something went wrong, please try again later. if this issue persists, please contact support."
            ]);
        }
    }

    public function initChat(Request $request): JsonResponse
    {
        $botToken = $request->header('X-Bot-Token');

        /** @var Chatbot $bot */
        $bot = Chatbot::where('token', $botToken)->first();

        if (!$bot) {
            return response()->json(
                [
                    "type" => "text",
                    "response" => [
                        "text" => "Could not find with token $botToken"
                    ]
                ]
            );
        }

        return response()->json(
            [
                "bot_name" => $bot->getName(),
                "logo" => "logo",
                "faq" =>  [],
                "inital_questions" => []
            ]
        );
    }

    public function sendChat(Request $request)
    {
        $this->validate($request, [
            'content' => 'required|string|max:255',
            'history' => 'sometimes|array|max:40',
            'history.*' => 'string|max:10000',
            'type' => 'in:text,button,email,emoji'
        ]);

        $botToken = $request->header('X-Bot-Token');
        /** @var Chatbot $bot */
        $bot = Chatbot::where('token', $botToken)->first();

        if (!$bot) {
            return response()->json(
                [
                    "type" => "text",
                    "response" => [
                        "text" => "I'm unable to help you at the moment, please try again later.  **code: b404**"
                    ]
                ]
            );
        }

        // Browser history is always loaded server-side. Never trust a transcript
        // supplied by the client as authoritative context.
        $sessionId = $request->header('X-OpenChat-Session');
        if (!is_string($sessionId) || !preg_match('/^[a-f0-9]{64}$/', $sessionId)) {
            $sessionId = null;
        }

        $history = [];
        if ($sessionId !== null) {
            $history = ChatHistory::where('chatbot_id', $bot->getId()->toString())
                ->where('session_id', $sessionId)
                ->orderByDesc('created_at')
                ->orderByDesc('id')
                ->limit(40)
                ->get(['from', 'message'])
                ->reverse()
                ->values()
                ->map(function (ChatHistory $entry) {
                    if ($entry->from === 'user') {
                        return 'Human: ' . $entry->message;
                    }
                    if ($entry->from === 'bot') {
                        return 'Assistant: ' . $entry->message;
                    }
                    return null;
                })
                ->filter()
                ->values()
                ->all();
        }

        $message = $request->input('content');

        // Keep the existing LLM request and response contract for the widget.
        $response = Http::timeout(200)->post('http://llm-server:3000/api/chat', [
            'question' => $message,
            'namespace' => $bot->getId()->toString(),
            'mode' => "assistant",
            'initial_prompt' => $bot->getPromptMessage(),
            'history' => $history,
        ]);

        if (is_null($response->json())) {
            return response()->json(
                [
                    "type" => "text",
                    "response" => [
                        "text" => "The request was received successfully, but the LLM server was unable to handle it, please make sure
                        your env keys are set correctly. **code: llm5XX**"
                    ]
                ]
            );
        }

        $botResponse = new ChatbotResponse($response->json());
        $reply = $botResponse->getBotReply();

        if ($sessionId !== null) {
            DB::transaction(function () use ($bot, $sessionId, $message, $reply) {
                $userTurn = new ChatHistory();
                $userTurn->setId(Uuid::uuid7());
                $userTurn->setChatbotId($bot->getId());
                $userTurn->setFromUser();
                $userTurn->setMessage($message);
                $userTurn->setSessionId($sessionId);
                $userTurn->save();

                $botTurn = new ChatHistory();
                $botTurn->setId(Uuid::uuid7());
                $botTurn->setChatbotId($bot->getId());
                $botTurn->setFromBot();
                $botTurn->setMessage($reply);
                $botTurn->setSessionId($sessionId);
                $botTurn->save();
            });
        }

        return response()->json(
            [
                "type" => "text",
                "response" => [
                    "text" => $reply
                ]
            ]
        );
    }
}
