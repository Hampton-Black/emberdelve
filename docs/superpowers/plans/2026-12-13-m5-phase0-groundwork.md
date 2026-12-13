# M5 phase 0 — the seam and the harness

**Status:** Built, 2026-12-13. All seven questions in §7 settled the same day; seam and harness on this branch, gate met (`docs/evidence/m5-phase0-harness.md`). Implements `docs/superpowers/specs/2026-12-12-m5-combat-rules-design.md` §11
*Phase 0*, which §14 Q1 settled to run alongside M1. Nothing in this plan changes a number a player
sees, an event, or `Event.SCHEMA_VERSION`.

Section numbers are this document's unless named otherwise (*spec §9*, *M4 §5a*).

---

## 1. What phase 0 is, in the spec's own words

> Open declare → windows → resolve in `CombatEngine` with an empty window list. Add the kept die to
> `RollResult`. Build the Java sim harness (§9) and check it against the Python sim's M4 tables with
> the free-approach turn switched on, then switch it off.
> *Gate:* every existing replay identical; harness matches the Python numbers. Closes `q8o`.

Three deliverables, then, and nothing else:

1. **The seam.** `CombatEngine`'s attack (and, if §7 Q5 says so, its move) is split into declare,
   windows and resolve. The window list is always empty, so every roll, event and diff comes out in
   the same order as today.
2. ~~**The kept die.**~~ Moved to phase 1 (§7 Q6).
3. **The harness.** A Java program that runs the real `GameEngine` and `CombatEngine` with
   `RandomDiceRoller` and a scripted hero, no model and no socket, and prints the tables M4 §5a and
   M1 §7c are written from.

---

## 2. What changed since the spec was written

- **`q8o` is already closed, by PR 3.** `m4-attrition-sim.py` on `claude/project-thread-jnzt20` now
  defaults to no approach turn and keeps the old figures behind `--approach`. So the harness no
  longer closes `q8o`; it **confirms** PR 3's corrected numbers with a second implementation. The
  cross-check reads the PR 3 copy of the sim, not `main`'s, which still has the old default.
