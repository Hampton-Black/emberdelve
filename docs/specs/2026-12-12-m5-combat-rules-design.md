# M5 — The rules engine: is a fight a decision?

**Gate question: is a fight a decision, or a dice race?** Today every fight is the same turn played
until one side stops: close the distance, swing, end turn. This milestone asks whether a condensed
5e ruleset, adjudicated by the engine, gives the player a reason to do something else.

**Status:** Draft, 2026-12-12. All twelve open questions in §14 settled the same day; not yet
marked approved. Phases 0 and 1 are built (§9a, §15d, §15e); phases 2 to 5 are re-cut in §16 (2026-12-14). Phase 1 was planned in §15,
with six open questions, 2026-12-14. The milestone number is a
working name: its rules land after M1's generated site, and only phase 0 runs alongside M1
(§14 Q1, settled).

This is the first spec for the engine `docs/ai-dm-system-design.md` §6 describes and every milestone
so far has deferred. It plans the **condensed ruleset** — the trimmed, SRD-shaped engine of §6 — and
not the whole of 5e. Where this document and that section disagree, this one is the newer reading of
the same intent; where either disagrees with `AGENTS.md`, `AGENTS.md` wins until this spec is
approved and §13 is applied to it.

Section numbers are this document's unless named otherwise (*design §6*, *M4 §5a*).

---

## 1. Why now, and what it is for

Design §17 risk 10 is the one this project exists to beat: *"Combat is the reason this project
exists. If encounters are four goblins in an empty room, the whole thing fails at the part that
matters most."* M4 proved a delve can be lost and that losing stings. It did that with one attack,
one action per turn, and no conditions. The fights work as a cost. They do not work as a puzzle.

Three findings from play say where the depth is missing:

- **Every fight is to the death, and every turn is the same turn.** `GoblinAi` closes and swings;
  the player closes and swings. M4 §5a's greed decision is *"do I open this door", never "do I
  finish this fight"*. That was the right scope for M4. It leaves nothing to decide once the door is
  open.
- **The action economy is the only lever, and it points one way.** Against a party of one, N weak
  enemies are always harder than one strong one, because each takes a full turn (M4 §5a). Nothing
  the player can do changes that ratio: no Disengage to break contact, no area to hit two at once,
  no condition to take an enemy out of the order.
- **The narrator has nothing new to say.** Combat beats are hit, miss, kill. A goblin knocked prone,
  a ghoul's claws locking a limb, a wizard's shield flaring at the last moment: those are the beats
  a spoken DM is good at, and the engine produces none of them.

Design §6 already says what the answer is and when it arrives: *"When the content it adjudicates
exists — more than one enemy kind, more than one attack, a spell list. An effect interpreter with one
attack to interpret is a tax; the same interpreter with four classes and thirty monsters is the
thing that makes them cheap."* And design §15 puts the engine, the content and the stance layer in
**one milestone**, because each is overhead without the others. This spec plans that milestone.

### The success criterion

> **In a played fight, the best move is often not "close and swing", the player can see that, and
> taking it changes how the fight goes** — and the session still replays identically.

---

## 2. What exists today

All of combat is `server/src/main/java/dm/engine/CombatEngine.java` (504 lines, of which attack
resolution is the ~40 AGENTS.md allows) and `GoblinAi.java` (79 lines).

| Area | Today |
|---|---|
| Turn order | d20 + DEX initiative, ties to higher DEX, then the player, then id. Folded from `CombatStarted` / `TurnAdvanced` |
| Turn economy | `CombatRecord`: `movementRemaining` and one `actionAvailable`. No bonus action, no reaction |
| Movement | BFS over passable squares, Chebyshev, speed / 5 squares. Server ships `legalMoves` |
| Attack | `d20 + toHit >= AC`; nat 20 doubles damage dice; nat 1 misses. One melee attack, adjacent only. Server ships `legalTargets` |
| Damage | One `damageDice` + `damageModifier` per entity. No types, no resistance |
| Conditions, saves, spells, reactions | None. `RollPurpose.SAVE` and `Advantage` exist as enums and are never used |
| Stats | `Entity` carries flat `ac`, `toHit`, damage, speed, `initiativeModifier` (DEX). Content files carry all six ability modifiers and five skills; the engine reads DEX and skills only |
| Cast | Fighter (Roderick, AC 16, HP 20, +5, 1d8+3), goblin (Vessk, AC 12, HP 6, +3, 1d4+1), brute (Brakk, AC 13, HP 16, +4, 1d8+2) |
| Monster AI | `GoblinAi`: move toward the nearest foe, swing if adjacent. Deterministic, ties by id. No stance layer |
| Recovery | Potion (8) and rest (4) are exploration-only (M4 §5c). Exits are illegal in combat, so no fleeing |
| Death | 0 HP on the only party member is `PARTY_LOST`. No downed state (M4 §4a) |
| Events | `AttackResolved` is one coarse event: attack roll, damage roll, damage dealt, hit, killed |
| Narration | Engine writes fact sentences (`BeatRenderer`); one prose call per enemy turn; the player's swings narrate only on kill, crit or fumble |
| Tuning | `docs/evidence/m4-attrition-sim.py`, a Python mirror of `resolveAttack` and `GoblinAi` |

### Open work that touches combat

- **PR 1** (merged into `main`) changes no combat rule. It settles in the M1 spec that the
  objective room may hold mobs in about one site in three (never a brute), that those mobs count
  against the site's fight budget, and that M1 bumps `Event.SCHEMA_VERSION` to 4 for `SiteLaidOut`
  (still 3 in code today). The
  fight budget it settles is computed by the attrition sim, which this milestone rewrites (§9).
- **`emberdelve-q8o`** (open): the sim gives every foe a free approach turn play never gave, so the
  M4 doubt windows read safer than play. M1's encounter budget inherits that sim. §11 phase 0 fixes
  it as a side effect.
- **`emberdelve-5yj`** (every goblin is Vessk) and **`emberdelve-87x`** (the copy says goblin over a
  skeleton mesh) are content bugs this milestone's roster makes moot, but they should be fixed
  first, because they are small and M1 needs them.
- **The art pipeline** (`docs/art-pipeline.md` on `claude/project-thread-week88`, unmerged) settled
  shared body types — humanoid, four-legged, winged, crawler, blob — and a clip set of idle, walk,
  attack, hit, death, cast, ranged attack, dodge and interact. §10 maps combat actions onto those
  clips. That pipeline's first build, an owlbear, is a CR 3 monster on this spec's roster.

---

## 3. Scope

### In — the condensed ruleset

The rule is design §6's: **full-SRD-shaped engine, trimmed content.** The engine's *shape* is 5e's
(action economy, reactions, saves, conditions as effects, concentration). The *content* is cut hard.

1. **Ability scores and proficiency.** Six abilities and a proficiency bonus on every creature;
   attack bonuses, save DCs and skill modifiers are derived, not typed in. Monsters keep their SRD
   flat numbers where the stat block gives them.
2. **The action economy.** Action, bonus action, reaction, movement — tracked per turn, folded from
   the log.
3. **Actions:** Attack, Cast a Spell, Dash, Disengage, Dodge, Shove (prone or push 5 ft), Grapple,
   Use a Class Feature. Help, Hide, Ready and Use an Object are §3 *Out* or §14 questions.
4. **Advantage and disadvantage.** 2d20, keep one. The `Advantage` enum already exists.
5. **Attack kinds:** melee, reach, ranged (normal and long range, disadvantage with a hostile
   adjacent), spell attacks.
6. **Opportunity attacks**, through a general reaction window (§5). The first reaction, and the
   reason the window exists.
7. **Saving throws** on all six abilities.
8. **Damage types**, with resistance, vulnerability and immunity on content.
9. **Nine conditions:** blinded, frightened, grappled, incapacitated, paralyzed, poisoned, prone,
   restrained, unconscious. Each is an effect, never a boolean on a creature (design §6).
10. **Durations** keyed to turns: until the start or end of someone's turn, N rounds, save ends.
11. **Concentration**, one per caster, CON save on damage.
12. **Area templates on the grid:** cone, line, cube, sphere — as square footprints the server
    computes.
13. **Four classes at level 3** (§14 Q3, settled): Fighter (Champion), Rogue (Thief), Cleric (Life),
    Wizard (Evocation) — transcribed from SRD 5.2 (§14 Q4, settled) — with the spells and features
   those builds have.
14. **A roster of ~12 monsters, CR 0–3**, grown toward design §6's ~30 as sites need them.
15. **Monster roles** replacing `GoblinAi`'s one behaviour, and the **stance layer** above them.
16. **Rest recharges short-rest features.** M4's rest stays a fixed heal and a clock tick (§7).
17. **Weapon mastery** (SRD 5.2): each weapon's mastery property — Topple, Push, Vex and the rest —
    as an `Effect` on hit or miss. The cheapest source of a per-turn choice for the Fighter and
    Rogue.

### Out — and why

| Out | Why |
|---|---|
| Levels and XP | No session resumes (AGENTS.md *still deliberately absent*), so there is nothing to level across. Pregens are built at a fixed level (§14 Q3) |
| A party of more than one | Every M4 number assumes one body. A second body cuts the two-goblin wipe rate from 42.8% to 3.1% (M4 §5a). §14 Q2 |
| Death saves and a downed state | At a party of one, 0 HP ends the fight the instant a downed clock would start (M4 §4a). They arrive with a second party member |
| Inventory and equipment | Each pregen's kit is fixed content. Design §16 keeps inventory deferred |
| Cover, difficult terrain, hazards, elevation | They belong to the room (design §10 *Encounter design*) and arrive with the generator's room templates. §11 phase 5 is a seam, not a commitment |
| Invisibility, charm, exhaustion, petrification, stun | No class or roster monster at this trim needs them yet |
| Hide in combat, Ready, Help | Hide needs a vision model (light *and* line of sight); Ready needs a trigger language; Help needs an ally. Hide comes back with cover in phase 5 (§14 Q10, settled) |
| Counterspell, Hellish Rebuke | No CR 0–3 roster monster casts; no trimmed class has Hellish Rebuke. The window is built so they slot in |
| Multiclassing, feats, magic items | Content long tail |
| Free walking outside combat | Unchanged (design §16) |

---

## 4. The engine's shape

