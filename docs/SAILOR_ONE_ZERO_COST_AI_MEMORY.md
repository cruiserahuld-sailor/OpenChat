# Sailor One — Zero-Cost AI and Durable Memory Contract

Status: architecture contract. Personal profile and recruitment records are intentionally excluded from source-controlled documentation and seed data.

## Non-negotiable cost invariant

Sailor One must not initiate a paid operation. The application must not create, upgrade, or activate billing; purchase credits; use a paid API fallback; or silently switch to a metered provider. A provider is eligible only when its configured mode is explicitly free-tier or local. If the application cannot establish that a request is free, it must stop and report that no eligible provider is available.

Free quotas are finite and may change. Zero spend is enforceable; unlimited free hosted inference is not a promise the system can make.

## Memory ownership and portability

The application owns durable memory. Models are stateless workers and must never be treated as the system of record.

- Persist user-confirmed facts, recruitment records, source references, timestamps, decisions, and workflow state in the authenticated owner's private data store.
- Retrieve only the relevant memory for each task and provide it to whichever provider is selected.
- Store structured facts separately from conversational summaries. Summaries are caches and can be rebuilt from structured records.
- Record provenance (source_type, source_reference, confidence, verification time) for every durable fact.
- Keep user/application records when changing, disabling, or exhausting an AI provider.
- Never place API keys, OAuth refresh tokens, passwords, identity numbers, passport details, or other credentials in memory content, logs, prompts, fixtures, screenshots, or Git.

## Provider routing and failover

The router uses a deterministic ordered allow-list of configured free/local providers. For each request:

1. Classify the task and select the smallest capable model/tool path.
2. Exclude providers that are disabled, unconfigured, over quota, cooling down, or not provably free.
3. Pass the same task contract and relevant owner-authorised memory to the next eligible provider.
4. On rate limit/quota exhaustion, record provider state and cooldown/reset time, then try the next eligible provider.
5. On authentication, policy, validation, or malformed-output errors, do not blindly retry across providers; classify the error and surface it safely.
6. Validate structured output against the task schema before applying any proposed change.
7. Record provider, model, outcome, latency, token counts when available, and estimated cost. The hard guard rejects any positive or unknown cost.
8. If no eligible provider remains, continue deterministic app functionality and show an honest AI-unavailable state.

Provider order must be configurable without changing stored memories. Do not hard-code a single provider as the owner of a conversation.

## Work that must not consume AI quota

Use ordinary application code for application and job deduplication; pipeline state transitions and evidence checks; deadline calculations and reminders; scheduled run bookkeeping; source URL canonicalization and hashes; Gmail message/thread ID deduplication; checklists and compliance fee arithmetic; data export, backup, and local search where practical.

Use models only for tasks that materially benefit from language understanding, such as classifying ambiguous recruiter messages or extracting fields from a document. All extracted facts require provenance; uncertain consequential fields require owner confirmation.

## Personal data handling

- Do not commit a user's employment history, education progress, joining availability, recruiter correspondence, application history, or mailbox summaries as seed data.
- Public demo fixtures must use fictional, generic examples that cannot be linked to a real candidate.
- Production personal memory is created only through authenticated owner-scoped APIs or explicit local user entry.
- A seeder must never overwrite, delete, or fabricate owner data.
- Repository history and repository visibility are separate privacy controls. Removing sensitive material from the current branch does not erase earlier commits or copies. Rotate any exposed credentials and review Git history separately.

## User workflow and safety boundaries

- Keep the application shipboard-focused when configured for cruise-career mode; do not silently mix in land-based roles.
- Keep recruitment records evidence-backed and timestamped.
- Gmail integration begins read-only with least-privilege OAuth. Gmail remains the source of truth; store message/thread IDs and sync state, not unnecessary mailbox content.
- Drafting and scanning may be automated. Sending email, submitting applications, payments, credential changes, deleting data, public posting, production deployment, and merging to a protected branch require explicit approval.
- Work on the authorised feature branch until separately approved.

## Acceptance tests before calling this feature complete

1. Exhaust provider A with a simulated quota error; provider B receives the same task with the same relevant memory context.
2. Restart the backend; owner memories and application pipeline remain unchanged.
3. Disable every AI provider; job tracking, duplicate detection, reminders, and history still work.
4. Simulate a positive or unknown provider cost; the router blocks the request.
5. Simulate malformed model output; no recruitment status is changed.
6. Verify each owner record retains its exact status and is not merged with a similar role.
7. Verify secrets and candidate-specific records are absent from seeders, fixtures, logs, Android resources, and source-controlled documentation.
8. Record test results and actual deployment limitations; do not mark the router as integrated until these tests pass.
