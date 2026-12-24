<?php

namespace Tests\\Feature;

use App\\Http\\Controllers\\ChatbotController;
use App\\Http\\Requests\\SendChatMessageRequest;
use App\\Models\\Chatbot;
use App\\Models\\ChatHistory;
use Illuminate\\Support\\Facades\\Cookie;
use Illuminate\\Support\\Facades\\DB;
use Illuminate\\Support\\Facades\\Http;
use Illuminate\\Support\\Facades\\Schema;
use Illuminate\\Database\\Schema\\Blueprint;
use Ramsey\\Uuid\\Uuid;
use Tests\\TestCase;

class ChatbotControllerConversationHistoryTest extends TestCase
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
                'foreign_key_constraints' => false,
            ],
        ]);
        DB::purge('sqlite');

        Schema::create('chatbots', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->string('name');
            $table->string('token')->unique();
            $table->text('prompt_message')->nullable();
            $table->timestamps();
            $table->softDeletes();
        });

        Schema::create('chat_histories', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->uuid('chatbot_id');
            $table->string('session_id')->nullable();
            $table->string('from');
            $table->text('message');
            $table->timestamps();
        });
    }

    public function test_empty_client_history_is_restored_only_for_the_matching_chatbot_and_session(): void
    {
        Http::fake([
            'http://llm-server:3000/api/chat' => Http::response([
                'text' => 'A restored-context reply',
                'sourceDocuments' => [],
            ], 200),
        ]);

        $bot = $this->createBot('primary-bot');
        $otherBot = $this->createBot('other-bot');
        $sessionId = str_repeat('a', 64);

        $this->createHistory($bot, $sessionId, 'user', 'Earlier question', '2026-12-24 10:00:00');
        $this->createHistory($bot, $sessionId, 'bot', 'Earlier answer', '2026-12-24 10:00:01');
        $this->createHistory($bot, str_repeat('b', 64), 'user', 'Private other session', '2026-12-24 10:00:02');
        $this->createHistory($otherBot, $sessionId, 'user', 'Other chatbot context', '2026-12-24 10:00:03');

        $request = SendChatMessageRequest::create('/chat/primary-bot/send-message', 'POST', [
            'message' => 'Continue our discussion',
            'history' => [],
        ]);
        $request->headers->set('X-OpenChat-Session', $sessionId);

        $response = (new ChatbotController())->sendMessage($request, 'primary-bot');

        $this->assertSame(200, $response->getStatusCode());

        Http::assertSent(function ($request) {
            return $request->url() === 'http://llm-server:3000/api/chat'
                && $request['history'] === [
                    'Human: Earlier question',
                    'Assistant: Earlier answer',
                ];
        });

        $this->assertSame(4, ChatHistory::where('chatbot_id', $bot->getId()->toString())
            ->where('session_id', $sessionId)
            ->whereIn('from', ['user', 'bot'])
            ->count());
    }

    public function test_invalid_or_missing_bridge_session_header_falls_back_to_browser_cookie(): void
    {
        Http::fake([
            'http://llm-server:3000/api/chat' => Http::response([
                'text' => 'Fresh reply',
                'sourceDocuments' => [],
            ], 200),
        ]);

        $bot = $this->createBot('cookie-bot');
        $cookieSessionId = 'browser-session-123';
        $this->createHistory($bot, $cookieSessionId, 'user', 'Browser history question', '2026-12-24 11:00:00');

        $request = SendChatMessageRequest::create('/chat/cookie-bot/send-message', 'POST', [
            'message' => 'Browser follow-up',
            'history' => [],
        ]);
        Cookie::shouldReceive('get')
            ->once()
            ->with('chatbot_' . $bot->getId()->toString())
            ->andReturn($cookieSessionId);

        $response = (new ChatbotController())->sendMessage($request, 'cookie-bot');

        $this->assertSame(200, $response->getStatusCode());
        Http::assertSent(function ($request) {
            return $request['history'] === ['Human: Browser history question'];
        });
    }

    private function createBot(string $token): Chatbot
    {
        $bot = new Chatbot();
        $bot->setId(Uuid::uuid4());
        $bot->setName($token);
        $bot->setToken($token);
        $bot->setPromptMessage('Test prompt');
        $bot->save();

        return $bot;
    }

    private function createHistory(
        Chatbot $bot,
        string $sessionId,
        string $from,
        string $message,
        string $createdAt
    ): void {
        $entry = new ChatHistory();
        $entry->setId(Uuid::uuid4());
        $entry->setChatbotId($bot->getId());
        $entry->setSessionId($sessionId);
        $entry->setMessage($message);

        if ($from === 'user') {
            $entry->setFromUser();
        } else {
            $entry->setFromBot();
        }

        $entry->created_at = $createdAt;
        $entry->updated_at = $createdAt;
        $entry->save();
    }
}