Pure, synchronous, no I/O, injected `DiceRoller`, as `CombatEngine` is today and design §6 asks.
Modern Java only (invariant #9): sealed interfaces, records, exhaustive `switch`. No visitor.

```java
sealed interface Effect
    permits Damage, Heal, ApplyCondition, EndEffect, ForcedMove, Modify, Summon {}

sealed interface Trigger
    permits OnLeaveReach, OnAttackRolled, OnHit, OnDamaged, OnTurnStart, OnTurnEnd,
            OnDropToZero {}

enum Condition { BLINDED, FRIGHTENED, GRAPPLED, INCAPACITATED, PARALYZED, POISONED,
                 PRONE, RESTRAINED, UNCONSCIOUS }

enum DamageType { ACID, BLUDGEONING, COLD, FIRE, FORCE, LIGHTNING, NECROTIC, PIERCING,
                  POISON, PSYCHIC, RADIANT, SLASHING, THUNDER }

record ActiveEffect(String instanceId, String sourceId, String holderId, EffectKind kind,
                    Duration duration, Optional<String> concentrationOf) {}
```

**What an action is.** Every combat action is resolved by the same three steps, which is the
interrupt point design §6 says the proxy is missing:

1. **Declare.** The engine checks legality (economy, range, targets, resources) and computes what
   would happen up to the first random step.
2. **Windows.** At each named window — *a creature leaves reach*, *an attack roll is known*, *damage
   is about to land* — every eligible reactor is asked whether it reacts. Monsters answer from their
   role (§8). The player answers from a policy or a prompt (§14 Q5).
3. **Resolve.** Apply the outcome, then run *after* triggers (concentration checks, Undead Fortitude,
   end-of-effect saves) in a fixed order.

Today's `CombatEngine.attack` does declare and resolve in one call with no gap. Opening that gap is
§11 phase 0's work and changes no number.

**Content-as-data** (design §2): spells, monster actions, traits and class features are JSON
evaluated by a small interpreter over `Effect` and `Trigger`. The interpreter is the only thing
that reads them. A sketch, not a schema:

```json
{
  "id": "thunderwave",
  "level": 1,
  "economy": "ACTION",
  "area": { "shape": "CUBE", "size": 3, "origin": "SELF_EDGE" },
  "save": { "ability": "CON", "dc": "CASTER" },
  "onFail":    [ { "damage": "2d8", "type": "THUNDER" }, { "push": 2, "away": "CASTER" } ],
  "onSuccess": [ { "damage": "2d8", "type": "THUNDER", "half": true } ]
}
```

```json
{
  "id": "ghoul.claws",
  "economy": "ACTION",
  "attack": { "kind": "MELEE", "toHit": 4, "reach": 1 },
  "onHit": [
    { "damage": "2d4+2", "type": "SLASHING" },
    { "save": { "ability": "CON", "dc": 10 },
      "onFail": [ { "condition": "PARALYZED", "duration": "1 MINUTE", "saveEnds": "END_OF_TURN" } ],
      "unless": { "kindIn": ["elf", "undead"] } }
  ]
}
```

*Assumption:* the numbers above are from memory of the SRD and are illustrative; content is
transcribed from the SRD text, not from this document.

**Closed vocabularies.** Every enum above is closed and validated (invariant #7). The interpreter's
JSON vocabulary is closed too: an unknown key fails `ContentLoader` at boot, not mid-fight.

**What stays tiny on purpose.** No general expression language. Dice expressions, a handful of
keywords for who and what (`CASTER`, `TARGET`, `SELF_EDGE`), and the effect and trigger lists. If a
feature cannot be written in that vocabulary, it is either hand-written Java behind one closed id
(the way `ConsequenceId` names a bundle — ADR-0012) or it is out of scope.

---

## 5. Events, seeds and replay

The spine does not change: **every state change is an event, state is a fold, replay reads the
dice and never re-rolls** (invariants #6 and #8, ADR-0002). Four properties of the current code
decide how the new rules land on it.

### 5a. The fold has no `ContentLoader`

`PartyMoved` carries its landing square and `RoomLightingChanged` carries `from` and `to`, because
*"the fold has no `ContentLoader` and must not grow one"* (`Event.java`). So an event cannot say
"Shield was cast" and leave the fold to look up +5 AC. **Every event carries the resolved numbers
the fold needs**: an applied effect carries its condition or modifier, its holder, its duration and
its concentration link; a spent spell slot carries the level. A content edit after a session was
recorded then changes nothing about how that session replays.

### 5b. One action, one beat, one run

`AttackResolved` is coarse on purpose: split into damage and death, *"the beat handed to the narrator
loses its attacker"* (`m0-evaluation.md` §4.4). Design §6 names the collision this milestone walks
into — a reaction fires *between* the parts of that event — and the way out: keep the coarse thing as
a projection over finer ones.

The proposal: **an action appends one contiguous run of events.**

- Zero or more **window** events that changed the outcome (`ReactionTaken`, carrying its cost and any
  `EffectApplied` it produced — Shield, at this trim).
- Exactly one **outcome** event, whole: `AttackResolved` (kept, with an `economy` and a `source`
  added), `SpellResolved` (caster, spell, slot, area, one damage roll, and per target its save, damage
  dealt, killed, effects applied), or `FeatureUsed` (Second Wind, Action Surge, Turn Undead).
- Zero or more **after** events: `ConcentrationChecked`, `EffectEnded` (with the save that ended it,
  if any), trait triggers.

`BeatRenderer` renders **the run**, not one event, so the narrator still receives one whole beat
with its attacker in it. Movement is a run too: a move that provokes an opportunity attack appends
`EntityMoved` to the square it left reach from, the opportunity `AttackResolved` (economy
`REACTION`), and, if the mover is still standing, `EntityMoved` for the rest of the path.

### 5c. Rolls replay in the order they were asked for

`ReplayDiceRoller` hands back recorded results strictly in sequence, and `ReplayRunner.rollsIn`
pulls them out of events in log order. So **the order rolls appear in the log must be the order the
engine asks for them.** Advantage is one `RollResult` with two faces (invariant #5 already keeps
faces a list), plus which face was kept — `natural()` reads `faces.getFirst()` today and must read
the kept die instead. A multi-target save is one roll per target, in initiative order.

### 5d. Every decision that is not deterministic is recorded

Replay re-drives the engine from recorded events (`ReplayRunner` maps `CombatStarted` to
`combat().start()`, and so on). That works for the monster side only because `GoblinAi` is
deterministic. The new rules add three kinds of decision:

| Decision | Who makes it | How it replays |
|---|---|---|
| Monster tactics within a stance | Engine, deterministic, ties by id. **No RNG in the AI** | Re-executed |
| Stance per enemy round (§8) | The tools model, closed enum | Recorded as `StanceSet`, read back like `RoomDressed` |
| A player's reaction (take Shield or not) | The player | Recorded as an input event (`ReactionAnswered`, inert in the fold, like `PlayerSaid`), *including a decline* — otherwise replay cannot tell "declined" from "never offered" |

### 5e. Schema

New events mean a new `Event.SCHEMA_VERSION`. M1 takes it to 4; this milestone takes it to at
least 5 and refuses every older log, per the standing rule. `crypt-fight.jsonl` is re-recorded with
`./gradlew recordFixture`, and a played M5 session joins `docs/evidence/`. The bump happens once, at
the start of phase 1, not once per phase (§11).

---

## 6. Who decides what

The governing principle is unchanged and does all the work here: **the LLM proposes, the engine
adjudicates** (design §1).

| Decided by the rules | Decided by the LLM, through a closed enum | Decided by the player |
|---|---|---|
| Initiative, turn order, the economy | Exploration DCs (unchanged, `Difficulty`) | Which action, target, square, spell, slot |
| Every hit, save, damage roll, resistance | Which creature kinds appear, from the site's roster (`spawn_entity`'s enum grows from `goblin`) | Reactions, by policy or prompt (§14 Q5) |
| Which conditions land, for how long | **Stance per enemy round** (§8) | Which pregen to play (§14 Q2) |
| Reaction eligibility; monster reactions | Narration of every beat | |
| Concentration, durations, effect ends | | |
| Monster movement and targeting within a stance | | |
| Legal sets shipped to the client | | |

**What the narrator is told.** The engine states facts and the model writes prose
(`CombatSink.beat`). New beats stay that plain: *"Vessk is knocked prone." "The ghoul's claws lock
Roderick's arm; he is paralyzed." "Roderick's shield flares and the blow glances off."* A condition
is named in plain words; a duration is never a number; hit points stay a band (*badly hurt*).

**What the narrator may not do** is unchanged and gets one new instance: it cannot narrate a
condition the engine did not apply. The reconcile pass gets no condition tool. A narrated stun with
nothing behind it is the hotdog (design §17 risk 3), and `assert_fact` is the only thing that may
record it.

**Free text in combat** still reaches the DM without consuming the turn (`PlayerAction.FreeText`).
It maps onto an existing action or stays narration; *"I kick the brazier into the ghoul"* becomes
Shove aimed at a prop, a phase 5 seam (§14 Q7, settled).

---

## 7. Resources and recovery

ADR-0013 holds: *no engine resource is spent as a consequence of a value the model selected.* Every
new resource is spent by a rule or by the player, never by the narrator.

- **Spell slots** and **long-rest features** do not recover inside a delve. A delve is one sitting;
  a long rest is the gap between delves. That makes a slot the same kind of thing as a potion — a
  finite thing the delve is spent against — which is what M4 wanted from scarcity.
- **Short-rest features** (Second Wind, Action Surge, Channel Divinity) recharge on M4's rest, and
  Arcane Recovery is spent there, once a delve. **The rest stays a fixed heal and a clock tick, never a roll** (M4 §5b); hit dice are
  out because they would make it one.
- **Potions work in combat as a bonus action** (§14 Q6, settled), reversing M4 §5c. That section
  found a mid-fight potion invalidates the tuning that made the gate sentence true, so the harness
  (§9) has to re-establish a doubt window with potions, Second Wind and the Cleric's healing all in
  the fight. A potion still restores a fixed 8 (*assumption*).
- **Turn Undead in a crypt** is a deliberate fit: a site full of skeletons and zombies gives the
  Cleric's Channel Divinity a job every delve.

---

## 8. Monsters: roles, then stance

**Roles** replace `GoblinAi`'s single behaviour with a small closed set, each deterministic, each a
generalisation of the code that exists:

| Role | Does | Roster examples |
|---|---|---|
| `BRUTE` | Close on the nearest foe, swing | skeleton, zombie, ogre, Brakk |
| `SKIRMISHER` | Hit and step out, using Disengage if it has a bonus action for it | goblin (Nimble Escape), wolf |
| `CONTROLLER` | Lead with the condition-applying attack; spread conditions before damage | ghoul, giant spider |
| `RANGED` | Keep distance, shoot, retreat from adjacency | skeleton archer, hobgoblin with a longbow |
| `SWARM` | Surround; Pack Tactics where it has it | giant rats, wolves |

**Stance** sits above roles, exactly as design §8 describes and as `GoblinAi`'s javadoc expects:
one tools-model call per enemy round for the whole enemy side, choosing per monster from a closed
`Stance` enum — `PRESS`, `HOLD`, `PROTECT(target)`, `FALL_BACK`, `FLEE`. The model reads the fiction
(a wounded cultist runs, a bodyguard holds by its master); the engine picks every square, target and
roll. **A fight must be fully playable with no stance call** — a missing or rejected call leaves each
monster on its role's default, the same degrade-to-default shape as a rejected tool call today. The
stance is recorded (`StanceSet`, §5d).

**`FLEE` is the one exit legal in combat, and only for monsters** (§14 Q8, settled). A monster
under `FLEE` that reaches a door leaves the fight: it is marked fled, it stops counting for the end of
combat, and the ALERT clock ticks as it raises the alarm. The party still cannot leave mid-fight —
exits stay withheld from `use_exit` in combat, as since M2. The engine decides the route and the
crossing; the stance call only chose to run.

**The starting roster** (*assumption*: CR values from the SRD, to be checked on transcription), cut
to the crypt biome M4 and M1 build and to the art pipeline's body types:

| Monster | CR | Body type | Why it is here |
|---|---|---|---|
| Skeleton | 1/4 | humanoid | The mesh the goblin already wears (`emberdelve-87x`). Vulnerable to bludgeoning |
| Zombie | 1/4 | humanoid | Undead Fortitude — the first `OnDropToZero` trigger |
| Goblin | 1/4 | humanoid | Nimble Escape — the first bonus-action monster |
| Giant rat | 1/8 | four-legged | Pack Tactics, the swarm role |
| Wolf | 1/4 | four-legged | Knocks prone on a hit |
| Giant bat | 1/4 | winged | Flies; the winged rig's first use |
| Hobgoblin | 1/2 | humanoid | Ranged pressure; Martial Advantage |
| Gray ooze | 1/2 | blob | Corrodes; the blob rig's first use |
| Ghoul | 1 | humanoid | Paralysis — the condition that makes a fight frightening |
| Giant spider | 1 | crawler | Web (restrained), poison; the crawler rig's first use |
| Ogre | 2 | humanoid | The successor to Brakk's slot as the hoard's brute |
| Owlbear | 3 | four-legged | The art pipeline's first build, end to end |

Twelve, toward design §6's ~30. Composition rules over CR math (design §10) are the generator's job;
this spec only has to make the roster expressible.

---

## 9. Tuning: the sim becomes the engine

`m4-attrition-sim.py` mirrors `resolveAttack` and `GoblinAi` line for line. That is viable for forty
lines and not for an effect interpreter: a second implementation of conditions, reactions and twelve
monsters would drift from the first within a week, and the M1 fight budget would silently describe
a game that no longer exists.

**Proposal: replace the Python mirror with a Java harness that runs the real `CombatEngine`** with a
`RandomDiceRoller`, a scripted player policy per class, and no model. It produces the same tables M4
§5a and M1 §7c use (dropped-from-full, doubt window, survives-at-5) and `emberdelve-q8o`'s fix comes
free, because the real engine has no free approach turn. The Python sim stays in `docs/evidence/` as
the record of how M4 was tuned.

What the harness has to re-measure, and why each one moves:

- **The encounter ladder per class.** A Wizard at the Fighter's numbers is a different game; each
  pregen gets its own doubt window.
- **In-combat healing** (Second Wind, Cure Wounds, Healing Word) against M4 §5c's finding.
- **The action economy against a party of one** once Thunderwave, Sleep and Disengage exist — the
  first time the player can answer "N weak enemies" at all.

### 9a. Phase 0 as built

Built 2026-12-13 on `emberdelve-m5c.1`; its seven questions were settled the same day and are
recorded here, so this section and the bead are the whole of phase 0. Nothing in it changes a
number a player sees, an event, or `Event.SCHEMA_VERSION`.

**The seam.** `attack` is declare → roll → `AttackRolled` → damage roll → `DamageLanding` →
resolve; `moveTo` is declare → walk the path square by square, asking `LeavesReach` for every foe
whose reach the mover leaves → resolve. Every window is asked and none is answered, so the dice are
rolled in the same order, one `AttackResolved` and one `EntityMoved` are appended per action, every
refusal message is unchanged and `CombatView` gains no field. Moves are covered now (settled), so
phase 1's opportunity attack does not reopen `moveTo` with a rules change riding on it.

**The harness.** `server/src/test/java/dm/sim/`, run by `cd server && ./gradlew sim` (add
`--args='--quick'` for a tenth of the samples); it writes `docs/evidence/m5-phase1-harness.md` (phase 0 wrote `m5-phase0-harness.md`).
It drives `CombatEngine` directly, one fresh `EventLog` and one seeded `RandomDiceRoller` per fight,
on a parallel stream, so a run is repeatable and nothing touches `server/sessions/`. Settled:

- **Ground.** An open arena with every foe beside the hero, which is the Python sim's model, carries
  the cross-check; the authored rooms, from the party's entry square, carry the report on today's
  fights.
- **Figures.** PR 3's corrected tables only. The harness has no free-approach switch; the old
  figures stay in M4 §5a as history.
- **Hero.** Python's roster order for the cross-check, weakest adjacent foe first (ties by id) in
  the rooms. The report names which each table used.
- **Delves.** Careful and greedy delves as well as single fights: the fights run through the engine,
  and rests (4) and potions (8) between them are the Python `delve()` arithmetic, two of each.
- **The bar, fixed before any run.** Every rate within 1.5 percentage points of Python's, and every
  doubt-window edge and 50% point within 1 hp, at Python's sample sizes. The JUnit cross-check runs
  fewer fights at 3 points.
- **The kept die** is not phase 0's; it moved to phase 1 (§11).

**Result.** Every ladder row and both delves within the bar; the authored rooms are far gentler
than the ladder (a lone skeleton drops a full-health fighter about 0.1% of the time). One stat
disagrees and is reported rather than patched: the Python brute has DEX 0 and
`content/entities/brute.json` gives it +1, worth under half a point.

---

## 10. The client and the narrator

### 10a. The server ships the answers

Invariant #1 taken literally, as `CombatView` already does with `legalMoves` and `legalTargets`:

- **Per action, its legal set.** `CombatView` grows a list of available actions, each with its own
  legal targets or squares, and the remaining economy (action, bonus, reaction, movement).
- **Area footprints, computed by the server.** For an area spell the server ships, per legal origin,
  the squares it would hit. The client highlights; it never works out a cone. They are sent **on
  selection** (§14 Q9, settled): picking the spell asks, the server answers in one message, and
  `CombatView` stays the size it is on every turn that casts nothing. A read-only request, so it
  emits no event and never reaches the log.
- **Conditions on `EntityView`** as a closed list, so the client can draw a chip and choose a clip.
  Never a duration, never a number.
- **Resources as counts** — slots left, feature uses left. Not a character sheet; the anti-goal
  stands. The test is *does the player need this number to choose this turn's action*.

### 10b. Animation clips

The art pipeline's clips (`docs/art-pipeline.md`, unmerged) map onto actions with no new clip:

| Engine | Clip |
|---|---|
| Melee attack, opportunity attack | attack |
| Ranged attack, spell attack | ranged attack |
| Cast a Spell (save or area), class feature | cast |
| Dodge action; a miss caused by a reaction (Shield) | dodge |
| Damage taken | hit |
| Drop to 0 | death |
| Shove, grapple, Use an Object | interact |
| Move, Dash, Disengage | walk |

Prone, paralyzed and restrained want a pose rather than a clip. *Assumption:* a held frame of
`death` or `hit` reads well enough for the first cut; a dedicated pose is an art-pipeline ask.

### 10c. Dice

`isDramatic()` keys off purpose (`docs/notes/dice-and-sound.md`). Saves become dramatic like attacks. A save
forced on three creatures throws **one tray of three d20s**, each labelled, rather than three
throws — the faces list already allows it. Damage still goes straight to the log.

### 10d. Narration

*Dramatic beats only* stays the rule. The structural test grows by three: the player's own action
narrates on a kill, a crit, a fumble, **a condition landing**, **an area hitting more than one
creature**, or **a reaction changing the outcome**. Consecutive enemy turns narrate as one call per
enemy round rather than one per monster, so a round of three skeletons is one narration call,
not three in a row; the enemy turn is still the animation's cover.

---

## 11. Order of work

Each phase ends on the suite passing, every replay identical and a harness report, plus a manual
play check of its mechanics, and each leaves the game shippable. A phase's *Check* line is that
manual check, not a gate: the one played gate is the milestone gate after phase 4 (§15c P1-Q6,
settled 2026-12-14).

**Phase 0 — The seam, no behaviour change. Runs alongside M1 (Q1).** Open declare → windows → resolve in `CombatEngine` with
an empty window list. Build the Java sim harness (§9) and check it against the Python sim's
corrected M4 tables (PR 3 already closed `q8o`, so there is no free-approach switch to reproduce).
*Gate:* every existing replay identical; harness matches the Python numbers. Built and settled:
§9a, bead `emberdelve-m5c.1`.

**Phase 1 — The 5e core on the existing cast.** Abilities and proficiency, the full economy, Dash,
Disengage, Dodge, Shove, advantage and disadvantage (with the kept die added to `RollResult`,
moved here from phase 0 because nothing rolls with advantage before this phase), opportunity
attacks through the window, damage types and resistances. Skeleton replaces the goblin stat block on the goblin's mesh. Schema bump.
*Check:* each new verb and an opportunity attack seen working in play; replays identical.

**Phase 2 — Saves, conditions, effects, concentration.** The `Effect` and `Trigger` interpreter, the
nine conditions, durations, concentration. Roster grows to the twelve in §8 with their traits.
*Check:* a ghoul paralyzes the fighter, the narrator says so and nothing it did not do.

**Phase 3 — The four classes.** Pregens as content, at the fixed level (§14 Q3); spells, area
templates, class features, short-rest recharge; pregen choice on the title screen. *Check:* one
delve each as two different classes.

**Phase 4 — Roles and the stance layer.** `GoblinAi` becomes the role table; the stance call and
`StanceSet`, a deadline on the call with role defaults on a miss, and `FLEE` through a door (§14 Q8,
Q11, settled). *Check:* a fight that reads as coordinated, and the same fight with stance switched
off still playable.

**Phase 5 — Terrain, as a seam for the generator.** Cover, difficult terrain and hazards read off
the room definition, which is where terrain already lives (`RoomDefinition.isObstructed`), and props
that an existing action can tip into a hazard (§14 Q7). Built only if the
generator's room templates are ready to place it.

**The milestone gate** is played after phase 4, in the real client, two sessions, two classes:

1. In each fight, at least one turn where the player chose something other than close-and-swing, and
   it changed the fight.
2. Both sessions replay identically.
3. No narrated condition, reaction or area without the engine having produced it.
4. An enemy round still resolves and narrates in under ~4 s (the table in `docs/notes/latency.md`).
5. The doubt window still exists for each class, re-measured by the harness against a generated site.

---

## 12. What this milestone does not build

A rules engine for 5e. It builds the shape of one and the trim of content §3 names. No levels, no
party, no inventory, no death saves, no magic items, no feats, no Counterspell, no Hide, no
terrain beyond a seam, no spell list beyond what four pregens at one level carry. The long tail is
design §17 risk 7, and the trim list is *"a commitment, not a suggestion"*.

---

## 13. What approving this changes in AGENTS.md

These are operational rules this spec contradicts. Nothing here changes until the spec is approved.

- **Invariant #10** (*do not add tools, entity types, props, or rules beyond what is listed*) — the
  rules list becomes this spec's §3.
- **Anti-goal** *do not build a rules engine yet* — retired for this milestone, as design §6 says it
  will be.
- **Anti-goal** *do not build a character sheet UI* — kept, with §10a's test written next to it.
- **Hardcoded shortcuts:** the Fighter, Goblin and Brute rows and *attack resolution* move to content;
  *skill check DCs* stay.
- **LLM tools:** `use_item` is offered in combat for a potion (§14 Q6); `spawn_entity`'s kind enum grows to the site's roster; the stance call is added as a
  separate call, not a twelfth tool on the mechanics pass.
- **Combat section** (since 2026-12-14 in `docs/notes/combat.md`): *no reach, no cover, no
  opportunity attacks, no conditions* is replaced.
- **Current milestone and Next** lines, and the milestones table (since 2026-12-14 in
  `docs/roadmap.md`).

---

## 14. Open questions for review

One at a time, each with a recommendation. Numbered so they can be settled out of order.

**Q1. Where does this sit against M1's generated site?**
*Recommendation:* phase 0 now, alongside M1 — it changes no number, and its Java harness is what M1's
fight budget should be computed with anyway (it fixes `q8o`). Phases 1+ after M1's gate, because each
of them moves the numbers M1 budgets fights against, and a generator tuned to a ruleset that is
changing underneath it gets tuned twice.
*Pushback:* if depth in combat is what you want to play next, is M1 still the more important
question — or should the generator wait for the rules it will have to budget?
**Settled 2026-12-12:** groundwork now, rules after M1. Phase 0 runs alongside M1 and changes no
number; phases 1+ start after M1's gate.

**Q2. Party of one with a choice of class, or a party?**
*Recommendation:* party of one, pick one of four pregens at the title screen. Every M4 and M1 number
assumes one body; the classes have to be fun alone first; the second body is its own milestone with
death saves and a downed state attached.
*Pushback:* reactions like Protection, the Cleric's healing and flanking are at their best with an
ally. Is solo the game you want, or a step on the way to a party?
**Settled 2026-12-12:** one hero, one of four pregens picked on the title screen. A party is its
own later milestone, with death saves and a downed state.

**Q3. Which fixed level?**
*Recommendation:* level 3. Every class has its subclass, 2nd-level spells exist, a Wizard has enough
hit points to survive a goblin, and there is no leveling to plan around because nothing persists.
*Pushback:* level 1 keeps M4's tuning closer and the content smaller. Is depth worth re-tuning
everything from scratch?
**Settled 2026-12-12:** level 3. Every pregen is built there, no leveling, and all fight tuning is
redone by the harness (§9).

**Q4. SRD 5.1 or SRD 5.2?**
*Recommendation:* SRD 5.2, for weapon mastery — Topple, Push, Vex and friends give martial classes a
choice every turn with no spell slots and almost no new engine. *Checked 2026-12-12* on D&D Beyond's SRD
page: SRD 5.2.1 is CC-BY-4.0 and lists weapon masteries as an addition. *Still an assumption:* that
it keeps the four subclasses above; check the PDF's contents before transcribing anything. Design §14 names 5.1.
*Pushback:* 5.1 has years of open JSON dumps to transcribe from; 5.2's may be thinner. Is weapon
mastery worth hand-transcription?
**Settled 2026-12-12:** SRD 5.2 (the 2024 rules), for weapon mastery. Content is transcribed by
hand from the SRD 5.2.1 text where no open data exists, with CC-BY-4.0 attribution and no D&D
branding (design §14). Confirm the four subclasses are in it before phase 3 starts.

**Q5. How does the player answer a reaction?**
*Recommendation:* free reactions are a standing policy (opportunity attacks always taken);
reactions that cost a resource (Shield, the only one at level 3) prompt in the dice tray,
holding the enemy turn, with a short timeout that declines. The decision is recorded either way
(§5d).
*Pushback:* a prompt on every enemy attack against a Wizard is a lot of clicking. Would a "Shield if
it turns a hit into a miss" policy be more fun than the choice?
**Settled 2026-12-12:** free reactions are automatic (opportunity attacks always taken); reactions
that spend a resource prompt in the dice tray, holding the enemy turn, and decline on a short
timeout. Every answer is recorded, declines included (§5d).

**Q6. Do potions work in combat now?**
*Recommendation:* still no, as a deliberate house rule against SRD 5.2 (which makes drinking a
potion a bonus action). The Cleric and Second Wind already put healing in combat, the harness has
to measure that first, and a bonus-action potion would move every class's numbers at once.
Revisit once the harness has measured in-combat healing.
*Pushback:* "I drink a potion mid-fight" is one of the most natural things a player types. Does
refusing it read as the game being stingy?
**Settled 2026-12-12:** yes, as a bonus action, per SRD 5.2. This reverses M4 §5c's exploration-only
rule: `use_item` is no longer withheld in combat for a potion, and the combat bar gets the potion
button. The harness (§9) tunes every class with mid-fight potions in it from the start.
*Assumption:* a potion still restores M4's fixed 8, not a roll, for the legibility reason M4 §5a
gives; flag it if you want SRD's dice.

**Q7. Can free text in combat become an action?**
*Recommendation:* only by mapping onto an existing action. *"I kick him over"* is Shove, *"I grab
him"* is Grapple, through one mechanics-phase tool with a closed enum of combat actions. No
improvised effects; anything else stays narration and the turn is not spent.
*Pushback:* rule-of-cool stunts (the brazier into the ghoul) are what a human DM is for. Is a closed
list a betrayal of the AI-DM premise, or the governing principle doing its job?
**Settled 2026-12-12:** map onto existing actions only, through one mechanics-phase tool with a
closed enum. Anything else is narration and spends no turn.

**The seam this leaves for stunts** (Hampton's point, out of scope here): the brazier is not a new
rule, it is an existing action aimed at a prop. A prop gains a closed-enum interaction in its room
data — `TOPPLE` with a hazard it leaves behind (fire, an area, damage dice, a duration) — and Shove
becomes legal against it. The engine computes the area and the damage like any other effect; the
model only maps *"I kick the brazier"* onto Shove-the-prop. That fits the `Effect` interpreter
unchanged and arrives with phase 5's hazards, where room templates already place props.

**Q8. Can a monster flee through a door?**
*Recommendation:* yes, monsters only, under `FLEE`. A fled monster leaves the fight and is marked,
and the ALERT clock ticks — the escapee raises the alarm. The party still cannot leave mid-fight.
*Pushback:* that makes exits in combat legal for one side. Is the asymmetry worth the fiction?
**Settled 2026-12-12:** yes, monsters only, under `FLEE`. The ALERT tick is the cost of letting
it go; chasing it is a later question, since the party's exits stay closed until the fight ends.

**Q9. Area footprints: all at once, or on selection?**
*Recommendation:* on selection. The client asks for an area spell's footprints when the player
picks it; the server answers in one message. A room of 12×12 origins is small, but most turns never
pick an area spell.
*Pushback:* a round trip is latency in the < 100 ms click path. Should the first area spell's
footprints ride along with `CombatView` so the first selection is instant?
**Settled 2026-12-12:** on selection. The server is local, so the round trip is well inside the
click budget; if play shows a lag on the first pick, prefetching that one spell's footprints is the
fix, not shipping every area spell every turn.

**Q10. Does the Rogue get Hide in combat?**
*Recommendation:* not in this milestone. Hide needs line of sight and the light model, and the Rogue
gets Sneak Attack from advantage the engine will already produce (a prone, restrained or paralyzed
target), and from an ally beside the target once a party exists. Revisit with cover in phase 5.
*Pushback:* a Rogue who cannot hide in a crypt the engine keeps dark is the obvious missing piece.
Is the M4 dark worth wiring into Stealth now?
**Settled 2026-12-12:** not yet; revisit with cover in phase 5, where line of sight arrives. A solo
Rogue still has advantage to spend on Sneak Attack without hiding: Steady Aim (*assumption*: a
level 3 bonus action in SRD 5.2, to check on transcription), Vex from a shortsword's mastery (item
17), and prone, restrained or paralyzed targets.

**Q11. Is the stance layer in this milestone?**
*Recommendation:* yes, as phase 4, with a fight playable without it. Design §15 bundles it here for
a reason: with five roles there is finally an intent to choose.
*Pushback:* it is a model call on the enemy round's critical path. Would a deterministic role
default be enough to judge the gate, leaving the stance call for later?
**Settled 2026-12-12:** yes, as phase 4 (§11). The tail risk is handled by the degrade path, not by
dropping the call: the stance call gets a short deadline (*assumption*: about 1.5 s, tuned in play),
and on a miss every monster plays its role default for that round. `StanceSet` records what was
actually used, defaults included, so a replay never waits on a model. `FLEE` (Q8) arrives with this
phase; before it, no monster runs.

**Q12. Which monster first, after the skeleton?**
*Recommendation:* the ghoul. Paralysis is the condition that makes a fight frightening, it exercises
saves, durations and save-ends in one stat block, and it lives in a crypt.
*Pushback:* the owlbear is the art pipeline's first build. Should the rules milestone pull its first
monster from the art milestone's, so both land together?
**Settled 2026-12-12:** the ghoul. Until the art pipeline builds one it stands on the humanoid body
with a placeholder mesh; the rules do not wait on the model. The owlbear follows when its art lands.

---

## 15. Phase 1: the plan, and its open questions

Planned 2026-12-14, after M1's gate (PR 6, merged). The work units are the beads
`emberdelve-m5c.2` to `m5c.8`; this section holds the decisions they rest on. Six questions were
asked below, each with a recommendation, and all six are settled. The server half is built
(§15d); the client half is `m5c.7` and the harness report is `m5c.8`.

### 15a. What phase 1 is, read against the code on `main`

§11 phase 1 lists: abilities and proficiency, the full economy, Dash, Disengage, Dodge, Shove,
advantage and disadvantage with the kept die, opportunity attacks through the window, damage types
and resistances, the skeleton stat block, and the schema bump. Three facts on `main` change how
that list lands:

- **The schema is already 5.** M1 took it there (`SiteLaidOut`, `SiteDressed`). Phase 1 takes it to
  **6**. That refuses the four M1 gate sessions in `docs/evidence/m1/`, which move to
  `docs/evidence/archive/` like every gate session before them, and `crypt-fight.jsonl` is
  re-recorded with `./gradlew recordFixture`.
- **The skeleton kind exists, on the goblin's numbers.** `emberdelve-87x` renamed the kind and left
  the stat block (AC 12, HP 6, +3, 1d4+1). §11's "skeleton replaces the goblin stat block" is the
  stat block, and it is Q1 below.
- **The kept die is already first.** `AbstractDiceRoller` puts the kept face at `faces[0]` and the
  discard at `faces[1]`, so `natural()` already reads the kept die. *My call:* `RollResult` gains no
  field; the convention is the record of which face was kept, and the client dims `faces[1]` when
  the request's `advantage` is not `NORMAL`. Phase 1's work on the die is the tray, not the model.

### 15b. Settled by the spec, so not asked again

- **Abilities and proficiency** go on `Entity` from the content files that already carry all six
  modifiers. The fighter's attack bonus is derived (STR + proficiency); monsters keep their flat
  stat-block numbers (§3 item 1). Initiative reads the content DEX, so **the brute's +1 stands** and
  the Python sim's 0 stays history (§9a). *My call, flag it if wrong.*
- **Damage types** go on every attack in content: longsword slashing, shortsword piercing. The
  skeleton gains vulnerability to bludgeoning and immunity to poison. Nobody deals either yet, so
  neither changes a number in phase 1; they are there so phase 2 cannot forget them.
- **Opportunity attacks are automatic** for both sides (§14 Q5). `Window.LeavesReach` gets its
  first answer: the reactor spends its reaction and swings, and the move's run is `EntityMoved` to
  the square that left reach, the opportunity `AttackResolved` (economy `REACTION`), then
  `EntityMoved` for the rest of the path if the mover still stands (§5b). Disengage closes the
  window for the rest of the turn.
- **`SkeletonAi` stays the brute role.** It closes and swings and never leaves reach, so in phase 1
  only the player can provoke. Roles are phase 4.
- **Grapple waits for phase 2.** It applies the grappled condition, and conditions are phase 2.
- **The economy** — action, bonus action, reaction, movement — is folded into `CombatRecord`, and
  Dash, Disengage and Dodge append one `ActionTaken` event each. `AttackResolved` gains `economy`,
  `damageType` and `source` (§5b).
- **No new LLM tool.** Free text in combat still maps onto nothing in phase 1; the closed combat
  enum of §14 Q7 arrives when there are enough verbs for it to choose between (phase 3).

### 15c. Open questions

**P1-Q1. When do the SRD stat blocks arrive?**
*Recommendation:* not in phase 1. Phase 1 re-expresses today's three stat blocks through abilities
and proficiency **with the same totals** (Roderick +5, 1d8+3; the skeleton +3, 1d4+1; Brakk +4,
1d8+2), so the harness can say exactly how much each new rule moves the fight. The SRD 5.2 skeleton
(*assumption*, to check on transcription: AC 14, HP 13, +5, 1d6+3) and the level-3 pregens land
together in phase 3, which retunes everything once (§14 Q3). The other order tunes twice: an SRD
skeleton against a level-1 fighter is a fight nobody will ever play.
*Pushback:* the harness already says a careful delve is lost 47% of the time against a 25% target.
Is a phase that keeps the numbers on purpose also keeping a game that is too hard for two more
phases?
**Settled 2026-12-14:** wait for phase 3. Phase 1 keeps today's totals, re-expressed through
abilities and proficiency; the SRD skeleton and the level-3 pregens land together in phase 3, with
one retune.

**P1-Q2. Prone and Dodge before the effect system.**
Shove's prone, Dodge and Disengage all last past the moment they are taken, and §3 item 9 says a
condition is an effect, never a boolean on a creature. The interpreter is phase 2.
*Recommendation:* bring the smallest piece of §4 forward: the `ActiveEffect` record and
`EffectApplied` / `EffectEnded` events, with a closed list of three kinds in phase 1 — `PRONE`
(until the holder stands, which costs half its speed), `DODGING` (until the start of its next turn)
and `DISENGAGED` (until the end of this turn). Phase 2 grows the list and adds the interpreter on
top, rather than replacing three booleans.
*Pushback:* a turn-scoped flag on `CombatRecord` is ten lines and phase 2 rewrites it anyway. Is the
effect record worth building before there is an interpreter to read it?
**Settled 2026-12-14:** the small effect record now: `ActiveEffect`, `EffectApplied` and
`EffectEnded`, with `PRONE`, `DODGING` and `DISENGAGED`. Phase 2 grows the list and adds the
interpreter on top.

**P1-Q3. Does the potion move to a bonus action in phase 1?**
§14 Q6 settled that it does; it did not settle when.
*Recommendation:* now. Phase 1 builds the bonus action, and without the potion nothing the player
has can spend one: Second Wind is a class feature and lands in phase 3. A bonus action with nothing
on it is a slot the player can see and never use. The harness measures the change to the careful
and greedy delves in the same report.
*Pushback:* the potion in combat moves every number at once (M4 §5c), and P1-Q1 keeps the numbers
still on purpose so each rule can be measured alone. Should the potion wait for phase 3's retune too?
**Settled 2026-12-14:** in phase 1, as a bonus action (`emberdelve-m5c.6`). The harness reports
its change to the careful and greedy delves as its own row, so it is still measured alone.

**P1-Q4. Does the board show where a move provokes?**
The success criterion is a better move the player *can see*. An opportunity attack the player only
learns about after the step is a trap, not a decision.
*Recommendation:* yes. `CombatView` gains `provokingMoves`: the legal squares whose path leaves a
foe's reach, computed by the server (invariant #1). The overlay draws them in a warning tint, and
after Disengage the list is empty. The path the tint describes is the one `moveTo` walks, so the
warning and the swing cannot disagree.
*Pushback:* a 5e table does not warn you; you are meant to know. Does a tinted square take the
decision away by making it obvious?
**Settled 2026-12-14:** mark them. `CombatView.provokingMoves`, computed by the server from the
path `moveTo` walks, tinted by the overlay; empty after Disengage.

**P1-Q5. How does the combat bar carry five new verbs?**
Today it has Attack, Move and End Turn. Phase 1 adds Dash, Disengage, Dodge, Shove (with a choice of
prone or push) and Potion.
*Recommendation:* group by the economy the server ships. The action row holds Attack, Shove, Dash,
Disengage and Dodge; a second, smaller row holds Potion under BONUS; Move and End Turn stay where
they are. Shove picks a target, then offers KNOCK DOWN or PUSH beside it. Each button is lit or dim
from `CombatView.actions`, never from a rule in the client.
*Pushback:* eight buttons is starting to be a character sheet (§13 keeps that anti-goal). Should
the rarer verbs (Dash, Disengage) live behind a "more" button?
**Settled 2026-12-14:** all visible, grouped. An action row (Attack, Shove, Dash, Disengage, Dodge),
a smaller BONUS row (Potion), Move and End Turn where they are; Shove then KNOCK DOWN or PUSH. Lit
or dim from `CombatView.actions` only.

**P1-Q6. What does phase 1's gate count?**
§11 says: a played fight where Disengage or an opportunity attack decided something. With the brute
role only, a skeleton never leaves reach, so the player's opportunity attack never fires, and there
is no ranged foe to Dash at.
*Recommendation:* the gate has two halves. Played: one session where the player took at least one
action other than Attack, Move and End Turn, and it changed the fight. Measured: the harness gains a
`TACTICAL` hero policy (Dodge when the next hit could drop it, Shove prone then attack, potion as a
bonus action) and its loss rate beats `WEAKEST_FIRST` on at least one ladder row. Both replays
identical.
*Pushback:* if neither half can pass because the skeleton has no reason to do anything but close,
is the honest answer to pull the `SKIRMISHER` role forward from phase 4?
**Settled 2026-12-14:** no played gate per phase. Hampton builds the whole milestone through phase 4
before the thorough played gate (§11's milestone gate), checking each phase's mechanics by hand as
it lands. Phase 1 closes on the suite, identical replays, the harness report (with the `TACTICAL`
policy, as a measurement rather than a pass mark) and his manual check. The skirmisher stays in
phase 4.

### 15d. As built (server, 2026-12-14)

What the build settled that the questions above did not. Each is my call; flag any that is wrong.

- **Shove is the SRD 5.2 save, not a contest.** 5.2 made Shove an Unarmed Strike option: the target
  makes a STR or DEX saving throw (its better modifier, ties to STR) against DC 8 + the shover's
  STR + proficiency. The fighter's DC is 13. A Dodging target has advantage on a DEX save. The
  `m5c.5` bead said Athletics contest, from 2014 rules; it now says save. `Shoved` carries the
  ability, the DC and the save roll, so the fold and the replay need no content.
- **A push needs somewhere to go.** `CombatView.pushTargets` lists the foes in reach with a free
  square straight behind them, and a PUSH at anyone else is refused before the action is spent.
  The table rule (the shove happens and the target does not move) would spend the action on a
  result the board already knew.
- **A prone creature stands before it moves.** No crawling: `legalMoves` is empty while prone and
  the bar offers STAND (`StoodUp`, half speed rounded up). `SkeletonAi` stands first when it can.
- **Effects end with the fight.** They live on `CombatRecord`, so `CombatEnded` drops them; nothing
  outlasts a fight in phase 1. Phase 2's conditions will need a home outside combat.
- **`AttackResolved.source` is deferred.** Every attack in phase 1 is the creature's one weapon, so
  the field would carry nothing. It arrives with the first creature that has two attacks.
- **The potion is the bonus action, in the engine only.** The `use_item` tool stays withheld in
  combat (the dispatcher refuses it), so the model never drinks for the player; the bar's Potion
  button is the way.
- **One opportunity attack per foe per move**, from each foe whose reach the path leaves and whose
  reaction is unspent. A swing that drops the mover stops the move where it landed and ends the
  delve if no one in the party stands.
- **Schema 6 is in.** The four M1 gate sessions moved to `docs/evidence/archive/m1/` and are refused;
  `crypt-fight.jsonl` is re-recorded.

### 15e. As built (client and harness, 2026-12-14)

- **The combat bar groups the verbs** (P1-Q5): an action row (Attack, Shove, Dash, Disengage,
  Dodge), a bonus row (Potion), a move row (Move, and Stand only while prone), then End Turn.
  Every verb is always drawn and is lit only when `CombatView.actions` lists it. Shove opens two
  ways, knock down and push; with one foe in reach the way sends at once, with more the board is
  armed and the next click on a foe sends it. Push is lit only for `pushTargets`.
- **A provoking square has its own tint** (P1-Q4), magenta over the usual move tint, from
  `provokingMoves`. A prone token tips back; nothing else on the client knows about effects.
- **The harness has two new heroes** (`m5c.8`). Shove first is worse than swinging in every fight
  measured: a lone hero with one attack a turn spends the swing to buy advantage on the next one,
  and the target stands on its own turn. The tactical hero, carrying the potions into the fights
  and drinking them as the bonus action, cut the careful delve's losses from about 47% to about
  28% in a quick run. Report: `docs/evidence/m5-phase1-harness.md` (phase 0's stays as it was).

---

## 16. Phases 2 to 5: the order re-cut

Planned 2026-12-14, after phase 1 merged (PR 8). Five questions were asked, each with a
recommendation, and Hampton settled all five the same day. They re-cut §11's phases 2 and 3; §11
is kept as the original plan and this section wins where they differ.

**P2-Q1. Phase 2's roster against P1-Q1.** §11 grows the roster to twelve in phase 2, but P1-Q1
holds the SRD stat blocks for phase 3, so they land with the level-3 pregens in one retune.
**Settled:** split. Phase 2 is the effect engine on today's cast plus **one** SRD monster, the
ghoul, reachable by debug spawn only (the generator does not place it). Concentration moves to
phase 3b, where the first caster arrives.

**P2-Q2. Playtest beads.** **Settled:** `emberdelve-ik6` (a late spawn misses initiative) is fixed
first, on its own, because phase 2's hand check starts fights through those paths.
`emberdelve-e3i` (the tray colours by the roller's success) folds into phase 2's dice work, since
saves forced on foes are exactly where that reads backwards: every roll is coloured by whether it
went the player's way. `emberdelve-qsh` stays open for later.

**P2-Q3. Phase 3 split.** **Settled:** 3a martial, then 3b casters, each playable when it lands.

**P2-Q4. Art.** **Settled:** the rules never wait on art (as Q12 did for the ghoul). A creature
with no model stands on a placeholder: a recoloured Skeleton_Warrior for monsters, a recoloured
Knight for heroes. **The generator places only monsters with their own model**, so a delve never
shows a "wolf" that is a skeleton; the rest are reachable by debug spawn. Art runs in its own
thread, in parallel; downloading or buying a kit waits on Hampton.

**P2-Q5. Phase 5.** Its prerequisites are three: the effect interpreter and area templates (phases
2 and 3b), a line-of-sight model, and rooms whose props carry terrain placed with intent by the
generator. **Settled:** the first two are built inside M5 — line of sight in 3a, with the first
ranged attacks. The third is a generator spec of its own and **out of M5's scope**; phase 5 is one
deferred bead until that spec exists.

### 16a. The phases as re-cut

**Phase 2 — The effect engine.** Saving throws on all six abilities; the `Effect` and `Trigger`
interpreter of §4 grown from phase 1's `ActiveEffect`; the nine conditions; durations (start or
end of a turn, N rounds, save ends); Grapple; the ghoul (SRD numbers, paralysis) on a placeholder,
debug spawn only; saves in the tray (§10c), coloured by the player's side (`e3i`); conditions on
`EntityView` and a held pose; the §10d structural test grows by *a condition landing*. *Check:* a
ghoul paralyzes the fighter, the narrator says so and nothing the engine did not do.

**Phase 3a — Martial classes.** The SRD 5.2 transcription check (Q4: the four subclasses are in
it); pregens as content at level 3 and the picker on the title screen; Fighter (Champion) and Rogue
(Thief) with their features; weapon mastery (§3 item 17); short-rest recharge on M4's rest; ranged
attacks (normal and long range, disadvantage with a hostile adjacent) and line of sight; the SRD
skeleton and the humanoid monsters (zombie, goblin, hobgoblin, ogre) with their traits; the retune
for two classes. *Check:* a delve as each martial class; Topple makes prone worth taking alone.

**Phase 3b — Casters.** Spell slots, spell attacks and save spells; concentration; area templates
with footprints sent on selection (Q9); the Shield prompt in the tray (Q5); Cleric (Life, Turn
Undead) and Wizard (Evocation); the rest of the roster, as its art lands; the retune for all four.
*Check:* a delve as each caster.

**Phase 4 — Roles and stance.** Unchanged from §11: the role table, the stance call with a
deadline and role defaults, `StanceSet`, `FLEE` through a door, one narration per enemy round. Then
the milestone gate (§11).

**Phase 5 — Terrain.** Deferred until the generator spec exists (P2-Q5).

### 16b. Phase 2 as built

- **`emberdelve-ik6`** (before phase 2): a room's occupants spawn before the entry's clocks tick, so
  a fight an ALERT fill starts on entry has them in initiative. Replay spawns the recorded
  occupants at the same point (`GameEngine.crossExitReplaying`).
- **Saves (`m5c.9`).** `RollRequest` gains `ability`, set on a save, so the tray reads `DEX SAVE`
  and the log records what was tested: **schema 7**, `crypt-fight.jsonl` re-recorded.
  `CombatEngine.savingThrow` is the one path every save takes (Shove's moved onto it); Dodge gives
  advantage on DEX saves. *My call:* the tray of several d20s for one save forced on several
  creatures (§10c) waits for 3b, the first time anything forces a save on more than one.
- **Tone is the player's side (`e3i`).** The tray and the roll log keep the roller's words (HIT,
  FAILURE) and colour by the player's seat: a skeleton's hit is red, a foe failing a save against
  the hero's shove is green, a foe's natural 20 is the fumble red. A roller the scene does not
  hold reads as the player's.
- **The interpreter (`m5c.10`).** `Effect` is a sealed, closed vocabulary of two: `ApplyCondition`
  (kind, duration, a round limit, an optional `SaveEnds`) and `Save` (ability, DC, `onFail`,
  `onSuccess`). The rest of §4's list arrives with the first content that needs it. Every save an
  effect asks for is one `SaveMade` event (inert in the fold, its roll replayed in order), and
  what it decided follows as `EffectApplied` or `EffectEnded`. At the end of a holder's turn each
  save-ends effect gets its repeat save, then anything at its last round runs out. *My calls:*
  the first trigger is **on hit**, as `CombatStats.onHit` on the creature's one attack (the
  ghoul's paralysis rides there); a `Trigger` type waits for a second kind (Undead Fortitude's
  on-drop-to-zero, 3a). **Effects still end with the fight**: at a party of one a fight ends only
  when one side is down, so nothing in phase 2 can outlast one; the question returns with `FLEE`
  (phase 4) and with spells that last past a fight (3b).
- **The nine conditions (`m5c.11`)**, read from SRD 5.2.1's rules glossary rather than memory.
  Each is an `EffectKind`; paralyzed and unconscious *bring* incapacitated, and unconscious brings
  prone, derived when asked rather than stored, so ending the one ends the other — except that
  unconscious also lays a prone effect of its own, since a creature wakes still prone.
  Incapacitated empties `actions` and `legalTargets`, refuses every verb but End Turn, closes the
  reaction, and passes a monster's turn. Speed 0 (grappled, paralyzed, restrained, unconscious)
  empties `legalMoves` and refuses standing. A paralyzed or unconscious creature fails STR and DEX
  saves **without a die thrown**, so `SaveMade.save` and `Shoved.save` are optional. A hit from
  beside a paralyzed or unconscious creature doubles the dice. Frightened closes every square
  nearer its source. Dodge gives nothing to a creature that is incapacitated or at speed 0.
  Conditions reach the narrator as a beat ("You are paralyzed.") and as tags on the creature in
  the world state (`[paralyzed]`), never with a duration; a condition landing makes the moment
  dramatic, so the player's own action narrates (§10d). A stat block may list
  `conditionImmunities`. `UNTIL_HOLDER_NEXT_TURN_END` is content's way of saying the ghoul's
  "until the end of its next turn"; the engine turns it into a round when the effect lands.
  *My calls:* a frightened attacker always has its fear in sight (no line of sight until 3a);
  Blinded's failed sight checks and Poisoned's disadvantage on checks wait for checks in combat,
  since effects end with the fight.
- **Grapple (`m5c.12`)**, from SRD 5.2.1's Unarmed Strike. The target saves with STR or DEX,
  whichever is better, against 8 + STR + proficiency; a failed save puts a `GRAPPLED` effect on
  it whose source is the grappler. A creature holds one grapple at a time, and the free hand and
  the size limit are assumed, since every creature so far is Medium and nothing tracks hands. The
  grappler drags its catch at double cost into the square it just left (`Event.Dragged`, which
  replay re-derives from the move). A dragged creature provokes nothing and is never counted as
  left behind. Escape is the held creature's action: Athletics, or a DEX check standing for
  Acrobatics, whichever is better, against the grapple's DC. *My call:* Acrobatics is not added to
  `Skill`, because that enum is also `roll_check`'s closed list. Release is free. A grapple ends
  when the grappler is incapacitated, dead or out of reach, checked after every move, push,
  attack and condition. Monsters do not grapple yet and do not try to escape; nothing in the cast
  needs either.
- **The ghoul (`m5c.13`)**, from SRD 5.2.1 p. 288: AC 12, 22 hp, speed 30 ft, STR +1, DEX +2,
  CON +0, initiative +2, immune to Poison damage and to the Poisoned condition (Charmed and
  Exhaustion are not conditions the engine has). It attacks with its **claw** (+4, 1d4+2
  slashing): on a hit the target makes a DC 10 CON save or is Paralyzed until the end of its
  next turn. *My calls:* the stat block's Multiattack (two bites) and its bite (+4, 1d6+2
  piercing plus 1d6 necrotic) wait for 3a, which brings a creature more than one attack and
  more than one damage type a swing; the claw is the attack that makes a ghoul a ghoul. The
  "not an Undead or elf" exception waits for creature types. The ghoul is placed by the debug
  bar's "spawn ghoul" and nothing else; it draws as a tinted Skeleton_Warrior until the art
  thread delivers its own. A hero who is incapacitated on their own turn keeps the turn and
  ends it by hand: every verb is greyed but End Turn, and the narrator is told ("It is your
  turn, and you cannot move a muscle") with the foe's turn that caused it. *Playtest
  2026-12-15:* the first cut passed the turn automatically, which ran the ghoul's two swings
  together (a paralysis, a lost turn, then a natural 20 that paralyzed again) and read as a
  double attack. Hampton asked for the lost turn to be seen and clicked through.
- **The client (`m5c.14`).** Conditions are read from `CombatView.effects`, not added to
  `EntityView`: every condition today is a combat effect and ends with the fight, so the fight's
  picture is where they already are. A token captions its bar with what it holds ("paralyzed ·
  prone") and freezes its clip while paralyzed, restrained or unconscious; prone still tilts it.
  Grapple sits on the combat bar beside Shove and is aimed the same way (one foe in reach sends
  it, two arm the board); Escape and LET GO appear only when the server offers them. An ability
  check with no skill (a DEX escape) reads "DEX CHECK" in the tray. *Not built:* the multi-die
  save tray waits for 3b, where an area spell first asks several creatures to save at once.
- **A condition wearing off is narrated (playtest 2026-12-15).** Paralysis ends as the hero
  ends the lost turn, and End Turn is not a dramatic action, so the beat "You are no longer
  paralyzed" was collected and thrown away. The ghoul then paralyzed again, and the narrator
  told three paralyses as one. A condition that ends at a turn's end now raises
  `CombatSink.conditionEnded`; `WsHandler` carries the player's beats to the head of the foe's
  turn and narrates that turn, so the order reads: free, struck, held again. Carried rather than
  narrated alone, because a second call would lose the lock to the foe's turn and be dropped.

### 16c. Phase 3a as built

- **SRD check and pregens (`m5c.16`).** Q4's assumption holds: SRD 5.2.1 carries Fighter
  (Champion), Rogue (Thief), Cleric (Life Domain) and Wizard (Evoker), all four. Attribution is the
  SRD's own statement, in `CREDITS.md`, with no other naming of the publisher. Two pregens at level
  3, as content: **Roderick, Fighter (Champion)**, chain mail and the Defense fighting style for AC
  17, 28 hp (10 + CON 2 at level 1, 6 + 2 a level after), longsword 1d8 + STR 3; **Wren, Rogue
  (Thief)**, leather for AC 14, 24 hp (8 + 2, then 5 + 2), shortsword 1d6 + DEX 3 with finesse,
  DEX and INT saves, Expertise in Stealth. Their features (Second Wind, Action Surge, Improved
  Critical, Sneak Attack, Cunning Action, Fast Hands) are `m5c.17`; the shortbow waits on ranged
  attacks (`m5c.19`). The title screen shows a button per pregen; the pick rides on `begin`, and
  the server lays the same site out again around that hero before the opening is narrated, so the
  log's `PartySpawned` names the hero and replay spawns the same one. A click off the buttons is
  the fighter, as before. The rogue is the Knight tinted blue until its own model lands (P2-Q4).
  The harness cross-check against the Python sim pins the M4 hero (AC 16, 20 hp), so a
  disagreement there is the engine's, not the new stat block's.
- **Class features (`m5c.17`).** A stat block carries `features`, a closed enum (`Feature`), read
  by the engine; counted ones are folded per creature (`WorldState.featureUses`) and shipped as
  counts on `CombatView.featureUses`. **Fighter:** Second Wind (bonus action, 1d10 + 3, two uses),
  Action Surge (one use, offered once the action is spent, so it is never wasted), Improved
  Critical (a natural 19 is re-read as a crit before the tray sees it, so it says CRIT and hits),
  Remarkable Athlete (advantage on initiative and on Athletics, the escape contest included).
  Defense is already in the AC. **Rogue:** Sneak Attack (2d6, once a turn, rolled as its own die
  and recorded on the attack; advantage or an ally beside the target, so solo it is advantage),
  Cunning Action (Dash or Disengage as the bonus action), Steady Aim (bonus action before moving:
  `AIMING` for the next attack, `STEADIED` for speed 0, neither a condition). **Schema 8.** M4's
  rest regains one Second Wind and the Action Surge (spec §7). Left out, and why: the Champion's
  half-speed move after a crit (a free move without opportunity attacks wants a move grant the
  engine does not have yet), Hide (no stealth rules), and Fast Hands (the potion is already
  everyone's bonus action, so it changes nothing in combat). The rules tests written against a
  featureless hero run on `ContentLoader.featureless()`: Remarkable Athlete's second initiative
  die shifts every scripted fight, and the features have tests of their own.
- **Weapon mastery (`m5c.18`).** A stat block carries the wielded weapon's `mastery`, a closed
  `Mastery` enum grown as the kits need it: **Topple** and **Vex**. The fighter now carries a
  **battleaxe** (1d8 slashing, the longsword's numbers) because the longsword's mastery is Sap, and
  Topple is what makes prone worth taking alone (phase 1 playtest). Topple: on a hit, a CON save
  against 8 + STR + proficiency (13), or prone, through the effect interpreter, so it is a save
  with a narrated condition like any other; not rolled at a creature already down. Vex (the
  rogue's shortsword, and its shortbow when ranged lands): a hit that deals damage leaves
  `VEXING` on the rogue, sourced on the target, for advantage on the next attack at it before the
  end of the rogue's next turn, which is also what Sneak Attack wants. Every mastery here is always
  worth using, so none is asked. Monsters have none.
- **Ranged attacks and line of sight (`m5c.19`).** A stat block may carry a `ranged` weapon,
  resolved to numbers at load (`RangedAttack`: dice, type, to-hit, damage bonus, normal and long
  range in squares, mastery). The rogue's shortbow is 1d6 piercing, 80/320 ft, Vex. **Shoot** is
  an action at anyone in `CombatView.rangedTargets`: hostile, alive, within long range and in line
  of sight; adjacent foes included. Disadvantage beyond normal range, and with a hostile beside the
  shooter who can act; prone is now range-aware for every attack (advantage within 5 ft,
  disadvantage beyond); frightened imposes disadvantage only while a source of the fear is in
  sight. The attack records `ranged`, so replay drives `shoot` (**schema 9**). Opportunity attacks
  and every monster stay melee. **Line of sight**, recorded here as the algorithm cover and Hide
  will stand on (`LineOfSight`): a segment from the centre of one square to the centre of the
  other, walked square by square as a supercover line (Amanatides and Woo, in integers); every
  square it enters, ends excluded, must not block sight; where it passes exactly through a corner
  it is blocked only if both squares beside the corner block. Only pillars and statues block sight
  (`PropType.blocksSight`); low furniture is cover at most, and cover is phase 5. Creatures never
  block. Everything is in one room, so walls never come into it. The client arms SHOOT as it arms
  Grapple: one foe in range sends at once, more arm the board, which marks the foes in range.
  **Clip mapping (§10b):** a shot plays the melee swing until the art thread imports KayKit's
  ranged rig clips; the token faces the target either way.
- **The SRD skeleton and the humanoid roster (`m5c.20`).** Transcribed from SRD 5.2.1, not from
  memory: the skeleton is now AC 14, 13 hp, +5 for 1d6+3, with a shortbow, poisoned-immune
  (§8's assumption checked and right). New: the **zombie** (AC 8, 15 hp, speed 20, Slam +3 1d8+1,
  **Undead Fortitude**: the first drop-to-zero trigger, a CON save at DC 5 + the damage taken,
  not against radiant or a crit, which rides on the attack's own event as `fortitude` so replay
  asks for the dice in order); the **goblin** warrior (AC 15, 10 hp, scimitar +4 1d6+2 and 1d4
  more on a hit with advantage, shortbow, **Nimble Escape** as a bonus Disengage through the same
  path as Cunning Action); the **hobgoblin** warrior (AC 18, 11 hp, longsword +3 2d10+1, longbow).
  5.2.1 gives it **Pack Tactics**, not 2014's Martial Advantage, so that is what it has; the
  longbow's 3d4 poison rider waits for a second damage type on one hit. The **ogre** (AC 11, 68
  hp, speed 40, greatclub +6 2d8+4, javelins) is Large and still takes one square: size waits on
  the generator's rooms. Traits are `Feature` values beside the class features. Extra dice on a
  hit are one field, `bonusDice` (Sneak Attack or the goblin's d4). **What did not move:** the
  generator still places only the skeleton and Brakk, the two with a model (P2-Q4), so the ogre
  takes Brakk's slot when its model lands; `spawn_entity` still offers the skeleton alone; the
  rest are on the debug bar (`debugSpawn` with a closed `kind`). Monsters still close and swing:
  shooting, Nimble Escape and Pack Tactics positioning are the roles of phase 4. Rules tests
  written before this fight the M4 skeleton through `ContentLoader.phaseTwo()` (which also
  strips class features), because they count its hit points.
- **Phase 3a close, measured (`m5c.21`, `docs/evidence/m5-phase3a-harness.md`).** The harness
  plays either pregen (`Harness(content, kind)`) with a class policy (`HeroPolicy.FIGHTER`: Second
  Wind at threat or half, Action Surge for a second swing; `ROGUE`: Steady Aim and a shot with
  nobody in reach, else stab and Cunning Disengage away), over the rooms 20 generated sites stage
  and over a full clear of each site with potions, Second Wind and Action Surge carried and M4's
  rest between fights. §1's cross-check still runs the M4 hero and skeleton (`phaseTwo()`) and is
  within the bar. **The one retune:** three SRD skeletons in one room dropped the fighter from full
  in half its fights and the rogue in three of four, so a generated room now holds two at most
  (`SiteFurnisher.MAX_PER_ROOM`, the draw kept so a seed's other choices are unchanged). After it,
  a full clear is lost 4.9% of the time as the fighter and 16.5% as the rogue, against M4's 25%
  target; the fighter's features are most of that (weakest-first with none of them loses two
  skeletons 49% of the time, against 10%). Two readings to carry: **the rogue's kiting is worth
  nothing on open ground** against speed-30 foes, which close and swing anyway, so its numbers
  equal plain stabbing, and Sneak Attack alone fires only through Vex or Steady Aim; and the
  rogue's doubt window against two skeletons is gone (it is dropped from full 67% of the time on
  open ground; the staged rooms, with distance to shoot across, are what keep its delve at 16.5%).
  The debug roster says the hobgoblin pair and the ogre are beyond a lone level 3 hero; neither is
  placed.

### 16d. Phase 3b as built

- **Spellcasting, slots and concentration (`m5c.22`, schema 10).** A stat block may carry
  `spellcasting`: the ability it casts with, its spells, and its slots by level. `Spell` is a
  closed enum of nine, transcribed from SRD 5.2.1 at level 3's numbers, each with its level,
  casting time, shape (spell attack, save, never-misses, heal, ward), range, dice and whether it
  concentrates: Fire Bolt, Ray of Frost, Sacred Flame, Magic Missile, Guiding Bolt, Cure Wounds,
  Healing Word, Shield of Faith, Scorching Ray. `CombatEngine.cast` is the only path; one
  `spell_cast` event carries the slot, the economy and every die in the order thrown, and what
  the spell leaves behind is an effect (`LIT` for Guiding Bolt, `CHILLED` for Ray of Frost,
  `WARDED` for Shield of Faith). Decisions made in building it, each reversible:
  - **The lowest slot that holds the spell is spent; no upcasting.** A slot level is a choice the
    combat bar has no room for yet. Slots are never regained inside a delve (§7); Arcane Recovery
    arrives with the Wizard (`m5c.24`).
  - **One slot a turn** (SRD 5.2.1): once a slot is spent, no other levelled spell is offered that
    turn; cantrips still are.
  - **Single target until area templates.** Magic Missile's three darts and Scorching Ray's three
    rays all go at the one creature named; the rays stop once it drops.
  - **A spell attack is a ranged attack:** disadvantage with an able foe beside the caster.
  - **Concentration is a duration** (`EffectDuration.CONCENTRATION`), held by the caster as the
    effect's source, with the spell named on the effect. It ends on a second concentration spell,
    on a failed CON save for each blow (DC 10 or half the damage, at most 30), when the caster is
    incapacitated or drops, and with the fight. The save is a `save_made` against the effect.
  - **What the server offers:** `CombatView.spells` lists each castable spell with its slot and
    targets (in range, in sight; a heal only at someone hurt, a ward only where there is none),
    and `spellSlots` the counts. `CAST` lights when any is open.
  - **Narration:** a spell that spends a slot is narrated, like a kill; a cantrip is narrated only
    on a kill or a crit, like a swing.
  - **Out of combat, nothing is cast yet.** Healing between fights is the Cleric's biggest job;
    how a player asks for it outside initiative (a DM tool, or a button) is open for `m5c.24`.
- **Area templates (`m5c.23`).** `Spell.Area` is `CONE` and `SPHERE`, the two the level 3 lists
  use: Burning Hands (15 ft cone, DEX, 3d6 fire) and Shatter (10 ft sphere within 60 ft, CON, 3d8
  thunder). A line and a cube arrive with the first spell that uses one. `Areas` is the pure
  geometry, Chebyshev like everything else: a sphere is a square block of its radius; a cone is
  as wide as it is far (1, 3, 3 squares for 15 ft straight ahead) and the square block of its
  length toward a corner. The engine takes off squares outside the room, solid squares, and any
  square the origin cannot see (the caster for a cone, the centre for a sphere), so a pillar
  shelters what stands behind it. **Footprints on selection** (§14 Q9): an area spell is offered
  in `CombatView.spells` with `area` set and no targets; picking it sends `footprints`, and the
  server answers with every legal aim (a cone's eight neighbouring squares, a sphere's squares
  in range and in sight) and the squares each covers. Read-only, never logged. Casting is
  `castArea` at one of those aims: every creature caught saves in id order, one damage roll is
  shared, half on a success, the caster included if it stands in its own sphere. One
  `area_spell_cast` event carries the saves, the damage and each creature's result. The client's
  highlight lands with the Cast button in `m5c.24`.
- **The casters (`m5c.24`, server).** Cleric (Life) Isolde and Wizard (Evoker) Corwin join the
  title picker, transcribed from SRD 5.2.1 at level 3. Corwin's AC 14 is Mage Armor cast at dawn,
  so he starts with three 1st-level slots, not four. Cleric: Channel Divinity is two uses, a rest
  gives one back, spent by **Turn Undead** (each Undead within 30 ft, WIS save against the spell
  save DC, or `TURNED` with frightened and incapacitated for ten rounds; any damage ends all three,
  and so does the cleric dropping or being incapacitated; a turned creature runs from its turner
  and does nothing else) and **Preserve Life** (an action; the party is one hero, so the bloodied
  creatures within 30 ft are the cleric: up to half its maximum, 15 at most). **Disciple of Life**
  adds 2 + the slot's level to a slot's healing. Divine Spark is left out: Sacred Flame and Guiding
  Bolt already cover what it would do here. Wizard: **Potent Cantrip** (a missed or saved damaging
  cantrip still deals half) and **Arcane Recovery** (once a delve, on a rest, slots whose levels add
  to 2, highest first, as a `slots_recovered` event). Sculpt Spells is SRD level 6, not 3, and is
  not built. **Shield** is the first reaction a player decides (§14 Q5): it is asked only when +5
  would turn a hit that is not a crit into a miss and a slot and the reaction are free. The engine
  asks through `ReactionPrompt`; the socket holds the enemy turn and sends `reactionPrompt`, and
  declines after 8 seconds or if asked anywhere but the enemy turn's own thread. The answer is
  logged as `reaction_answered`, declines too, so a replay answers from the log; a Shield taken is
  a `spell_cast` with no rolls, and the attack is recorded as the miss it became. No upcasting:
  every spell takes the lowest free slot.
- **The rest of the roster (`m5c.25`).** Six SRD 5.2.1 beasts, debug spawn only until the art
  thread delivers each one's model (P2-Q4); until then each is the skeleton, tinted and sized.
  Giant **rat** (Pack Tactics) and **wolf** (Pack Tactics; its bite knocks prone, no save) are
  content. The giant **bat** `FLIES`: its path crosses furniture, and it lands only on open floor.
  The **gray ooze** has its resistances and immunities; its pseudopod leaves `CORRODED` (-1 AC
  each, never below 10) and `CORROSIVE_FORM` leaves `DULLED` on a melee weapon that damages it
  (-1 to hit each, to -4; SRD's -5 destroys the weapon, and the hero has one). Both last the fight,
  since effects live on the fight. The giant **spider**'s bite carries 2d6 poison through a new
  effect, `damage`, recorded as `effect_damage`; its `WEB` is one use, recharged on a 5 or 6 at
  the start of its turn (`recharged`), and leaves `RESTRAINED` with a `WEBBED` mark. SRD 5.2.1
  breaks the web as an object; here Escape tears free with Athletics against DC 13, as SRD 5.1's
  Strength check did, so Escape is the one way out of anything that holds. The **owlbear** has
  `MULTIATTACK`: its Attack is two Rends, the second only on a target still up and beside it, and
  a replay drives both from the first. Large creatures still take one square. The ghoul joins
  the generator when its model is merged from the art branch.

### 16e. Phase 4 as built

- **Roles (`m5c.27`).** `SkeletonAi` is now `MonsterAi`, and a closed `Role` table keyed by kind
  decides each monster's turn. A kind the table does not name is a `BRUTE`, as every monster was
  before. Every role shares the front of the turn (a turned creature runs, an incapacitated one
  passes, a prone one stands), and every choice ties by position or id with no dice of its own, so
  replay re-drives the events and never re-runs the AI.
  - `BRUTE` (skeleton, zombie, ogre, brute, bat, ooze, owlbear): close on the nearest foe, swing.
  - `SKIRMISHER` (goblin): swing, then Nimble Escape (a bonus-action Disengage) and walk back out
    of reach with what movement is left. If it cannot reach its foe this turn, it shoots instead.
  - `CONTROLLER` (ghoul, giant spider): web first where it can, then as a brute. With one hero,
    "spread conditions before damage" has nobody to spread them to.
  - `RANGED` (hobgoblin): beside its foe, the sword, since walking off draws a free swing.
    Otherwise the square, among those it can reach without provoking, that keeps the foe in sight
    and is as far off as the bow's normal range allows, then the shot.
  - `SWARM` (giant rat, wolf): as a brute, but of the squares as near its foe, the one farthest
    from the rest of its side, so a pack takes the hero's sides rather than queueing.

  The wolf is in both rows of §8's table; it is a swarm, for Pack Tactics. The bat and the ooze
  have no row there, and are brutes.
- **Stance (`m5c.28`).** Before each enemy round, `WsHandler` asks the tools model, with
  `prompts/dm-stance.md`, the world state and the transcript window, for one `set_stances` call:
  every living hostile here once, `press` / `hold` / `protect` / `fall_back` / `flee`, and a ward
  for `protect`, all closed enums. The call has a 1.5 s deadline (`emberdelve.stanceDeadlineMs`);
  a miss, a failure or an unreadable answer leaves every monster on its role. Either way a
  `StanceSet` records what was played (`fromModel` says which), the fold keeps it on the
  `CombatRecord` until the next, and a replay reads it back. `DM_STANCES=off` drops the call, and
  with no key there is none: the fight is the same fight on role defaults.
  - `HOLD`: no step; swing at what is beside it, else shoot.
  - `PROTECT`: a step to the ward's side nearest the foe, then as `HOLD`. A ward down or gone, and
    it presses.
  - `FALL_BACK`: beside its foe it Disengages (Nimble Escape's bonus action if it has one, else
    its action), then the farthest square it can reach without provoking; a bow still shoots.
  - `FLEE`: the nearest door that leads to a room in the session, never the way out. Disengage if
    beside its foe, else Dash, then toward the door, and on or beside it, `flee`: whatever it held
    or was held by ends, `Fled` puts it in the room beyond where a party coming back would land,
    ALERT ticks, and the client drops its token. A monster in another room takes no more turns,
    so the last foe fleeing ends the fight. With no such door, `FLEE` falls back.

  Two calls on the enemy round now: the stance call before it and the narration after. The
  narration is still one call per round (§10d), as it already was.
- **The 3b retune (`m5c.26`).** `docs/evidence/m5-phase3b-harness.md`, 20 generated sites, each
  class on its own harness policy. Delves lost, full clears with two potions and two rests:
  fighter 4.9%, rogue 16.5%, cleric 5.0%, wizard 6.4%. No content changed. The quick run had the
  cleric at 37.6%, and the fault was the policy, not her stat block: Shield of Faith cast every
  fight spent the slots Healing Word needed by the third, and Sacred Flame is a DEX save a
  skeleton passes about half the time while her mace does double to it. A cleric who maces
  skeletons and keeps her slots for healing loses 5%. The rogue is still the outlier, as in 3a,
  and on the same rooms: two skeletons at once, which a Thief alone does not out-trade.
- **Themed sites (playtest 2026-12-16).** A generated site draws a theme from its seed on a
  stream of its own (`Theme`): undead (skeletons, zombies), goblins (goblins, a hobgoblin for two
  slots) or beasts (one kind a room: wolves, giant bats or giant rats). The budget stays in
  skeletons. A giant rat takes a whole slot: four to a room took the cleric in 96% of delves on
  the one site that drew them. The hoard keeps the brute, now KayKit's skeleton golem. ALERT
  sends a goblin where nothing undead walks. The ghoul, ooze, spider, ogre and owlbear stay
  debug-only. Quick harness: `docs/evidence/m5-themed-sites-harness-quick.md`.