- **The reference numbers** (PR 3's sim, run 2026-12-13, fighter HP 20):

  | Ladder | Dropped from full | 50% at | Doubt window | Survives at 5 hp |
  |---|---|---|---|---|
  | 2 mobs | 3.3% | 6 | 5–9 | 40.7% |
  | 3 mobs | 23.8% | 13 | 12–18 | 11.5% |
  | 1 brute | 15.0% | 9 | 8–14 | 29.2% |
  | brute + 2 mobs | 70.9% | 20 | none | 1.6% |

  Careful three-fight delve lost 46.7%; greedy five-fight delve lost 94.0%.
- **One stat disagrees.** The Python brute has DEX 0; `content/entities/brute.json` gives Brakk
  DEX +1. The harness reads content, so a brute now ties the fighter on initiative modifier and the
  tie goes to the player. Expected effect: under half a point on the brute rows. Reported, not
  patched in either file.

### Collisions with work in flight

| Work | Touches | Overlap with phase 0 |
|---|---|---|
| PR 3 (`claude/project-thread-jnzt20`, unmerged) | `GameEngine`, `ReplayRunner`, `EntityDefinition`, the Python sim | **None in the same files** as the seam. The harness spawns through `GameEngine.spawnHostile`, which PR 3 changes to draw names; names do not affect a number. A rebase after PR 3 merges should be clean |
| M1 step 1 plan (`claude/project-thread-7zh9wm`) | `SiteRules`, a schema bump to 4 | None. Phase 0 adds no event and does not bump the schema |
| Planned wall-torch / ALERT bead | Room lighting, ALERT spawns | None. The harness runs fights, not clocks |

This branch is `main` plus PR 2's spec (merged in, one file), so it merges cleanly behind either PR.

---

## 3. The seam

### 3a. Shape

```java
// dm.engine — package-private
sealed interface Window permits Window.LeavesReach, Window.AttackRolled, Window.DamageLanding { … }
record Declared(…)                  // what the action would do up to its first random step
List<Reaction> ask(Window window)   // phase 0: always List.of()
```

`attack(actorId, targetId, sink)` becomes:

1. **declare** — today's legality checks (`requireActive`, `actionAvailable`, `legalTargets`),
   unchanged messages, returning a `Declared` value.
2. **roll** the attack, exactly as now.
3. **window** `AttackRolled` → `ask` → empty.
4. **roll** damage on a hit, exactly as now.
5. **window** `DamageLanding` → `ask` → empty.
6. **resolve** — the same single `AttackResolved` append, the same diffs, the same beat.

`moveTo` (if Q5 says so) walks the path square by square and asks `LeavesReach` for each foe whose
reach the mover leaves. Empty answers mean it appends the one `EntityMoved` it appends today.

### 3b. What must not change

- The order of `dice.roll` calls, which is the order `ReplayDiceRoller` hands rolls back.
- Exactly one `AttackResolved` per swing and one `EntityMoved` per move.
- Every `IllegalArgumentException` message — `ToolDispatcher` and the client surface them.
- `CombatView`. No new field.

### 3c. Tests

- The whole suite, unchanged, including the four replays it already runs (`crypt-fight.jsonl`,
  `session-m4-delve.jsonl`, `session-m4-extract.jsonl` and the M3 traversal session).
- `CombatSeamTest` (new): a recording window hook proves each window is asked once, in order,
  with the right actor and target, on a hit, a miss and a kill; and that a move past an adjacent
  foe asks `LeavesReach` (Q5). The hook is a test seam, not a public API.

---

## 4. The kept die

Today `AbstractDiceRoller` already puts the kept d20 first and the discarded one second, and
`natural()` reads `faces.getFirst()`. Nothing in the game rolls with advantage yet (only
`DiceRollerTest` does). So the spec's concern, that `natural()` must read the kept die, is met by
convention rather than by a field. Q6 decides whether to keep the convention or make it explicit.

---

## 5. The harness

### 5a. Where it lives and how it runs

`server/src/test/java/dm/sim/` (test sources, like `FixtureRecorder`), run by a new Gradle task:

```bash
cd server && ./gradlew sim                    # every table, PR-3 sample sizes
cd server && ./gradlew sim --args='--quick'   # a tenth of the samples, for a sanity check
```

| File | Does |
|---|---|
| `Harness.java` | Builds a `GameEngine` on a room, spawns the hero and foes, runs one fight to the end through `CombatEngine` (`start`, hero turns from a policy, `runAutomaticTurns` with a no-op beat). Returns hit points left |
| `HeroPolicy.java` | The scripted player (Q3). Close on the target, swing, end turn |
| `Arena.java` | A synthetic open room with the foes placed (Q1) |
| `Ladder.java` | The four M4 ladder rows and the two delve plans, read from content stats |
| `Tables.java` | Survival, doubt window, dropped-from-full, survives-at-5, delve (Q4) — the same definitions as the Python functions of the same names |
| `SimMain.java` | Prints the report and writes it to `docs/evidence/m5-phase0-harness.md` |
| `HarnessCrossCheckTest.java` | JUnit, small samples, fixed seed: each ladder row's dropped-from-full within tolerance of §2's table (Q7) |

One `ContentLoader` is shared; each fight gets a fresh `EventLog` and engine. No `SessionWriter`,
so nothing touches `server/sessions/`. Fights run on a parallel stream, one seeded
`RandomDiceRoller` per fight index, so a run is repeatable.

### 5b. What "run the harness against today's fights" produces

A plain report, one table per section, in the shape of PR 3's sim output:

1. **The ladder** — the four rows of §2's table, harness against Python, side by side, with the
   difference.
2. **Today's rooms** — if Q1 says so: each authored fight as the site actually stages it (crypt
   lid goblin, undercroft pair, vault brute), from the party's entry square, with props in the way.
3. **The delve** — careful and greedy, if Q4 says so.
4. **Notes** — the brute DEX disagreement, and anything else the two implementations disagree on.

---

## 6. Gate, and what is left for later

**Gate:** the suite is green with no replay or fixture re-recorded; the harness's ladder sits
within tolerance of PR 3's Python numbers; the report is in `docs/evidence/`.

Left to phase 1 and after, on purpose: any reactor that answers a window, any event, the schema
bump, the class pregens and their policies (the harness takes one hero today and is written so a
policy per class slots in).

---

## 7. Open questions

**Q1. Which ground do the fights stand on?**
*Options:* (a) an open arena with every foe placed beside the hero, which is exactly the Python
sim's model; (b) the authored rooms, from the party's entry square, with pillars and sarcophagi in
the way; (c) both — the arena for the cross-check, the rooms for "today's fights".
*Recommendation:* (c). The arena is the only fair test against Python; the rooms are the only honest
answer to how hard the M4 site plays, and they cost one loop over content the engine already loads.
*Pushback:* the rooms' numbers will differ from the ladder for reasons that are geometry, not
rules. Is a second set of numbers a finding, or noise M1 has to explain?
**Settled 2026-12-13:** both. The arena carries the cross-check against Python; the authored rooms
carry the report on today's fights.

