# Sailor One Firebase Authentication and Cloud Backup

## Purpose

This is the first step toward secure Android-to-backend communication. The Android APK must never contain SAILOR_ONE_EXECUTION_TOKEN or any reusable server credential.

## Implemented authentication boundary

- AuthenticateFirebaseOwner validates Firebase ID-token structure and RS256 signatures using Google's Secure Token public certificates.
- It checks the Firebase project audience and issuer, token subject, issued-at time, expiry, and authentication time.
- It accepts only the one Firebase UID configured in SAILOR_ONE_OWNER_FIREBASE_UID.
- The owner UID is not hardcoded. If the Firebase project ID or owner UID is missing, the middleware fails closed.
- Certificate retrieval uses HTTPS and caches successful certificate responses for 50 minutes. Failed certificate retrievals are not cached.
- GET /api/sailor/v1/mobile/session is a minimal identity handshake. It returns no recruitment, memory, or private profile data.
- Existing server-to-server/MCP routes remain protected by the private execution token.
- Android has a user-triggered Connect Secure Account action. It uses Firebase Anonymous Authentication and obtains a short-lived ID token when the provider is enabled.

## Implemented opt-in cloud backup

- The app can upload the local opportunity pipeline to users/{uid}/private/snapshot after a separate confirmation.
- The app can retrieve that snapshot and restore it to the phone after showing the record count and requiring a second, destructive-action confirmation.
- Restore validates the snapshot version and basic required fields, then replaces the local opportunity table in one SQLite transaction. If the transaction fails, SQLite rolls back.
- The cloud payload includes employer, role, department, cruise line, location, source URL, application URL, stage, notes, local record ID and creation timestamp.
- Chat transcripts are not included.
- Upload is limited to 700 KiB to stay below Firestore's single-document size ceiling.
- The app keeps local records unchanged when upload or download fails.
- The current Firestore rules allow only the authenticated matching UID to read, delete, create or update users/{uid}/private/snapshot. They validate the snapshot schema, payload size, record count and server timestamp, and deny every other path.

## Important account recovery limitation

Anonymous Firebase accounts are tied to the app's local authentication state. Clearing app data or uninstalling the app may make that anonymous UID unrecoverable. Do not rely on this as the only backup. Export and keep a private local JSON backup. A durable sign-in/linking option is a future task and must be implemented before treating cloud backup as a reliable device-migration mechanism.

## Owner setup

1. In Firebase Console, open the sailor-one project.
2. In Authentication, enable Anonymous sign-in if you want to use the in-app Connect Secure Account action.
3. Ensure Cloud Firestore is enabled on the existing no-cost Spark plan.
4. Review and deploy firebase/firestore.rules. Never replace the user-UID ownership condition with public read/write access.
5. In the app, open Safety, choose Connect Secure Account, and complete the in-app action.
6. Use Back Up to My Private Cloud only after reviewing the data-sharing confirmation. Keep a separate local JSON export.
7. Do not enable billing or upgrade plans to make this feature work.

## Backend limitation

The mobile identity handshake is not yet connected to recruitment, memory, or AI endpoints. Those records currently use a single-owner primary key and must first be migrated to strict owner-UID scoping. Do not expose those endpoints to Android or replace their server-only middleware until that migration and its authorization tests are complete.

The Laravel backend is not deployed. No production endpoint is configured. No Firebase Console setting or rules deployment has been performed by this code change.
