# OpenChat MCP bridge

A separate, authenticated Streamable HTTP MCP service for connecting one configured OpenChat chatbot to an MCP client such as ChatGPT. It does not replace or modify the existing OpenChat dashboard and customer-facing chat UI.

## Current scope

- `get_chatbot_info`: read-only lookup of the configured chatbot name.
- `send_chat_message`: sends a message to that chatbot and returns its reply and source references.
- The service is deliberately limited to one chatbot token. It does not list all chatbots or offer destructive management operations.
- The bridge derives a stable, opaque session key from the configured bot token and MCP bearer secret. Laravel uses that key to scope persisted history to this chatbot and bridge session.
- Conversation history is restored by Laravel from the existing `chat_histories` table when the bridge sends an empty context. The bridge itself does not retain a transcript in process memory.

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
- This bridge is a single-owner/single-operator integration, not a multi-tenant service. All requests using the same bearer secret access the same configured chatbot and share one database-backed conversation. Do not distribute the bearer secret to separate users or customers.
- The stable session key is derived from the bot token and bearer secret. Rotating either value starts a different conversation identity; keep both secrets protected.
- Laravel restores only records matching both the configured chatbot ID and exact session ID, with a maximum of 40 recent history entries. Browser-widget requests continue to use their existing chatbot cookie session.
- The database-backed history survives bridge process restarts. It does not provide per-customer or multi-operator isolation; that requires authenticated user/session identity and authorization before broader deployment.
- Global chatbot listing, history search, rename, and delete are not exposed through MCP. Those capabilities require authenticated per-user ownership and authorization in the legacy app.

## Known limitations

The bridge sends an empty client history and relies on Laravel to restore up to 40 recent `Human:` / `Assistant:` entries from the existing database, scoped by chatbot and stable bridge session ID. This survives bridge restarts for the configured single operator. Multi-operator isolation, per-customer histories, and multi-chatbot access remain deferred until the core app has per-user ownership and access control.
