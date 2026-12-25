# Sailor One — Product Vision and Execution Plan

Status: target product specification; not a claim that every listed capability is implemented.
Owner: single-user personal deployment.
Client priority: Android phone.
Cost ceiling: INR 0. No billing activation, paid APIs, paid hosting tiers, or subscriptions.

## Product promise

Sailor One is a personal operations command centre. It discovers opportunities, organises evidence, prepares work, coordinates approved actions, and explains what happened. It is not a generic chatbot, static dashboard, or vacancy scraper that pretends every result is verified.

The user should be able to ask for work in natural language, inspect the evidence and proposed action, approve consequential operations, and see the durable result in the same workspace.

## Experience principles

- Premium, calm, emerald/forest-green visual identity with high contrast and restrained gold accents.
- Android-first, one-thumb controls, accessible text, large tap targets, responsive layouts and predictable Back navigation.
- Every asynchronous task has queued/running/succeeded/failed/cancelled states and a visible last-run time.
- Empty states explain the exact missing dependency and provide a useful next action.
- No fake progress, demo records presented as live data, unexplained counters, or silent failures.
- Local tracker and saved drafts remain usable offline. Sync status is explicit.
- AI is an assistant to deterministic application services, never the system of record.
- Every important fact has provenance, timestamp, confidence and verification state.

## Navigation model

Bottom navigation has five destinations:

1. **Home** — Today dashboard and next best move.
2. **Discover** — official-source job feed, saved searches and scan coverage.
3. **Pipeline** — saved opportunities and applications.
4. **Inbox** — Gmail evidence, review proposals and drafts.
5. **Zeus** — conversational command centre, action approvals and automation controls.

Secondary destinations are reached from contextual cards: Readiness, Documents, Calendar, Recruitment Safety, Automations, Connections, Backup, Activity Log and Settings.

## Screen specifications

### Home — Today command centre

Top area:
- Greeting and date.
- Connectivity indicator, last successful sync, next scheduled scan.
- Compact privacy/account status.

Priority cards:
- **New verified opportunities:** count of new records since last successful scan, not total cached records.
- **Needs attention:** overdue follow-ups, unread recruiter evidence, expiring deadlines, failed automations.
- **My pipeline:** stage counts calculated from durable records.
- **Next best move:** one evidence-backed action, owner, due date, and a direct route to complete it.
- **Readiness:** checklist progress with missing items clearly identified.
- **Automation health:** latest job scan, inbox sync, backup and provider state.

Home must never imply a job scan succeeded when only a phone-side download was queued.

### Discover — official cruise vacancy feed

Each job card contains:
- Employer and cruise brand.
- Exact role and department.
- Ship/vessel, location or joining port when sourced.
- Contract/rotation and compensation only when published by a reliable source.
- Essential requirements and eligibility, clearly separating sourced facts from interpretation.
- Original employer/ATS URL and direct application URL.
- Source checked timestamp and freshness label.
- Verification state: official source, authorised recruiter, unverified lead, closed, or stale.
- Actions: inspect, save, compare, hide, report source issue.

Filters include shipboard-only, department, employer, retail brand, joining window, experience, language and source verification. Search criteria are saved and can be scheduled.

Source coverage screen lists every configured source and its last result: checked, unchanged, new records, blocked, authentication required, rate-limited, or failed. The system respects site terms, rate limits, robots policies and access controls; it never bypasses login, CAPTCHA or access restrictions.

### Pipeline — permanent evidence-backed records

Application lifecycle:
- Interested
- Saved
- Applied
- Acknowledged
- Assessment
- Interview
- Offer
- Medical / documentation
- Joining
- Rejected / withdrawn / closed

Not every status is necessarily linear. Enquiry, recruiter registration and talent-pool profile are distinct record types and must not be misrepresented as a job application.

Every record has employer, role, department, ship/vessel, source, application URL, recruiter, status, status basis, evidence reference, dates, deadline, next action, notes and append-only event history.

Editing details must not silently change status. Status changes require a source/evidence basis or explicit owner confirmation. Duplicate detection uses employer + normalized role + vessel/location + external job ID/canonical URL. Similar roles must not merge blindly.

### Inbox — read-only first

- OAuth uses minimum read-only scopes.
- Sync uses message/thread IDs and a cursor; duplicate messages are ignored.
- Classify acknowledgements, assessments, interviews, offers, rejections, recruiter questions and unrelated messages.
- Display evidence excerpts with source date and matched application.
- Propose a tracker update; owner reviews and approves it.
- Never send, delete, archive, label, or modify Gmail messages in the first release.
- Security messages, OTPs, passwords and login links are excluded from AI context and UI summaries.

### Zeus — conversational command centre

Example intents:
- Find new shipboard guest-services and retail vacancies.
- Show the applications needing follow-up.
- Explain why the last scan failed.
- Summarise recruiter replies since yesterday.
- Prepare a follow-up draft for a selected application.
- Compare two official vacancies.
- Check whether an agency is authorised and identify what still needs verification.

Zeus resolves intent into typed tool calls. Before execution it displays: requested action, exact target, data to be read/shared, evidence, expected side effect, cost class and whether approval is required. After execution it displays the real result and links to the created record/run.

No arbitrary shell, SQL, unrestricted HTTP, or open-ended browser execution is exposed to the model. Tool permissions are server-side allow-lists.

### Approvals and drafts

Each approval card shows:
- Exact action and target.
- Exact email recipient/content or application form fields.
- Evidence/source.
- Data that will be shared.
- Consequence and reversibility.
- Approve, edit, or reject controls.

