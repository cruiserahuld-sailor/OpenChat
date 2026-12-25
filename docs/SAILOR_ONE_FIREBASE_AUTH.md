# Sailor One Firebase Authentication Boundary

## Purpose

This is the first step toward secure Android-to-backend communication. The Android APK must never contain SAILOR_ONE_EXECUTION_TOKEN or any reusable server credential.

## What is implemented

- AuthenticateFirebaseOwner validates Firebase ID-token structure and RS256 signatures using Google's Secure Token public certificates.
- It checks the Firebase project audience and issuer, token subject, issued-at time, expiry, and authentication time.
- It accepts only the one Firebase UID configured in SAILOR_ONE_OWNER_FIREBASE_UID.
- The owner UID is not hardcoded. If the Firebase project ID or owner UID is missing, the middleware fails closed.
- Certificate retrieval uses HTTPS and caches successful certificate responses for 50 minutes. Failed certificate retrievals are not cached.
- GET /api/sailor/v1/mobile/session is a minimal identity handshake. It returns no recruitment, memory, or private profile data.
- Existing server-to-server/MCP routes remain protected by the private execution token.

## Required owner setup before mobile sign-in can work

1. In Firebase Console, open the sailor-one project.
2. Open Authentication and enable the selected sign-in provider. Anonymous sign-in is the intended low-friction first option, but must be explicitly enabled by the owner.
3. The Android app must then sign in and obtain a short-lived Firebase ID token. That client implementation is a separate next step.
4. Obtain the resulting Firebase UID and set it as SAILOR_ONE_OWNER_FIREBASE_UID in the backend's private environment configuration.
5. Keep FIREBASE_PROJECT_ID=sailor-one in that backend environment.

Do not put the owner UID, server execution token, or any backend secret into source code, a public issue, or the APK. The UID is an account identifier and should be configured only in the private backend environment.

## Deliberate limitation

The mobile identity handshake is not yet connected to the recruitment, memory, or AI endpoints. Those records currently use a single-owner primary key and must first be migrated to strict owner-UID scoping. Do not expose those endpoints to the Android app or replace their server-only middleware until that migration and its authorization tests are complete.

No production deployment or Firebase Console setting change has been performed.
