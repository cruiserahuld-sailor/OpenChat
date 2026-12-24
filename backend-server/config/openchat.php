<?php

return [
    /*
    |--------------------------------------------------------------------------
    | OpenChat dashboard access
    |--------------------------------------------------------------------------
    |
    | The legacy dashboard is designed as a single-owner console. Configure
    | these credentials in the deployment environment; never commit secrets.
    |
    */
    'dashboard' => [
        'username' => env('OPENCHAT_DASHBOARD_USER', ''),
        'password' => env('OPENCHAT_DASHBOARD_PASSWORD', ''),
    ],
];
