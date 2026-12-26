<?php

return [
    // Fail closed: no provider is usable until explicitly enabled as free/no-billing.
    'providers' => [
        'gemini' => [
            'enabled' => env('SAILOR_AI_GEMINI_ENABLED', false),
            'free_confirmed' => env('SAILOR_AI_GEMINI_FREE_CONFIRMED', false),
            'driver' => 'gemini',
            'model' => env('SAILOR_AI_GEMINI_MODEL', 'gemini-3.8-flash'),
            'api_key' => env('SAILOR_AI_GEMINI_API_KEY', ''),
            'base_url' => 'https://generativelanguage.googleapis.com/v1beta',
            'priority' => 10,
        ],
        'compatible_fallback' => [
            'enabled' => env('SAILOR_AI_FALLBACK_ENABLED', false),
            'free_confirmed' => env('SAILOR_AI_FALLBACK_FREE_CONFIRMED', false),
            'driver' => 'openai_compatible',
            'model' => env('SAILOR_AI_FALLBACK_MODEL', ''),
            'api_key' => env('SAILOR_AI_FALLBACK_API_KEY', ''),
            'base_url' => env('SAILOR_AI_FALLBACK_BASE_URL', ''),
            'priority' => 20,
        ],
        'ollama' => [
            'enabled' => env('SAILOR_AI_OLLAMA_ENABLED', false),
            'free_confirmed' => true,
            'driver' => 'ollama',
            'model' => env('SAILOR_AI_OLLAMA_MODEL', 'qwen2.5:3b'),
            'api_key' => '',
            'base_url' => env('SAILOR_AI_OLLAMA_BASE_URL', 'http://127.0.0.1:11434'),
            'priority' => 30,
        ],
    ],

    'timeout_seconds' => (int) env('SAILOR_AI_TIMEOUT_SECONDS', 25),
    'max_output_tokens' => (int) env('SAILOR_AI_MAX_OUTPUT_TOKENS', 1200),
    'memory_limit' => (int) env('SAILOR_AI_MEMORY_LIMIT', 25),
    'context_char_limit' => (int) env('SAILOR_AI_CONTEXT_CHAR_LIMIT', 12000),
];
