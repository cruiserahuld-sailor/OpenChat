<?php

return [
    /*
    |----------------------------------------------------------------------
    | OpenChat dashboard and Sailor One access
    |----------------------------------------------------------------------
    |
    | These credentials are supplied only through the deployment environment.
    | Never commit actual secrets to source control.
    */
    'dashboard' => [
        'username' => env('OPENCHAT_DASHBOARD_USER', ''),
        'password' => env('OPENCHAT_DASHBOARD_PASSWORD', ''),
    ],

    'execution_token' => env('SAILOR_ONE_EXECUTION_TOKEN', ''),\n    'gemini_api_key' => env('SAILOR_ONE_GEMINI_API_KEY', ''),\n    'gemini_model' => env('SAILOR_ONE_GEMINI_MODEL', 'gemini-3-flash-preview'),
];
