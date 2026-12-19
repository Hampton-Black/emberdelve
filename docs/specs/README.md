# Specs

One spec per milestone or large feature. A spec holds the **decisions**; beads hold the **work**
(ADR-0014). There are no separate plan documents.

## Index

The status line inside an older spec is what was true when it was written. This table is current.

| Spec | Milestone | State |
|---|---|---|
| [2026-08-20 Procedural dungeon generation](2026-08-20-m1-procedural-generation-design.md) | M1, first half | Built (room generation); dungeon half superseded by the generated-site spec |
| [2026-08-21 Godot desktop client](2026-08-21-godot-client-design.md) | Client migration | Shipped 2026-08-23 |
| [2026-08-22 Chrome direction](2026-08-22-chrome-direction-design.md) | Client chrome | Approved 2026-08-22; prototype built (`emberdelve-gl8`) |
| [2026-08-23 The spine](2026-08-23-m2-spine-design.md) | M2 | Built; gate passed 2026-09-05 |
| [2026-09-05 Traversal](2026-09-05-m3-traversal-design.md) | M3 | Built; gate passed 2026-09-06 |
| [2026-09-10 The delve](2026-09-10-m4-delve-design.md) | M4 | Built; gate passed 2026-09-13 |
| [2026-09-13 M4 site as generator input](2026-09-13-m4-site-as-generator-input.md) | M4 → M1 | Folded into the generated-site spec |
| [2026-09-16 The generated site](2026-09-16-m1-generated-site-design.md) | M1 | Built; gate passed 2026-12-13; the alcove cache (§17) built after it |
| [2026-12-12 The rules engine](2026-12-12-m5-combat-rules-design.md) | M5 | Built through phase 4; gate passed 2026-12-16; phase 5 deferred (`emberdelve-m5c.30`) |
| [2026-12-13 Chrome: Ember & Filigree](2026-12-13-chrome-ember-and-filigree-design.md) | Client chrome | Approved 2026-12-16; amends the 2026-08-22 chrome direction (`emberdelve-chr`) |
| [2026-12-14 CI/CD](2026-12-14-ci-cd-design.md) | Tooling | CI built; no releases yet, by the owner's choice |
| [2026-12-16 World presentation](2026-12-16-m55-world-presentation-design.md) | M5.5 | Built; gate passed 2026-12-18; camera in ADR-0016 |
| [2026-12-16 The overworld](2026-12-16-m6-overworld-design.md) | M6 | Approved; epic `emberdelve-m6o` |
| [2026-12-18 Jev decision trial](2026-12-18-jev-decision-trial-design.md) | Trial beside M6 | Draft; groundwork built, not yet run live; epic `emberdelve-jev` |

Milestone order and what each gate handed forward: `docs/roadmap.md`.

## How a spec works

1. **Name.** `docs/specs/YYYY-MM-DD-<short-name>.md`, dated the day it was drafted. The date stays
   when the spec is revised.
2. **Header.** The gate question (a milestone asks a question, not a feature list), a `**Status:**`
   line (Draft, Approved, Built, Superseded by …), and what it supersedes or builds on.
3. **Body.** Why now; what exists today; scope in and out, with reasons; the shape of the change
   (types, events, files); what is recorded or measured; an *Order of work* section of phases, each
   with its own gate; what the spec does not build; and what approving it changes in `AGENTS.md`.
4. **Open questions.** Numbered, reviewed one at a time (`/grill-with-docs`): the question, a
   recommendation, the pushback, then the settled answer and its date, kept in place. A spec is
   ready to approve when none is open.
5. **Beads.** Approving a spec opens an epic for it (`bd create --type=epic`) with the gate as its
   acceptance criteria. Each phase gets a child bead when it starts, naming the spec section that
   decides it, rather than a plan file. Work found along the way is a new bead, not a new section.
6. **Revisions.** When play or building changes an answer, edit the spec and say so in a dated
   section (the M1 spec's §16 is the model). When a whole spec is replaced, the new one says what it
   supersedes and the old one stays.
7. **After the gate.** The verdict goes in `docs/milestones/m<n>-evaluation.md`. Rules the spec
   changes move into `AGENTS.md`; lasting decisions become ADRs; the roadmap is updated.

A step that is large or touches code nobody has read recently can get a written approach: put it in
the spec's phase section or the bead's `--design` field first. A separate file is the last resort,
and lives next to the spec as `<spec-name>-<phase>.md`.
