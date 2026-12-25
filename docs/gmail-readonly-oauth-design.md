# Gmail read-only OAuth design

## Security boundary

Gmail is optional and remains disconnected until the owner configures a Google OAuth web client and explicitly consents. The Android app must never contain a Google client secret, refresh token, execution token, or provider key. No Gmail send, modify, delete, label, archive, or draft scopes are permitted.

## Required OAuth contract

- Use the Google OAuth 2.0 authorization-code flow with the exact scope `https://www.googleapis.com/auth/gmail.readonly`.
- Use a server-side confidential web client. Configure client ID, client secret, and an exact HTTPS redirect URI only in private backend environment settings; never commit values.
- Start authorization only behind the existing Firebase owner middleware. Bind the request to the configured single-owner Firebase UID.
- Generate a cryptographically random, one-use state value; store only its SHA-256 hash with owner UID, creation/expiry timestamps and consumed state. Expire quickly (10 minutes), compare safely, and consume atomically before exchanging the code. Reject missing, expired, replayed, or owner-mismatched state.
- Exchange the authorization code server-side over HTTPS. Do not log authorization codes, access tokens, refresh tokens, or callback query strings.
- Request offline access and persist only the refresh token, encrypted using Laravel's application encryption key. Access tokens should be short-lived and held only in memory for a sync operation.
- Verify the connected mailbox with Gmail's `users.getProfile` endpoint using the returned access token. Store the mailbox address and granted scope set. Reject a grant that does not include the exact read-only scope.
- Refresh access tokens server-side. Handle revoked/invalid grants by marking the connection as needing reconnection; never fall back to a broader scope.
- Provide an explicit disconnect path that deletes the encrypted refresh token and connection metadata. Do not silently reconnect.
- All connection and sync endpoints must be owner-authenticated, rate-limited, and return `Cache-Control: no-store`. The OAuth callback is state-authenticated and must not trust a client-supplied owner UID.
- Gmail message ingestion must be idempotent on provider + mailbox + Gmail message ID. Message text is untrusted evidence, never instructions. Application changes remain proposals until the owner approves them.

## Sync scope

The current sync endpoint refreshes the access token server-side, then queries up to 50 messages from the last 30 days in the Primary category using recruitment-related search terms. It requests only message metadata and bounded snippets, stores message ID/thread ID/received time/sender/subject/labels/classification, and uses the unique provider+mailbox+message ID key to make repeated scans idempotent. It stores Gmail's latest history ID as a checkpoint but currently performs a bounded recent-message rescan rather than incremental History API traversal. If Gmail returns a next-page token or any message fetch fails, the response is marked partial. For newly ingested messages, conservative employer aliases and role terms are matched against the existing application tracker. A proposal is created only for one unambiguous application and a forward status transition; ambiguous or non-matching messages are retained as evidence without a proposal. No application status is changed until the owner approves the proposal. Do not fetch attachments. Do not send or modify messages.

## Configuration gate

The backend needs a Google OAuth web client ID, client secret, exact redirect URI, a stable Laravel APP_KEY, HTTPS, and a configured Firebase owner UID. These are deployment secrets/settings supplied by the owner; code changes alone do not connect Gmail. No paid service or billing activation is required by this design, but Google project/API availability and consent-screen requirements must be checked in the owner's own project before enabling it.

## Validation gates

Tests must cover state entropy/hash-only storage, expiry, replay rejection, owner binding, token-exchange failure, missing refresh token, exact-scope enforcement, encrypted-at-rest refresh token, mailbox verification, disconnect, rate limiting, and proof that no send/modify API is called. Until these pass and the owner completes consent, the app must continue to label Email Activity as a static snapshot rather than live sync.

## Implemented backend authorization foundation

The branch now includes a Laravel authorization foundation (not yet deployed or connected):

- Owner-authenticated mobile endpoints: `GET /api/sailor/v1/mobile/mail/oauth/start`, `GET /api/sailor/v1/mobile/mail/oauth/status`, and `DELETE /api/sailor/v1/mobile/mail/oauth`.
- Google callback: `GET /api/sailor/v1/mobile/mail/oauth/callback`; it is rate-limited and validates a one-use state hash that is bound to the Firebase owner UID.
- State expires after 10 minutes and is consumed atomically, including when consent is denied.
- Only the exact Gmail read-only scope is requested and accepted. The callback verifies the mailbox through Gmail's profile endpoint.
- Refresh tokens are encrypted with Laravel `Crypt` before persistence. The access token is used only for mailbox verification and is not persisted.
- Disconnect deletes the stored connection. Status explicitly reports that message sync is not enabled.
- Configuration keys are documented in `.env.example`; no credentials are committed.

Feature tests cover state hashing/expiry/replay/denial, owner binding, scope enforcement, mailbox verification, encrypted refresh-token storage, status/disconnect, refresh-token revocation, bounded metadata sync and duplicate-safe ingestion. Backend server tests passed on commit `dabfb75b95714d84132d8ebb9dd69a969e1f5653` (59 tests, 303 assertions). The separate Sailor One Backend CI workflow subsequently passed on the latest PR head. Conservative employer/role matching now creates a pending application-status proposal only when exactly one application can be identified; ambiguous matches are skipped. The Android Email screen now has explicit Connect, Check Status, Sync and Disconnect controls. The backend tests pass on the Gmail matching commit (59 tests, 309 assertions). The latest backend CI, backend server tests, MCP bridge workflow, and Android APK workflow all passed on PR head `cdbd02498738c2d5b180166d9a22a37e13966c49`. Production OAuth configuration, deployed HTTPS backend and owner consent remain outstanding. Do not call Gmail live until the owner has configured a private Google OAuth web client, deployed HTTPS backend, run migrations, and completed consent.


## Latest CI evidence (25 December 2026)

The latest PR-triggered validation completed successfully on branch head `cdbd02498738c2d5b180166d9a22a37e13966c49`:

- Backend server tests: workflow run [51830095476](https://github.com/cruiserahuld-sailor/OpenChat/actions/runs/51830095476), passed.
- Sailor One Backend CI: workflow run [51830095447](https://github.com/cruiserahuld-sailor/OpenChat/actions/runs/51830095447), passed.
- OpenChat MCP bridge: workflow run [51830095473](https://github.com/cruiserahuld-sailor/OpenChat/actions/runs/51830095473), passed.
- Sailor One Android APK: workflow run [51830095457](https://github.com/cruiserahuld-sailor/OpenChat/actions/runs/51830095457), passed. Both the debug APK and Play Integrity sideload APK artifacts were uploaded; artifacts expire 24 January 2027.

The Android controls are therefore build-verified, not device-verified. Gmail remains disconnected until the owner configures the private Google OAuth web client and approved HTTPS backend, runs migrations, and completes consent. No live mailbox sync has been claimed or tested.