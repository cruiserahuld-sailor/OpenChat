# Sailor One Firebase setup (no-card route)

Sailor One uses Firebase Spark and Firebase AI Logic with the Gemini Developer API. Do not link a Cloud Billing account or upgrade to Blaze.

## Create the project

1. Open https://console.firebase.google.com/ on your phone and create a Firebase project named Sailor One.
2. Choose the no-cost Spark plan. Skip Google Analytics.
3. Register an Android app with package name `com.zeus.openchat`.
4. Download `google-services.json` and place it at `android-app/app/google-services.json`. Do not send this file publicly; it contains project identifiers and a Firebase API key, which must be restricted to Firebase APIs.
5. In Build > Authentication > Sign-in method, enable Email/Password. Do not enable phone/SMS sign-in.
6. In Build > Firestore Database, create the database in production/locked mode. Publish the rules from `firebase/firestore.rules`.
7. In AI Services > AI Logic, choose Get started and select **Gemini Developer API**. Do not choose Agent Platform / Vertex AI because that route requires billing.
8. Keep the project on Spark. Do not attach a Cloud Billing account. Firebase AI Logic's Gemini Developer API free tier is available without a payment method, subject to model availability and quotas.
9. Rebuild the Android app after adding the configuration file.

## App Check

AI Logic setup enables App Check protection. The debug APK uses the Firebase App Check debug provider. After first launch, retrieve the debug token from Android log output and register it under Security > App Check > Apps > Manage debug tokens. Never ship a debug token in a release build. Before production distribution, use Play Integrity.

## Data and privacy

- Firestore rules scope records to the authenticated user's UID.
- Do not store passport numbers, CDC numbers, identity scans, OTPs or bank details.
- Do not paste confidential recruiter messages or personal documents into Gemini.
- Gemini Developer API unpaid-service terms may allow submitted prompts and responses to be used to improve Google's products. Use only limited job-search context.
- Spark quotas are finite. If a quota is exceeded, a product may pause until the next usage period; do not upgrade to paid billing.

## Current implementation status

- Firebase SDK foundations and AI Logic chat client are in the Android branch.
- A Firebase project and its owner-supplied `google-services.json` are required before runtime connection.
- Firestore account sign-in and tracker synchronisation still need to be wired and tested.
