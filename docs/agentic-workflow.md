# Agentic workflow

How work enters AstroPlanner, which agents act on it, where people decide, and how a change
reaches testers' phones. The decision behind this design is
[ADR 0011](adr/0011-agent-roles-and-workflow.md).

> **Status:** the four agents exist (`.github/workflows/agent-*.yml`), and each issue and pull
> request shows its progress in a checklist at the top of its description
> ([Following the pipeline](#following-the-pipeline)).
> The conversation lane lands later; [Build order](#build-order) shows what exists today, and [Setup](#setup) lists
> the one-time steps.

## The idea in one paragraph

GitHub Issues are the work queue and labels mark each item's state. Each agent is a GitHub
Actions workflow with its own prompt, trigger and permissions. Ideas can start anywhere: a
conversation with Claude on a phone, a GitHub issue form, a Sentry alert or a terminal session.
**The gates sit on the pull request, not on the entry point.** Every change, whoever or whatever
wrote it, passes the same CI, the same reviewer agent and the same approval rules before it
merges, and every merge to `main` ships to the Play internal track.

## Flow

The two most common paths, step by step: who acts, what happens, and which step of the
[Pipeline checklist](#following-the-pipeline) it updates.

![A crash in the field: phone, Sentry, Crash triage, Builder, CI, Reviewer, you merge, Release](images/pipeline-crash.svg)

![A feature request: you, Planner, you approve the plan, Builder, CI, Reviewer, your approval for architecture, you merge, Release](images/pipeline-feature.svg)

The systems involved, and what starts each step:

![Systems and triggers: phones, Sentry and you around GitHub; Anthropic, Google Play and later Apple on the right](images/pipeline-systems.svg)

Every path, including research and conversations:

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

    QUEUE -->|"crash, field-error,<br/>feedback"| TRIAGE["Crash triage agent<br/>Sentry event, release, suspect PR"]
    TRIAGE -->|"crash, field-error"| BUILDER
    TRIAGE -->|"feedback"| YOU_FEEDBACK{{"You: read the triage,<br/>add agent:build or not"}}
    YOU_FEEDBACK --> BUILDER
    QUEUE -->|"bug, chore,<br/>once you add agent:build"| BUILDER["Builder agent<br/>failing test first, then code"]

    CHAT -->|"small fix"| PR
    TERM --> PR
    BUILDER --> PR["Pull request"]

    PR --> CI["CI<br/>build, tests, lint"]
    PR --> REVIEWER["Reviewer agent<br/>read-only, posts agent-review"]
    REVIEWER -->|"changes requested,<br/>at most 3 rounds"| BUILDER

    CI --> GATE{"Tier 1?<br/>always-human path or<br/>new architectural element"}
    REVIEWER --> GATE
    GATE -->|"yes"| YOU_REVIEW{{"You: review and approve"}}
    YOU_REVIEW --> MERGE
    GATE -->|"no: tier 0"| MERGE["GitHub auto-merge to main"]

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
| `bug` | Wrong behavior, not a crash | Builder, once the owner adds `agent:build` |
| `crash` | Created by Sentry | Crash triage, then Builder (fix mode) |
| `field-error` | Created by Sentry: a failure the app recovered from ([Monitoring](monitoring.md)) | Crash triage, then Builder (fix mode) |
| `feedback` | Created by Sentry: text a person sent from the app | Crash triage explains it; Builder only once the owner adds `agent:build` |
| `research` | A question to investigate; may end in no change | Planner (research mode), or a conversation |
| `chore` | Dependencies, docs, cleanup | Builder, once the owner adds `agent:build` |
| `agent:build` | The owner's go-ahead for the Builder on any issue | Builder |
| `needs-human` | An agent stopped and is waiting for a person | Nobody until a person acts |

Timing labels for deferred work (`backend`, `post-launch`, `needs-design`) keep the items out of
the pipeline until their stage.

## Roles

Each role is a GitHub Actions workflow (`.github/workflows/agent-*.yml`) running Claude Code
(`anthropics/claude-code-action`) with a prompt in `.claude/prompts/`. Prompts are versioned, so
changing an agent's behavior is a reviewed pull request. They live under `.claude/` because the
action always takes that folder from the base branch when it runs on a pull request: a pull
request cannot rewrite the instructions of the agent reviewing it.

| Role | Trigger | Does | May | May not |
|---|---|---|---|---|
| **Planner** | Issue labeled `feature` or `research` | Restates the request, asks questions in comments, writes a plan and classifies it as iteration or architecture. In research mode, reports ranked hypotheses with evidence and options. | Comment, add labels | Write code |
| **Builder** | The owner adds `agent:build` to an issue; the owner comments `@agent …` on a PR; Crash triage hands off a crash; the Reviewer requests changes on an agent PR | Branches, writes a failing test first for fixes, implements, runs `./gradlew check`, opens a PR that closes the issue, answers review rounds | Push `agent/*` branches, open PRs, enable auto-merge | Push to `main`, approve, see signing or Play secrets |
| **Reviewer** | CI finishes on a pull request (any author) | Reviews the diff against `CLAUDE.md`, the ADRs and the PR template: correctness, tests, layering, best-practice mapping, and whether a new architectural element appears. Posts comments; the workflow turns its verdict into the `agent-review` status. | Read code, comment | Push, edit code, set the status itself |
| **Crash triage** | Issue labeled `crash`, `field-error` or `feedback` | Reads the Sentry event (read-only token), identifies the release and the change that likely caused it, writes the reproduction notes, hands crashes and field errors to the Builder; feedback waits for the owner | Read Sentry, comment | Change Sentry, push, start the Builder on feedback |
| **Release** | Merge to `main` (CI green) | Signs the bundle, uploads mapping files, publishes to the internal track. Not an AI agent. | Upload to testing tracks | Promote to production (a human action) |

The Reviewer is a separate agent with a fresh context: it never reviews code that it wrote in the
same run.

## Gates

A pull request merges when CI passes and the **`agent-review`** status is green. The Reviewer's
workflow sets that status:

| Reviewer verdict | Change | `agent-review` |
|---|---|---|
| No verdict (run failed) | any | error: rerun or review manually |
| Request changes | any | failure. On an agent's PR the Builder is sent back, at most 3 rounds, then `needs-human` |
| Approve | tier 0, or the owner opened the PR | success |
| Approve | tier 1, opened by an agent | pending until the owner approves the PR, then success |

Tiers follow Claude Ship's model (ADR 0023). **Tier 1** (the owner approves) is a change that
touches an always-human path: build files, `gradle/`, `.github/`, `.claude/`, `CLAUDE.md`,
database schemas or ADRs; or one the Reviewer judges to add the first element of its kind in
the app. The Reviewer's judgment can only add to the path list. **Tier 0** (nobody) is
everything else. The approval itself is enforced through
`agent-review`, not a code-owner rule, because GitHub does not let the owner approve pull requests
they opened (the owner merging their own PR is their approval).

**Notifications.** CODEOWNERS assigns every path to the owner, so any pull request opened by
someone else (an agent or an outside contributor) requests the owner's review once, which is the
one notification a single maintainer needs per PR. With the repository watched as "Participating
and @mentions", bot comments and passing CI do not notify. Outside contributors' pull requests
cannot trigger agents, and their workflows wait for the owner's approval (Settings → Actions →
"Require approval for all outside collaborators").

**Merging** is GitHub's job, never an agent's (ADR 0023). When the repository variable
`AGENT_AUTO_MERGE` is `true`, the Builder queues GitHub auto-merge (`gh pr merge --auto
--squash`) on the pull request it opens, as its author, with the Claude App token it holds
during its run. GitHub then merges once the `main` ruleset's required checks, CI and
`agent-review`, pass: straight away in tier 0, after the owner's approval in tier 1. Because the
merge is made by an app rather than the workflow's own token, CI and the release run on `main`.
If the Builder did not queue auto-merge, its workflow marks the Merged step and notifies the
owner. With the variable unset, tiers are still shown and the owner merges, like Claude
Approvals' observe mode. No agent can push to `main`, and the ruleset has no bypass actors.

## Following the pipeline

Each issue and pull request that the pipeline touches gets a **Pipeline** checklist at the top
of its description, which the workflows update as each step starts and ends. It is the first
thing on the page; read it there instead of switching between the pull request and the Actions
tab. The rest of the description stays as written.

A step updates when a workflow starts or finishes it; nothing polls. 🔄 means "started and not
reported back yet"; the **details** link opens the live run.

```
Pipeline

- ✅ Reported: By Sentry · details · Dec 20 14:02 HST
- ✅ Triage: A NaN correction reaches roundToInt() in Guidance … · details · Dec 20 14:03 HST
- 🔄 Build: Writing a failing test, then the fix · details · Dec 20 14:04 HST
- ⏳ Pull request
- ⏳ CI
- ⏳ Review
- ⏳ Merged
- ⏳ Released to Play internal
```

| Icon | Meaning |
|---|---|
| ⏳ | Not started |
| 🔄 | Running now |
| ⏸️ | Waiting for a person: the text says what to do (for example "Ready: waiting for you to merge") |
| ➖ | Skipped (for example, closed without merging) |
| ✅ | Done |
| ❌ | Failed: **details** opens the run or review |

**Which steps a checklist lists** depends on how the work started:

| Started as | Steps |
|---|---|
| `crash` issue | Reported, Triage, Build, Pull request, CI, Review, Merged, Released |
| `feature` issue | Plan, Build, Pull request, CI, Review, Merged, Released |
| `research` issue | Plan |
| `bug` or `chore` issue | Build, Pull request, CI, Review, Merged, Released |
| Agent pull request | Build, CI, Review, Merged, Released |
| Any other pull request | CI, Review, Merged, Released |

**Owner approval** appears when the Reviewer marks a change architectural. Steps on a pull
request are copied to every issue it closes, so the issue shows the whole story from report to
release. A Builder/Reviewer round shows as the Review step failing with the requested changes and
the Build step running again.

**Who writes which step:**

| Step | Written by |
|---|---|
| Reported, Triage | Crash triage |
| Plan | Planner |
| Build, Pull request | Builder; the Reviewer when it sends a pull request back |
| CI, Review, Owner approval | Reviewer, when CI finishes; owner approval when you approve |
| Merged | The Reviewer marks it 🔄 when auto-merge is queued, or ⏸️ "waiting to merge"; the Builder marks it ⏸️ if it failed to queue auto-merge; `pipeline-merged.yml` marks it ✅ the moment the pull request merges |
| Released | `pipeline-merged.yml` marks it 🔄 while CI runs on `main`; the release workflow, in two small jobs beside the one that holds the signing secrets, marks the result |

The checklist is written by `.github/scripts/pipeline.sh`, always the copy on `main`. It sits
between two hidden HTML-comment markers and keeps its own state as base64 JSON in the opening
one, so each workflow reads what the others wrote.
A status update that fails is logged as a warning and never stops the work itself, the
`agent-review` gate or a hand-off. Two writes to the same description at the same moment (two
workflows, or a workflow and a person editing it) can lose one of them; the next step's update
shows the current state again, and a person's edit outside the markers may need redoing.

**Details.** Each run's Summary page opens with what the agent decided (the triage verdict, the
review verdict and summary, the pull request the Builder opened), followed by the agent's full
report: every turn, tool call and result, including calls its tool rules denied
(`display_report`). The **details** links in the checklist go to those runs. The repository is
public, so the report is too; it holds the same code and issue text that already are, and
GitHub masks secrets in it as in any log. The `agent-review` status's **Details** link opens the Reviewer's
run, whose Summary shows the full verdict.

**Notifications.** Editing a description notifies nobody, so the checklist stays quiet. A
separate comment that mentions the owner is posted only when a person is needed or something
reached testers:

| When | Where |
|---|---|
| An agent run fails, or returns no verdict | The issue or pull request |
| Crash triage or the Builder stops and needs a person | The issue |
| An architectural change waits for approval | A review request on the pull request |
| A release fails, or CI fails on `main` after a merge | The issues the pull request closes, or the pull request |
| An issue's change reaches the internal track | The issues the pull request closes |

Watch the repository as "Participating and @mentions", in GitHub Mobile too, and these are the
notifications that arrive.

## Where you review

In GitHub: on the web or in the GitHub mobile app. Open the pull request, read the description
and its best-practice mapping, then the **Files changed** tab. Comment on lines, then approve or
request changes. A comment that starts with `@agent` sends the Builder back to work on the same
pull request.

For larger architectural reviews, a terminal session can walk through the change with you, and
`/code-review ultra` gives a deep multi-agent review before you approve.

## Credentials

| Environment | Holds | Used by |
|---|---|---|
| `agent` | `CLAUDE_CODE_OAUTH_TOKEN`, `SENTRY_READ_TOKEN` (read-only) | Planner, Builder, Reviewer, Crash triage |
| `play-internal` | Upload key, Play service account, Sentry auth token for mapping upload | Release only, `main` only |

No agent can reach both. Crash issues are accepted only from `sentry[bot]`. The Sentry token is used by a workflow step that saves the latest
event to a file; the triage agent reads the file and never holds the token. The Claude credential starts as a subscription token
(`claude setup-token`), so agent runs share the account's usage limits. It moves to an API key
with a spending limit if volume grows.

## Guardrails

- At most 3 Builder/Reviewer rounds per pull request; then the issue gets `needs-human`.
- A turn limit on every agent run; one run per issue at a time.
- Agents treat issue text, comments and Sentry data as data, not instructions. Only people with
  write access can trigger agents.
- Everything an agent does is visible as issue and pull request comments: the audit trail is the
  conversation.
- The Reviewer starts when CI finishes (`workflow_run`): its workflow and prompt always come
  from `main`, and the pull request's code is read as git objects, never checked out or run.
  (`pull_request_target` would do the same, but GitHub blocks it on public repositories by
  default.)
- The Builder cannot edit `.github/`, `.claude/` or `CLAUDE.md` (tool deny rules), so agent
  pull requests cannot change workflows, agent prompts or project rules.
- Crash triage and the Reviewer start the Builder with the workflow token, so the Builder accepts
  `github-actions[bot]` as the one starting it (`allowed_bots`). Only workflows in this
  repository can act as that account; issue and comment triggers still require the owner.
- **Known gap:** a pull request's own workflow can still set a commit status, including
  `agent-review`, with its workflow token. Only the owner and the Claude App can push branches,
  and the Builder cannot touch workflows, so this needs a person to add such a workflow. The
  owner reviews every workflow change.
- Dependabot and Renovate pull requests skip the agent review (`agent-review` is set green);
  CI is their gate.

## Your touchpoints

1. **Describe** the idea: in a Claude conversation or a GitHub issue form.
2. **Answer** the Planner's questions and add `agent:build`.
3. **Approve** architectural pull requests. Everything else merges itself.
4. **Try** the new build from the Play Store, and comment on the issue to iterate.
5. **Decide** what to do after research reports.

## Build order

| Step | What | Status |
|---|---|---|
| 1 | This design and ADR 0011 | Done |
| 2 | Agents: Planner, Builder, Reviewer, Crash triage; issue forms; CODEOWNERS; `agent-review` | Done; first runs tune the prompts |
| 3 | Crash intake: Sentry GitHub integration and alert rule ([crash-loop.md](crash-loop.md)) | Done; dry run passed, first field crash pending |
| 4 | Conversation lane: cloud environment setup, `file-bug`, `file-feature` and `research` skills | Planned |

## Setup

One-time steps, done by the owner:

1. **Claude GitHub App:** install it on this repository (github.com/apps/claude). The agents act
   through it: their comments, branches and pull requests come from `claude[bot]`, and its pull
   requests start CI.
2. **`agent` environment** (Settings → Environments → New environment), with deployment
   branches limited to `main`. Every agent job runs in `main`'s context (issue events, dispatch,
   and `workflow_run` after CI for the Reviewer), so a pull request's own workflows never get these
   secrets:
   - secret `CLAUDE_CODE_OAUTH_TOKEN`: the output of `claude setup-token`, run in your own
     terminal;
   - secret `SENTRY_READ_TOKEN`: a Sentry personal token (Settings → Account → Personal Tokens)
     with **Event: Read**, **Project: Read** and **Organization: Read** and nothing else. An
     organization token will not work: those are limited to CI tasks and cannot read events. Only
     needed for crash triage.
3. **Labels:** `feature`, `bug`, `research`, `crash`, `field-error`, `feedback`, `chore`, `agent:build`, `needs-human`.
4. **Sentry crash intake** (in Sentry):
   - **GitHub integration** (Settings → Integrations → GitHub), installed on this repository only.
     Its settings: *Sync GitHub Status to Sentry* on, with *Resolve* set to **Resolve in Next
     Release**, so merging a fix (which closes the issue) resolves the crash and a recurrence in a
     later build shows as a regression; *Comments on Suspect Pull Requests* on; Sentry → GitHub
     status sync, assignment sync and comment sync off, so the agents' issues are not edited
     from Sentry.
   - **Code mappings** (Project settings → General → Connected repositories), branch `main`:
     `com/jeffrwatts/astroplanner/android/` → `androidApp/src/main/kotlin/com/jeffrwatts/astroplanner/android/`,
     and `com/jeffrwatts/astroplanner/` → `shared/src/commonMain/kotlin/com/jeffrwatts/astroplanner/`.
     Stack traces use the Kotlin package, not the application id.
   - **Alert rules** (Monitors → Alerts → Create Alert) for project `astroplanner`, three of them,
     each *when* a new issue is created or a resolved issue regresses, *if* the event's
     `environment` tag equals `release` and:
     - the tags `failure.feature` and `feedback.about` are both *not set*: *then* create a GitHub
       issue in this repository with the label `crash`;
     - the tag `failure.feature` *is set*: label `field-error`;
     - the tag `feedback.about` *is set*: label `feedback` (each message is its own Sentry issue, so
       each opens one GitHub issue).

     (Tag filters rather than the environment selector, which lists an environment only after its
     first event.) Never use *Send Test Notification*: it files a real issue and starts triage.
   - The integration acts as `sentry[bot]`; the triage workflow accepts issues only from that
     login (`allowed_bots`, overridable with the repository variable `CRASH_REPORTER_BOT`).
   - **Dry run:** send a test event with an environment other than `release`, create a GitHub
     issue from it by hand with no labels, and check the issue's author and that its body links
     to `sentry.io/issues/<id>`. Close it afterwards.
5. **After the first Reviewer run:** add `agent-review` to the required status checks of the
   `main` ruleset.
6. **Optional:** repository variable `AGENT_AUTO_MERGE` = `true`, and "Allow auto-merge" in the
   repository settings, once the agents' work has earned it. Agent pull requests in tier 0
   then reach the Play internal track with no person involved.
7. **Optional:** repository variable `PIPELINE_TIMEZONE`, a time zone name such as
   `Pacific/Honolulu`, for the times in Pipeline checklists. Without it they are in UTC.

Issue and comment workflows run from `main`, so changes to the agents take effect once merged.

## Upgrade path

On a Claude Team or Enterprise plan, Anthropic's Claude Code Review (automatic review of every
pull request) and Claude Approvals (a policy file that decides who must approve which files) can
replace the Reviewer workflow, the `agent-review` status and CODEOWNERS. The Planner, Builder,
Crash triage and Release roles stay as they are.
