# Emberdelve — Agent Rules

An AI Dungeon Master. A Java server owns the dice, the rules and every fact about the world; a Godot
desktop client renders what the server tells it; two language models narrate and call validated
tools. **Where the project stands and what is next: `docs/roadmap.md`.**

This file is the rules: what every change must respect, wherever it lands. How each subsystem works
lives in `docs/notes/`, decisions and their reasons in `docs/adr/`, and the vocabulary in
`CONTEXT.md`. Keep this file short. A new rule goes here; a new explanation goes in a note.

## Before you start

1. `bd ready`, then `bd show <id>` and `bd update <id> --claim`. The bead holds the acceptance
   criteria and names the spec section that decides it.
2. Read that spec in `docs/specs/`, the ADRs for the area, and the note for anything you will touch
   (`docs/notes/README.md` has the table). Use the words `CONTEXT.md` defines.
3. If what you are about to do contradicts an invariant, a locked decision or an ADR, stop and say
   so. Do not route around it.

| Where | What it holds |
|---|---|
| `docs/roadmap.md` | Current milestone, phases, done and ahead, which document wins |
| `docs/specs/` | One spec per milestone: the decisions, settled questions, phases (`README.md` says how) |
| `docs/adr/` | Decisions that outlive a spec |
| `docs/notes/` | How a subsystem works and the numbers behind it |
| `docs/playtest-findings.md` | Dated observations from play, and what became of each |
| `docs/milestones/` | Gate evaluations: the signed answer to each milestone's question |
| `docs/evidence/` | Played sessions kept as proof and replay fixtures |
| `docs/agents/` | How the engineering skills map onto this repo (beads, labels, domain docs) |
| `docs/ai-dm-system-design.md` | The long-range design. History on ordering, not a plan |
| `docs/archive/` | Retired documents. Read for history; never execute |

**Precedence:** this file beats any spec until the spec is approved and its "what this changes in
AGENTS.md" section has been applied; an approved spec beats `docs/ai-dm-system-design.md`; between
milestone documents, the later gate wins (`docs/roadmap.md`).

---

## Invariants — do not violate these

Each one is expensive to unwind. They are not style preferences.

1. **The server is authoritative.** The client never computes a roll, a hit, a legal move, or a
   death. It renders what it is told, including the legal sets (ADR-0001).
2. **No singleton player.** `List<PartyMember>`, always, even with one member. Every action carries
   an `actorId`.
3. **Game state never lives in a Control or Node3D.** It lives in `Table`; chrome and world both
   subscribe. Breaking this rebuilds the world on a chrome redraw.
4. **Each 3D world is created once:** the dungeon, and from M6 phase 4 the region map (M6 spec
   §8 Q7). Neither is rebuilt on a chrome redraw or a crossing; one is shown at a time.
5. **`RollResult.faces` is a `List<Integer>`.** Never collapse it to a total: the UI animates each
   die, and crits key off the natural d20.
6. **Roll results are logged as events.** Never replay by re-rolling from a seed.
7. **Every LLM-facing enum is closed and validated server-side.** No free-form model string reaches
   the engine or the renderer. Tools use `strict: true`. Free text may enter the *prompt*
   (`assert_fact`, `place_marker`); nothing else (ADR-0004).
8. **Every state change is an event, and state is only a fold over the log.** No setter, no `put`,
   no second write path. If a change did not emit an event, it did not happen (ADR-0002).
9. **Modern Java only:** records, sealed interfaces, pattern matching, virtual threads. No Spring,
   no `AbstractXFactory`, no mutable POJOs with getters and setters.
10. **Do not add tools, entity types, props, or rules** beyond what this file lists, unless an
    approved spec says so and its changes to this file have been applied.

## Locked decisions

Settled in review. Do not silently revisit these; reopen one with a new ADR.

| Area | Decision |
|---|---|
| Client | Godot 4.7 desktop client (ADR-0006). The web client is gone |
| Look | Stylized 3D at native resolution with KayKit-class meshes, linear filtering and real lights. Keep figures and the combat grid legible. |
| Camera | Bounded perspective orbit and wheel zoom in exploration. Four orthographic isometric corners in combat. Q/E and quiet-bar buttons recover diagonals. ADR-0016 |
| Assets | KayKit: Adventurers Knight, Skeletons Warrior, the Dungeon kit, and for M6 KayKit hex and nature pieces. Each kit in its own folder (`docs/notes/characters.md`) |
| LLM provider | Venice.ai, OpenAI-compatible, one key (ADR-0007) |
| The DM | Two models: tools on `DM_MODEL_TOOLS`, prose on `DM_MODEL_PROSE`, dress on `DM_MODEL_DRESS`. Config strings, never literals (ADR-0003) |
| Narration | A text channel with inline `[[speaker]]` markers, not a tool (ADR-0004). The parser decides who speaks (ADR-0015) |
| TTS | ElevenLabs Flash v2.5 behind `TtsClient`, synthesised server-side. OS TTS is the placeholder |
| Determinism | Real DM discretion. `ScriptedDiceRoller` behind `--demo` for reproducible tuning |
| Combat voice | Dramatic beats only: kills, crits, and the enemy's turn |
| Old logs | A log at an older `Event.SCHEMA_VERSION` is refused, never upgraded (ADR-0002) |
| Build | Gradle with the Kotlin DSL, JDK 25 toolchain |

