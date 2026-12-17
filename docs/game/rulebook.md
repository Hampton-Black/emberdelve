# Rulebook

**The source of truth for every number in the game.** A figure here and the content file or
constant it names agree, or one of them is a bug. Change a figure here and in its source in the
same commit. Where the two differ today, the code is what plays: fix this page, then decide.

This is the game as it plays at the M5 gate. It is not lore (`world.md`) and not how the engine
is built (`docs/notes/`). Words follow `CONTEXT.md`.

## States and screens

```
title → delve → ending → title
```

- **Title** (`godot/chrome/title.gd`): pick one hero of four (keys 1–4; the fighter is the default).
- **Delve**: one generated site, played room by room. Out of combat the player types or picks an
  action; in combat the turn order runs and the combat bar holds the legal actions.
- **Ending** (`godot/chrome/ending.gd`): one sentence and a ledger. DESCEND AGAIN, or Enter,
  starts a fresh site. Nothing carries over and nothing resumes.

## Win and loss

A delve ends one of three ways (`Ending`):

| Ending | When |
|---|---|
| `EXTRACTED_WITH_OBJECTIVE` | The party leaves by the way out carrying the reliquary |
| `EXTRACTED_WITHOUT` | The party leaves by the way out without it |
| `PARTY_LOST` | No hero is left standing |

The ledger counts rooms entered of five, potions and torches used of those brought, fights, loot
taken of loot in the site (the caches and the hoard's gold, a count and never a value), and where
the reliquary ended up.

## The site

Five rooms in a tree (`SiteRules`). One room per role: `ENTRANCE`, `PASSAGE`, `OBJECTIVE`,
`DEPTH`, `HOARD`.

- The objective room is one or two crossings from the entrance. It is empty, or holds a small
  fight in about one site in three; never the brute.
- The hoard holds the brute and the greed prize (gold), deeper than the objective.
- Every generated alcove (a secret) holds a cache, a coin bag the hero can take once it is found
  (`SiteFurnisher`). The authored five have none.
- At most 3 occupied rooms counting the hoard (`MAX_OCCUPIED_ROOMS`), 3 skeleton slots of
  monsters (`MAX_SKELETONS`), 1 brute (`MAX_BRUTES`).
- Doors are never locked. Exits are illegal in combat: nobody in the party flees.
- `--site authored` swaps in the authored five (`content/rooms/`).

## Themes

One theme a generated site, drawn from the seed (`Theme`). A slot is one SRD skeleton (CR 1/4).

| Theme | A room's occupants |
|---|---|
| Undead | Skeletons and zombies, one a slot, even odds each |
| Goblins | A hobgoblin for two slots (50% when two are free), then goblins |
| Beasts | One kind a room: wolves, giant bats or giant rats, one a slot |

The hoard's brute (the skeleton golem) appears whatever the theme. The ghoul, ooze, spider, ogre
and owlbear are never drawn; they are on the debug bar only.

## What the party carries

Each delve starts with 2 potions, 2 torches and 0 rope (`WorldState`).

| Thing | Effect |
|---|---|
| Potion | +8 HP. Out of combat through the DM; in combat the hero's bonus action |
| Torch | Relights the party's light: LIGHT back to empty |
| Rest | +4 HP; regains counted features (below). Ticks LIGHT, then ALERT. Refused in combat, with a living hostile in the room, or with no hero standing |

## The two clocks

Each clock has 6 segments (`Clock.SEGMENTS`) and starts empty.

| Tick | LIGHT | ALERT |
|---|---|---|
| Entering a room | 1 | 1 |
| A rest | 1 | 1 |
| A natural 1 on a skill check | 1 | |
| A fight starts | | 1 |
| A monster flees through a door | | 1 |
| LIGHT fills | | 1 |

**LIGHT** is the party's own light: 0–1 full, 2–3 low, 4 guttering, 5 failing, 6 out
(`PartyLight`). Signs at 2 (`LIGHT_LOW`), 4 (`LIGHT_GUTTERING`) and 5
(`LIGHT_FAILING`). At 6 the party's own light is out (`LIGHT_OUT`); the room's fires keep burning.

**ALERT** is the site waking up. Signs at 2 (`SOMETHING_STIRRED`), 4 (`THE_FLAME_LEANS`) and 5
(`IT_IS_CLOSE`). When it fills, the room's wall torches go out and one consequence is drawn:
`PATROL_ARRIVES` or `SOMETHING_WANDERS_IN` (a hostile carrying a torch arrives and starts or joins
a fight; not drawn with 3 or more hostiles in the room), `IT_PASSES_BY` (nothing comes), or
`DRAWN_BY_THE_NOISE` (a hostile from elsewhere moves in).

## Checks

A skill check is d20 + the hero's skill modifier against one of five DCs (`Difficulty`):

| `TRIVIAL` | `EASY` | `MEDIUM` | `HARD` | `VERY_HARD` |
|---|---|---|---|---|
| 5 | 10 | 15 | 20 | 25 |

Skills: `ATHLETICS`, `PERCEPTION`, `INVESTIGATION`, `STEALTH`, `PERSUASION`. The DM picks the
skill and the DC; the server rolls.

## Combat

- **Initiative:** d20 + DEX; the champion rolls it with advantage. Ties go to the higher modifier, then the player, then the id.
- **A turn:** one action, one bonus action, movement up to speed. One reaction a round.
- **Actions:** attack, shoot, cast, shove, grapple, escape, release, dash, disengage, dodge, stand.
  Class actions are listed with each hero.
- **Attack:** d20 + to-hit ≥ AC hits. A natural 20 crits (19 for the champion) and doubles the
  damage dice; a natural 1 misses. A hit from within 5 ft on a paralyzed or unconscious creature
  is a crit.
- **Damage:** vulnerable doubles, resistant halves (rounded down), immune is 0 (`Defense`).
- **Opportunity attack:** leaving a hostile's reach provokes one, unless the mover disengaged.
- **Shove and grapple:** the target saves (STR or DEX, its better) against 8 + STR + proficiency.
  A failed shove knocks it prone or pushes it 5 ft. A grappled creature is dragged at double cost.
- **Spell save DC:** 8 + spell attack bonus. Spell attack: casting modifier + proficiency.
- **Stances:** before each enemy round the DM may set each hostile's stance (`press`, `hold`,
  `protect`, `fall_back`, `flee`). With no answer in 1.5 s, each monster plays its role.

