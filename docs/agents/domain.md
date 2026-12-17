# Domain Docs

How the engineering skills should consume this repo's documentation.

## Before exploring, read these

- **`AGENTS.md`** — the rules: invariants, locked decisions, guardrails, how work is done. It
  outranks everything else here.
- **`CONTEXT.md`** — the glossary. What the domain nouns mean and which synonyms to avoid.
- **`docs/roadmap.md`** — the current milestone and its phases, so you know which spec is live.
- **The spec for the work** in `docs/specs/`, named by the bead you are working from.
- **`docs/adr/`** — decisions that touch the area you're about to work in.
- **`docs/notes/`** — how the subsystem you'll touch works, and the measured numbers behind it.

This is a **single-context** repo. There is no `CONTEXT-MAP.md`: the Java server in `server/` and
the Godot client in `godot/` share one vocabulary, and splitting the glossary along that line would
duplicate every term that crosses the wire.

If a file listed here doesn't exist yet, proceed silently: don't flag its absence and don't propose
creating it upfront. `/domain-modeling` (reached through `/grill-with-docs` and
`/improve-codebase-architecture`) creates ADRs lazily, when a decision actually gets made.

## File structure

```
/
├── AGENTS.md               ← project rules (CLAUDE.md imports this)
├── CONTEXT.md              ← glossary
├── docs/
│   ├── roadmap.md          ← where the project stands; which document wins
│   ├── specs/              ← one spec per milestone: decisions and settled questions
│   ├── adr/                ← architectural decisions
│   ├── notes/              ← how each subsystem works, with its measurements
│   ├── playtest-findings.md← dated observations from play
│   ├── milestones/         ← gate evaluations (and the M0 build plan)
│   ├── evidence/           ← played sessions kept as proof and replay fixtures
│   ├── agents/             ← this directory: skill configuration
│   └── archive/            ← retired plans; history, never instructions
├── server/                 ← Java 25, Gradle; authoritative
└── godot/                  ← Godot 4.7 client; renders what it's told
```

## Use the glossary's vocabulary

When your output names a domain concept (an issue title, a test name, a hypothesis, a refactor
proposal), use the term as `CONTEXT.md` defines it. Don't drift to a synonym the glossary explicitly
avoids; several of them are avoided because the drift caused a real bug.

If the concept you need isn't in the glossary, that's a signal: either you're inventing language the
project doesn't use, or there's a genuine gap worth noting for `/domain-modeling`.

## Where a skill's output goes

| A skill produces | It goes |
|---|---|
| A PRD, design or milestone plan | A spec in `docs/specs/` plus an epic in beads (`docs/specs/README.md`) |
| A decision worth keeping | An ADR in `docs/adr/` (`docs/adr/README.md` says what earns one) |
| Implementation tasks | Child beads under the epic, each naming the spec section that decides it |
| An explanation of how something works | The subsystem's note in `docs/notes/` |
| A playtest observation | `docs/playtest-findings.md`, and a bead if it needs work |
| A step-by-step plan | Not a file. Put it in the bead's `--design` field or the spec's phase section (ADR-0014) |

## Flag conflicts, don't route around them

`AGENTS.md` § Invariants and § Locked decisions are the load-bearing ones. If your output
contradicts an invariant, stop and say so: those are listed precisely because each is expensive to
unwind. If it contradicts an ADR or a locked decision, surface it explicitly rather than silently
overriding:

> _Contradicts ADR-0003 (the DM is two models) — but worth reopening because…_

When documents disagree, `docs/roadmap.md` § Done says which wins.
