# Plan: `emberdelve-m1s.1` — room roles and `SiteRules`, run against the authored site

**Status:** ready to build, 2026-12-13. Nothing built yet. All five questions in §6 settled the same day; build on top of PR 3 once it merges.

Spec: `docs/superpowers/specs/2026-09-16-m1-generated-site-design.md` §4a and §5a, order of work
step 2. No generation yet: this is the step where the specification becomes executable, and its
whole job is to make "the authored site is the generator's specification" a test instead of a
sentence.

---

## 1. Where it stands

`m1s.1` is blocked by five prerequisite beads. **All five are fixed on PR 3
(`claude/project-thread-jnzt20`), and none on `main`.** The PR exports the five as closed in
`.beads/issues.jsonl`, so `m1s.1` becomes ready once PR 3 merges and the beads are imported.

| Bead | On `main` | On PR 3 | Evidence on the branch |
|---|---|---|---|
| `q8o` attrition sim's free approach turn | open | **closed** | `m4-attrition-sim.py` defaults to no approach turn, `--approach` keeps the old figures; M4 §5a carries both columns |
| `4f9` fires die with the torch | open | **closed** | `GameEngine` darkens the current room on `LIGHT_OUT`, fires object or not; `ClockTriggersTest` (+109 lines). Widened in play: an ALERT fill on the torch's own tick does not move the fires (spec §7e amended) |
| `5yj` every goblin is Vessk | open | **closed** | `goblin.json` gains a name pool, `NameDraw`, `CreatureNamesTest`; replay feeds recorded names back by id |
| `87x` say skeleton | open | **closed** | description, crypt notes, prompt examples and spawn result say skeleton; kind, enum and voice stay `goblin` |
| `pa8` `assert_fact` drift | open | **closed, partly split off** | duplicates and grid coordinates fixed (`AssertFactTest`); wrong anchors and misattributed speech moved to the new `emberdelve-mvi` |

I could not run the server suite in the cloud container: the build asks for a Java 25 toolchain
and the container has 21. The PR reports 475+ server tests and 339/339 client tests green.

PR 3 also files `7gx` for the ALERT band hole (spec §10 asks for that bead, and says to leave it out
of M1), so that is done.

**PR 3 merged 2026-12-13**, and so did `9dd54f8`, which renames the hostile kind from `goblin` to
`skeleton` (and `goblinSpawn` to `skeletonSpawn`) and already takes `Event.SCHEMA_VERSION` to 4.
This plan uses the new names. `SiteLaidOut` (`m1s.2`) therefore bumps the schema to **5**, not 4
as spec §6 says.

**This plan assumes PR 3 has merged.** It touches none of the same files except the five room
JSONs, where it only adds keys.

---

## 2. Gaps in the spec that `m1s.1` hits

Four places where §5a names a check and nothing says how to compute it. Each is a question in §6.

1. **A secret's host is prose, not structure.** §5a checks "at least one hidden prop with a host",
   and §7b says the alcove stands "directly behind" it and that all five authored rooms already
   follow the pattern. On the board, three do: the chapel, undercroft and vault alcoves sit on the
   west wall with their host two squares out on the same row. The crypt alcove (9,6) is three
   squares from the sarcophagus (6,7) with a vase between them. The gallery niche (0,9) is five
   squares from the brazier its hint names, and no prop at all is next to it. The host lives only
   in `revealHint`, so `SiteRules` has nothing to check, and as written the authored site would
   fail the rule the spec says it passes.
2. **The fight budget has no unit and no number.** §5a says "authored fights within §7c's bounds"
   and §7c says objective-room mobs "count against the site's budget, so another room gets
   lighter". Neither says what the site total is. M4 §14 gives the nearest thing: "about three
   fights, one brute, or three mobs".
3. **`BRAZIERLIT` has no allowed direction.** §7e's table covers `TORCHLIT`, `DIM` and `DARK`.
   The crypt is `BRAZIERLIT` moving to `DARK`, so the fires rule needs a row for it.
4. **The greed prize is required but not checked.** §7a says `HOARD` gets a second takeable;
   §5a's list never mentions it. The vault's `gold-chest` is that prize today.

If the answers to 1 and 2 are big enough, I'd file them as beads that block `m1s.1`. My
recommendations below keep all four inside `m1s.1`, with one small change to the gallery and crypt
content.

---

## 3. What it builds

### `RoomRole` — `dm.model.RoomRole`

```java
public enum RoomRole { ENTRANCE, PASSAGE, OBJECTIVE, DEPTH, HOARD }
```

Closed, like every other enum. Not LLM-facing yet: the dress pass reads it at step 7.

### `RoomDefinition.role`

A new record component, read from a `"role"` key in each room file. The five authored rooms get:

| Room | Role |
|---|---|
| crypt | `ENTRANCE` |
| gallery | `PASSAGE` |
| chapel | `OBJECTIVE` |
| undercroft | `DEPTH` |
| vault | `HOARD` |

Three places construct a `RoomDefinition` and pass the role through: `Dressings` (copies it from
the structure), `GeneratedRoom.toRoomDefinition()` (the single generated room has no site, so no
role — see Q5), and `SyntheticRooms` in the tests. The convenience constructors default it the same
way they default `fires` and `occupants` today.

