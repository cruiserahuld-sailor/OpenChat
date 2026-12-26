import assert from "node:assert/strict";
import test from "node:test";
import { SailorExecutionClient } from "./sailor-execution-client.js";

const token = "x".repeat(40);

test("requires HTTPS outside local development and a strong execution token", () => {
  assert.throws(() => new SailorExecutionClient("http://example.com", token), /HTTPS/);
  assert.throws(() => new SailorExecutionClient("https://example.com", "short"), /32 characters/);
  assert.doesNotThrow(() => new SailorExecutionClient("http://localhost:8000", token));
});

test("sends authenticated job tracker requests", async () => {
  const originalFetch = globalThis.fetch;
  const calls: Array<{ url: string; init?: RequestInit }> = [];
  globalThis.fetch = (async (input: string | URL | Request, init?: RequestInit) => {
    calls.push({ url: String(input), init });
    return new Response(JSON.stringify({ data: [] }), {
      status: 200,
      headers: { "content-type": "application/json" },
    });
  }) as typeof fetch;

  try {
    const client = new SailorExecutionClient("https://private.example", token);
    await client.listJobs();
    assert.equal(calls[0].url, "https://private.example/api/sailor/v1/jobs");
    assert.equal((calls[0].init?.headers as Record<string, string>).Authorization, `Bearer ${token}`);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("approval endpoint is called only through the explicit approve method", async () => {
  const originalFetch = globalThis.fetch;
  const calls: Array<{ url: string; method?: string }> = [];
  globalThis.fetch = (async (input: string | URL | Request, init?: RequestInit) => {
    calls.push({ url: String(input), method: init?.method });
    return new Response(JSON.stringify({ result: { submission_status: "not_submitted" } }), {
      status: 200,
      headers: { "content-type": "application/json" },
    });
  }) as typeof fetch;

  try {
    const client = new SailorExecutionClient("https://private.example", token);
    await client.approveAction("abc-123");
    assert.deepEqual(calls, [{
      url: "https://private.example/api/sailor/v1/actions/abc-123/approve",
      method: "POST",
    }]);
  } finally {
    globalThis.fetch = originalFetch;
  }
});
