# Sailor One — Repository Privacy Remediation

Date: 26 December 2026
Scope: current authorised feature branch only.

## Why this remediation exists

The repository was confirmed to be public. The working branch contained source-controlled candidate-specific recruitment history and profile/memory seed data, plus a hardcoded Android Gmail/application snapshot. These are private owner records and must not be distributed as demo content.

## Changes committed to the current feature branch

- Replaced the recruitment pipeline seeder with an intentional no-op.
- Replaced the core memory seeder with an intentional no-op.
- Replaced seeder tests so they assert that public seeders import no owner records.
- Removed Android first-run code that seeded candidate-specific application records.
- Removed the hardcoded mailbox/application snapshot from the Android screen. Gmail now starts with a neutral private-connection state and requires owner-authorised read-only OAuth.
- Preserved the local SQLite schema and all existing device records. No data deletion or destructive migration was introduced.
- Removed candidate-specific application history from the zero-cost architecture document.
- Added the product vision and staged execution plan separately from owner-specific data.

## Verified current-branch checks

At the current branch head:
- Android MainActivity contains no embedded named candidate application records or hardcoded Gmail snapshot.
- Recruitment and memory seeders contain no candidate-specific values.
- Zero-cost architecture documentation contains no personal application-history table.
- Backend feature tests passed in GitHub Actions after the seeder change.
- The Android build remains a separate validation gate.

## Critical repository-level action still required

The repository metadata currently reports visibility as **public**. The GitHub connector available to this workflow can read repository settings and commit files, but cannot mutate repository visibility.

The owner must connect GitHub through the secure sign-in card in this conversation. After that, the browser workflow can use GitHub's Settings UI to change repository visibility to **Private**, if GitHub confirms the action. Do not share the repository link publicly while this remains unresolved.

Changing visibility to Private protects the existing repository and its history from public access, but does not erase historical commits, forks, cached copies, downloaded archives, or prior clones. A separate history rewrite would require a coordinated approval because it changes commit IDs and can disrupt the open PR and clones. No history rewrite or force-push has been performed.

## Additional security actions

- Review GitHub Actions logs/artifacts for accidental secrets before sharing artifacts.
- Rotate any credential that may have appeared in a public commit or build log.
- Keep OAuth refresh tokens, API keys, Firebase debug tokens and backend secrets out of source and APKs.
- After repository visibility is private, review collaborators and GitHub App permissions.
- Keep PR #1 open and unmerged until the product regression suite is complete.

## Explicitly not done

- No repository history rewrite.
- No force-push.
- No PR merge.
- No production deployment.
- No paid service activation.
- No deletion of local or backend user records.
