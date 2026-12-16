# M5 — Combat rules evaluation

**The deliverable of the milestone.** Spec §11
(`../superpowers/specs/2026-12-12-m5-combat-rules-design.md`) asks one question:

> Is a fight a decision?

**Status: PASS, signed 2026-12-16 by the player. The evidence is three full delves in the Godot
client, each as a different class, plus one debug-bar session.** Hampton played the sessions on
`claude/project-thread-2i2t4c`. On the cleric run: *"combat was much more interesting now! I tried
several abilities and they all seem to work as expected."* On the doubt window: the player was not sure they
would survive the brute. The wizard and rogue runs followed: *"a lot of fun, and different
playstyle"*; *"all the abilities seemed to work pretty well."* All three delves extracted with the
objective. At sign-off all four logs replayed identically. The originals are in `../evidence/m5/`.

**Post-review replay check (emberdelve-hrd).** The wizard fought twice. Starting the hoard fight
filled ALERT and brought in a patrol. The patrol started the same fight again, ticking ALERT once
more and rolling initiative twice (lines 109–111). The corrected engine rolls once for everyone.
Both cleric logs and the rogue log still match. The wizard log now diverges at the extra ALERT
tick. `OccupantsTest.alertFilledByStartingTheFightRollsOneInitiative` covers the corrected
sequence and its replay.

Phase 5 (terrain) was not built. Its generator half is `emberdelve-m5c.30`, which was deferred by
decision on 2026-12-14. The milestone gate comes after phase 4, as the spec places it.

## 1. What was under test

| Session | Class | Prose model | Ending | Fights |
|---|---|---|---|---|
| `20261216-010709-0acf89e0` | Cleric (Isolde) | Opus 5.5 | extracted with the objective, 12 hp | 3, brute last |
| `20261216-013729-82101f94` | Cleric | Opus 5.5 | lost to Varr the hobgoblin | debug-bar spawns: goblin, zombie, ooze, hobgoblin |
| `20261216-032819-026e41e4` | Wizard (Corwin) | Opus 5.5 | extracted with the objective | 2, on a beast-and-goblin themed site |
| `20261216-045758-2a850431` | Rogue | DeepSeek v4.1 Flash | extracted with the objective | 3: bat, wolf, brute |

The tools model was Haiku 5.5 with reasoning off throughout. The stance pass was on throughout.

## 2. The gate, point by point

| # | Criterion | Verdict | Evidence |
|---|---|---|---|
| 1 | In each fight, a turn that was not close-and-swing, and it changed the fight | **Met** | The cleric used Turn Undead, Preserve Life and Healing Word, and drank her last potion before the brute. The wizard cast Shield twice as a reaction, Burning Hands at two levels, and Magic Missile and Ray of Frost. The rogue used Steady Aim, Vex, Disengage and Sneak Attack. 13 effects were applied in the rogue run alone. |
| 2 | Both sessions replay identically | **Met** | At sign-off all four logs reported `replayed N events: identical` (275, 144, 320 and 238 events). |
| 3 | No narrated condition, reaction or area the engine did not produce | **Met** | Every narration line was scanned for condition, reaction and area words. Each hit was either scenery (a cobweb, braziers burning, a goblin's battered shield) or matched an applied effect (the ooze's acid-slick tiles are `corroded`). |
| 4 | An enemy round resolves and narrates in under ~4 s | **Met at the median, with a tail** | Enemy-round resolution: median 1.8 s (cleric), 2.6 s (wizard) and 2.5 s (rogue). The worst were 4.3 s, 5.1 s and 4.0 s. Combat narration with DeepSeek: first token 0.5–2.4 s, done in about 1 s, with one 7.9 s outlier. Narration starts while the round is still animating, so it overlaps with the round's time. |
| 5 | The doubt window exists for each class on a generated site | **Met** | Quick harness on themed generated sites (`../evidence/m5-themed-sites-harness-quick.md`): delves lost were fighter 4.3%, rogue 5.5%, cleric 10.3% and wizard 7.4%. In play, the cleric run spent a potion, Preserve Life and a Healing Word on one early fight, and the player was in doubt before the brute. |

## 3. What play turned up, and what was fixed between runs

- **Heroes held no weapons, and the brute was a tinted skeleton.** Fixed: the cleric holds a mace,
  the rogue a dagger and the wizard a staff. The brute is KayKit's skeleton golem with its axe.
- **The token base discs** were removed. The figures stand on the floor.
- **Generated sites held only skeletons.** Each site now draws a theme (`Theme`): undead, goblins
  or beasts, within the same skeleton budget. The first harness run found four giant rats in one
  room taking the cleric in 96% of delves. A rat now costs a whole slot.
- **Shatter did nothing.** The list of places Shatter could be aimed, each with the area it would
  hit, was over 64 KiB in a big room. Godot's WebSocket closed with 1009 and the client
  reconnected, which looked like the spell being refused. The client's inbound buffer is now
  4 MiB.
- **Arcane Recovery was invisible.** It ran on the rest, and a level 2 slot came back, but nothing
  said so. The rest beat now names the recovered slots.
- **The new chrome (PR 12) threw a script error** on a room with no name. Fixed.

## 4. Recorded, not graded

- **The stance call works, and nearly always answers PRESS.** On the cleric runs, 37 calls
  answered (median 960 ms, max 1.5 s) and 4 missed the deadline. Monsters held once. A fight that
  reads as coordinated was not felt in play; it was not asked for either.
- **DeepSeek v4.1 Flash narrated one full delve cleanly.** Lines were short (the longest was 218
  characters) and the first word usually came under a second. It is one session, so it is not
  re-signed against ADR-0008. `.env` still names Opus 5.5.
- **The cleric is weakest against beasts** (34.5% of delves lost on the site with two giant rats
  and a bat): Turn Undead and her undead-only edges do not reach them. Watch for it.
- Clicks onto solid squares still log as server errors (`Something solid is already at`). They are
  correct refusals logged at the wrong level.

## 5. Verdict

**PASS.** A fight in M5 is a decision. Every fight in every run had a turn that was not walking up
and swinging, the engine produced everything the narrator described, and the player was unsure
about at least one fight in a run they went on to win.

## 6. Carried out of M5

- `emberdelve-m5c.31` (P3): healing spells out of combat.
- `emberdelve-m5c.30`: terrain from the generator's room templates (phase 5), deferred, and it
  needs its own spec.
- Spider figure: Widow is in use. Hunter is the alternative, and that choice is still the
  player's. The spider's web clip is not played in game.
- Whether DeepSeek takes the prose slot: one clean session, which is not enough to sign.
