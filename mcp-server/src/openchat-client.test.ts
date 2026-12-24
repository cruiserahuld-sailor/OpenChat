import assert from "node:assert/strict";
import test from "node:test";
import { OpenChatClient } from "./openchat-client.js";

test("uses the existing public chat routes and reuses the chatbot session cookie", async () => {
  const originalFetch = globalThis.fetch;
  const calls: Array<{ url: string; init?: RequestInit }> = [];

  globalThis.fetch = (async (input: string | URL | Request, init?: RequestInit) => {
    const url = String(input);
    calls.push({ url, init });

    if (init?.method === undefined && url.endsWith("/chat/demo-token")) {
      return new Response("<html>chat</html>", {
        status: 200,
        headers: { "set-cookie": "chatbot_demo-id=session-123; Path=/; HttpOnly; SameSite=Lax" },
      });
    }

    if (url.endsWith("/chat/demo-token/send-message")) {
      return new Response(JSON.stringify({ botReply: "Hello from OpenChat", sources: [] }), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    }

    throw new Error("Unexpected OpenChat request: " + url);
  }) as typeof fetch;

  try {
    const client = new OpenChatClient("https://openchat.example", "demo-token");
    const result = await client.sendMessage("Hello");
    const secondResult = await client.sendMessage("What next?");

    assert.deepEqual(result, { reply: "Hello from OpenChat", sources: [] });
    assert.deepEqual(secondResult, { reply: "Hello from OpenChat", sources: [] });
    assert.equal(calls.length, 3);
    assert.equal(calls[0].url, "https://openchat.example/chat/demo-token");
    assert.equal(calls[1].url, "https://openchat.example/chat/demo-token/send-message");
    assert.equal(calls[1].init?.method, "POST");
    assert.match(String((calls[1].init?.headers as Record<string, string>).Cookie), /^chatbot_demo-id=session-123$/);
    assert.deepEqual(JSON.parse(String(calls[1].init?.body)), {
      message: "Hello",
      history: [],
      mode: "assistant",
    });
    assert.equal(calls[2].url, "https://openchat.example/chat/demo-token/send-message");
    assert.deepEqual(JSON.parse(String(calls[2].init?.body)), {
      message: "What next?",
      history: ["Human: Hello", "Assistant: Hello from OpenChat"],
      mode: "assistant",
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});
