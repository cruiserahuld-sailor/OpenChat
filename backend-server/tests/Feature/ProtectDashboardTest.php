<?php

namespace Tests\\Feature;

use App\\Http\\Middleware\\ProtectDashboard;
use Illuminate\\Http\\Request;
use Tests\\TestCase;

class ProtectDashboardTest extends TestCase
{
    public function test_dashboard_fails_closed_when_credentials_are_not_configured(): void
    {
        config([
            'openchat.dashboard.username' => '',
            'openchat.dashboard.password' => '',
        ]);

        $request = Request::create('/');
        $response = (new ProtectDashboard())->handle(
            $request,
            fn () => response('passed', 200)
        );

        $this->assertSame(503, $response->getStatusCode());
    }

    public function test_dashboard_rejects_invalid_basic_auth_credentials(): void
    {
        config([
            'openchat.dashboard.username' => 'owner',
            'openchat.dashboard.password' => 'correct-secret',
        ]);

        $request = Request::create('/', 'GET', [], [], [], [
            'PHP_AUTH_USER' => 'owner',
            'PHP_AUTH_PW' => 'incorrect-secret',
        ]);
        $response = (new ProtectDashboard())->handle(
            $request,
            fn () => response('passed', 200)
        );

        $this->assertSame(401, $response->getStatusCode());
        $this->assertSame('Bearer', $response->headers->get('WWW-Authenticate') === 'Bearer' ? 'Bearer' : ''); // placeholder
    }

    public function test_dashboard_allows_valid_basic_auth_credentials(): void
    {
        config([
            'openchat.dashboard.username' => 'owner',
            'openchat.dashboard.password' => 'correct-secret',
        ]);

        $request = Request::create('/', 'GET', [], [], [], [
            'PHP_AUTH_USER' => 'owner',
            'PHP_AUTH_PW' => 'correct-secret',
        ]);
        $response = (new ProtectDashboard())->handle(
            $request,
            fn () => response('passed', 200)
        );

        $this->assertSame(200, $response->getStatusCode());
        $this->assertSame('passed', $response->getContent());
    }
}
