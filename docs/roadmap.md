# Roadmap

Where Emberdelve stands, what each milestone settled, and what comes next. **Update this file when a
gate passes, a milestone starts, or a phase merges.** Work items live in beads (`bd ready`); this
file names the epics, not the tasks.

*Last updated 2026-12-14.*

## Now

**Current milestone: M5, the rules engine.** Gate question: *is a fight a decision, or a dice race?*
Spec: `docs/specs/2026-12-12-m5-combat-rules-design.md` (draft; its review questions are settled).
Epic: `emberdelve-m5c`.

| Phase | What | State |
|---|---|---|
| 0 | The declare → windows → resolve seam, and the Java tuning harness (`./gradlew sim`) | Merged (PR 5). Close `emberdelve-m5c.1` |
| 1 | The 5e core on the existing cast: economy, Dash, Disengage, Dodge, Shove, opportunity attacks, advantage | Merged (PR 8). Harness figures in `docs/evidence/m5-phase1-harness.md` |
| 2 | Saves, conditions, effects, concentration; the roster grows to twelve | Not started |
| 3 | The four classes as pregens; spells and areas; pregen choice on the title screen | Not started |
| 4 | Roles and the stance layer; `FLEE` through a door | Not started |
| 5 | Terrain as a seam for the generator | Only if the generator's room templates are ready |

The M5 gate is played after phase 4, in the real client: two sessions, two classes (spec §11).
Until the spec is approved and its §13 is applied, `AGENTS.md` still holds the M0 combat rules.

**Also open, outside M5:**

- **A reason to search** (`emberdelve-0sg`): a takeable cache in a generated alcove. In PR 7 (branch
  `claude/project-thread-npim1a`).
- **The look and new settings:** Blender tile sketches and a village and mine pass, on branch
  `claude/project-thread-week88` (`tools/blender/README.md` there). No spec yet.
- **Playtest leftovers:** standalone beads, `bd list --status=open`. Findings without work are in
  `docs/playtest-findings.md`.

## Done

Each milestone is a question, not a feature list, and ends with a signed answer in its evaluation.
The numbers are names, not order: M1's second half landed after M4.

| | Gate question | Verdict | Evaluation | What it handed forward |
|---|---|---|---|---|
| **M0** | Does this feel like a DM running a game? | PASS 2026-08-20 | `milestones/m0-evaluation.md` | Multi-turn consistency is the metric, not latency |
| — | Godot replaces the web client (parity gate) | PASS 2026-08-23 | `specs/2026-08-21-godot-client-design.md` | ADR-0006 |
| **M2** | Can a fault found in play be turned into a test? | PASS 2026-09-05 | `milestones/m2-evaluation.md` §8 | The spine: event log, fold, replay |
| **M3** | Is a room a place you can leave and come back to? | PASS 2026-09-06 | `milestones/m3-evaluation.md` §8 | Rooms in one world frame; visible is not addressable |
| **M4** | Can you lose a delve, and does losing it sting? | PASS 2026-09-13 | `milestones/m4-evaluation.md` §8 | Clocks, attrition, endings; the doubt window still unreached |
| **M1** | Can the world be made rather than authored? | PASS 2026-12-13 | `milestones/m1-evaluation.md` §7 | Generated sites are the default; nothing hidden was found and no door was faced hurt |

M1 passed with two rows unmet, by the player's call: nothing hidden was found (`emberdelve-0sg`) and
no door was faced hurt (`emberdelve-8xh`). A plain `./gradlew run` now draws a generated site per
delve; `--site authored` boots the authored five, which the fixtures replay in.

**When documents disagree,** the later gate wins: M0 < M2 < M3 < M4 < M1. `AGENTS.md` beats every
spec until a spec is approved and its "what this changes in AGENTS.md" section has been applied, and
beats `docs/ai-dm-system-design.md` always.

### What M0 was for

M0 was a **gate, not a foundation.** Everything that contributed to *feel* was in scope; everything
that contributed to *correctness, scale or persistence* was hardcoded on purpose, and much of it has
been thrown away as intended. M2 built the foundation M0 deliberately skipped: state is a fold, the
log is durable, the context is bounded. M3 retired the one-room shortcut and M1 the authored site.
The rest of M0's shortcuts (one skeleton stat block, forty lines of attack resolution) stand until
M5 replaces them. If you are generalising the *rules* or the *content* outside a milestone that asks
for it, stop.

## Ahead

In the order `docs/ai-dm-system-design.md` §15 lists them. The order is not settled; each becomes a
spec when it is next.

1. **M5: content, the rules engine and the stance layer, together.** In progress, above.
2. **Persistence and resume.** Snapshotting and schema migration arrive with it; until then an old
   log is refused (ADR-0002).
3. **Campaign layer.** Session-zero intake, arc skeletons, the quest graph, the synthesis worker,
   the persistent antagonist (design §10).
4. **Encounter depth.** Terrain in the scene schema, encounter templates, composition rules,
   objective-based encounters (design §10). M5 phase 5 is its seam.
5. **An open map for each site.** Decided by Hampton on 2026-12-15, planned as M7 or M8. A site
   becomes one continuous space under fog of war, explored without clicking from room to room.
   It comes after M5, whose line of sight and cover it builds on, and after the art and chrome
   work and the start of the overworld. It replaces the room as the unit of play: where the
   server files the party, creatures, facts and props; what ticks the clocks, wakes occupants
   and starts narration (today a crossing); combat bounds and fleeing; the DM's room-shaped
   prompt and per-room tool enums; and the client's per-room camera, picking and lighting
   (ADR-0009 to ADR-0011). An event schema bump. Needs a spec before it starts.

Not yet placed in that order: **new settings and the look**, a village and a mine sketched in
Blender on the `week88` branch. It needs a spec before it gets a place here.

Deferred work and the condition that brings each back: `docs/ai-dm-system-design.md` §16.