If Q1 lands on an explicit host, `PropDefinition` gains `host` (a prop id) the same way.

### `SiteRules` — `dm.generate.SiteRules`

Pure, beside `SpatialValidator`, and shaped like it: returns every violation as a sentence, never
throws on the first.

```java
public static List<String> check(List<RoomDefinition> rooms)
public static List<String> check(Rooms rooms)   // convenience, same thing
```

Takes structure only, so it runs the same on authored rooms, on the generator's output at step 6,
and on what `SiteLaidOut` replays at step 3. The checks, as §5a lists them, against fields that
already exist:

**Topology**
- Exactly five rooms.
- The door graph (each exit's `toRoomId`, ignoring the way out's empty one) is a tree: connected,
  four joins, no cycle.
- Every exit is reciprocated: an exit from A to B has an exit from B to A.
- Exactly one exit with `wayOut`, and it is in the `ENTRANCE` room.
- The `ENTRANCE` is the first room, since `Rooms.first()` is where the party starts.

**Roles**
- Every room has a role. Exactly one `ENTRANCE`, one `OBJECTIVE`, one `HOARD`.
- The objective is one or two crossings from the entrance.
- The hoard is at maximum depth, and not on the path from the entrance to the objective.

**Contents**
- Every room has a hidden `ALCOVE` with a host (rule depends on Q1).
- A prop with id `reliquary` (`EndingReport.OBJECTIVE_NAME`) and the `take` action is in the
  objective room and in no other.
- The hoard holds a second takeable that is not the reliquary (Q4).
- No brute in the objective room. No room holds a brute and a skeleton together. The entrance has
  no authored occupants (the lid's spawn is the model's decision).
- Every room has a `skeletonSpawn` square.

**Fires**
- Where a room has a fires object, `to` is an allowed move from its initial preset (§7e, plus
  `BRAZIERLIT` per Q3).
- At least one room per site moves brighter, with brightness ordered `DARK` < `DIM` < `TORCHLIT`.

**Budget** (shape depends on Q2)
- Per role, §7c's bounds: `PASSAGE` none or one skeleton; `OBJECTIVE` none or skeletons, never a
  brute; `DEPTH` two or three skeletons; `HOARD` exactly one brute.
- A site total, counting the objective room's skeletons like any other room's.

The authored site passes every rule today, except the host rule as Q1 resolves it.

### Not built here

No generator, no `SiteLaidOut`, no schema bump, no `--dump`, nothing on the client. Nothing at boot
calls `SiteRules` yet: the generator's reseed loop is its first caller, at step 6.

---

## 4. Files touched

| File | Change |
|---|---|
| `server/src/main/java/dm/model/RoomRole.java` | new |
| `server/src/main/java/dm/content/RoomDefinition.java` | `role` component; `host` on `PropDefinition` if Q1 says so |
| `server/src/main/java/dm/content/Dressings.java` | carry `role` (and `host`) through |
| `server/src/main/java/dm/generate/GeneratedRoom.java` | pass the single room's role (Q5) |
| `server/src/main/java/dm/generate/SiteRules.java` | new |
| `server/src/main/resources/content/rooms/*.json` | `"role"` on all five; `"host"` on each alcove if Q1 says so; the gallery niche and crypt alcove moved if Q1 says so |
| `server/src/test/java/dm/engine/SyntheticRooms.java` | role in the helper |
| `server/src/test/java/dm/generate/SiteRulesTest.java` | new |
| `docs/superpowers/specs/2026-09-16-m1-generated-site-design.md` | §5a, §7b, §7c and §7e amended with whatever Q1 to Q4 settle |
| `CONTEXT.md` | `RoomRole` and the five role names in the glossary |

If Q1 moves the gallery niche or the crypt alcove, the M3 and M4 evidence sessions that revealed
them would replay a reveal at a different square. `reveal_prop` addresses the prop by id, so the
event stream should stay identical, but that is the first thing I would check.

---

## 5. Tests

`SiteRulesTest`, in the style of `SpatialValidatorTest`:

- **The authored site passes.** `SiteRules.check(Rooms.authored(content, crypt … vault))` is
  empty. This is criterion 7's first half (§11) and the reason the step exists.
- **One failing site per rule.** Start from the authored five and break one thing: a sixth room, a
  cycle, an exit with no partner, a second `wayOut`, the way out on the gallery, two `OBJECTIVE`
  rooms, the objective three crossings deep, the hoard on the objective's path, an alcove with no
  host, the reliquary in the vault, a brute in the chapel, a brute and a skeleton together, a fires
  object moving the wrong way, no room moving brighter, four skeletons in the undercroft, a budget
  over the site total. Each asserts the violation names the room.
- **Every violation at once.** A site broken three ways reports three sentences, not one.
- **Roles load.** Each authored room parses with its role, and a missing or misspelled role is a
  load error or a violation (Q5).

No replay fixture changes: `role` is structure and appears in no event until step 3 records it.

---

## 6. Questions, settled 2026-12-13

Asked one at a time, each with my pick. Each answer is recorded under its question.

