# OpenChat MCP bridge

A separate, authenticated Streamable HTTP MCP service for connecting one configured OpenChat chatbot to an MCP client such as ChatGPT. It does not modify the existing OpenChat UI or expose the database directly.

## Current scope

- `get_chatbot_info`: read-only lookup of the configured chatbot name.
- `send_chat_message`: sends a message to that chatbot and returns its reply and source references.
- The service is deliberately limited to one chatbot token. It does not list all chatbots, expose other users' conversations, or offer destructive operations.
- The bridge creates and reuses a browser-style chat cookie so OpenChat's existing chat endpoint can associate messages with one server-side chat session.

## Requirements

- Node.js 20 or later.
- A running OpenChat instance with a valid chatbot token.
- A reverse proxy or hosting platform that provides HTTPS for remote access.

## Local setup

1. Copy `.env.example` to `.env`.
2. Set `OPENCHAT_BASE_URL` and `OPENCHAT_BOT_TOKEN`.
3. Generate a long random secret for `MCP_BEARER_TOKEN` (at least 32 characters).
4. Set `MCP_ALLOWED_HOSTS` to the hostname that will serve this MCP endpoint.
5. Install and run:

```sh
npm install
npm test
npm run build
npm start
```

The MCP endpoint is `/mcp`; the health endpoint is `/healthz`.

## ChatGPT connection

After deploying behind HTTPS, add a custom MCP connection in ChatGPT's Apps & Connectors settings using:

- Server URL: `https://YOUR-HOST/mcp`
- Authentication: Bearer token
- Secret: the value of `MCP_BEARER_TOKEN`

Do not put either token in source control, browser code, screenshots, or support messages.

## Security notes

- The bearer token is compared in constant time and is never logged.
- Requests are rate-limited; host validation is enabled with an explicit hostname allowlist.
- The OpenChat chatbot token stays server-side and only authorizes the single configured chatbot.
- `send_chat_message` is a write/action tool, not read-only.
- Put the service behind HTTPS. Do not expose it directly over plain HTTP.
- The legacy OpenChat application has public dashboard and chatbot-management routes. This bridge therefore does not expose global chatbot listings, history search, rename, or delete. Those capabilities require first adding authenticated user ownership to the legacy app.
- The bridge keeps its cookie in process memory. A restart creates a new chat session. Horizontal deployments need shared session storage before they can safely share one conversation.

## Known limitations

The current legacy OpenChat chat endpoint accepts a history array but the bridge starts each request with an empty array. Persistent database history is recorded through the session cookie, but prior messages are not yet replayed into the model context. Conversation retrieval and multi-chatbot access are intentionally deferred until the core app has per-user ownership and access control.
