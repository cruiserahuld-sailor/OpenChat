# Sailor One security and integration review

Date: 2026-12-25
Branch reviewed: feat/secure-chatgpt-mcp
Scope: static review of the current PR files; this is not a penetration test or a deployment verification.

## Findings

### High — mobile data APIs previously lacked Firebase owner authentication (route-level remediation committed; data partition remains single-owner)

Initial evidence:
- The original data endpoints were protected by `sailor.execution`, a server-to-server bearer-token middleware, while Firebase authentication protected only the mobile session handshake.
- Controllers use the fixed `owner_key = primary` partition for the personal workspace.

Remediation committed on 25 Dec 2026:
- Added a separate `/api/sailor/v1/mobile/*` route group protected by `sailor.firebase.owner` and rate limiting.
- Exposed mobile jobs, actions, memory, applications and AI routes only inside that Firebase-authenticated group.
- Kept the original `/api/sailor/v1/*` execution-token routes server-to-server.
- Added feature-test assertions that unauthenticated requests to mobile jobs, memory, applications, provider-state, AI response and write routes return 401.

Remaining boundary:
- This is intentionally a single-owner personal app. Firebase middleware checks the token subject against one configured `SAILOR_ONE_OWNER_FIREBASE_UID`, and workspace controllers use the fixed `primary` partition. Do not allow multiple Firebase UIDs or present this as a multi-user service without adding `owner_uid` scoping and cross-owner tests to every data table.
- Route tests passed in GitHub Actions on commit `0f11c14ad85032f712fb33894d7b225fa60aa02a`: 27 tests, 97 assertions. The test suite includes a valid RSA-signed test token for the allowlisted UID and rejects a different UID. This is a test-key happy path, not proof that the live Firebase project is configured. Do not mark the security gate passed until the configured Firebase project token flow and physical Android sign-in are verified.

### High — Android chat is not using the server-side provider router

Evidence:
- `android-app/app/src/main/java/com/zeus/openchat/ChatActivity.java` initializes Firebase AI Logic directly with Gemini and calls `generateContent`.
- `backend-server/app/Services/Sailor/FreeAiRouter.php` contains the server-side provider selection and fallback logic, but the Android chat code does not call the backend AI endpoint.

Impact:
- Provider failover and server-managed provider secrets are not active in the Android chat path.
- The Android chat transcript is locally stored; it is not yet using the backend's persistent Sailor One memory pipeline.

Required remediation:
1. Use the new Firebase-authenticated single-owner mobile API; verify its CI tests and live Firebase token flow first.
2. Replace direct Android Gemini calls with an authenticated backend request.
3. Keep provider credentials server-side; do not add API keys to Android resources.
4. Add tests for primary-provider failure, fallback selection, quota cooldown, empty provider configuration and persistent memory continuity.

### Medium — Firebase and cloud security configuration are not proven deployed

Evidence:
- The repository contains restrictive Firestore rules and Firebase owner-authentication code.
- The repository documentation describes Firebase Console setup as a separate step.

Impact:
- Source files alone do not prove that Authentication, Firestore rules, App Check or owner UID configuration are enabled in the live Firebase project.

Required remediation:
- Verify each setting in Firebase Console and test sign-in, owner rejection, Firestore read/write denial and backup/restore on the physical device. Do not enable paid billing.

### Medium — Android product documentation conflicts

Evidence:
- Root `README.md` describes the Android client as a wrapper around a private HTTPS OpenChat deployment.
- `android-app/README.md` describes a local-first offline app with no server, account, API key or network permission.
- The current `ChatActivity` source contains Firebase AI Logic network calls.

Impact:
- The install/build instructions and actual app architecture are ambiguous. A successful APK build alone does not prove the expected product works.

Required remediation:
- Reconcile the documentation against the actual manifest, activities, network permissions and build variants. State clearly which features work offline and which require Firebase/backend configuration.

### Review note — legacy public chat endpoints

The API routes `chat/search`, `chat/init` and `chat/send` are not in the new Sailor execution-token group. The existing public, token-addressed web chat routes also remain public by design. This review has not yet established whether all controller-level chatbot-token checks and rate limits are sufficient. Keep these routes in the original OpenChat regression/security test scope; do not label them vulnerable without controller-level evidence.

## Positive controls observed

- Firebase owner middleware fails closed when project ID, allowlisted owner UID or bearer token is missing.
- Firebase JWT verification checks RS256 signature, key ID, issuer, audience, subject, issue time, expiry and auth time.
- Firestore rules deny all unspecified documents and constrain the private snapshot schema.
- Dashboard routes are grouped behind Basic authentication; destructive chatbot deletion uses POST.
- The provider router ignores providers unless explicitly enabled and marked free-confirmed.

## Gate before connecting app data to backend

Do not mark the mobile/backend integration complete until:
- Every mobile data endpoint is behind the allowlisted Firebase owner middleware; the legacy execution routes remain server-to-server only.
- The single-owner partition assumption is documented and enforced; any multi-user expansion requires UID-scoped tables and cross-owner tests.
- Android does not contain server/provider secrets.
- Provider routing and persistent memory tests pass.
- Physical-device sign-in, backup and restore tests pass.
- Existing OpenChat dashboard, onboarding, data sources, analytics, integrations and chat-history regressions pass.

