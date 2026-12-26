<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Http;
use Symfony\Component\HttpFoundation\Response;
use Throwable;

class AuthenticateFirebaseOwner
{
    private const CERT_URL = 'https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com';

    public function handle(Request $request, Closure $next): Response
    {
        $projectId = (string) config('firebase_auth.project_id', '');
        $ownerUid = (string) config('firebase_auth.owner_uid', '');
        $token = (string) $request->bearerToken();

        if ($projectId === '' || $ownerUid === '' || $token === '') {
            return $this->unauthorized();
        }

        try {
            $claims = $this->verifyToken($token, $projectId);
        } catch (Throwable $error) {
            report($error);
            return $this->unauthorized();
        }

        if (!is_array($claims) || !isset($claims['sub']) || !hash_equals($ownerUid, (string) $claims['sub'])) {
            return $this->unauthorized();
        }

        $request->attributes->set('sailor_owner_uid', (string) $claims['sub']);

        return $next($request);
    }

    private function verifyToken(string $token, string $projectId): ?array
    {
        if (strlen($token) > 8192) {
            return null;
        }

        $parts = explode('.', $token);
        if (count($parts) !== 3) {
            return null;
        }

        [$encodedHeader, $encodedPayload, $encodedSignature] = $parts;
        $header = $this->decodeJson($encodedHeader);
        $claims = $this->decodeJson($encodedPayload);

        if (($header['alg'] ?? null) !== 'RS256'
            || !isset($header['kid'])
            || !is_string($header['kid'])
            || $header['kid'] === ''
            || strlen($header['kid']) > 128
            || !is_array($claims)) {
            return null;
        }

        $now = time();
        $notBefore = filter_var($claims['nbf'] ?? null, FILTER_VALIDATE_INT);
        $issuedAt = filter_var($claims['iat'] ?? null, FILTER_VALIDATE_INT);
        $expiresAt = filter_var($claims['exp'] ?? null, FILTER_VALIDATE_INT);
        $authTime = filter_var($claims['auth_time'] ?? null, FILTER_VALIDATE_INT);
        $subject = (string) ($claims['sub'] ?? '');

        if (($claims['aud'] ?? null) !== $projectId
            || ($claims['iss'] ?? null) !== 'https://securetoken.google.com/' . $projectId
            || $subject === ''
            || strlen($subject) > 128
            || $notBefore === false
            || $notBefore > $now + 60
            || $issuedAt === false
            || $expiresAt === false
            || $authTime === false
            || $issuedAt > $now + 60
            || $issuedAt < $now - 3660
            || $expiresAt <= $now
            || $expiresAt > $issuedAt + 3600 + 60
            || $authTime > $now + 60
            || $authTime > $issuedAt + 60) {
            return null;
        }

        $cacheKey = 'sailor.firebase.securetoken.certs.' . $projectId;
        $certificates = Cache::get($cacheKey);
        if (!is_array($certificates)) {
            $response = Http::timeout(5)->acceptJson()->get(self::CERT_URL);
            if (!$response->successful() || !is_array($response->json())) {
                return null;
            }
            $certificates = $response->json();
            Cache::put($cacheKey, $certificates, now()->addMinutes(50));
        }

        $certificate = is_array($certificates) ? ($certificates[$header['kid']] ?? null) : null;
        if (!is_string($certificate) || $certificate === '') {
            return null;
        }

        $publicKey = openssl_pkey_get_public($certificate);
        $signature = $this->base64UrlDecode($encodedSignature);
        if ($publicKey === false || $signature === null) {
            return null;
        }

        $verified = openssl_verify(
            $encodedHeader . '.' . $encodedPayload,
            $signature,
            $publicKey,
            OPENSSL_ALGO_SHA256
        );

        return $verified === 1 ? $claims : null;
    }

    private function decodeJson(string $value): ?array
    {
        $decoded = $this->base64UrlDecode($value);
        if ($decoded === null) {
            return null;
        }

        $json = json_decode($decoded, true);
        return is_array($json) ? $json : null;
    }

    private function base64UrlDecode(string $value): ?string
    {
        if ($value === '' || !preg_match('/^[A-Za-z0-9_-]+$/', $value)) {
            return null;
        }

        $padding = (4 - strlen($value) % 4) % 4;
        $decoded = base64_decode(strtr($value, '-_', '+/') . str_repeat('=', $padding), true);

        return $decoded === false ? null : $decoded;
    }

    private function unauthorized(): Response
    {
        return response()->json(['error' => 'Unauthorized'], 401, [
            'Cache-Control' => 'no-store',
        ]);
    }
}
