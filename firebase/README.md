# Sailor One Firebase setup (no-card route)

Sailor One uses Firebase Spark and Firebase AI Logic with the Gemini Developer API. Do not link a Cloud Billing account or upgrade to Blaze.

## Create the project

1. Open https://console.firebase.google.com/ and create a Firebase project named Sailor One.
2. Keep the project on the no-cost Spark plan. Skip Google Analytics.
3. Register an Android app with package name com.zeus.openchat.
4. Download google-services.json and place it at android-app/app/google-services.json. Do not publish this file in messages or support requests; restrict its API key to the required Firebase APIs and Android app identity.
5. In Build > Authentication > Sign-in method, enable Anonymous sign-in. The current Android account bootstrap calls signInAnonymously(); enabling only Email/Password will not work for that flow. Anonymous identity is tied to this app installation and needs a separate account-linking/recovery feature before reinstall/device migration.
6. In Build > Firestore Database, create the database in production/locked mode. Publish the rules from firebase/firestore.rules.
7. In AI Services > AI Logic, choose Get started and select Gemini Developer API. Do not choose Agent Platform / Vertex AI because that route requires billing.
8. Complete the guided setup. Both generativelanguage.googleapis.com (Gemini Developer API) and firebasevertexai.googleapis.com (Firebase AI Logic API) must be enabled. The Firebase AI Logic guided flow enables these and configures the API-key allowlist.
9. Keep the project on Spark. Do not attach a Cloud Billing account. Use a model marked as not requiring billing; free-tier quotas are finite and can change.

## App Check — do not disable it

Firebase automatically enforced App Check for Firebase AI Logic on 2 November 2026. Sailor One uses separate provider implementations:
- Debug builds: Firebase App Check debug provider.
- Release builds: Play Integrity provider.

### Debug APK testing

1. Install the latest debug APK and launch Sailor One while connected to the internet.
2. Obtain the generated App Check debug secret from Android Logcat. Filter for DebugAppCheckProvider. The log line says: Enter this debug secret into the allow list in the Firebase Console for your project.
3. In Firebase Console, open Security > App Check > Apps. On the com.zeus.openchat app, open the overflow menu and choose Manage debug tokens. Register the debug secret.
4. Keep the token private. Do not paste it into chat, email, GitHub, screenshots, or source files.
5. Force-stop and relaunch Sailor One, then retry AI chat.

The debug token is specific to the installation. If app data is cleared or the installation changes and a new debug token is generated, register the new token too. Never put a debug token into a release build.

### Production attestation

Before a signed release is distributed, register the Android app in Security > App Check using the SHA-256 fingerprint of the release signing certificate, and configure Play Integrity. Link the app's Play Integrity API to the same Google Cloud project as the Firebase project when distributing through Google Play. For sideload-only distribution, configure App Check's advanced Play Integrity settings for distribution outside Google Play; do not require Play recognition or licensing labels that sideloaded installs cannot receive.

### Firebase AI Logic enforcement

In Security > App Check > APIs, keep Firebase AI Logic baseline protection Enforced. Leave replay protection disabled until the client is updated to request limited-use tokens. Do not switch off App Check to work around a 403.

If AI chat still returns 403 after the debug token is registered, verify:
- the APK uses package com.zeus.openchat and the google-services.json belongs to the same Firebase project where the token was registered;
- the Firebase AI Logic API and Gemini Developer API are both enabled;
- the Firebase AI Logic API is included in the API-key allowlist;
- the current installation's debug token—not a token from another device/build—is registered;
- no replay-protection mode is enabled before the app uses limited-use tokens.

## Data and privacy

- Firestore rules scope records to the authenticated user's UID.
- Do not store passport numbers, CDC numbers, identity scans, OTPs or bank details.
- Gemini free-tier terms can allow submitted prompts and responses to be used to improve Google's products. Use only limited job-search context.
- Spark quotas are finite. If a quota is exceeded, wait for quota reset; do not upgrade to paid billing.

## Current implementation status

- Firebase AI Logic is initialized in the Android app.
- Debug App Check uses the debug provider; release App Check uses Play Integrity.
- Android AI chat uses gemini-3.8-flash, a current stable model that does not require billing according to Firebase's supported-model guidance.
- A Firebase project and owner-supplied google-services.json are required for runtime connection.
- Firestore tracker sync, Gmail OAuth and scheduled recruitment scanning are not yet connected end-to-end. The backend URL is unset and no always-on backend is deployed, so the app must not report these automation features as live.
