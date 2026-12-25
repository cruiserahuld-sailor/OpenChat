## Sailor One — offline Android app

This is a local-first Android application. Its core features require no server, account, API key, cloud database, subscription or network permission.

### Offline features
- Save cruise and onboard-retail opportunities on the device.
- Store employer, role, department, cruise line, location, source URL, application URL and notes.
- Track status from Interested through Hired.
- Review recruitment-safety guidance for zero-fee hiring, official portals, RPSL checks, document privacy and offer verification.
- Export saved opportunities to a JSON backup using Android's document picker.

### Privacy
Records are stored in a private SQLite database in app storage. The manifest does not request INTERNET permission. Uninstalling the app or clearing its storage deletes local records; export backups periodically and protect them because notes and links may be sensitive.

### Build and install
GitHub Actions builds a debug APK. Download the sailor-one-android-debug-apk artifact from a successful run, extract the APK, open it on Android, and allow installation from that source if prompted. This is a private testing APK, not a Play Store release.

### Verification limitations
Safety guidance is not an automated government-register lookup. Saved vacancies are not automatically verified. Check current official cruise-line careers pages and the Directorate General of Shipping before acting. Online research is intentionally not part of the offline core.
