<?php

namespace Tests\Unit;

use App\Http\GetLogoFromUrlTrait;
use GuzzleHttp\Client;
use GuzzleHttp\Handler\MockHandler;
use GuzzleHttp\HandlerStack;
use GuzzleHttp\Middleware;
use GuzzleHttp\Psr7\Response;
use Illuminate\Support\Facades\Storage;
use Tests\TestCase;

class GetLogoFromUrlTraitTest extends TestCase
{
    private function subject(Client $client): object
    {
        return new class($client) {
            use GetLogoFromUrlTrait;

            public function __construct(private Client $client)
            {
            }

            protected function makeLogoClient(): Client
            {
                return $this->client;
            }
        };
    }

    public function test_rejects_unsafe_website_urls_without_contacting_logo_provider(): void
    {
        $history = [];
        $stack = HandlerStack::create(new MockHandler([]));
        $stack->push(Middleware::history($history));
        $subject = $this->subject(new Client(['handler' => $stack, 'allow_redirects' => false]));

        foreach ([
            'http://careers.example.com',
            'https://127.0.0.1/logo',
            'https://localhost/logo',
            'https://user:password@careers.example.com',
            'https://careers.example.com:8443/jobs',
            'https://not a valid host.example/jobs',
        ] as $url) {
            $this->assertNull($subject->getLogo($url), $url);
        }

        $this->assertCount(0, $history);
    }

    public function test_requests_only_validated_domain_and_stores_a_png_response(): void
    {
        Storage::fake('public');
        $png = "\x89PNG\r\n\x1a\n" . 'small-test-image';
        $history = [];
        $stack = HandlerStack::create(new MockHandler([
            new Response(200, [
                'Content-Type' => 'image/png',
                'Content-Length' => (string) strlen($png),
            ], $png),
        ]));
        $stack->push(Middleware::history($history));
        $subject = $this->subject(new Client(['handler' => $stack, 'allow_redirects' => false]));

        $logo = $subject->getLogo('https://Careers.Example.com/jobs?source=private-data');

        $this->assertSame(md5('careers.example.com') . '.png', $logo);
        Storage::disk('public')->assertExists($logo);
        $this->assertCount(1, $history);
        $this->assertSame(
            'https://logo.clearbit.com/careers.example.com',
            (string) $history[0]['request']->getUri()
        );
    }

    public function test_rejects_oversized_or_redirected_logo_responses(): void
    {
        Storage::fake('public');
        $oversized = new Response(200, [
            'Content-Type' => 'image/png',
            'Content-Length' => '1048577',
        ], '');
        $redirect = new Response(302, ['Location' => 'https://attacker.example/logo'], '');
        $history = [];
        $stack = HandlerStack::create(new MockHandler([$oversized, $redirect]));
        $stack->push(Middleware::history($history));
        $subject = $this->subject(new Client(['handler' => $stack, 'allow_redirects' => false]));

        $this->assertNull($subject->getLogo('https://careers.example.com'));
        $this->assertNull($subject->getLogo('https://jobs.example.com'));
        $this->assertCount(2, $history);
        $this->assertSame(302, $history[1]['response']->getStatusCode());
        Storage::disk('public')->assertMissing(md5('careers.example.com') . '.png');
        Storage::disk('public')->assertMissing(md5('jobs.example.com') . '.png');
    }
}