**Q1. How does `SiteRules` know a secret's host?**
- (a) An explicit `host` prop id on the hidden prop, checked to exist, be visible and solid, be a
  `CONTAINER`, `FURNITURE`, `STATUE`, `SARCOPHAGUS`, `BRAZIER` or `PILLAR`, and stand within two
  squares of the alcove. Move the gallery niche next to the brazier, and the crypt alcove next to
  the sarcophagus, so the board says what the hint says.
- (b) Derive it: any visible solid prop within two squares of the alcove counts. No new field, but
  the hint can name a different prop from the one the rule found.
- (c) Check only that a hidden alcove exists, and leave the host to the dress pass and play.

My pick is (a). The generator decides the host at step 6 anyway, so recording it costs one field,
and it makes gate criterion 2 ("reveal hints against the host a player searched") something a test
can count. It also fixes the gallery, which is the room where both M3 players searched the brazier
and found nothing next to it.

**Settled 2026-12-13: (a), record the host.** `PropDefinition` gains `host`; each authored alcove
names its host; the gallery niche moves beside the brazier and the crypt alcove beside the
sarcophagus. The hints stay as written.

**Q2. What is the site's fight budget?**
- (a) A count of fights: at most three rooms with authored occupants, one of them the hoard's
  brute. Matches M4 §14's "about three fights".
- (b) A count of goblins: at most three across the site, plus the one brute.
- (c) Both: at most three fights and at most three goblins.

My pick is (c). The authored site has two fights and two goblins, so it passes with room for one
more of either. The corrected ladder says three goblins together from full HP is already the doubt
window (23.8%), and a cap on goblins alone would let a generator spread four fights of one goblin
each through a five-room site. The numbers stay constants in `SiteRules` for step 6 to tune.

**Settled 2026-12-13: (c), cap both.** At most three rooms with authored occupants and at most three
skeletons per site, plus the hoard's one brute. Objective-room skeletons count toward both.

**Q3. Where may a `BRAZIERLIT` room's fires go?**
My pick: the same as `TORCHLIT`, to `DIM` or `DARK`, since the preset is "TORCHLIT's air with no
wall torches". The generator still never writes `BRAZIERLIT`.

**Settled 2026-12-13: like `TORCHLIT`.** `BRAZIERLIT` may move to `DIM` or `DARK`, and ranks with
`TORCHLIT` for "moves brighter".

**Q4. Should `SiteRules` check the hoard's greed prize?**
My pick: yes. §7a requires it, the vault already has it, and without a second takeable the hoard
is a brute with nothing to fight for, which takes the greed decision out of the site.

**Settled 2026-12-13: check it.** The hoard must hold a prop with the `take` action that is not
the reliquary.

**Q5. What role does the single generated room (`--generate 7`) get?**
My pick: none. `role` is nullable on the record so `--generate` keeps working, and `SiteRules`
reports a missing role as a violation. Authored room files must carry one, and the loader refuses
a room file without it. The single-room path is retired at step 9 anyway.

**Settled 2026-12-13: no role.** `role` is nullable; `--generate` leaves it empty; authored room
files must carry one.

---

## 7. Fires, revised 2026-12-13 after play

Hampton, after the 2026-12-12 sessions: the torch clock and the ALERT clock both moved the wall
torches, and that read as confusing. **Settled: each light gets one clock.**

- **ALERT owns the room's fires.** An ALERT fill puts the current room's wall torches out. That is
  the big ambient shift, and it is the warning. Fires only ever go dark; no ALERT move makes a room
  brighter.
- **The torch clock owns the party's light only.** `LIGHT_OUT` darkens the party's own light and
  leaves the room's fires as they are. This reverses the half of `emberdelve-4f9` that PR 3
  widened. The narrator's `LIGHT_OUT` clause has to say what is still burning, or 4f9's original
  complaint ("pitch darkness" under lit wall torches) comes back.
- **Patrols carry their own light.** What ALERT brings in (`PATROL_ARRIVES`,
  `SOMETHING_WANDERS_IN`) carries a handheld torch: a small light on the token, inside the room's
  light budget. A torch moving through a dark room means the site is awake.

What it changes here:

- `SiteRules`' fires check shrinks to: a fires object's `to` is `DARK`. The "at least one room
  moves brighter" rule goes, and Q3 (`BRAZIERLIT`) no longer matters.
- Spec §7e's direction table, the 2026-11-01 Q5 ruling, and M4 §14's "at least one room per site
  moves brighter" are superseded.
- The chapel's sconces never light. It needs new `lit` / `moved` copy, or no fires object.
- The M4 evidence sessions diverge again where fires moved; `emberdelve-dv3` already covers
  re-recording them.

Draft bead, not filed yet: **"Each light has one clock: ALERT puts wall torches out, patrols carry
torches, LIGHT_OUT darkens only the party."** Blocks `m1s.1`, because `SiteRules` checks fires.

**Settled 2026-12-13: a new bead, after PR 3.** PR 3 merges as it stands; this bead is filed once it
has (filing it now would collide with PR 3's edits to `.beads/issues.jsonl`), and lands before
`m1s.1` is built.