## Status

Static review completed; Firebase-authenticated mobile route surface committed; backend CI passed (27 tests, 97 assertions). Live Firebase configuration, physical-device sign-in, Android/backend integration, and full original OpenChat regression/dynamic security testing remain open. No merge, deployment, paid service activation, external message or job application submission was performed.


### Newly verified — browser widget and MCP use separate chat transports (browser history is not yet durable)

Static source inspection on 2026-12-25:
- `backend-server/resources/views/chat.blade.php` loads `/chat.js?v6` and calls `initializeChatWidget({ token, isFullScreen: true })`.
- The compiled `backend-server/public/chat.js` configures Axios with the absolute base URL `http://localhost:8000/api`, sends the bot token as `X-Bot-Token`, loads `GET /chat/init`, and sends browser messages to `POST /chat/send`.
- The widget's in-memory React message state uses objects shaped like `{ from: "user", type: "text" | "button" | "email" | "emoji", content: string }`; bot responses are rendered from `{ type: "text", response: { text } }`. The send path passes the current message object but does not include a `history` array. Its message state is therefore not restored after a page/widget reload by this code path.
- `ChatbotController::getChatView()` queues a per-chatbot cookie named `chatbot_{UUID}` with a 20-character random value and a one-year lifetime when absent.
- The browser widget API path is the Laravel `api` middleware group, which does not include the `web` group's `EncryptCookies` middleware. The current `MessageController::sendChat()` neither reads that cookie nor writes `ChatHistory` rows. The cookie's actual delivery on an embedded cross-origin widget is not proven: Axios is configured with an absolute origin and does not set `withCredentials` in the inspected bundle.
- The MCP bridge uses a different endpoint, `POST /chat/{token}/send-message`, in the `web` routes, and supplies a stable 64-character `X-OpenChat-Session` header. The controller restores and writes history scoped by both chatbot ID and session ID. Passing MCP history tests must not be represented as browser-widget history persistence.

Impact:
- Durable history is implemented and CI-tested for the MCP bridge endpoint, but the original browser widget still has an independent non-persistent chat path. A page reload can lose the widget's displayed transcript, and browser messages are not currently recorded in `chat_histories` by `MessageController::sendChat()`.
- Do not change the widget's history/session behavior until a browser-level test confirms the intended deployment topology, cookie delivery and encryption behavior. Do not assume cross-origin cookies are sent.

Next safe implementation step:
1. Add controller-level tests for the existing browser API's request/response contract and a proposed session transport.
2. Choose an explicit browser session transport: preferably a server-issued opaque session ID returned by `chat/init` and sent in a dedicated header, or a carefully configured/decrypted cookie with verified same-site/credential behavior.
3. Persist normalized user/bot turns in `ChatHistory` under the exact chatbot/session pair, while preserving the widget's current rendering schema and never trusting client-supplied history as authoritative.
4. Add an integration/browser test for initial cookie or session issuance, send, page reload and restoration before changing production widget behavior.

This is a static code-path finding only; no live browser session or cross-origin cookie test has been run.


### Superseding update — browser session transport and history persistence (25 Dec 2026, verified at PR head 100902a1e39c9ef181fe26d5b967d8f27c54de77)

The earlier “browser history is not yet durable” static finding above described the pre-change implementation and is superseded by the current branch source:

- `ChatbotController::getChatView()` creates a cryptographically random 32-byte session value (64 lowercase hexadecimal characters) when the chatbot-specific cookie is absent or malformed, queues it as `chatbot_{chatbot UUID}` for one year, and passes the value to the Blade view.
- `chat.blade.php` injects that server-issued value as `sessionId` in `initializeChatWidget()`.
- Static inspection of the current compiled `public/chat.js` confirms the widget creates a same-origin `/api` client and sets both `X-Bot-Token` and `X-OpenChat-Session` from the initialization options. Its message requests use `POST /chat/send`.
- `MessageController::sendChat()` validates the session header format, retrieves up to 40 prior turns from `chat_histories` using the exact chatbot ID + session ID pair, does not use client-supplied history as authoritative context, and persists the user and bot turns after a successful LLM response.
- `ChatbotController::sendMessage()` uses a valid MCP session header first and otherwise falls back to the chatbot-specific cookie; it also restores and persists history within the exact chatbot/session pair.
- `ChatbotControllerConversationHistoryTest` now includes a browser API regression test proving header-scoped restore, rejection of forged client history as context, and persistence of the new turns. The MCP restore test separately proves chatbot/session isolation.

What is verified: source-level wiring plus controller-level regression tests; the four PR workflow runs on this head all report success.

What remains unverified: no live browser, embedded cross-origin iframe, deployed HTTPS, or physical-device test has exercised cookie issuance, page reload, header transport, and restored widget rendering end-to-end. The current test file also does not directly assert the HTTP response's cookie attributes or a browser reload. Therefore browser persistence is implemented and controller-tested, but its real-browser acceptance gate remains open. The earlier statement that the widget still uses a hard-coded API origin and has no session header is no longer current.
