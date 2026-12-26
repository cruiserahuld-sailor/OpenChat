## Sailor One — personal ship-joining workspace

Sailor One is a private, local-first Android workspace focused on one user's cruise-career search and ship-joining progress. The offline pipeline requires no server, account, cloud database or subscription. Gemini chat uses Firebase AI Logic when the Firebase project is configured and the no-cost Gemini Developer API is enabled; chat connectivity is separate from offline application tracking.

### Product focus
- Hotel Department opportunities: Guest Services, Front Desk, Reception and Purser.
- Onboard retail opportunities: cruise retail operators and brands such as Harding+, Starboard, Effy and Park West.
- Personal joining target displayed on the dashboard: February 2027 onward.
- A personal pipeline from Interested / Researching through Applied, Assessment, Interview, Offer, Joining and Hired.
- Quick counts for saved leads, applications and interviews, plus a live stage-distribution chart calculated from local records.
- An Inbox entry point that clearly distinguishes a disconnected Gmail account from imported or live messages. Gmail OAuth and read-only message synchronisation are not configured by this build.
- Vacancy source and direct application URL fields, plus follow-up notes.
- Recruitment-safety guidance for zero-fee hiring, official employer portals, Indian RPSL checks, written offers and document privacy.
- Version 2 JSON backup export includes each opportunity and its complete locally recorded stage history. Version 1 backups remain importable. Local and cloud restore merge missing records only; they never replace existing applications.
- Application records cannot be deleted from the app. Stage changes remain available, and existing records are preserved during restore.
- CI now caches a stable debug signing key for future updates. The first APK produced before this signing-key cache was added may have a different signature; if that earlier APK is installed, export your local JSON backup before changing installations. Do not uninstall the current app until the backup is safely exported.

### Privacy and safety
Records are stored in a private SQLite database in app storage. The app requests INTERNET permission for Firebase AI chat and optional cloud backup. The local SQLite pipeline remains available without a network connection. Uninstalling the app or clearing its storage deletes local records; export backups periodically and protect them because notes and links may be sensitive. Do not store passport numbers, OTPs, bank details or identity-document scans in opportunity notes.

A saved vacancy is not automatically verified. The Discover portal links are directories, not current vacancy claims. The app does not currently perform automated government-register checks or live Gmail synchronisation. Check current official cruise-line careers pages and the Directorate General of Shipping before acting. Never pay a recruiter for placement.

### Build and install
GitHub Actions builds a debug APK. Download the `sailor-one-android-debug-apk` artifact from a successful run, extract the APK, open it on Android, and allow installation from that source if prompted. This is a private testing APK, not a Play Store release.

### Verification limitations
The joining target is a planning preference, not a guaranteed joining date. The app does not submit job applications, contact recruiters, verify vacancies online, or perform government-register checks. Online research is intentionally not part of the offline core.

### Backup compatibility and data preservation

- Local JSON export uses format version 2 and includes opportunity records plus recorded Pipeline stage transitions.
- Local restore accepts format versions 1 and 2. Version 1 imports receive an honest baseline event because the older format did not contain transition history.
- Restore adds missing opportunities only; it does not overwrite or delete existing local applications.
- Firebase cloud snapshot currently uses its own version 1 merge format and does not preserve Pipeline transition history. Do not treat cloud backup as a complete substitute for the version 2 local export.
