# Sailor One for Android

This is the first Android client shell for the existing OpenChat application. It does not replace the Laravel application or MCP bridge.

## Current scope

- Native Android launcher and Sailor One-branded connection screen.
- Connects to a user-supplied private HTTPS OpenChat server.
- Loads the existing responsive OpenChat dashboard in a locked-down WebView.
- Uses the server's existing HTTP Basic dashboard authentication challenge.
- Stores dashboard credentials encrypted at rest with an AES-GCM key held by Android Keystore.
- Blocks cleartext HTTP, mixed content, file access, and navigation to a different origin.

## Requirements

The Android app is a client, not the server. A reachable HTTPS OpenChat deployment is required. The server must have:
- The original Laravel backend, LLM service, database and vector store running.
- `OPENCHAT_DASHBOARD_USER` and `OPENCHAT_DASHBOARD_PASSWORD` configured.
- A valid TLS certificate and a reachable HTTPS hostname.
- Any required model-provider credentials configured server-side.

Do not expose the Laravel development server or Docker ports directly to the public internet. Do not use the repository's example database credentials in production.

## Build

The GitHub Actions workflow builds a debug APK when Android app files change. Download the `sailor-one-android-debug-apk` artifact from the successful workflow run. Debug APKs are for private testing and are not Play Store releases.

## Install

Download the APK on Android, open it, allow installation from that source if Android prompts, then launch Sailor One and enter the private HTTPS server address. Sign in when the dashboard authentication prompt appears.

## Current limitations

- This is an initial WebView client, not yet a fully native Compose redesign.
- No server is bundled in the APK.
- The APK cannot work until a private HTTPS OpenChat server exists.
- Dashboard credentials are encrypted at rest with Android Keystore and can be reused for the same HTTPS origin. Execution API credentials are not yet collected by the Android client.
- A signed release build, application icon, offline behaviour, push notifications, and device-level biometric unlock are not implemented yet.
