# 0023. Risk-tiered merges for agent pull requests, modeled on Claude Ship

- **Status:** Proposed
- **Date:** 2026-12-20

## Context

ADR 0011 set up the agent pipeline: a Builder opens pull requests, a separate Reviewer posts the
required `agent-review` status, architectural changes wait for the owner, and everything else
"can merge automatically when green, once auto-merge is switched on". It named Anthropic's
managed Code Review and Claude Approvals as the closest fit and the upgrade path, unavailable
because they need a Claude Team or Enterprise organization.

Anthropic has since released those pieces, together with PR Steward, as **Claude Ship**. Its
design answers two questions this pipeline had left open, and both caused stalls when auto-merge
was first switched on:

- **Who merges, and with which identity.** The Reviewer's workflow enabled auto-merge with the
  Claude app token from its review step. The action revokes that token when the step ends, so
  the call failed with `401 Bad credentials` (#60). The workflow's own `GITHUB_TOKEN` cannot be
  used instead: a merge made with it does not start the CI and release workflows on `main`.
- **What decides how many people must approve.** The Reviewer flagged the Jupiter planner (#58)
  as architectural, reading "the first repository" as the first of a feature rather than of the
  app. In Claude Approvals, file paths in a policy decide the strict cases and model judgments
  are inputs to rules, not the rule itself.

The pipeline stays self-hosted (Pro plan), but its shape should follow Claude Ship so that each
part maps to a documented equivalent and can be swapped for it later.

## Decision

### Tiers

A change's tier is set by the change, not by who wrote it.

| Tier | People | When | Examples |
|------|--------|------|----------|
| 0 | None | CI and the Reviewer pass, no always-human path is touched, and the Reviewer does not flag a new architectural element | Iterations, bug fixes, tests, docs, UI inside an existing screen |
| 1 | The owner | Any always-human path is touched, or the Reviewer flags a new architectural element as `CLAUDE.md` defines it | Workflows, agent prompts, build setup, database schema, new modules, ADRs |

There is no two-person tier: the project has one maintainer. The highest-risk step, promotion
from Play testing tracks to production, is already a human action outside the pipeline
(`CLAUDE.md`, Delivery).

### Always-human paths

These paths put a pull request in tier 1 whatever the Reviewer judged. They are the pipeline's
equivalent of Claude Approvals' protected files plus the `.github` rule its docs recommend:

- `.github/`, `.claude/` and `CLAUDE.md`: the pipeline, the agents' prompts and the rules they
  follow. An agent must not be able to loosen its own gates.
- `settings.gradle.kts`, `gradle/` and `build.gradle.kts` files: the build and its dependencies.
- `**/schemas/`: Room schema exports, because a migration error loses data on users' devices.
- `docs/adr/`: recorded decisions.

The list stays in `agent-review.yml`, fails closed if the file list cannot be read, and changes
only through tier 1. Compared with the list before this ADR, `/di/` is dropped: adding a binding
to an existing Koin module is an iteration, and a new DI module is caught by the Reviewer.

### The Reviewer as a classifier

The Reviewer's `architecture` flag can only raise a tier, never lower one. Its prompt asks
whether the change adds the **first** element of a kind **in the whole app** (the first
repository, data source, ViewModel, DI module, navigation setup, database, network client,
pipeline or Gradle module). A second repository in a new feature is an iteration of an approved
element.

### Merging

GitHub merges, never an agent. As in Claude Ship, required checks and branch rules decide what
merges:

- The `main` ruleset requires CI and `agent-review`, both pinned to the GitHub Actions app, so a
  same-named status from elsewhere does not count.
- When the repository variable `AGENT_AUTO_MERGE` is `true`, the Builder turns on GitHub
  auto-merge (`gh pr merge --auto --squash`) right after opening its pull request, as its
  author, with the Claude app token it already holds. A merge made by an app starts the
  workflows on `main`, so the release follows. The Builder's allowed tools include only that
  exact command, and the ruleset rejects any merge before both checks pass.
- A workflow step after the Builder checks that auto-merge is on and flags the pipeline
  checklist if it is not.
- The Reviewer no longer calls any merge command. In tier 0 it sets `agent-review` to success
  and GitHub merges; in tier 1 it leaves `agent-review` pending until the owner approves, and
  the approval sets it to success and GitHub merges.
- With `AGENT_AUTO_MERGE` unset, tiers are still computed and shown, and the owner merges. This
  is the equivalent of Claude Approvals' observe mode.

### Separation of duties

The agent that writes a change cannot approve it. The Builder has no tool that sets a status or
submits a review; the Reviewer is a separate run with read-only tools; statuses are set by the
review workflow, not by either model.

## Mapping to Claude Ship

| Claude Ship | AstroPlanner | Difference |
|-------------|--------------|------------|
| Code Review: reviews each pull request and posts findings by severity | Reviewer (`.claude/prompts/reviewer.md`, `agent-review.yml`) | One review pass per push, posting one comment and a structured verdict, instead of several specialized passes with inline comments |
| PR Steward: works on failing checks, conflicts and review comments; never approves or merges | Builder's review rounds (at most 3) | Rounds start when the Reviewer requests changes, and bring the branch up to date with `main`; failed CI jobs are not rerun on their own |
| Claude Approvals policy file (`.claude/approvals.yml`): rules by path with a verdict | Always-human path list and tier rules in `agent-review.yml` | A pattern list in a workflow, not a declarative file |
| `seats: 0`, `1`, `2` | Tier 0 and tier 1 | No two-person tier |
| Classifiers (`claude/code_review`, custom `repo/…`) read by rules | Reviewer's `verdict` and `architecture` fields | The flag can only raise a tier |
| Protected files, and the docs' advice to write a rule for `.github` | `.github/`, `.claude/`, `CLAUDE.md` are always-human paths | — |
| Required "Claude Approvals" check, its source pinned to the Claude app | Required `agent-review` and CI checks, pinned to the GitHub Actions app | — |
| A separate Claude Approvals app approves, so the author's app cannot | Separate Reviewer run; the Builder cannot set statuses | No approving review is posted; the status is the gate |
| Observe mode: the check reports what it would decide and does not block | `AGENT_AUTO_MERGE` unset: tiers shown, the owner merges | — |
| Merging left to GitHub: auto-merge or a person, under branch rules | GitHub auto-merge, turned on by the Builder as author | — |
| `/ship` and `/steward` from a local session | Conversation front door (ADR 0011): sessions file issues or open pull requests that pass the same gates | — |
| Issue to code: not part of Claude Ship; Claude Code GitHub Actions | Builder on `anthropics/claude-code-action` | — |

## Alternatives considered

- **Adopt Claude Ship** on a Claude Team organization: less of the pipeline to maintain and a
  richer review, at the cost of a paid organization plan and per-token review billing, with
  Approvals still in beta. Remains the upgrade path; the mapping above is the migration plan.
- **A dedicated GitHub App for merges**, whose token a fixed workflow step uses after the
  Reviewer approves. This is the route the Claude Code GitHub Actions docs give for narrower
  permissions; it adds a private key to manage. Kept as the fallback if the Builder's auto-merge
  proves unreliable.
- **A personal access token**: a long-lived credential tied to the owner's account. Rejected.
- **Only the owner merges**: every change waits for a person, including fixes to crashes in the
  field, which defeats the crash loop's purpose.

## Consequences

- Tier-0 changes go from issue to the Play internal track with no person involved; tier-1
  changes need one approval, after which they merge and release on their own.
- Any new Room schema version is tier 1, so a feature that adds a table waits for the owner even
  when nothing else in it is new.
- Every dependency change is tier 1 through `gradle/`, unless it comes from Dependabot or
  Renovate, which CI gates on its own (ADR 0011).
- The Builder's tools grow by one command, `gh pr merge --auto --squash`; its safety rests on
  the ruleset, not on the model.
- `CLAUDE.md`'s review policy and `docs/agentic-workflow.md` describe tiers in these terms.
- The Builder's turn limit rises from 100 to 150: a feature the size of the Jupiter planner
  used about 120 turns, and running out marks a finished run as failed.

## References

- [Claude Ship](https://code.claude.com/docs/en/claude-ship) and its
  [announcement](https://claude.com/resources/articles/introducing-claude-ship)
- [Set up Claude Approvals](https://code.claude.com/docs/en/approvals-setup) and
  [Claude Approvals on a pull request](https://code.claude.com/docs/en/approvals-pull-requests)
- [Claude Code GitHub Actions](https://code.claude.com/docs/en/github-actions)
- [How the Claude Code team does code review](https://claude.com/resources/webinars/how-the-claude-code-team-does-code-review)
