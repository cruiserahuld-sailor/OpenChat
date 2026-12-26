# Sailor One — Firebase AI Logic and App Check

This document is the operational checklist for the Android debug APK and future signed release.

## Why the AI request is rejected

Firebase AI Logic verifies app/device attestation through App Check before forwarding requests to Gemini. Firebase automatically enforced App Check for Firebase AI Logic across projects on 2 November 2026. A request without a valid App Check token is rejected even if the Gemini Developer API is otherwise enabled.

## Code paths

- Debug variant: android-app/app/src/debug/java/com/zeus/openchat/AppCheckInstaller.java uses DebugAppCheckProviderFactory.
- Release variant: android-app/app/src/release/java/com/zeus/openchat/AppCheckInstaller.java uses PlayIntegrityAppCheckProviderFactory.
- The debug provider dependency is debug-only; it is not included in release builds.
- Provider installation runs in SailorOneApp immediately after Firebase initialization and before Firebase AI Logic is used.

## Fix a 403 on the debug APK

1. Confirm the Firebase Android app package is exactly com.zeus.openchat.
2. Confirm google-services.json came from that same Firebase project.
3. Install the current debug APK and launch it.
4. Retrieve the debug secret from Logcat using the DebugAppCheckProvider tag. Do not publish the secret.
5. Firebase Console > Security > App Check > Apps > com.zeus.openchat > Manage debug tokens: register the secret.
6. Restart the app and retry.
7. Firebase Console > Security > App Check > APIs: Firebase AI Logic baseline protection should be Enforced. Do not disable enforcement.
8. Firebase Console > AI Services > AI Logic: choose Gemini Developer API and finish setup. Verify both generativelanguage.googleapis.com and firebasevertexai.googleapis.com are enabled.

Keep replay protection disabled for now: the client has not yet been migrated to limited-use App Check tokens. Enabling replay protection prematurely can reject otherwise valid requests.

## Production release

A signed release must register its signing certificate SHA-256 fingerprint with Firebase App Check and use Play Integrity. The Play Integrity API must be linked to the same Google Cloud project if distributing through Google Play. For sideload-only distribution, configure the provider's advanced settings for out-of-Play distribution so the service does not require Play-only recognition/licensing verdicts.

## Build verification

CI must run:
- testDebugUnitTest
- assembleDebug (uses the debug provider)
- assembleRelease (compiles the Play Integrity provider path)

A successful CI build proves the source compiles; it does not prove that Firebase console configuration or the on-device attestation token is valid. Device verification remains a separate acceptance gate.