## Heroes

All level 3, proficiency +2, speed 30 ft (`content/entities/`). To-hit is ability + proficiency.

| Hero | Class | AC | HP | Attack | Saves |
|---|---|---|---|---|---|
| Roderick | Fighter, Champion | 17 | 28 | +5, 1d8+3 slashing (Topple) | STR, CON |
| Wren | Rogue, Thief | 14 | 24 | +5, 1d6+3 piercing (Vex); shortbow 80/320 | DEX, INT |
| Isolde | Cleric, Life | 16 | 24 | +3, 1d6+1 bludgeoning; spells +5, DC 13 (WIS) | WIS, CHA |
| Corwin | Wizard, Evoker | 14 | 20 | +3, 1d4+1 piercing; spells +5, DC 13 (INT) | INT, WIS |

| Feature | Hero | What it does | Uses (back on a rest) |
|---|---|---|---|
| Second Wind | Fighter | Bonus action: heal 1d10 + 3 | 2 (1) |
| Action Surge | Fighter | One more action this turn | 1 (1) |
| Improved Critical | Fighter | Crits on 19–20 | — |
| Remarkable Athlete | Fighter | Advantage on initiative and Athletics | — |
| Sneak Attack | Rogue | +2d6 once a turn, with advantage or an ally beside the target | — |
| Cunning Action | Rogue | Dash or disengage as a bonus action | — |
| Steady Aim | Rogue | Bonus action before moving: advantage on the next attack, speed 0 | — |
| Channel Divinity | Cleric | Turn Undead (WIS save or flee, 30 ft) or Preserve Life (15 HP shared, none above half) | 2 (1) |
| Disciple of Life | Cleric | Slot healing +2 + slot level | — |
| Potent Cantrip | Wizard | A missed or saved damage cantrip still deals half | — |
| Arcane Recovery | Wizard | On a rest, slots back up to 2 levels, highest first | 1 a delve (0) |

**Spells** (`Spell`), slots 1st: 4 and 2nd: 2 for the cleric, 1st: 3 and 2nd: 2 for the wizard.
Cleric: Sacred Flame, Guiding Bolt, Cure Wounds, Healing Word, Shield of Faith. Wizard: Fire Bolt,
Ray of Frost, Magic Missile, Burning Hands, Shield (reaction), Scorching Ray, Shatter.

## Monsters

SRD 5.2.1 stat blocks, proficiency +2 (`content/entities/`).

| Kind | AC | HP | Attack | Speed | Traits |
|---|---|---|---|---|---|
| skeleton | 14 | 13 | +5, 1d6+3 piercing; shortbow 80/320 | 30 | Vulnerable to bludgeoning; immune to poison |
| zombie | 8 | 15 | +3, 1d8+1 bludgeoning | 20 | Undead Fortitude; immune to poison |
| goblin | 15 | 10 | +4, 1d6+2 slashing; shortbow | 30 | Nimble Escape |
| hobgoblin | 18 | 11 | +3, 2d10+1 slashing; longbow 1d8+1 | 30 | Pack Tactics |
| wolf | 12 | 11 | +4, 1d6+2 piercing, knocks prone | 40 | Pack Tactics |
| giant bat | 13 | 22 | +5, 1d6+3 piercing | 60 | Flies |
| giant rat | 13 | 7 | +5, 1d4+3 piercing | 30 | Pack Tactics |
| brute | 13 | 16 | +4, 1d8+2 slashing | 30 | The hoard's guard |
| ghoul | 12 | 22 | +4, 1d4+2; DC 10 CON or paralyzed | 30 | Debug bar only |
| gray ooze | 9 | 22 | +3, 2d8+1 acid | 10 | Resists acid, cold, fire; corrodes; debug bar only |
| giant spider | 14 | 26 | +5, 1d8+3 + 2d6 poison | 30 | Web; debug bar only |
| ogre | 11 | 68 | +6, 2d8+4; javelin 2d6+4 | 40 | Debug bar only |
| owlbear | 13 | 59 | +7, 2d8+5 | 40 | Multiattack; debug bar only |

## The region (M6, not built yet)

Settled in the M6 spec (`docs/specs/2026-12-16-m6-overworld-design.md` §3); these figures become
true as its phases land.

- **Region**, from M6 phase 1: a generated hex region per session, 37 hexes (the start and three
  rings), three generated sites (two known at the start, one found on the road), a safe start hex
  with no services, `RegionRules` checked on every one. Hardcoded lore names one required site;
  the `WATCH` clock is its deadline.
- **Road fight**, from M6 phase 3: a one-room outdoor clearing from the room generator, KayKit
  ground and a solid edge that never reads as an exit.

## Session length

A delve runs 13 to 30 minutes: the four M5 gate sessions took 29.8, 13.4, 28.2 and 17.1 minutes
(`docs/evidence/m5/`).
