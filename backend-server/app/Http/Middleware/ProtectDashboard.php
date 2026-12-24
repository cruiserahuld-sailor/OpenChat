<?php

namespace App\\Http\\Middleware;

use Closure;
use Illuminate\\Http\\Request;
use Symfony\\Component\\HttpFoundation\\Response;

class ProtectDashboard
{
    /**
     * Protect the single-owner dashboard with credentials supplied at deploy time.
     *
     * This is intentionally separate from the public, token-addressed chat widget.
     */
    public function handle(Request $request, Closure $next): Response
    {
        $username = (string) config('openchat.dashboard.username', '');
        $password = (string) config('openchat.dashboard.password', '');

        if ($username === '' || $password === '') {
            return response('Dashboard credentials are not configured. Set OPENCHAT_DASHBOARD_USER and OPENCHAT_DASHBOARD_PASSWORD.', 503);
        }

        $providedUser = (string) $request->getUser();
        $providedPassword = (string) $request->getPassword();

        $validUser = hash_equals($username, $providedUser);
        $validPassword = hash_equals($password, $providedPassword);

        if (!$validUser || !$validPassword) {
            return response('Authentication required.', 401, [
                'WWW-Authenticate' => 'Basic realm="OpenChat Dashboard", charset="UTF-8"',
                'Cache-Control' => 'no-store',
            ]);
        }

        return $next($request);
    }
}
