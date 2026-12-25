# Sailor One — Product and Engineering Blueprint

## Product goal

Sailor One is a phone-first personal operations centre. It should reduce the user's manual work by discovering information, proposing plans, preparing artifacts, executing permitted actions, and reporting verifiable outcomes. The first deployment is focused on the user's cruise-career workflow, but the architecture should support additional personal workflows without becoming a generic job board.

## Product principles

1. **One command centre:** a natural-language command surface plus clear task cards, queues, and history.
2. **Automation before chat:** the app must expose working scheduled jobs and integrations, not merely an AI conversation screen.
3. **Evidence before status:** every job, email event, application update, and external action records its source, timestamp, and evidence. Never infer "applied" from an acknowledgement.
4. **Offline-first core:** tracker, reminders, saved drafts, and history remain usable without network or model access.
5. **Provider-neutral AI:** OpenAI and Gemini are interchangeable providers behind a server-side interface. No API key is shipped in the APK.
6. **Human control at consequential boundaries:** scanning, classification, reminders, and draft preparation can run automatically. Sending messages, submitting applications, payments, credential changes, and destructive actions require explicit approval.
7. **Privacy and least privilege:** per-user authentication, encrypted transport, minimal OAuth scopes, secret storage, redacted logs, and revocable connections.
8. **Phone-first accessibility:** concise cards, large tap targets, clear progress/error states, and no desktop-only workflows.

## Main app areas

- **Today:** next actions, overdue follow-ups, scheduled scans, recent results, pending approvals, and integration health.
- **Command:** natural-language requests routed to typed, allow-listed tools.
- **Discover:** scheduled and on-demand vacancy discovery, source filters, deduplication, fit scoring, and saved searches.
- **Pipeline:** evidence-backed opportunities and application stages.
- **Inbox:** read-only Gmail monitoring initially; classify recruitment messages and link them to applications.
- **Drafts & approvals:** generated emails/documents with recipient, subject, source context, and explicit approve/send controls.
- **Automations:** schedules, enabled/paused state, last run, next run, run logs, retry controls, and failure alerts.
- **Connections:** OpenAI, Gemini, Gmail, GitHub, and future integrations with scope/status/revoke controls.
- **Build & diagnostics:** latest GitHub Actions status, artifact, test results, and safe diagnostics.

## Target architecture

- **Android client:** existing Java app retained initially; local SQLite remains the resilient source for offline work. Add repositories/view models and WorkManager only for device-side sync/reminders, not as the sole scheduler.
- **Backend/API:** existing Laravel backend is the initial system-of-record and authenticated integration boundary. Audit its routes, auth, queue, and deployment before enabling actions.
- **Scheduler/worker:** server-side scheduled jobs and queue workers perform daily scans and mailbox polling while the phone is off. A hosted scheduler such as GitHub Actions may bootstrap low-volume scans, but it must not hold user secrets in source or depend on the handset being online.
- **AI orchestration:** a provider adapter exposes OpenAI and Gemini with the same typed tool contracts. Prefer server-side function calling/Agents SDK patterns with bounded tool allowlists, timeouts, tracing, and approval gates.
- **Data:** normalized job/source/run/event/action tables; dedupe keys; append-only audit events; encrypted tokens; backups and conflict-safe sync.
- **Connectors:** official career pages and employer ATS feeds first; approved public sources second. Gmail read-only first. GitHub read/status/workflow dispatch only within the connected repository's approved permissions.

## First release scope (ordered)

### P0 — Reliability and visibility
- Fix Android CI reliability and publish an artifact only after a successful build.
- Add a real Today dashboard showing pipeline counts, due actions, last scan, next scan, pending approvals, and connection health.
- Add Automation History with success/failure, timestamps, source coverage, and retry details.
- Preserve all current opportunity records and statuses.

### P1 — Job discovery
- Add user-configurable saved search criteria, source registry, scheduled daily scan, and manual Scan Now.
- Initial scope: shipboard Hotel Department (Guest Services, Front Desk, Purser) and onboard retail (Harding+, Starboard, Effy, Park West); target February–April 2027 with May–July buffer.
- Prefer official cruise-line career sites and ATS endpoints. Store source URL and observed date. Deduplicate by employer + role + vessel/location + canonical URL.
- Do not use brittle scraping or bypass authentication/CAPTCHAs. Respect source terms, rate limits, robots policies, and personal-data restrictions.
- Keep search coverage transparent: show sources checked, failed, and not accessible.

### P2 — Recruitment inbox
- Gmail OAuth with minimum read-only scope first.
- Match email messages to employers/roles; classify acknowledgements, assessments, interviews, offers, rejections, and recruiter follow-ups.
- Suggest tracker updates with the email evidence. Never silently upgrade an enquiry to an application.
- Draft follow-up messages. Sending remains approval-gated until the user separately enables a narrow auto-send policy.

### P3 — AI command and integrations
- Add server-side OpenAI integration as an optional provider alongside Gemini.
- Tools are typed and allow-listed: search jobs, inspect source, read pipeline, update status with evidence, create draft, list pending approvals, check GitHub run, and trigger approved CI workflow.
- Enforce per-task budgets, timeouts, idempotency, audit logs, and confirmation for irreversible actions.
- No model may invent evidence or bypass tool authorization.

### P4 — Safe execution
- Approval inbox for email send, application submission, document sharing, and other external actions.
- Each approval shows exact action, destination, content/data to be shared, source, and consequences.
- Default-deny for payments, credential changes, deleting data, and public posting.

## Security and operational requirements

- Never put OpenAI, Gemini, Gmail refresh, GitHub, or backend bearer tokens in Android source, APK resources, logs, or Git.
- Store OAuth refresh tokens server-side encrypted; use narrow scopes and revocation.
- Validate every tool request server-side against authenticated user, role, action allowlist, and approval state.
- Use idempotency keys for writes; record request, result, provider, timestamps, and external IDs.
- Apply rate limits and exponential backoff for 429/5xx responses. Do not retry non-idempotent external sends blindly.
- CI should run unit/static checks and Android build; transient dependency throttling gets bounded retries, other failures fail immediately.
- No production deployment, paid infrastructure, merge to main, or external send without separate approval.

## Open-source evaluation notes

- OpenAI Agents SDK: reference implementation for tool calling, bounded orchestration, handoffs, and human approval patterns; integrate server-side rather than embedding model secrets in Android.
- n8n: useful reference/integration option for workflow orchestration and connector breadth. Its fair-code license is not equivalent to permissive MIT/Apache; do not embed or redistribute it without reviewing licensing and hosting implications. Prefer a small purpose-built scheduler/queue initially if free operation is the priority.
- JobSpy and similar job scrapers: evaluate source coverage, maintenance, licensing, terms, and rate-limit behavior. They are not a substitute for official cruise employer sources and should not be treated as authoritative for application status.
- Android offline-first patterns: use a local source of truth, repository boundary, background sync, and explicit sync status. WorkManager is for resilient device-side tasks, not the only scheduler for phone-off operation.

## Definition of done

A feature is not "done" because a screen exists. It is done only when its workflow is connected, permission-checked, exercised with test data, produces a visible result and audit event, handles failure/retry, and has a phone-sized UI state for loading, empty, success, and error.
