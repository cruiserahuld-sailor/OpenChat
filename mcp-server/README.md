# Sailor One MCP service

An authenticated Streamable HTTP MCP service for Sailor One's private, single-owner workspace. It preserves the original OpenChat chatbot and adds a separately configured execution API connection.

## Current tools

OpenChat:
- `get_chatbot_info`: read-only lookup of the configured chatbot name.
- `send_chat_message`: sends a message to that chatbot and returns its reply and source references.

Sailor One execution tools (enabled only when both execution environment variables are configured):
- `list_cruise_job_leads`: read the private recruitment tracker.
- `save_cruise_job_lead`: save or update a sourced job listing.
- `request_application_pack`: create a pending approval request using candidate facts supplied by the owner.
- `list_pending_sailor_actions`: inspect actions awaiting approval.
- `approve_sailor_action`: execute the specifically identified action only after the owner explicitly approves it.
- `reject_sailor_action`: reject a pending action at the owner's request.

The first registered executor only prepares a cover-letter draft from the facts supplied in the request. It does not send email, submit an application, create accounts, spend money, or claim that an application was submitted. Job sources and application URLs must be HTTPS.

## Backend configuration

The Laravel backend stores job leads and action requests in its database. Apply the new migration during a future, explicitly approved deployment:

```sh
cd backend-server
php artisan migrate
```

Set a unique random `SAILOR_ONE_EXECUTION_TOKEN` (at least 32 characters) in the backend environment. Set the same value as `SAILOR_EXECUTION_TOKEN` in the MCP service environment, and set `SAILOR_EXECUTION_BASE_URL` to the private Laravel HTTPS base URL. Do not reuse the MCP inbound bearer token for this backend credential.

Execution tools remain disabled if these optional values are absent. Never commit real tokens.

## Requirements

- Node.js 20 or later.
- A running OpenChat/Laravel instance with a valid chatbot token.
- A reachable HTTPS hostname and reverse proxy for remote use.
- A configured database for the Laravel job tracker.
- Separate strong secrets for inbound MCP authentication and backend execution API authentication.

## Local setup

1. Copy `.env.example` to `.env`.
2. Set `OPENCHAT_BASE_URL`, `OPENCHAT_BOT_TOKEN`, `MCP_BEARER_TOKEN`, and `MCP_ALLOWED_HOSTS`.
3. Configure the optional Sailor One execution variables only when the backend API and migration are available.
4. Install and verify:

```sh
npm install
npm test
npm run build
npm start
```

The MCP endpoint is `/mcp`; the health endpoint is `/healthz`.

## Approval policy

- Reading the tracker and saving sourced leads are non-destructive workspace operations.
- Creating an application pack creates a pending request only.
- The owner must explicitly approve the identified action before the draft is generated.
- The executor is allowlisted by action type; it does not execute arbitrary shell commands, arbitrary URLs, or model-generated code.
- A completed application pack is still a draft. Sending, submitting, deleting, purchasing, or making commitments are not implemented and must never be inferred from draft generation.
- Every action request records its status, input, approval timestamp, execution timestamp, and result in the backend database.

## Security notes

- MCP bearer authentication uses constant-time token comparison.
- Requests are rate-limited and the MCP host allowlist is explicit.
- The OpenChat chatbot token and execution API token remain server-side.
- Put remote services behind HTTPS. Do not expose local development ports directly to the public internet.
- The legacy dashboard remains protected by HTTP Basic authentication. Configure `OPENCHAT_DASHBOARD_USER` and `OPENCHAT_DASHBOARD_PASSWORD`.
- This is a single-owner integration. Do not share its secrets with other people or users.
- Do not place secrets in source control, screenshots, browser code, or support messages.

## Current limitations

The execution engine is a first safe slice, not a fully autonomous agent. It has a persistent cruise-job tracker and one approval-gated draft-generation action. It does not yet connect Gmail, Google Calendar, cruise-line portals, or an external browser automation provider from the standalone app. Those require separately authorized OAuth/API credentials and integration adapters. The ChatGPT-connected tools are not automatically inherited by the Android app.

No hosting, deployment, paid service, account connection, or secret provisioning is performed by this repository change.