**Q2. Do we reproduce the old "free approach turn" figures at all?**
The spec asks to match Python with the approach turn on, then off. In the real engine a creature
that starts within a move closes and swings in one turn, and one that starts further away makes the
hero walk too, which the Python hero never does. So "on" has no honest geometric version.
*Options:* (a) match only PR 3's corrected figures (approach off), and quote the old ones as
history; (b) add a harness switch that skips each foe's first turn, only to reproduce the old table;
(c) start foes out of reach and accept a third set of numbers.
*Recommendation:* (a). Matching the corrected table proves the harness reads the same arithmetic;
reproducing a known misreading proves nothing new.
*Pushback:* M4's gate was signed against the old numbers. Is it worth one flag to show the two
implementations agree on those too?
**Settled 2026-12-13:** corrected figures only. The harness has no approach switch; the old
figures stay in M4 §5a as history, and `--approach` stays the Python sim's alone.

**Q3. How does the scripted hero fight?**
The Python hero swings at the first living foe in list order, so against brute + 2 mobs it takes
on the brute first, which a real player rarely does.
*Options:* (a) mirror Python (list order) everywhere; (b) weakest adjacent foe first, everywhere;
(c) Python's order for the cross-check, weakest-first for today's rooms.
*Recommendation:* (c). The cross-check needs the same tactics to mean anything; the report on
today's fights should describe a sensible player.
*Pushback:* two policies is two numbers per row to explain. Would one policy, used everywhere, keep
the report simpler to trust?
**Settled 2026-12-13:** (c). `HeroPolicy.ROSTER_ORDER` (Python's) for the arena cross-check,
`HeroPolicy.WEAKEST_FIRST` (lowest current hit points among adjacent foes, ties by id) for today's
rooms. The report names which policy each table used.

**Q4. Does the harness simulate whole delves, or single fights only?**
*Options:* (a) single fights only, as spec §9 lists (dropped-from-full, doubt window,
survives-at-5); (b) also the careful and greedy delves, with rests and potions between fights as
plain arithmetic, exactly as the Python `delve()` does; (c) whole delves through `GameEngine` —
crossings, clocks, ALERT spawns.
*Recommendation:* (b). M1's open tuning question ("should `DEPTH` read two mobs?") is a delve
number, and (b) is twenty lines over (a). (c) is a site simulator, which is M1's territory.
*Pushback:* (b)'s rests are not the engine's rests, so it is half a mirror again. Is that worth it?
**Settled 2026-12-13:** (b). Careful and greedy delves, fights through the engine, rests (4) and
potions (8) between fights as the Python `delve()` arithmetic, two of each.

**Q5. Does the seam cover movement now, or only attacks?**
*Options:* (a) attacks only; (b) attacks and moves, with a `LeavesReach` window that is asked and
always empty.
*Recommendation:* (b). The first reaction phase 1 builds is the opportunity attack, which hangs off
movement; opening only the attack would mean reopening `moveTo` in phase 1 with a rules change
riding on it, which is the thing phase 0 exists to avoid.
*Pushback:* walking a path square by square for a window nobody answers is code with no behaviour.
Is it cheaper to open it in phase 1, next to the rule that needs it?
**Settled 2026-12-13:** (b). Attacks ask `AttackRolled` and `DamageLanding`; moves walk their path
and ask `LeavesReach`. All three are always empty in phase 0.

**Q6. How does a roll say which die it kept?**
*Options:* (a) keep the convention: the kept die is `faces[0]`, pinned by a test and a javadoc, and
amend the spec's line; (b) add a `kept` index to `RollResult` now, so `faces` can stay in the order
the dice were thrown; (c) leave it to phase 1, where advantage is first used.
*Recommendation:* (a). Two d20s thrown together have no meaningful order, the convention already
holds, and a new field changes every logged roll's JSON one schema bump ahead of M1's.
*Pushback:* a convention is one refactor from being broken silently; a field cannot be misread.
Worth the extra JSON?
**Settled 2026-12-13:** (c). Phase 0 does not touch `RollResult` or `AbstractDiceRoller`. The kept
die moves to phase 1, where advantage is first used and the schema bumps anyway; spec §11's phase 0
line is amended to say so when PR 2 is next edited.

**Q7. What counts as "matches the Python numbers"?**
Two random streams never agree exactly; at 40,000 fights one rate wanders about ±0.5 points.
*Options:* (a) every rate within 1.5 points and every doubt-window edge within 1 hp; (b) tighter,
by running more fights; (c) eyeball it.
*Recommendation:* (a), with the brute rows allowed the DEX difference in §2, and the JUnit version
at a looser tolerance on fewer fights so the suite stays quick.
*Pushback:* a tolerance chosen after seeing one run is easy to fit. Fix it now, before any number
comes out?
**Settled 2026-12-13:** (a), fixed before any run. Every rate within 1.5 percentage points, every
doubt-window edge and 50%-point within 1 hp, at Python's sample sizes; the brute rows are read with
the DEX difference in §2 in mind. The JUnit cross-check runs fewer fights at 3 points.
