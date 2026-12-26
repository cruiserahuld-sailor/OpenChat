<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\Response;

class AuthenticateSailorExecution
{
    public function handle(Request $request, Closure $next): Response
    {
        $expected = (string) config('openchat.execution_token', '');
        $provided = (string) $request->bearerToken();

        if (strlen($expected) < 32 || $provided === '' || !hash_equals($expected, $provided)) {
            return response()->json(['error' => 'Unauthorized'], 401, [
                'Cache-Control' => 'no-store',
            ]);
        }

        return $next($request);
    }
}
