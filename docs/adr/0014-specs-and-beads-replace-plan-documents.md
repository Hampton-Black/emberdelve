# ADR-0014: Specs and beads replace plan documents

**Status:** Accepted 2026-12-14
**Milestone:** M5 (process, not code)

## Context

M1 through M3 were built from two documents each: a design spec under `docs/superpowers/specs/`
and a step-by-step implementation plan under `docs/superpowers/plans/`, written for the superpowers
plugin's plan-execution skills. The plans ran to 2,000–4,600 lines each, about 18,000 in all.

Three things went wrong with them. They went stale in pieces: the M1 dungeon-navigation plan was
stale in its client half the day Godot replaced the web client, and stale in its traversal half once
M3 shipped, while parts of it still lifted. They duplicated the spec, so every settled question had
to be written twice and the two drifted. And they tracked progress as checkboxes in markdown, which
no other session could query, block on, or claim.

Beads (`bd`) became the issue tracker on 2026-09-06 (`emberdelve-1fk`), and from M4 on the specs
began carrying their own settled questions and handing each phase to a child bead instead of a plan
(M4 wayfinder `emberdelve-ffi`; M1 generated site `emberdelve-m1s`, whose separate plan was folded
back into the spec; M5 `emberdelve-m5c`).

## Decision

Work is described in two places and no third:

- **The spec** (`docs/specs/YYYY-MM-DD-<name>.md`) holds the *decisions*: the gate question, scope,
  the shape of the change, the order of work as phases, and every open question with its settled
  answer. It is reviewed one question at a time and updated as questions settle.
- **Beads** hold the *work*: one epic per milestone or spec, one child bead per phase or task, with
  acceptance criteria in the bead and a pointer to the spec section that decides it. Dependencies,
  claims and status live in beads only.

A separate plan document is written only when a single bead is large or touches code nobody has
read recently, and then it is a section of the spec or a bead's `--design` field before it is a
file. Decisions that outlive one spec become ADRs. Progress and milestone status live in
`docs/roadmap.md`, not in `AGENTS.md`.

The superpowers plugin stays disabled in `.claude/settings.json`. The old plans are kept read-only
in `docs/archive/plans/`, each marked as history.

## Consequences

- One place to update when a question settles; no plan to fall out of step with its spec.
- Progress is queryable (`bd ready`, `bd blocked`) and survives across sessions and machines.
- A spec has to be specific enough to work from without a plan: each phase names its gate, the
  files or types it touches, and what it leaves out. A phase that cannot be stated that way is not
  ready for a bead.
- Rejected: keeping plans but shortening them (they still duplicate the spec), and putting
  decisions in bead descriptions only (beads are hard to read as a whole design and are not
  reviewed as one).

## Related

`docs/specs/README.md`, `docs/roadmap.md`, `docs/agents/issue-tracker.md`. `emberdelve-1fk`.
