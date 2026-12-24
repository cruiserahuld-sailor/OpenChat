<?php

namespace App\Http\Requests;



use Illuminate\Foundation\Http\FormRequest;

class SendChatMessageRequest extends FormRequest
{
    public function rules(): array
    {
        return [
            'message' => 'required|string|max:4000',
            'mode' => 'sometimes|string|in:assistant,pair_programmer',
            'history' => 'sometimes|array|max:40',
            'history.*' => 'string|max:10000',
        ];
    }

    public function getMessage(): string
    {
        return $this->get('message');
    }

    public function getHistory(): array
    {
        return array_values($this->input('history', []));
    }

    public function getMode(): string
    {
        return $this->input('mode', 'assistant');
    }
}
