# Sailor One security and integration review

Date: 2026-12-25
Branch reviewed: feat/secure-chatgpt-mcp
Scope: static review of the current PR files; this is not a penetration test or a deployment verification.

## Findings

### High — the Firebase owner identity boundary does not protect the current Sailor data APIs

Evidence:
- `backend-server/routes/api.php` places jobs, actions, memory, applications and AI endpoints under `sailor.execution`, a shared server-to-server bearer-token middleware.
- The Firebase owner middleware is currently applied only to `/sailor/v1/mobile/session`.
- `SailorAiController` reads memory rows using the fixed `owner_key = primary` and reads recruitment applications without a per-UID predicate.

Impact:
- The mobile Firebase handshake proves identity but does not yet authorize access to the data APIs.
- Do not connect the Android client to these endpoints or expose the execution token to the APK until the data APIs enforce verified UID ownership and database queries are scoped to that UID.

Required remediation:
1. Add owner-authenticated mobile API routes (or apply the Firebase owner middleware to the existing data routes).
2. Derive owner identity only from the verified middleware request attribute; never accept an owner UID from request JSON.
3. Add owner UID columns/indexes and scope every read, update, archive, history, application, provider-state and usage query by the authenticated owner.
4. Keep the execution-token routes strictly server-to-server and keep the token out of Android resources, assets and logs.
5. Add cross-owner denial tests for every data family before integration.

### High — Android chat is not using the server-side provider router

Evidence:
- `android-app/app/src/main/java/com/zeus/openchat/ChatActivity.java` initializes Firebase AI Logic directly with Gemini and calls `generateContent`.
- `backend-server/app/Services/Sailor/FreeAiRouter.php` contains the server-side provider selection and fallback logic, but the Android chat code does not call the backend AI endpoint.

Impact:
- Provider failover and server-managed provider secrets are not active in the Android chat path.
- The Android chat transcript is locally stored; it is not yet using the backend's persistent Sailor One memory pipeline.

Required remediation:
1. Complete the UID-scoped API boundary first.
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
- Every data endpoint is UID-authenticated and owner-scoped.
- Cross-owner tests pass.
- Android does not contain server/provider secrets.
- Provider routing and persistent memory tests pass.
- Physical-device sign-in, backup and restore tests pass.
- Existing OpenChat dashboard, onboarding, data sources, analytics, integrations and chat-history regressions pass.

## Status

Static review started; remediation and dynamic testing remain open. No merge, deployment, paid service activation, external message or job application submission was performed.
