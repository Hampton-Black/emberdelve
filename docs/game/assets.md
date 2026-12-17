# Asset table

Every figure, kit and sound the game loads, and where each stands. Change a row when an asset
changes; a figure's height must match `MODELS` in `godot/world/tokens/token.gd`.

**Status:** *placeholder* stands in for another figure. *Draft* is its own asset, in play, with
work still planned. *Final* is in use as it is, with no work planned. How a creature goes from draft to final:
`art/ASSET_PIPELINE.md` and `art/ART_DIRECTION.md`.

Heights are board units; the Knight is 0.8. Paths are under `godot/`. `premium/` is the private
KayKit submodule; a checkout without it plays the free fallback.

## Figures

| Kind | Figure | Height | Status | Path |
|---|---|---|---|---|
| fighter | KayKit Knight | 0.8 | final | `world/kits/characters/kaykit_adventurers/Knight.glb` |
| rogue | Knight, tinted blue | 0.8 | placeholder (KayKit Rogue in `premium/`) | same |
| cleric | Knight, tinted warm white | 0.8 | placeholder (KayKit Cleric in `premium/`) | same |
| wizard | Knight, tinted violet | 0.8 | placeholder (KayKit Mage in `premium/`) | same |
| skeleton | KayKit Skeleton Warrior | 0.68 | final | `world/kits/characters/kaykit_skeletons/Skeleton_Warrior.glb` |
| brute | Skeleton Warrior | 0.68 | placeholder (the skeleton golem has no figure) | same |
| hobgoblin | Skeleton Warrior, tinted | 0.72 | placeholder (KayKit orc in `premium/`) | same |
| ogre | Skeleton Warrior, tinted | 1.0 | placeholder (KayKit orc in `premium/`) | same |
| zombie | Zombie v2 | 0.68 | draft | `dev/zombie_v2/Zombie_v2.glb` |
| goblin | Goblin v2 | 0.52 | draft | `dev/goblin_v2/Goblin_v2.glb` |
| ghoul | Ghoul v2 | 0.8 | draft | `dev/ghoul_v2/Ghoul_v2.glb` |
| rat | Rat v2 | 0.38 | draft | `dev/rat_v2/Rat_v2.glb` |
| wolf | Wolf v2 | 0.5 | draft | `dev/wolf_v2/Wolf_v2.glb` |
| bat | Bat v1 | 0.48 | draft | `dev/bat_v1/Bat_v1.glb` |
| ooze | Ooze v1, gel shader | 0.73 | draft | `dev/ooze_v1/Ooze_v1.glb` |
| spider | Widow v1 (Hunter v1 is the alternative) | 0.48 | draft | `dev/spider_v1/Widow_v1.glb` |
| owlbear | Owlbear, refined | 1.0 | draft | `dev/owlbear_v2/Owlbear_refined.glb` |

## Animation

| Clip | Source | Status |
|---|---|---|
| idle, walk, melee attack, die | KayKit `Rig_Medium_*` (`Idle_A`, `Walking_A`, `Melee_1H_Attack_Chop`, `Death_A`) | final |
| the same four on broad bodies | KayKit `Rig_Large_*` in `premium/` | final |
| claw swipe (ghoul, zombie) | `world/animations/Claw_Swipe.glb` | draft |
| beasts' clips | carried in each beast's own `.glb` | draft |

Not made yet: hit, cast, ranged attack, dodge, interact.

## Places

| Kit | Use | Path |
|---|---|---|
| KayKit Dungeon | Floors, walls, doors: the rooms | `world/kits/kaykit_dungeon/` |
| Dungeon props | Set dressing | `world/kits/dungeon_props/` |
| KayKit Halloween | Bones, gates and grave props | `world/kits/kaykit_halloween/` |
| Ruins | Broken masonry | `world/kits/ruins/` |

Props are mapped to kit files in `server/src/main/resources/content/appearances.json`; the
alcove cache is `coin_bag`, the dungeon props' `Bag_Coins`.

Licences: `world/kits/LICENSES.md` and `art/public-assets.txt`. No outdoor kit yet.

## Sound

| Sound | Status | Path |
|---|---|---|
| Dice grab, shake, throw | final | `audio/samples/dice/` |
| Hits (generic, metal) | final | `audio/samples/impact/` |
| UI and item sounds | final | `audio/samples/rpg/` |
| Drum stings: combat, fell, lid | final | `audio/samples/drop_*.wav` |
| Voices | ElevenLabs Flash v2.5 by kind; OS speech as the placeholder | server, `TtsClient` |
| Music, ambient bed | none | |

## Chrome

| Asset | Source | Path |
|---|---|---|
| Fonts: Cinzel, Alegreya, Alegreya Sans | OFL | `chrome/fonts/` |
| Icons | Lucide (ISC) and our own in its style | `chrome/icons/` |
