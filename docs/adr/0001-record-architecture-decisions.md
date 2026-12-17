# 0001. Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

AstroPlanner is built incrementally by people and agents working through pull requests.
Reviewers and agents need to know why the code is shaped the way it is without reconstructing
the reasoning from history.

## Decision

Significant decisions are recorded as Architecture Decision Records in `docs/adr/`, using the
lightweight format in `0000-template.md` (context, decision, consequences). A PR that makes such
a decision includes its ADR.

## Consequences

- The rationale for the architecture lives next to the code and is reviewed with it.
- Agents can read the ADR folder to stay consistent with earlier decisions.
- Writing an ADR adds a small cost to architectural PRs; trivial choices do not need one.