## The failure mode to watch for

The load-bearing dependency is **tool-calling reliability**, not prose quality and not price. A
model that narrates a skeleton and forgets `spawn_entity` produces a skeleton that is vividly
described and never appears, with no error. When the world does not match the narration, suspect a
dropped tool call before you suspect the renderer.

## The DM's models

Current pick, signed 2026-12-13 on three played sessions (ADR-0008):

```
DM_MODEL_TOOLS=claude-haiku-5-5      DM_REASONING_EFFORT_TOOLS=none
DM_MODEL_PROSE=claude-opus-5-5       DM_REASONING_EFFORT_PROSE=low
```

A model enters a slot on a **played session**, not a benchmark, and its tail matters more than its
median. Narration stays on one model. Never set Claude's thinking to `disabled`; use a low effort.
Reasoning, disqualifications and the numbers: `docs/notes/models.md`.

## Hardcoded shortcuts — implement exactly these, do not "improve" them

| Shortcut | Value |
|---|---|
| Rooms | A generated five-room site per delve. The authored five (`content/rooms/crypt.json`, `gallery.json`, `chapel.json`, `undercroft.json`, `vault.json`) behind `--site authored` |
| Occupants | One theme a generated site (`Theme`, M5): undead (skeletons, zombies), goblins (goblins, a hobgoblin for two slots) or beasts (one kind a room: wolves, giant bats, giant rats), within the skeleton budget. The hoard's brute is the skeleton golem. Ghoul, ooze, spider, ogre and owlbear are debug bar only |
| Region | From M6 phase 1: a generated hex region per session, 37 hexes (the start and three rings), three generated sites (two known at the start, one found on the road), a safe start hex with no services, `RegionRules` checked on every one. Hardcoded lore names one required site; the `WATCH` clock is its deadline (M6 spec §3) |
| Road fight | From M6 phase 3: a one-room outdoor clearing from the room generator, KayKit ground and a solid edge that never reads as an exit |
| Pursuit | Entering a room with a living enemy that fled starts combat even after a detour. Wary occupants alone do not trigger it (M6 §11) |
| Party | `List<PartyMember>` containing one member |
| Fighter | Level 3 Champion (M5 phase 3a): AC 17, HP 28, speed 30ft, STR 16 (+3), proficiency +2; +5 to hit and 1d8+3 slashing are derived from the stat block |
| Rogue | Level 3 Thief, picked on the title screen: AC 14, HP 24, speed 30ft, DEX 16 (+3); +5 to hit and 1d6+3 piercing, finesse. Features arrive with `m5c.17` |
| Skeleton | SRD 5.2.1 (M5 phase 3a): AC 14, HP 13, +5 to hit, 1d6+3, speed 30ft, a shortbow it does not yet use |
| Brute | AC 13, HP 16, +4 to hit, 1d8+2 damage, speed 30ft |
| Ghoul | AC 12, HP 22, +4 to hit, 1d4+2 claw, DC 10 CON or paralyzed; debug bar only (M5 phase 2) |
| Zombie, goblin, hobgoblin, ogre | SRD 5.2.1 stat blocks and traits (Undead Fortitude, Nimble Escape, Pack Tactics); debug bar only until each has a model (M5 phase 3a) |
| Attack resolution | `d20 + bonus >= AC`; nat 20 doubles dice. No crit tables, no resistances |
| Skill check DCs | A 5-value enum only: 5 / 10 / 15 / 20 / 25 |
| Voices | Voice IDs in config, chosen by entity **kind** |
| System prompt | `prompts/dm.md`, loaded at boot |
| Errors | No recovery: log, and surface a visible error toast |

