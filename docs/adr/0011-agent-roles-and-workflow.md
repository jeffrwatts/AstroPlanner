# 0011. Agent roles and workflow

- **Status:** Proposed
- **Date:** 2026-12-17

## Context

`CLAUDE.md` makes agentic engineering a project goal: agents build, review, monitor production,
fix issues and prepare releases. Work can start in several places: a conversation on a phone, a
GitHub issue, a Sentry alert, a terminal session. The review policy already says which changes
need a person (new architectural elements) and which do not (iterations, fixes, chores).

The design must keep every change under the same gates however it started, give each agent only
the access its job needs, and be readable in the repository.

## Decision

- **GitHub Issues are the work queue**; labels (`feature`, `bug`, `crash`, `research`, `chore`,
  `agent:build`, `needs-human`) carry state.
- **Agents are GitHub Actions workflows** running Claude Code (`anthropics/claude-code-action`),
  one per role: Planner, Builder, Reviewer, Crash triage. Their prompts live in
  `.claude/prompts/`, which the action takes from the base branch on pull requests, and change
  through pull requests. Release stays the existing non-AI workflow.
- **The Reviewer is a separate, read-only agent** that posts a required `agent-review` status.
- **Gates sit on the pull request**: CI and `agent-review`. For architectural changes opened by
  an agent, `agent-review` stays pending until the owner approves; architecture is the
  Reviewer's judgment plus a fixed list of paths. This is enforced through the status rather
  than a code-owner rule, because the owner cannot approve pull requests they opened. Other
  changes can merge automatically when green, once auto-merge is switched on. The `main`
  ruleset enforces this.
- **Conversations are a front door, not a bypass**: Claude Code cloud sessions use repository
  skills to file issues in the same format as the issue forms, or open small pull requests that
  pass the same gates.
- **Least privilege by environment**: agents use an `agent` environment (Claude credential,
  read-only Sentry token); release credentials stay in `play-internal`.
- **The Claude credential is the owner's subscription token at first**, with per-run turn limits;
  an API key with a spending limit replaces it if usage grows.

The full design, with the flow chart, is in [`docs/agentic-workflow.md`](../agentic-workflow.md).

## Alternatives considered

- **Claude Code Review and Claude Approvals** (Anthropic's managed review and policy-based
  approvals): the closest fit, but they require a Claude Team or Enterprise organization. Recorded
  as the upgrade path; they would replace the Reviewer, `agent-review` and CODEOWNERS.
- **Scheduled cloud agents** polling Sentry and issues: simpler to start, but slower to react and
  configured outside the repository.
- **One general agent for everything**: fewer workflows, but it would review its own work and
  need every permission at once.

## Consequences

- Each role is small, testable on its own and can be built in order: crash loop first, then the
  conversation lane, then the feature lane.
- Agent runs draw on the account's Claude usage; limits and caps are part of each workflow.
- Prompts in `.claude/prompts/` become code that needs review like any other.
- A person reviews only what the policy says needs one, and does it in GitHub (web or mobile).
