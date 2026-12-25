# Roadmap

Where Emberdelve stands, what each milestone settled, and what comes next. **Update this file when a
gate passes, a milestone starts, or a phase merges.** Work items live in beads (`bd ready`); this
file names the epics, not the tasks.

*Last updated 2026-12-24.*

## Now

**M6, the overworld, is underway.** Hampton approved the [M6 spec](specs/2026-12-16-m6-overworld-design.md)
on 2026-12-16. The camera decision that its client phase needed is settled.
Epic `emberdelve-m6o` began with [one hero across delves](evidence/m6/phase-0.md).
In phase 0, DESCEND AGAIN after extraction takes the same party to another site.
After the [woodland trial](evidence/m6/woodland.md), Hampton expanded
[phase 1](specs/2026-12-16-m6-overworld-design.md#5-order-of-work) to a playable
37-hex region. [Phase 1A](evidence/m6/phase-1a.md) generates and records the Vale
on the server. In [phase 1B](evidence/m6/phase-1b.md) Hampton crossed five times
without noticing the transition. [Phase 1C](evidence/m6/phase-1c.md) recorded two
[regional walks](playtest-findings.md#m6-drowned-vale). Hampton followed clues
from the bridge road towards the mine, then found the dam and the abbey.

**[Phase 1D](evidence/m6/phase-1d.md#hamptons-walk) passed its play check.**
Hampton visited all three entrances and returned to the shore to follow
up on earlier clues. All 912 events matched on replay. Run
`cd server && ./gradlew region` to walk the Vale. The trial ends at the
entrances.

**[Phase 2](evidence/m6/phase-2.md) runs on the server.** The party can follow
the road, turn away from signs, camp and enter the surveyed sites. Both region
endings replay. Run `cd server && ./gradlew sim --args='--region --record'` for
the two scripted journeys. The [harness](evidence/m6/phase-2-harness.md) measures
the deadline and hostile meetings.

**[Phase 3](evidence/m6/phase-3.md) is playable in a local trial.** Run
`cd server && ./gradlew clearing` for a road fight or add `--args='--camp'`
for an interrupted night. A victory returns the party to the same spot on foot.
The [road fight](evidence/m6/cart-road.jsonl) and the
[camp attack](evidence/m6/cart-camp.jsonl) replay identically.
The [region harness](evidence/m6/phase-3-harness.md) now
plays the outdoor fights.

**[Phase 4](evidence/m6/phase-4.md) connects the journey in the normal client.**
Choose a hero and start on foot in the Vale. Press M for the landscape with
survey lines. Run `cd server && ./gradlew expedition` to play without model keys.
In a scripted Godot run the Rogue survived a camp attack, returned to the
abbey and extracted with the reliquary. All 687 events matched on replay.

The integration pass before Phase 5A starts with
[walking during narration](notes/voice.md#on-the-road) from
[Corwin's playtest](evidence/m6/phase-4-corwin.md). The route still stops
at a sign. The next walking order can go through while the DM speaks.
[Isolde’s run](evidence/m6/phase-4-isolde.md) confirmed movement on the road
and inside both sites. With [short combat introductions](notes/voice.md#combat-introductions),
the median wait for the first enemy action fell from 31.43 s in Isolde’s three
enemy-first crossings to 6.44 s in [Wren’s four](evidence/m6/phase-4-wren.md).
Following a [living escapee](notes/combat.md) starts combat again, even
after a detour. The DM names the door and [calls the final blow](notes/voice.md#retreats-and-clearing-victories)
before a clearing returns to the road.
The [DM’s current view](notes/voice.md#who-and-what-is-here) now separates
living opponents from bodies and tracks the solo hero, taken prizes and
the contract through extraction. [Nell’s white marks](notes/room-interiors.md#white-marks-in-the-mine)
lead from the mine entrance to the equipment chest on each layout. The DM
[opens the expedition and reads new clues](notes/voice.md#the-commission-and-inspections)
while the party is free to move. The [travel view](evidence/m6/phase-4.md#shared-travel-controls)
shares the party ring, quiet bar, journal and subtitles with the dungeon.
The Vale now starts preparing room descriptions at first sight. The
[crossing measurements](notes/latency.md#dungeon-crossings) separate
time waiting at the door, building the room, hearing the DM and regaining control.
[Corwin’s three-site expedition](evidence/m6/phase-4-corwin-glm.md)
reached all three objectives and confirmed pursuit and extraction.
Walking opened within 407 ms of each entry click. The
[camp follow-up](notes/voice.md#on-the-road) gives recovery a written
line and checks road narration before it reaches the journal or voice.

[Phase 5A](specs/2026-12-16-m6-overworld-design.md#15-a-wetter-vale-2026-12-24)
adds wetlands, exposed lakebed and reusable environment pieces to the Vale.
[Phase 5B](specs/2026-12-16-m6-overworld-design.md#14-inhabitants-of-the-drowned-vale-2026-12-22)
introduces the first regional creatures on that same journey before the M6 gate.

Hampton signed the [M5.5 gate](milestones/m5.5-evaluation.md) on 2026-12-18 after two generated
delves. Keep the perspective orbit for exploration and orthographic combat
([ADR-0016](adr/0016-bounded-orbit-keeps-a-tactical-view.md)), the [crypt kit](evidence/m55-crypt-kit.md)
and [surroundings](evidence/m55-live-backdrops.md) in authored and generated rooms.

M5's spec is `docs/specs/2026-12-12-m5-combat-rules-design.md`, its evaluation
`docs/milestones/m5-evaluation.md`, its epic `emberdelve-m5c`.

**Carried out of M5** (evaluation §6):

- `emberdelve-m5c.30`: terrain from the generator's room templates (phase 5), deferred. It needs
  its own spec.
- `emberdelve-m5c.31`: healing spells out of combat.
- Whether DeepSeek takes the prose slot: one clean session, not enough to sign.
- The spider figure: Widow is in use, Hunter is the alternative, and the choice is the player's.

**Also open:**

- **The look and new settings:** Blender tile sketches and a village and mine pass, on branch
  `claude/project-thread-week88` (`tools/blender/README.md` there). No spec yet.
- **Jev, a decision model, on the stance pass:** a trial, not a milestone. It has run live
  and in one played session (2026-12-19) with `DM_STANCES=jev`; Hampton is playing on with it.
  Adopting it needs an ADR
  ([spec](specs/2026-12-18-jev-decision-trial-design.md), epic `emberdelve-jev`).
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
| **M5** | Is a fight a decision? | PASS 2026-12-16 | `milestones/m5-evaluation.md` §6 | An SRD-shaped rules engine, level 3 pregens, the stance pass, themed sites; terrain deferred |
| **M5.5** | Does the dungeon feel like a place? | PASS 2026-12-18 | [World presentation](milestones/m5.5-evaluation.md) | Perspective exploration, orthographic combat, taller walls, visible figures and site backdrops |

M1 passed with two rows unmet, by the player's call: nothing hidden was found (`emberdelve-0sg`) and
no door was faced hurt (`emberdelve-8xh`). Since then each generated alcove holds a cache worth
searching for (PR 7, M1 spec §7f). A plain `./gradlew run` now draws a generated site per
delve; `--site authored` boots the authored five, which the fixtures replay in.

**When documents disagree,** the later gate wins: M0 < M2 < M3 < M4 < M1 < M5 < M5.5. `AGENTS.md` beats every
spec until a spec is approved and its "what this changes in AGENTS.md" section has been applied, and
beats `docs/ai-dm-system-design.md` always.

### What M0 was for

M0 was a **gate, not a foundation.** Everything that contributed to *feel* was in scope; everything
that contributed to *correctness, scale or persistence* was hardcoded on purpose, and much of it has
been thrown away as intended. M2 built the foundation M0 deliberately skipped: state is a fold, the
log is durable, the context is bounded. M3 retired the one-room shortcut and M1 the authored site.
M5 replaced the rest of M0's combat shortcuts with a rules engine. If you are generalising the *rules* or the *content* outside a milestone that asks
for it, stop.

## Ahead

Not yet ordered past M6; each becomes a spec when it is next. Item 6, the starting zone and preset
characters in item 5, and the UI and sound lines below came from Hampton's notebook on 2026-12-16.

1. ~~**M5: content, the rules engine and the stance layer, together.**~~ Passed 2026-12-16.
2. ~~**M5.5: world presentation.**~~ Passed 2026-12-18.
3. **M6: the overworld.** A hex region, the watch loop and travel between generated sites, with
   the party carrying what it has from one site to the next (design §9 *The region*). Spec:
   `docs/specs/2026-12-16-m6-overworld-design.md`, approved; epic `emberdelve-m6o`.
4. **Persistence and resume.** Snapshotting and schema migration arrive with it; until then an old
   log is refused (ADR-0002).
5. **Campaign layer.** Session zero, a starting zone or area, preset characters, arc skeletons, the
   quest graph and the persistent antagonist (design §10).
6. **Fronts, clocks and the synthesis agent.** Clocks at campaign scale (`ClockScale.FRONT`
   exists and nothing uses it) and the worker that rewrites the campaign between sessions (design
   §10 *Fronts and clocks*). May fold into the campaign layer when that spec is written.
7. **Encounter depth.** Terrain in the scene schema, encounter templates, composition rules,
   objective-based encounters (design §10). M5 phase 5 (`emberdelve-m5c.30`) is its seam.
8. **An open map for each site.** Decided by Hampton on 2026-12-15, planned as M7 or M8. A site
   becomes one continuous space under fog of war, explored without clicking from room to room.
   It comes after M5, whose line of sight and cover it builds on, and after the art and chrome
   work and the start of the overworld. It replaces the room as the unit of play: where the
   server files the party, creatures, facts and props; what ticks the clocks, wakes occupants
   and starts narration (today a crossing); combat bounds and fleeing; the DM's room-shaped
   prompt and per-room tool enums; and the client's per-room camera, picking and lighting
   (ADR-0009 to ADR-0011). An event schema bump. Needs a spec before it starts.

Not yet placed in that order, and none of them is a milestone with a gate question yet:

- **New settings and the look:** a village and a mine sketched in Blender on the `week88` branch,
  and a model for every M5 hero and monster (`emberdelve-2dk`). Runs alongside the milestones.
- **UI redesign and polish, character sheets, inventory management.** Character sheets and
  inventory are still anti-goals in `AGENTS.md` and deferred in design §16; each needs a spec
  that lifts the rule before it is built.
- **Music, sound effects, visual effects and ambient sound.** Today there is no ambient bed, and
  the braziers burn without a sound (`docs/notes/dice-and-sound.md`).

Deferred work and the condition that brings each back: `docs/ai-dm-system-design.md` §16.
