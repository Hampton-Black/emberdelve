# World kits — provenance and licensing

Public kits live under `godot/world/kits/`. Paths starting with `premium/` are relative to the Godot project and belong to the optional private submodule. Kay Lousberg released [The Complete KayKit](https://kaylousberg.itch.io/kaykit-complete) under CC0. The project keeps the collection private by choice. The original license is in `premium/library/kaykit-v8/License.txt`. Creature references are relative to the private checkout.

Sizes are per-model world units **before** any scaling the renderer applies. Read the
Module column before wiring a new prop: the packs do not agree on scale.

| Folder | Source | Author | License | Module |
|---|---|---|---|---|
| `kaykit_dungeon/` | KayKit Dungeon Pack 1.1 FREE | Kay Lousberg | CC0 1.0 | **4 units = 1 square** (measured off `wall.gltf` AABB 4×4×1) |
| `kaykit_halloween/` | KayKit Halloween Bits 1.0 FREE | Kay Lousberg | CC0 1.0 | **1 unit ≈ 1 metre**; props fitted from AABB |
| `characters/kaykit_adventurers/` | KayKit Adventurers 2.0 FREE | Kay Lousberg | CC0 1.0 | Knight |
| `premium/runtime/characters/kaykit_adventurers/` | KayKit Adventurers 2.0 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Rogue, Rogue_Hooded, Mage |
| `premium/runtime/characters/kaykit_cleric/` | KayKit Mystery Monthly Series 6, Sep 2025 Cleric (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Cleric; same 23-joint Rig_Medium as the adventurers |
| `characters/kaykit_skeletons/` | KayKit Skeletons 1.1 FREE | Kay Lousberg | CC0 1.0 | Skeleton_Warrior; fitted to ~0.68 |
| `characters/tripo_goblin/` | Generated in Tripo Studio (paid plan) on 2026-12-15 from our own reference image, `art/source/goblin/refs/goblin_1.png` | Emberdelve | Owned; commercial use, no credit required | Goblin mesh skinned to KayKit Rig_Medium by `art/tools/fit_to_kaykit_rig.py`, so the Rig_Medium clips play on it unchanged |
| `characters/tripo_ghoul/` | Generated in Tripo Studio (paid plan) on 2026-12-15 from our own reference image, `art/source/ghoul/refs/ghoul_image_3.png` | Emberdelve | Owned; commercial use, no credit required | Ghoul, skinned to Rig_Medium the same way, arms raised from A-pose |
| `premium/runtime/characters/kaykit_orc_raider/` | KayKit Mystery Monthly Series 4, Orc Raider (1.1) | Kay Lousberg | CC0 1.0 | The hobgoblin; Rig_Medium. Texture A embedded by re-export (the shipped GLB had none). Carries `Orc_Axe` |
| `premium/runtime/characters/kaykit_orc_brute/` | KayKit Mystery Monthly Series 6, Orc Brute (1.1) | Kay Lousberg | CC0 1.0 | The ogre; Rig_Large. Carries `Orc_Axe_Large` |
| `characters/tripo_owlbear/` | Generated in Tripo Studio (paid plan) on 2026-12-15 from our own reference image, `art/source/owlbear/refs/owlbear_image_4.png` | Emberdelve | Owned; commercial use, no credit required | Owlbear, skinned to KayKit Rig_Large (broad body) by `art/tools/fit_to_kaykit_rig.py` |
| `characters/tripo_wolf/` | Generated in Tripo Studio (paid plan) on 2026-12-15 from our own reference image, `art/source/wolf/refs/wolf_image_2.png`; Tripo quadruped auto-rig and its walk preset | Emberdelve | Owned; commercial use, no credit required | Wolf. Idle, bite and death keyed by hand in Blender; all four clips ship in the GLB under their game names |
| `characters/tripo_rat/` | Generated in Tripo Studio (paid plan) on 2026-12-15 from our own reference image, `art/source/rat/refs/rat_image_1.png`; Tripo quadruped auto-rig | Emberdelve | Owned; commercial use, no credit required | Giant rat. The auto-rig gave it one hind leg, so the other was added by mirror in Blender. Idle, walk, bite and death keyed by hand; all four clips ship in the GLB under their game names |
| `characters/tripo_zombie/` | Generated in Tripo Studio (paid plan) on 2026-12-15 from our own reference image, `art/source/zombie/refs/zombie_image_5.png` | Emberdelve | Owned; commercial use, no credit required | Zombie, skinned to Rig_Medium the same way |
| `premium/runtime/kaykit_weapons/` | KayKit Fantasy Weapons Bits 1.0 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Same scale as the KayKit characters; hung 1:1 on `handslot.r` (token.gd WEAPONS). dagger_A only so far |
| `characters/kaykit_animations/` | KayKit Character Animations 1.1 | Kay Lousberg | CC0 1.0 | Rig_Medium clips |
| `premium/runtime/characters/kaykit_animations/` | KayKit Character Animations 1.1 | Kay Lousberg | CC0 1.0 | Rig_Large General, MovementBasic and CombatMelee for broad bodies |
| `dungeon_props/` | Updated Modular Dungeon (May 2019) | Quaternius | CC0 1.0 | 2 units = 1 square |
| `ruins/` | Ultimate Modular Ruins Pack (Aug 2021) | Quaternius | CC0 1.0 | 2 units = 1 square |

KayKit dungeon `wall` is the live room module. Halloween Bits is a different convention and is
never scaled by the dungeon module.

Samplers on KayKit atlases (`dungeon_texture.png`, `halloweenbits_texture.png`, character
colormaps) use linear filtering. The old nearest/pixel pipeline is gone.

Do not add a pack whose zip has no license. The old `freesample/` folder was unknown-license
and must not be re-imported.
