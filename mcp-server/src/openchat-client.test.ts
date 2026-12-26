import assert from "node:assert/strict";
import test from "node:test";
import { OpenChatClient } from "./openchat-client.js";

const sessionId = "a".repeat(64);

test("sends messages with a stable session key and delegates history to Laravel", async () => {
  const originalFetch = globalThis.fetch;
  const calls: Array<{ url: string; init?: RequestInit }> = [];

  globalThis.fetch = (async (input: string | URL | Request, init?: RequestInit) => {
    const url = String(input);
    calls.push({ url, init });

    if (url.endsWith("/chat/demo-token/send-message")) {
      return new Response(JSON.stringify({ botReply: "Hello from OpenChat", sources: [] }), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    }

    throw new Error("Unexpected OpenChat request: " + url);
  }) as typeof fetch;

  try {
    const client = new OpenChatClient("https://openchat.example", "demo-token", sessionId);
    const result = await client.sendMessage("Hello");
    const secondResult = await client.sendMessage("What next?");

    assert.deepEqual(result, { reply: "Hello from OpenChat", sources: [] });
    assert.deepEqual(secondResult, { reply: "Hello from OpenChat", sources: [] });
    assert.equal(calls.length, 2);
    assert.equal(calls[0].url, "https://openchat.example/chat/demo-token/send-message");
    assert.equal(calls[0].init?.method, "POST");
    assert.equal((calls[0].init?.headers as Record<string, string>)["X-OpenChat-Session"], sessionId);
    assert.deepEqual(JSON.parse(String(calls[0].init?.body)), {
      message: "Hello",
      history: [],
      mode: "assistant",
    });
    assert.equal((calls[1].init?.headers as Record<string, string>)["X-OpenChat-Session"], sessionId);
    assert.deepEqual(JSON.parse(String(calls[1].init?.body)), {
      message: "What next?",
      history: [],
      mode: "assistant",
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("a newly created bridge client retains the same database conversation identity", async () => {
  const originalFetch = globalThis.fetch;
  const sessions: string[] = [];
  const bodies: Array<Record<string, unknown>> = [];

  globalThis.fetch = (async (_input: string | URL | Request, init?: RequestInit) => {
    sessions.push((init?.headers as Record<string, string>)["X-OpenChat-Session"]);
    bodies.push(JSON.parse(String(init?.body)) as Record<string, unknown>);
    return new Response(JSON.stringify({ botReply: "Recovered reply", sources: [] }), {
      status: 200,
      headers: { "content-type": "application/json" },
    });
  }) as typeof fetch;

  try {
    const beforeRestart = new OpenChatClient("https://openchat.example", "demo-token", sessionId);
    await beforeRestart.sendMessage("First turn");

    // A new client instance represents a bridge process restart. It has no local
    // transcript, so Laravel must restore prior turns using the stable session key.
    const afterRestart = new OpenChatClient("https://openchat.example", "demo-token", sessionId);
    await afterRestart.sendMessage("Follow-up after restart");

    assert.deepEqual(sessions, [sessionId, sessionId]);
    assert.deepEqual(bodies.map((body) => body.history), [[], []]);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("rejects malformed stable session identifiers", () => {
  assert.throws(
    () => new OpenChatClient("https://openchat.example", "demo-token", "not-a-session"),
    /SHA-256 hex digest/,
  );
});
