# Sailor One: Open-Source Product Research and Integration Plan

Research date: 2026-12-26
Target branch: feat/secure-chatgpt-mcp
Policy: ₹0 runtime spend; no merge/deploy; preserve owner data; human approval for external side effects.

## What the owner reported

A phone screen recording (about 3m50s) shows the current debug build running on Android. It confirms the app launches and navigation/screens render, but it also exposes important product gaps:
- Discover reports that no backend leads have been downloaded.
- Refresh reports that a secure HTTPS backend must be configured; this is not live job discovery yet.
- Official career-portal buttons open external websites; they are shortcuts, not in-app verified vacancy discovery.
- Gmail correctly reports that live connection is not configured; sync is not verified.
- Manual application entry is present, but needs clearer validation and feedback.
- Test strings in the manual form are not real applications and must never be imported as candidate records.

## Repository candidates reviewed

### 1. mquadros/job-tracker — MIT
https://github.com/mquadros/job-tracker
- Node.js, Express, SQLite, vanilla JavaScript; Docker-ready.
- Dashboard, analytics, Kanban pipeline, document attachments, CSV export and per-user isolation.
- Personal API token with scoped REST and Streamable HTTP MCP tools for listing, finding, adding, updating and deleting jobs.
- MIT permits reuse subject to retaining license/notice.
- Assessment: best lightweight reference for pipeline and narrow agent API. Selectively borrow patterns, not its entire app or security assumptions.

### 2. Esg450/Jobify — AGPL-3.0
https://github.com/Esg450/Jobify
- TypeScript app, single Docker container and SQLite.
- Rich application timeline, dashboard, Kanban/list/timeline views, job-hunt history, ATS importers, JSON/CSV portability, optional AI and phone-responsive layout.
- Assessment: excellent UX reference. Do not copy code without deliberate AGPL compliance review.

### 3. sanmaxdev/legate-agent — MIT
https://github.com/sanmaxdev/legate-agent
- Self-hosted agent runtime with plan/act/observe, workflow graph, MCP connectors, default-deny policy, approval inbox and tamper-evident audit log.
- Requires a multi-service stack (FastAPI, PostgreSQL, Redis/Celery, Qdrant, Next.js).
- Assessment: borrow default-deny policy, explicit approvals, per-tool allowlists, bounded runs and audit-log concepts. Do not import its stack; excessive for this ₹0 Android-first app.

### 4. DaKheera47/job-ops — AGPLv3 + Commons Clause
https://github.com/DaKheera47/job-ops
- Multi-board job search, tailored CV, fit scoring, visa checks, Gmail-based application tracking and many AI-provider options.
- Assessment: workflow inspiration only; license and scraping/paid-provider options make direct code reuse unsuitable. Broad job-board scraping conflicts with official-source-only cruise-job policy.

### 5. AienTech/dossier — AGPL-3.0
https://github.com/AienTech/dossier
- Self-hosted job search and resume builder; evidence-grounded profile-to-resume and cover-letter tailoring.
- Assessment: useful reference for factual profile locking and document tailoring. No code copy without AGPL review.

## Recommended integration strategy

Do not replace the Laravel + Android app with a separate tracker. Sailor One already has local SQLite, an Android client, Laravel backend and MCP bridge. Integrate the best ideas into those boundaries:

1. Pipeline v2 (Jobify + mquadros inspiration): real list/board views, cruise-specific stages, immutable stage-history events, follow-up/interview timeline, filters and search. Preserve local SQLite as offline source of truth; use safe migrations and merge-only restore. No fake sample applications.
2. Evidence-first Discover: store employer, role, shipboard evidence, official URL, source URL, observed/last-checked timestamps, source type and verification state. Separate portal shortcut from verified vacancy. Add employer-specific ATS adapters only where public pages permit; respect robots/terms/rate limits. No LinkedIn/Indeed scraping or metered browser services. If backend/scheduler is absent, say discovery is unavailable; do not imply a scan was queued.
3. Zeus action governance (Legate inspiration): typed tool registry, read-only default, explicit preview/approval for writes, deny destructive operations, idempotency keys, execution receipts and append-only audit events. AI proposes; deterministic services validate and execute. No autonomous applications or email sends.
4. Recruitment evidence inbox: Gmail read-only OAuth, minimal scopes, user-approved extraction proposals, source message ID and evidence snippet attached to proposed status change. Never delete/send/forward or auto-update without approval.
5. Career document studio: one fact-checked profile as source of truth; tailored documents only use verified facts. Explicit warnings for overlaps, gaps and incomplete education; never invent metrics, certificates or experience.
6. Reliability: visible loading, empty, offline, backend-not-configured, permission-denied, validation-failure and success states. Add Android UI tests for install/launch, tabs, form validation, save/reopen, backup merge safety and offline behavior. Backend scanner, Gmail and AI remain not operational until end-to-end tests pass.

## Immediate implementation order

- P0: fix confusing Discover refresh behavior and distinguish portal shortcuts from verified job records.
- P0: audit manual-entry validation, keyboard/scroll behavior, duplicate detection and save confirmation from the owner's recording.
- P0: add stable evidence/provenance contract for discovered jobs and source freshness.
- P1: implement application timeline and Kanban/list pipeline on existing local DB, without replacing or deleting records.
- P1: formalize Zeus typed action/approval/audit contract and test denial paths.
- P2: add official-source adapters and scheduler only after an approved free HTTPS backend runtime exists.
- P2: complete Gmail read-only OAuth only after owner configures Google OAuth and consents.

## Licensing and reuse rules

- mquadros/job-tracker and Legate Agent are MIT: retain copyright/license notices if code is copied. Prefer adapting patterns in native Android/Laravel code.
- Jobify and Dossier are AGPL-3.0; JobOps is AGPLv3 + Commons Clause. Treat as design references unless a separate license/compliance review is approved.
- Never copy secrets, sample personal data, analytics, hosted-service dependencies or paid integrations into Sailor One.

## Acceptance criteria

A feature is not done because a screen exists. It must pass unit/integration tests; Android build and artifact checksum; real-device touch/keyboard/scroll/back/process-restart tests; persistence after restart; offline and backend-unconfigured behavior; clear user-visible receipt; and no regression to owner data or ₹0 / approval-only constraints.