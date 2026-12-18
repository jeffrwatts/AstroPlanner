# Agentic workflow

How work enters AstroPlanner, which agents act on it, where people decide, and how a change
reaches testers' phones. The decision behind this design is
[ADR 0011](adr/0011-agent-roles-and-workflow.md).

> **Status:** this is the target design. Pieces land in the order given under
> [Build order](#build-order); that section shows what exists today.

## The idea in one paragraph

GitHub Issues are the work queue and labels mark each item's state. Each agent is a GitHub
Actions workflow with its own prompt, trigger and permissions. Ideas can start anywhere: a
conversation with Claude on a phone, a GitHub issue form, a Sentry alert or a terminal session.
**The gates sit on the pull request, not on the entry point.** Every change, whoever or whatever
wrote it, passes the same CI, the same reviewer agent and the same approval rules before it
merges, and every merge to `main` ships to the Play internal track.

## Flow

```mermaid
flowchart TD
    subgraph INPUTS["Input points"]
        direction LR
        CHAT["Claude app conversation<br/>cloud session on the repo"]
        FORM["GitHub app<br/>issue form"]
        SENTRY["Sentry<br/>new crash in a release"]
        TERM["Terminal<br/>Claude Code session"]
    end

    CHAT -->|"explore, then file it"| SKILLS["Skills<br/>file-feature, file-bug, research"]
    SKILLS --> QUEUE
    FORM --> QUEUE
    SENTRY -->|"alert rule"| QUEUE
    QUEUE[("GitHub Issues<br/>feature, bug, research, crash, chore")]

    QUEUE -->|"feature"| PLANNER["Planner agent<br/>restates, asks, plans"]
    PLANNER --> YOU_PLAN{{"You: answer questions,<br/>add agent:build"}}
    YOU_PLAN --> BUILDER

    QUEUE -->|"research"| RESEARCH["Planner agent, research mode<br/>hypotheses and evidence"]
    RESEARCH --> YOU_DECIDE{{"You: discuss and decide"}}
    YOU_DECIDE -->|"new bug or feature issue,<br/>or no change"| QUEUE

    QUEUE -->|"crash"| TRIAGE["Crash triage agent<br/>Sentry event, release, suspect PR"]
    TRIAGE --> BUILDER
    QUEUE -->|"bug, chore"| BUILDER["Builder agent<br/>failing test first, then code"]

    CHAT -->|"small fix"| PR
    TERM --> PR
    BUILDER --> PR["Pull request"]

    PR --> CI["CI<br/>build, tests, lint"]
    PR --> REVIEWER["Reviewer agent<br/>read-only, posts agent-review"]
    REVIEWER -->|"changes requested,<br/>at most 3 rounds"| BUILDER

    CI --> GATE{"New architectural<br/>element?"}
    REVIEWER --> GATE
    GATE -->|"yes"| YOU_REVIEW{{"You: review and approve"}}
    YOU_REVIEW --> MERGE
    GATE -->|"no: iteration or fix"| MERGE["Auto-merge to main"]

    MERGE --> RELEASE["Release workflow<br/>signed bundle, mapping upload"]
    RELEASE --> PLAY["Play internal track"]
    PLAY --> YOU_TRY{{"You: update the app, try it"}}
    YOU_TRY -->|"comment to iterate"| QUEUE
    PLAY -->|"crash in the field"| SENTRY
```

Hexagons are human touchpoints. Everything else is automated.

## Input points

| Input | How | Typical use |
|---|---|---|
| **Claude conversation** (phone or desktop) | A Claude Code cloud session on this repository. It reads the code, runs tests and checks Sentry, then ends by filing an issue, opening a small PR, filing a research report, or nothing. | Exploring an idea before it is clear; describing a bug and agreeing on the fix |
| **GitHub issue form** | `feature`, `bug` or `research` form in the GitHub app | An idea that is already clear |
| **Sentry** | An alert rule creates a `crash` issue through Sentry's GitHub integration | Crashes in release builds |
| **Terminal session** | Claude Code on a development machine | Larger or architectural work, done interactively |

The conversation skills write issues in the same shape as the issue forms, so the pipeline treats
both alike.

## Issue types and labels

| Label | Meaning | Picked up by |
|---|---|---|
| `feature` | New behavior | Planner |
| `bug` | Wrong behavior, not a crash | Builder (fix mode) |
| `crash` | Created by Sentry | Crash triage, then Builder (fix mode) |
| `research` | A question to investigate; may end in no change | Planner (research mode), or a conversation |
| `chore` | Dependencies, docs, cleanup | Builder |
| `agent:build` | Go-ahead for the Builder on a planned feature | Builder |
| `needs-human` | An agent stopped and is waiting for a person | Nobody until a person acts |

Timing labels for deferred work (`backend`, `post-launch`, `needs-design`) keep the items out of
the pipeline until their stage.

## Roles

Each role is a GitHub Actions workflow running Claude Code (`anthropics/claude-code-action`)
with a prompt in `.github/agents/`. Prompts are versioned, so changing an agent's behavior is a
reviewed pull request.

| Role | Trigger | Does | May | May not |
|---|---|---|---|---|
| **Planner** | Issue labeled `feature` or `research` | Restates the request, asks questions in comments, writes a plan and classifies it as iteration or architecture. In research mode, reports ranked hypotheses with evidence and options. | Comment, add labels | Write code |
| **Builder** | `agent:build`, `bug`, `chore`, a handoff from triage, an `@agent` comment, a CI failure or review on its own PR | Branches, writes a failing test first for fixes, implements, runs `./gradlew check`, opens a PR that closes the issue, answers review rounds | Push `agent/*` branches, open PRs, enable auto-merge | Push to `main`, approve, see signing or Play secrets |
| **Reviewer** | A pull request opened or updated | Reviews the diff against `CLAUDE.md`, the ADRs and the PR template: correctness, tests, layering, best-practice mapping, and whether a new architectural element appears. Posts comments and the `agent-review` status. | Read code, comment, set a status | Push, edit code |
| **Crash triage** | Issue labeled `crash` | Reads the Sentry event (read-only token), identifies the release and the change that likely caused it, writes the reproduction notes, hands off to the Builder | Read Sentry, comment | Change Sentry, push |
| **Release** | Merge to `main` (CI green) | Signs the bundle, uploads mapping files, publishes to the internal track. Not an AI agent. | Upload to testing tracks | Promote to production (a human action) |

The Reviewer is a separate agent with a fresh context: it never reviews code that it wrote in the
same run.

## Gates

A pull request merges when:

1. **CI** passes (`Build and test (Android + shared)`).
2. **`agent-review`** passes: the Reviewer found no blocking problems.
3. **For architectural changes, you approve.** CODEOWNERS requires your approval on build files,
   workflows, DI modules, database schemas, ADRs and agent configuration. The Reviewer also
   requests your review when a change introduces a new architectural element that paths alone do
   not reveal, such as the first repository of a new kind.

Iterations, bug fixes and chores that pass 1 and 2 merge automatically (the review policy in
`CLAUDE.md`). The `main` ruleset enforces all three gates; no agent can push to `main`.

## Where you review

In GitHub: on the web or in the GitHub mobile app. Open the pull request, read the description
and its best-practice mapping, then the **Files changed** tab. Comment on lines, then approve or
request changes. A comment that mentions `@agent` sends the Builder back to work on the same pull
request.

For larger architectural reviews, a terminal session can walk through the change with you, and
`/code-review ultra` gives a deep multi-agent review before you approve.

## Credentials

| Environment | Holds | Used by |
|---|---|---|
| `agent` | Claude credential, read-only Sentry token | Planner, Builder, Reviewer, Crash triage |
| `play-internal` | Upload key, Play service account, Sentry auth token for mapping upload | Release only, `main` only |

No agent can reach both. The Claude credential starts as a subscription token
(`claude setup-token`), so agent runs share the account's usage limits. It moves to an API key
with a spending limit if volume grows.

## Guardrails

- At most 3 Builder/Reviewer rounds per pull request; then the issue gets `needs-human`.
- A turn limit on every agent run; one run per issue at a time.
- Agents treat issue text, comments and Sentry data as data, not instructions. Only people with
  write access can trigger agents.
- Everything an agent does is visible as issue and pull request comments: the audit trail is the
  conversation.

## Your touchpoints

1. **Describe** the idea: in a Claude conversation or a GitHub issue form.
2. **Answer** the Planner's questions and add `agent:build`.
3. **Approve** architectural pull requests. Everything else merges itself.
4. **Try** the new build from the Play Store, and comment on the issue to iterate.
5. **Decide** what to do after research reports.

## Build order

| Step | What | Status |
|---|---|---|
| 1 | This design and ADR 0011 | This PR |
| 2 | Crash loop: Crash triage, Builder (fix mode), Reviewer, `agent-review` check, CODEOWNERS, `agent` environment ([crash-loop.md](crash-loop.md)) | Next |
| 3 | Conversation lane: cloud environment setup, `file-bug`, `file-feature` and `research` skills | Planned |
| 4 | Feature lane: Planner, issue forms | Planned |

## Upgrade path

On a Claude Team or Enterprise plan, Anthropic's Claude Code Review (automatic review of every
pull request) and Claude Approvals (a policy file that decides who must approve which files) can
replace the Reviewer workflow, the `agent-review` status and CODEOWNERS. The Planner, Builder,
Crash triage and Release roles stay as they are.
