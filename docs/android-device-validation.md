# Sailor One Android physical-device validation

## Purpose

CI proves that the Android variants compile and their automated tests pass. It does not prove installation, local persistence, navigation, offline behaviour, or Firebase/App Check configuration on a physical phone. Use this checklist before enabling any live backend integration.

## Build to install

Use the **debug APK** from the latest successful PR Android workflow artifact. Do not install the Play Integrity sideload variant for this first smoke test.

1. Download the debug APK artifact ZIP from the GitHub Actions run linked in the PR validation section.
2. Extract the ZIP on the Android phone.
3. Open the extracted APK from Downloads or the file manager.
4. If Android blocks installation, allow the file manager/browser to install unknown apps for this one installation, then return to the installer.
5. Install and launch Sailor One. Do not uninstall an existing build or clear app storage if it contains tracker data.

If the app cannot be installed over the existing version, stop and preserve the current app data. Record the exact Android error rather than uninstalling.

## Smoke-test sequence

Record pass/fail and a short note for each item.

| ID | Test | Pass condition |
|---|---|---|
| D-01 | Cold launch | App opens without crash or blocking startup error. |
| D-02 | Dashboard navigation | Main screens open and return navigation works. |
| D-03 | Create opportunity | A clearly labelled temporary test opportunity can be created and appears in the list. |
| D-04 | Edit opportunity | Change the temporary test record; updated values remain visible. |
| D-05 | Process restart | Close the app from Android recents, relaunch, and confirm the test record remains. |
| D-06 | Chat persistence | Send a harmless test prompt if chat is configured; close/reopen and verify the transcript remains. |
| D-07 | Email snapshot | Dated offline email snapshot opens; do not interpret it as a live sync. |
| D-08 | Gmail disconnected state | Connect/status controls show the correct unconfigured/disconnected state while backend settings are absent. Do not attempt consent until the private OAuth client and HTTPS backend are configured. |
| D-09 | Backup export | Export a local JSON backup to a user-selected location if the feature is available. |
| D-10 | Backup import safety | Import the exported backup only if a safe test copy is available; verify it merges and does not remove existing records. |

## Stop conditions

- Any crash, data loss, unexpected sign-in requirement, or destructive overwrite.
- Any prompt to enter a provider secret, Google client secret, or backend bearer token into the Android app.
- Any request to pay, enable billing, or subscribe to a service.
- Any Gmail or job-scanner screen claiming live operation when no approved backend runtime is configured.

Do not delete real applications or clear app storage during validation. Use a temporary test record and preserve the exported backup.

## Report back

Send the test IDs that passed or failed, plus the exact error text for any failure. A screenshot of an error is useful, but crop out email addresses, tokens, and personal application details.

## Current known limits

- The Android APK build is CI-verified; physical-device validation is still pending.
- The Gmail OAuth backend and Android controls are implemented but not live until private Google OAuth configuration, an approved HTTPS backend, migrations, and owner consent are complete.
- Official-source shipboard scanning is implemented but needs an approved zero-cost backend runtime and Laravel scheduler.
- No merge, production deployment, paid activation, email send, or job submission is authorized by this checklist.
