# Sailor One — Zero-Cost AI and Durable Memory Contract

Status: architecture contract and database foundation. Provider integrations and application UI are not yet implemented.

## Non-negotiable cost invariant

Sailor One must not initiate a paid operation. The application must not create, upgrade, or activate billing; purchase credits; use a paid API fallback; or silently switch to a metered provider. A provider is eligible only when its configured mode is explicitly free-tier or local. If the application cannot establish that a request is free, it must stop and report that no eligible provider is available.

Free quotas are finite and may change. Zero spend is enforceable; unlimited free hosted inference is not a promise the system can make.

## Memory ownership and portability

The application owns durable memory. Models are stateless workers and must never be treated as the system of record.

- Persist user-confirmed facts, recruitment records, source references, timestamps, decisions, and workflow state in Sailor One's database.
- Retrieve only the relevant memory for each task and provide it to whichever provider is selected.
- Store structured facts separately from conversational summaries. Summaries are caches and can be rebuilt from structured records.
- Record provenance (source_type, source_reference, confidence, verification time) for every durable fact.
- Keep user/application records when changing, disabling, or exhausting an AI provider.
- Never place API keys, OAuth refresh tokens, passwords, or other credentials in memory content, logs, prompts, or Git.

## Provider routing and failover

The future router should use a deterministic ordered allow-list of configured free/local providers. For each request:

1. Classify the task and select the smallest capable model/tool path.
2. Exclude providers that are disabled, unconfigured, over quota, cooling down, or not provably free.
3. Pass the same task contract and relevant Sailor One memory to the next eligible provider.
4. On rate limit/quota exhaustion, record the provider state and cooldown/reset time, then try the next eligible provider.
5. On authentication, policy, validation, or malformed-output errors, do not blindly retry across providers; classify the error and surface it safely.
6. Validate structured output against the task schema before applying any proposed change.
7. Record provider, model, outcome, latency, token counts when available, and estimated cost. The hard guard rejects any positive or unknown cost.
8. If no eligible provider remains, continue deterministic app functionality and show an honest AI-unavailable state.

Provider order must be configurable without changing stored memories. Do not hard-code a single provider as the owner of a conversation.

## Work that must not consume AI quota

Use ordinary application code for application and job deduplication; pipeline state transitions and evidence checks; deadline calculations and reminders; scheduled run bookkeeping; source URL canonicalization and hashes; Gmail message/thread ID deduplication; checklists and compliance fee arithmetic; data export, backup, and local search where practical.

Use models only for tasks that materially benefit from language understanding, such as classifying ambiguous recruiter messages or extracting fields from an offer letter. All extracted facts require provenance; uncertain consequential fields require user confirmation.

## Recruitment memory — initial user-confirmed import

These are seed facts supplied by the user in conversation. They are not Gmail-verified unless a later sync attaches a message ID and evidence.

| Employer / channel | Role or record | Current status |
|---|---|---|
| Royal Caribbean / SeaTrack | Guest Services | Acknowledgement / receipt confirmation; do not treat as an offer |
| Royal Caribbean / SeaTrack | Shore Excursions | Acknowledgement / receipt confirmation |
| MSC Cruises | Bike Leader | Application received; under review |
| MSC Cruises | Assistant Bike Leader | Application received; under review |
| MSC Cruises | Cruise Ambassador | User-reported submitted 25 Dec 2026 using a Claude-prepared CV; awaiting ATS confirmation/screening; do not duplicate |
| Explora Journeys | Assistant Retail Manager | Acknowledged; under review |
| Costa Cruises / Cruise Careers | Shop Supervisor | Application confirmation received |
| Harding+ | Cruise retail application | Under review; Big5 assessment completed 25 Dec 2026 |
| EFFY / Harding+ | Retail Assistant Manager | Application completed; assessment completed 25 Dec 2026; awaiting result |
| CSSI | Assessment | Assessment completed; retain separately from employer applications |
| Kamaxi | Skills assessment | Requested / pending |
| Crystal | Recruitment contact | Enquiry acknowledgement only; not a submitted application |
| Park West | Cruise retail role | Recruiter ATS instructions received; user replied submitted; ATS acceptance unverified |
| Air Borne | Viking Ocean & Expedition Guest Services | Email sent 24 Dec 2026; awaiting recruiter response after out-of-office through 27 Dec |
| Heinemann | General Applications APAC | Profile receipt only; not a specific vacancy |
| ROHI | Interview | Scheduled 10 May 2027 at 10:00, Teams |
| Air Borne | Registration | Registration record; do not infer a specific application |
| Holland America / Seabourn | Talent profile | Profile created / submitted; vacancy-specific application not confirmed |
| Clarendon, Cordelia, Viking, Ocean K | Recruitment enquiries | Enquiries; do not infer submitted applications |
| Starboard | Cruise retail | Researching / pending |
| Margaritaville at Sea | Application forms | Submitted; role-specific confirmation should be attached when available |

SeaTrack is Royal Caribbean's application channel, not a separate employer. Keep each employer, role, vessel, job ID, and application record distinct. Similar titles alone must never merge separate applications. Do not promote an acknowledgement or enquiry to Applied without submission evidence.

Exclude Air Charter Service/private-jet and all land-based roles from the shipboard pipeline.

## User workflow and safety boundaries

- Target: shipboard Hotel Department (Guest Services, Front Desk, Purser) and onboard retail.
- Earliest joining availability: February 2027; primary window February–April 2027; May–July 2027 buffer.
- Minimum spend; no recruitment or placement fees. Verify statutory requirements and separate official charges from agency/training charges.
- Keep all application updates evidence-backed and timestamped.
- Gmail integration begins read-only with least-privilege OAuth. Gmail remains the source of truth; store message/thread IDs and sync state.
- Drafting and scanning may be automated. Sending email, submitting applications, payments, credential changes, deleting data, public posting, production deployment, and merging to main require explicit approval.
- Work only on the feature branch until separately approved.

## Acceptance tests before calling this feature complete

1. Exhaust provider A with a simulated quota error; provider B receives the same task with the same relevant memory context.
2. Restart the backend; user memories and application pipeline remain unchanged.
3. Disable every AI provider; job tracking, duplicate detection, reminders, and history still work.
4. Simulate a positive or unknown provider cost; the router blocks the request.
5. Simulate malformed model output; no recruitment status is changed.
6. Verify each imported application retains its exact status and is not merged with a similar role.
7. Verify secrets are absent from database memory payloads, logs, Android resources, and Git.
8. Record test results and actual deployment limitations; do not mark the router as integrated until these tests pass.