M5 changed the cast rows as its phases landed (its spec §13); the table stands as of its gate. Retired at the M2 gate and **not to be restored:** `GameRepository`, in-memory event lists,
an uncompacted transcript (the window is `WINDOW_TURNS = 6` plus an engine-owned projection).
**Still deliberately absent:** Postgres, resume from a log, snapshotting, schema migrations, party
splits, and fleeing (exits are illegal in combat). M6 adds getting lost, supplies, towns, shops and
an economy to the list (its spec §6).

## LLM tools — exactly these eleven, and the stance pass's one

On the **mechanics** pass: `roll_check` (skill and difficulty enums), `reveal_prop` (this room's
hidden prop ids), `spawn_entity` (kind `skeleton` only), `start_combat`, `use_exit` (this room's
exits; withheld in combat), `move_entity` (living `entitiesHere()`, this room's bounds), `use_item`
(`potion`, `torch`; withheld in combat, where a potion is the player's bonus action through the
combat bar; withheld at zero, and for the torch when LIGHT is empty), `rest`
(withheld in combat and with a living hostile in the room), `take_prop` (this room's takeable ids;
withheld when none remain).

On the **reconcile** pass only: `reveal_prop`, `spawn_entity`, `start_combat`, `assert_fact`,
`place_marker`, `move_entity`. No dice there; the outcome is already narrated. A tool belongs in
reconcile when a false positive is cheap and the narrator holds the information: walking to a pillar
is; leaving the room or taking the objective is not.

Invalid calls are rejected with a structured error; the model retries once, then the turn degrades
to narration only. `assert_fact`'s `anchor` and `place_marker`'s `tag` are closed enums like every
other argument.

On the **stance** pass (M5 phase 4, spec §8), before each enemy round: `set_stances` only, one
closed stance per living hostile (`press`, `hold`, `protect`, `fall_back`, `flee`) and a ward from
the hostiles here. It has a 1.5s deadline and no retry: a miss leaves every monster on its role,
and `StanceSet` records what was played either way. `DM_STANCES=off` turns the pass off.

## Anti-goals

These are the things most likely to eat a week.

- **Do not build a rules engine** ahead of its phase. M5 built a condensed, SRD-shaped one in
  phases, and its phase 5 (terrain) is deferred. A condition, a reaction or a rule that no spec has
  reached does not arrive early; build the phase in front of
  you, not the long tail (design §17 risk 7).
- **Do not tune lighting and post-processing for more than one evening.** Timebox it.
- **Do not generate past the authored site's shape.** Five rooms, a tree, one objective,
  `SiteRules`. A sixth room, a second objective or a new prop type is a design change. A region's
  shape is M6's (37 hexes, three sites, `RegionRules`); a fourth site is a design change too.
- **Do not build save/load.** Sessions are written for replay; nothing resumes from one.
- **Do not optimize, and do not generalize** past what the current milestone needs.
- **Do not build a character sheet UI.** HP and AC as text is enough.
- **Do not propose latency work on the DM path unprompted.** The gate is multi-turn consistency,
  not speed (`docs/notes/latency.md`).

---

## How work is done

- **Beads is the only tracker.** No TodoWrite, no markdown checklists, no GitHub Issues. Commands
  and conventions: `docs/agents/issue-tracker.md`, including what to do in a session without `bd`.
- **Specs hold decisions, beads hold work, and there are no plan documents** (ADR-0014). A new
  milestone starts as a spec, reviewed one question at a time, then an epic with a child bead per
  phase. Work you find along the way is a new bead, not scope on the current one.
- **Measured, not guessed.** A claim about feel, latency or a model needs a played session or a
  number, and says how it was measured. One observation is a finding, not a rule.
- **A fault found in play becomes a test.** Every session writes itself to `server/sessions/`. Copy
  the one that shows the fault into `server/src/test/resources/sessions/` or `docs/evidence/` and
  make it replay before you fix it.
- **Keep the docs true as you go.** Changed how a subsystem works: update its note. Settled a spec
  question: write the answer into the spec. Passed a gate or merged a phase: update
  `docs/roadmap.md`. Found something in play: `docs/playtest-findings.md`, and a bead if it needs
  work. Only a new *rule* comes here.
- **Commits** say what changed in plain words and name the bead: `Dress pass: seeded premise
  (emberdelve-m1s.7)`. One bead per commit where practical. Do not commit, push or sync beads unless
  asked (the conservative profile below).

## Style

- **Java:** see invariant #9. Immutable records for data, sealed interfaces for closed sets,
  exhaustive `switch`. Prefer a small pure function and a test to a new class hierarchy.
- **GDScript:** state lives in `Table` (invariant #3); nodes render and send intents. A thing with
  nothing behind it must not shadow a thing that has something behind it when picking.
- **Prompts** (`server/src/main/resources/prompts/`): terse instructions win. Writing more about
  brevity made narration longer. Measure before believing a prompt edit helped, and keep the prompt
  in agreement with the parser.
- **Docs:** plain declarative sentences; state a decision as a decision; give a number with how it
  was measured; use `CONTEXT.md`'s terms. Name the type, file or config key so a rule is greppable.

## Commands

```bash
cd server && ./gradlew test                              # the whole suite, with replayed sessions
cd server && ./gradlew run                               # server on :7070, a generated site per delve
cd server && ./gradlew run --args='--site authored'      # the authored five
cd server && ./gradlew run --args='--demo'               # scripted dice, reproducible
cd server && ./gradlew run --args='--generate 7'         # pin the generated site to seed 7
cd server && ./gradlew run --args='--dump 7'             # print site 7 as text: no key, no server
cd server && ./gradlew run --args='--measure-dress 20'   # dress seeds 1-20, count failures
cd server && ./gradlew run --args='--replay <file.jsonl>'  # replay a session offline; exit 0 if identical
cd server && ./gradlew recordFixture                     # re-record crypt-fight.jsonl after a schema bump
cd server && ./gradlew sim                               # the M5 combat tuning harness
cd godot && ./test.sh                                    # client tests; finds Godot.app if godot is not on PATH
cd godot && godot .                                      # the editor
```

Both test suites are the quality gate. After a schema bump, re-record the fixture and copy a new
played session into the suite; never migrate an old log.

## Secrets

`VENICE_API_KEY` and `ELEVENLABS_API_KEY` come from a gitignored `.env` (`.env.example` documents
every key). Never commit a key. Never log one.

## Agent skills

This repo uses the [engineering skills](https://github.com/mattpocock/skills): `/grill-with-docs`
and `/implement` are the entry points; `/tdd`, `/triage`, `/wayfinder`, `/domain-modeling` and
`/review` are reached from there or invoked directly. Every skill's "issue tracker" is beads.
`docs/agents/` maps them onto this repo; read `docs/agents/domain.md` before exploring.

<!-- BEGIN BEADS INTEGRATION v:1 profile:minimal hash:970c3bf2 -->
## Beads Issue Tracker

This project uses **bd (beads)** for issue tracking. Run `bd prime` to see full workflow context and commands.

### Quick Reference

```bash
bd ready              # Find available work
bd show <id>          # View issue details
bd update <id> --claim  # Claim work
bd close <id>         # Complete work
```

### Rules

- Use `bd` for ALL task tracking — do NOT use TodoWrite, TaskCreate, or markdown TODO lists
- Run `bd prime` for detailed command reference and session close protocol
- Use `bd remember` for persistent knowledge — do NOT use MEMORY.md files

**Architecture in one line:** issues live in a local Dolt DB; sync uses `refs/dolt/data` on your git remote; `.beads/issues.jsonl` is a passive export. See https://github.com/gastownhall/beads/blob/main/docs/SYNC_CONCEPTS.md for details and anti-patterns.

## Agent Context Profiles

The managed Beads block is task-tracking guidance, not permission to override repository, user, or orchestrator instructions.

- **Conservative (default)**: Use `bd` for task tracking. Do not run git commits, git pushes, or Dolt remote sync unless explicitly asked. At handoff, report changed files, validation, and suggested next commands.
- **Minimal**: Keep tool instruction files as pointers to `bd prime`; use the same conservative git policy unless active instructions say otherwise.
- **Team-maintainer**: Only when the repository explicitly opts in, agents may close beads, run quality gates, commit, and push as part of session close. A current "do not commit" or "do not push" instruction still wins.

## Session Completion

This protocol applies when ending a Beads implementation workflow. It is subordinate to explicit user, repository, and orchestrator instructions.

1. **File issues for remaining work** - Create beads for anything that needs follow-up
2. **Run quality gates** (if code changed) - Tests, linters, builds
3. **Update issue status** - Close finished work, update in-progress items
4. **Handle git/sync by active profile**:
   ```bash
   # Conservative/minimal/default: report status and proposed commands; wait for approval.
   git status

   # Team-maintainer opt-in only, unless current instructions forbid it:
   git pull --rebase
   bd dolt push
   git push
   git status
   ```
5. **Hand off** - Summarize changes, validation, issue status, and any blocked sync/commit/push step

**Critical rules:**
- Explicit user or orchestrator instructions override this Beads block.
- Do not commit or push without clear authority from the active profile or the current user request.
- If a required sync or push is blocked, stop and report the exact command and error.
<!-- END BEADS INTEGRATION -->
