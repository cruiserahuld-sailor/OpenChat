<?php

namespace Tests\Feature;

use App\Http\Middleware\ProtectDashboard;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Route;
use Tests\TestCase;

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
        $this->assertStringContainsString('Basic realm=', (string) $response->headers->get('WWW-Authenticate'));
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

    public function test_dashboard_routes_are_protected_but_public_chat_routes_are_not(): void
    {
        $dashboardRoute = Route::getRoutes()->getByName('index');
        $publicChatRoute = Route::getRoutes()->getByName('chat');
        $publicSendRoute = collect(Route::getRoutes())->first(
            fn ($route) => $route->uri() === 'chat/{token}/send-message'
        );

        $this->assertNotNull($dashboardRoute);
        $this->assertNotNull($publicChatRoute);
        $this->assertNotNull($publicSendRoute);

        $deleteRoute = Route::getRoutes()->getByName('chatbot.settings.delete');
        $this->assertNotNull($deleteRoute);
        $this->assertSame(['POST'], $deleteRoute->methods());
        $this->assertContains('dashboard.basic', $deleteRoute->gatherMiddleware());

        $this->assertContains('dashboard.basic', $dashboardRoute->gatherMiddleware());
        $this->assertNotContains('dashboard.basic', $publicChatRoute->gatherMiddleware());
        $this->assertNotContains('dashboard.basic', $publicSendRoute->gatherMiddleware());
        $this->assertContains('throttle:60,1', $publicSendRoute->gatherMiddleware());
    }
}
