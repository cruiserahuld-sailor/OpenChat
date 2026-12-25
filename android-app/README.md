## Sailor One — personal ship-joining workspace

Sailor One is a private, local-first Android workspace focused on one user's cruise-career search and ship-joining progress. The offline core requires no server, account, API key, cloud database, subscription or network permission.

### Product focus
- Hotel Department opportunities: Guest Services, Front Desk, Reception and Purser.
- Onboard retail opportunities: cruise retail operators and brands such as Harding+, Starboard, Effy and Park West.
- Personal joining target displayed on the dashboard: February 2027 onward.
- A personal pipeline from Interested / Researching through Applied, Assessment, Interview, Offer, Joining and Hired.
- Quick counts for saved leads, applications and interviews.
- Vacancy source and direct application URL fields, plus follow-up notes.
- Recruitment-safety guidance for zero-fee hiring, official employer portals, Indian RPSL checks, written offers and document privacy.
- JSON backup export through Android's document picker.

### Privacy and safety
Records are stored in a private SQLite database in app storage. The manifest does not request INTERNET permission. Uninstalling the app or clearing its storage deletes local records; export backups periodically and protect them because notes and links may be sensitive. Do not store passport numbers, OTPs, bank details or identity-document scans in opportunity notes.

A saved vacancy is not automatically verified. Safety guidance is not an automated government-register lookup. Check current official cruise-line careers pages and the Directorate General of Shipping before acting. Never pay a recruiter for placement.

### Build and install
GitHub Actions builds a debug APK. Download the `sailor-one-android-debug-apk` artifact from a successful run, extract the APK, open it on Android, and allow installation from that source if prompted. This is a private testing APK, not a Play Store release.

### Verification limitations
The joining target is a planning preference, not a guaranteed joining date. The app does not submit job applications, contact recruiters, verify vacancies online, or perform government-register checks. Online research is intentionally not part of the offline core.