Payments, credential changes, data deletion, public posting, production deployment, branch merges and application submission remain default-deny unless separately approved.

### Readiness and recruitment safety

Checklist covers identity documents, passport validity, CDC, STCW, INDoS, medical, visas, employer onboarding and travel. Each item shows required/optional/unknown, official source, date checked, payer, official fee, training-provider fee and recruitment charge separately.

The app never claims a qualification or visa exists without evidence. It flags unverified recruitment intermediaries and checks RPSL/DGS information from official sources when available. No recruitment or placement fee is recommended.

### Automations

A run history shows:
- Automation name and schedule.
- Last run, next run, duration.
- Queued/running/success/partial/failure status.
- Sources attempted and source-level outcomes.
- Records found, deduplicated, rejected and stored.
- Retry count, next retry and safe error message.
- Manual Run Now and pause/resume controls.

Server-side scheduling is required for scans while the phone is off. Android WorkManager handles device-side sync and reminders only; it is not the only scheduler.

### Connections and security

Show each integration's connected/disconnected/error state, granted scopes, last successful use, token expiry status, reconnect and revoke controls. Never display secret values. Provider keys and OAuth refresh tokens remain server-side encrypted; no API secret is shipped in the APK.

### Backup and portability

- Local export to an encrypted, versioned archive.
- Import preview before restore.
- Schema version and checksum validation.
- Merge/dedupe by stable record IDs and identity keys.
- Never overwrite newer records without a conflict report.
- Verify restore on a test copy before calling backup complete.

## Target architecture

### Android
Retain the existing Java Android app and its established visual identity for the first reliable release. Refactor gradually into Activities/screens, repositories, typed API clients, local SQLite DAO layer and state models. Keep WorkManager for device tasks, never as the sole source scheduler. Handle lifecycle and Back navigation with one clear navigation model.

### Laravel backend
Laravel is the authenticated system-of-record and integration boundary. It owns source registry, scan runs, job leads, owner records, application events, Gmail evidence, action requests, approvals, provider state, audit log and backup metadata. All personal endpoints enforce the configured single-owner Firebase identity. No multi-user claims until all tables and tests are UID-scoped.

### MCP and OpenChat preservation
Preserve the existing OpenChat multi-chatbot architecture, browser widget, ChatHistory scoping and MCP endpoint ending in /mcp. Sailor One commands should be an additional typed tool surface, not a replacement for existing chatbots or web workflows.

### AI router
The existing provider-neutral router remains server-side. It may use only explicitly configured free-tier or local providers. It blocks unknown/paid cost. Core job discovery, deduplication, tracker updates, reminders, backup and audit history continue when AI is unavailable.

### Source discovery
Use official employer career sites and ATS pages first. A source adapter returns normalized vacancy records with original URLs, timestamps, observed fields and extraction confidence. Do not scrape inaccessible/private content or bypass technical restrictions. Store source health and coverage.

## Delivery roadmap

### Milestone 0 — Privacy and baseline
- Redact candidate-specific seed data, static snapshots, fixtures and docs from the current working branch.
- Keep existing device data intact.
- Make repository private through GitHub Settings; connector currently supports repository reads and file commits but not repository-visibility mutation.
- Review Git history for old sensitive commits and plan a separate, carefully coordinated history rewrite/credential rotation if required.
- Verify no secrets or personal identifiers remain in current branch.

### Milestone 1 — Reliability
- Make Android navigation, lifecycle, chat send/failure state, and local database operations predictable.
- Build and test the exact debug variant on CI and physical Android.
- Make feed refresh status honest and render real synced leads.
- Add opportunity edit, validation and dedupe without destructive defaults.
- Preserve all existing local application records.

### Milestone 2 — Real job discovery
- Configure official sources and source coverage.
- Run scanner through a reliable free scheduler/runtime.
- Persist real listings and display provenance.
- Test source failures, dedupe, freshness, retries and empty results.

### Milestone 3 — Pipeline and next actions
- Add durable application events, reminders and due-action calculation.
- Ensure local and backend records reconcile without status regression.
- Add edit/history/search/filter/export and restore tests.

### Milestone 4 — Gmail and calendar
- Finish least-privilege Gmail read-only OAuth and evidence classification.
- Add approval-based tracker proposals.
- Implement calendar read/write only after explicit scope and approval design; no invitations are accepted automatically.

### Milestone 5 — Zeus execution
- Connect Android chat to the authenticated Laravel AI router.
- Add typed tools, action plans, approvals, idempotency and audit results.
- Test provider quota failure and no-provider fallback.

### Milestone 6 — readiness and compliance
- Add official, dated source references and fee/payer separation.
- Add RPSL/DGS validation and red-flag reporting.
- Add document checklist and truthful readiness state.

### Milestone 7 — backup and release candidate
- Verify encrypted backup, restore, conflict handling and data integrity.
- Run complete backend, Android, MCP, browser-widget and device test matrix.
- Package APK in one ZIP, verify contents and checksums.
- Keep PR unmerged and deployment off until separate approval.

## Definition of done

A feature is done only when:
1. The UI action reaches the intended service.
2. The service enforces owner authentication and permissions.
3. The result is persisted with evidence and an audit event.
4. Duplicate and retry behavior is safe.
5. Loading, empty, success, partial and failure states are understandable.
6. Automated tests pass.
7. The physical Android workflow is exercised when device behavior matters.
8. Cost remains zero and no paid operation is possible.
9. Existing OpenChat functionality and user records remain intact.
