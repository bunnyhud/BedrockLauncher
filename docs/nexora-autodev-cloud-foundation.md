# NEXORA AUTODEV — Cloud Foundation

## Goal

Run the NEXORA development coordinator independently of the owner's Android phone. The Redmi 14C is an optional dashboard/client, not the compute host.

## Current host split

- **GitHub Actions:** scheduled/manual orchestration and CI builds.
- **GitHub repository:** roadmap, bounded task queue (Issues), branches, pull requests, and audit trail.
- **Model API:** optional code-planning and code-generation provider. It is deliberately not enabled until an API provider, an adult-approved budget/usage cap, and a repository secret are configured.
- **Android phone:** optional status dashboard and notifications only. No root, local model, or large build cache required.

## Operating loop (target design)

1. Start from a specifically labelled, open AUTODEV task; process at most one task per run.
2. Read the task and relevant project docs; produce a short plan and acceptance criteria.
3. Create a dedicated branch. Never write directly to `main`.
4. Make a narrowly scoped change in a restricted runner.
5. Run repository checks and Android build/test jobs through GitHub Actions.
6. Open a draft pull request with a summary, test results, and known limitations.
7. Stop for human review before merge, release, signing, publishing, or changes to secrets/permissions.
8. Record a run report. If a physical Android device is required, mark the task blocked and request device testing.

## Safety and cost controls

- No automatic merge or release.
- No access to production credentials, signing keys, or unrelated repositories.
- Model/API calls remain disabled until a spending limit and provider are explicitly approved.
- One task per run, bounded runtime, bounded retries, and a maximum diff size.
- Treat repository files, issue text, and model output as untrusted input; do not execute arbitrary commands copied from them.
- Use least-privilege GitHub permissions. Prefer short-lived workflow tokens; do not ask the owner to paste tokens into chat.
- Do not store secrets in the repository or logs.
- Scheduled GitHub Actions availability and included minutes depend on repository/account settings; verify those limits before enabling frequent schedules.

## Implementation milestones

### C0 — Design (this document)
Agree on the architecture and safety boundaries.

### C1 — Free coordinator skeleton
Add a manual/scheduled workflow that validates the task queue and produces a status report. No model API calls and no code-writing permissions yet.

### C2 — Isolated worker
Add a constrained worker that can create a branch and draft PR for a pre-approved task. Keep human review mandatory.

### C3 — Optional model integration
Only after provider and budget approval, add a model adapter using a repository secret and hard usage limits. Never expose the secret to pull-request code from forks.

### C4 — Device-aware QA
Connect CI results to the Java-first roadmap; physical-device milestones remain blocked until a real Android device test is performed.

## Initial project priority

For NEXORA BEDROCK, preserve the existing JAVA FIRST roadmap. The first engineering target remains a real Android-compatible JVM host and game bootstrap. A successful file download, generated launch plan, or native symbol probe must not be reported as a successful Minecraft launch.
