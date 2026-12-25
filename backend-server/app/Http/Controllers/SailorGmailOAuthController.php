<?php

namespace App\Http\Controllers;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Crypt;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Str;
use Throwable;

class SailorGmailOAuthController extends Controller
{
    private const SCOPE = 'https://www.googleapis.com/auth/gmail.readonly';
    private const AUTHORIZE_URL = 'https://accounts.google.com/o/oauth2/v2/auth';
    private const TOKEN_URL = 'https://oauth2.googleapis.com/token';
    private const PROFILE_URL = 'https://gmail.googleapis.com/gmail/v1/users/me/profile';

    public function start(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        $clientId = (string) config('services.google_gmail.client_id', '');
        $redirectUri = (string) config('services.google_gmail.redirect_uri', '');

        if ($ownerUid === '' || $clientId === '' || $redirectUri === '' || !str_starts_with($redirectUri, 'https://')) {
            return $this->error('Gmail OAuth is not configured for a secure HTTPS callback.', 503);
        }

        $state = Str::random(64);
        DB::table('sailor_gmail_oauth_states')->insert([
            'id' => (string) Str::uuid(),
            'state_hash' => hash('sha256', $state),
            'owner_uid' => $ownerUid,
            'expires_at' => now()->addMinutes(10),
            'created_at' => now(),
            'updated_at' => now(),
        ]);

        $query = http_build_query([
            'client_id' => $clientId,
            'redirect_uri' => $redirectUri,
            'response_type' => 'code',
            'scope' => self::SCOPE,
            'access_type' => 'offline',
            'prompt' => 'consent',
            'include_granted_scopes' => 'false',
            'state' => $state,
        ], '', '&', PHP_QUERY_RFC3986);

        return response()->json([
            'authorization_url' => self::AUTHORIZE_URL . '?' . $query,
            'expires_in_seconds' => 600,
            'scope' => self::SCOPE,
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function callback(Request $request): JsonResponse
    {
        $state = (string) $request->query('state', '');
        $code = (string) $request->query('code', '');
        if ($state === '' || strlen($state) > 256) {
            return $this->error('Gmail authorization state is missing or invalid.', 400);
        }

        $stateRow = DB::transaction(function () use ($state) {
            $row = DB::table('sailor_gmail_oauth_states')
                ->where('state_hash', hash('sha256', $state))
                ->lockForUpdate()
                ->first();

            if (!$row || $row->consumed_at !== null || now()->greaterThanOrEqualTo($row->expires_at)) {
                return null;
            }

            DB::table('sailor_gmail_oauth_states')->where('id', $row->id)->update([
                'consumed_at' => now(),
                'updated_at' => now(),
            ]);

            return $row;
        });

        if (!$stateRow) {
            return $this->error('Gmail authorization state is invalid, expired, or already used.', 400);
        }

        // Consume valid state even when the owner denies consent or Google omits a code.
        if ($code === '' || strlen($code) > 4096 || $request->filled('error')) {
            return $this->error('Gmail authorization was not completed.', 400);
        }

        $clientId = (string) config('services.google_gmail.client_id', '');
        $clientSecret = (string) config('services.google_gmail.client_secret', '');
        $redirectUri = (string) config('services.google_gmail.redirect_uri', '');
        if ($clientId === '' || $clientSecret === '' || $redirectUri === '' || !str_starts_with($redirectUri, 'https://')) {
            return $this->error('Gmail OAuth server configuration is incomplete.', 503);
        }

        try {
            $tokenResponse = Http::asForm()->acceptJson()->timeout(10)->post(self::TOKEN_URL, [
                'code' => $code,
                'client_id' => $clientId,
                'client_secret' => $clientSecret,
                'redirect_uri' => $redirectUri,
                'grant_type' => 'authorization_code',
            ]);

            if (!$tokenResponse->successful()) {
                return $this->error('Google token exchange failed. Start a new connection attempt.', 502);
            }

            $tokens = $tokenResponse->json();
            $accessToken = is_array($tokens) ? (string) ($tokens['access_token'] ?? '') : '';
            $refreshToken = is_array($tokens) ? (string) ($tokens['refresh_token'] ?? '') : '';
            $scope = is_array($tokens) ? (string) ($tokens['scope'] ?? '') : '';
            $grantedScopes = preg_split('/\s+/', trim($scope)) ?: [];

            if ($accessToken === '' || $refreshToken === '' || !in_array(self::SCOPE, $grantedScopes, true)) {
                return $this->error('Google did not grant the required read-only scope and offline refresh access. No connection was saved.', 403);
            }

            $profileResponse = Http::withToken($accessToken)->acceptJson()->timeout(10)->get(self::PROFILE_URL);
            if (!$profileResponse->successful()) {
                return $this->error('The authorized Gmail mailbox could not be verified.', 502);
            }

            $email = strtolower(trim((string) $profileResponse->json('emailAddress', '')));
            if ($email === '' || strlen($email) > 320 || !filter_var($email, FILTER_VALIDATE_EMAIL)) {
                return $this->error('Google returned an invalid mailbox identity.', 502);
            }

            DB::table('sailor_gmail_connections')->updateOrInsert(
                ['owner_uid' => $stateRow->owner_uid],
                [
                    'id' => (string) (DB::table('sailor_gmail_connections')->where('owner_uid', $stateRow->owner_uid)->value('id') ?: Str::uuid()),
                    'mailbox_email' => $email,
                    'refresh_token_encrypted' => Crypt::encryptString($refreshToken),
                    'granted_scope' => self::SCOPE,
                    'connection_status' => 'connected',
                    'connected_at' => now(),
                    'created_at' => now(),
                    'updated_at' => now(),
                ]
            );

            return response()->json([
                'connected' => true,
                'mailbox' => $email,
                'scope' => self::SCOPE,
                'message' => 'Gmail connected with read-only access. Message sync is not enabled yet.',
            ], 200, ['Cache-Control' => 'no-store']);
        } catch (Throwable $error) {
            report($error);
            return $this->error('Gmail connection could not be completed. Start a new attempt.', 502);
        }
    }

    public function status(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        $connection = DB::table('sailor_gmail_connections')->where('owner_uid', $ownerUid)->first();

        return response()->json([
            'connected' => (bool) ($connection && $connection->connection_status === 'connected'),
            'mailbox' => $connection?->mailbox_email,
            'scope' => $connection?->granted_scope,
            'sync_enabled' => false,
            'status' => $connection?->connection_status ?? 'disconnected',
        ], 200, ['Cache-Control' => 'no-store']);
    }

    public function disconnect(Request $request): JsonResponse
    {
        $ownerUid = (string) $request->attributes->get('sailor_owner_uid', '');
        DB::table('sailor_gmail_connections')->where('owner_uid', $ownerUid)->delete();

        return response()->json(['disconnected' => true], 200, ['Cache-Control' => 'no-store']);
    }

    private function error(string $message, int $status): JsonResponse
    {
        return response()->json(['error' => $message], $status, ['Cache-Control' => 'no-store']);
    }
}
