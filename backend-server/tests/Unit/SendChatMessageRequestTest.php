<?php

namespace Tests\Unit;

use App\Http\Requests\SendChatMessageRequest;
use PHPUnit\Framework\TestCase;

class SendChatMessageRequestTest extends TestCase
{
    public function test_optional_chat_context_defaults_to_an_empty_history_and_assistant_mode(): void
    {
        $request = SendChatMessageRequest::create('/chat/demo', 'POST', [
            'message' => 'Hello',
        ]);

        $this->assertSame([], $request->getHistory());
        $this->assertSame('assistant', $request->getMode());
    }

    public function test_chat_context_values_are_preserved_when_provided(): void
    {
        $history = ['Human: Hi', 'Assistant: Hello'];
        $request = SendChatMessageRequest::create('/chat/demo', 'POST', [
            'message' => 'What next?',
            'history' => $history,
            'mode' => 'pair_programmer',
        ]);

        $this->assertSame($history, $request->getHistory());
        $this->assertSame('pair_programmer', $request->getMode());
    }

    public function test_sparse_history_keys_are_normalized_to_a_list(): void
    {
        $request = SendChatMessageRequest::create('/chat/demo', 'POST', [
            'message' => 'Continue',
            'history' => [
                2 => 'Human: Earlier question',
                5 => 'Assistant: Earlier answer',
            ],
        ]);

        $this->assertSame([
            'Human: Earlier question',
            'Assistant: Earlier answer',
        ], $request->getHistory());
    }

    public function test_history_entries_are_limited_to_strings_and_reasonable_lengths(): void
    {
        $rules = (new SendChatMessageRequest())->rules();

        $this->assertSame('sometimes|array|max:40', $rules['history']);
        $this->assertSame('string|max:10000', $rules['history.*']);
    }
}
