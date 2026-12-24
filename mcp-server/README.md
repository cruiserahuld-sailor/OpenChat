# OpenChat MCP bridge

A separate, authenticated Streamable HTTP MCP service for connecting one configured OpenChat chatbot to an MCP client such as ChatGPT. It does not replace or modify the existing OpenChat dashboard and customer-facing chat UI.

## Current scope

- `get_chatbot_info`: read-only lookup of the configured chatbot name.
- `send_chat_message`: sends a message to that chatbot and returns its reply and source references.
- The service is deliberately limited to one chatbot token. It does not list all chatbots or offer destructive management operations.
- The bridge creates and reuses a browser-style chat cookie so OpenChat's existing chat endpoint can associate messages with a server-side chat session.
- Recent conversation turns are replayed to the LLM as context; the bridge retains at most 40 history entries in process memory.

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
- The legacy dashboard and chatbot-management routes are protected by HTTP Basic authentication. Configure `OPENCHAT_DASHBOARD_USER` and a strong `OPENCHAT_DASHBOARD_PASSWORD`; the public, token-addressed customer chat widget remains separate.
- This bridge is a single-owner/single-operator integration, not a multi-tenant service. All requests using the same bearer secret access the same configured chatbot and share the bridge's in-memory browser chat session. Do not distribute the bearer secret to separate users or customers.
- The bridge keeps its cookie and recent LLM context in process memory. A restart creates a new chat session and clears the in-memory context; the existing OpenChat database still records chat messages, but this bridge does not yet restore context from that database. Horizontal deployments need shared session storage before they can safely share one conversation.
- Global chatbot listing, history search, rename, and delete are not exposed through MCP. Those capabilities require authenticated per-user ownership and authorization in the legacy app.

## Known limitations

The bridge now sends up to 40 recent `Human:` / `Assistant:` history entries on each message so follow-up questions retain context during a running process. This history is held in memory and is shared by the one configured operator; it is not yet restored from the OpenChat database after a restart. Durable per-user conversation retrieval and multi-chatbot access remain deferred until the core app has per-user ownership and access control.
