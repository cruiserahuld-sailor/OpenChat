<?php

namespace App\Http\Requests;



use Illuminate\Foundation\Http\FormRequest;

class SendChatMessageRequest extends FormRequest
{
    public function rules(): array
    {
        return [
            'message' => 'required|string',
            'mode' => 'sometimes|string|in:assistant,pair_programmer',
            'history' => 'sometimes|array|max:40',
        ];
    }

    public function getMessage(): string
    {
        return $this->get('message');
    }

    public function getHistory(): array
    {
        return $this->input('history', []);
    }

    public function getMode(): string
    {
        return $this->input('mode', 'assistant');
    }
}
