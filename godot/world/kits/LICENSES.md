# World kits — provenance and licensing

Public kits live under `godot/world/kits/`. Paths starting with `premium/` are relative to the Godot project and belong to the optional private submodule. Kay Lousberg released [The Complete KayKit](https://kaylousberg.itch.io/kaykit-complete) under CC0. The project keeps the collection private by choice. The original license is in `premium/library/kaykit-v8/License.txt`. Creature references are relative to the private checkout.

Sizes are per-model world units **before** any scaling the renderer applies. Read the
Module column before wiring a new prop: the packs do not agree on scale.

| Folder | Source | Author | License | Module |
|---|---|---|---|---|
| `crypt/` | Original meshes generated in Blender with [crypt_kit.py](../../../art/tools/crypt_kit.py) | Emberdelve | Project-owned, no third-party inputs | [One unit per square](../../../docs/notes/environment-art.md) |
| `kaykit_dungeon/` | KayKit Dungeon Pack 1.1 FREE | Kay Lousberg | CC0 1.0 | **4 units = 1 square** (measured off `wall.gltf` AABB 4×4×1) |
| `kaykit_halloween/` | KayKit Halloween Bits 1.0 FREE | Kay Lousberg | CC0 1.0 | **1 unit ≈ 1 metre**; props fitted from AABB |
| `characters/kaykit_adventurers/` | KayKit Adventurers 2.0 FREE | Kay Lousberg | CC0 1.0 | Knight |
| `premium/runtime/environment/dungeon/` | KayKit Dungeon Pack 1.1 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | 4-unit walls, 2-unit flags, props fitted from AABB |
| `premium/runtime/environment/halloween/` | KayKit Halloween Bits 1.0 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Skull candle fitted from AABB |
| `premium/runtime/environment/furniture/` | KayKit Furniture Bits 1.0 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | 3 × 2 rug |
| `premium/runtime/environment/forest/` | KayKit Forest Nature Pack 1.0, Color1 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | 8 × 8 hill, trees, bushes, rocks and grass for the [clearing](../../../docs/notes/environment-art.md#the-clearing) and [the Vale](../../../docs/notes/environment-art.md#the-landscape-on-foot) |
| `premium/runtime/characters/kaykit_adventurers/` | KayKit Adventurers 2.0 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Rogue, Rogue_Hooded, Mage |
| `premium/runtime/characters/kaykit_cleric/` | KayKit Mystery Monthly Series 6, Sep 2025 Cleric (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Cleric; same 23-joint Rig_Medium as the adventurers |
| `characters/kaykit_skeletons/` | KayKit Skeletons 1.1 FREE | Kay Lousberg | CC0 1.0 | Skeleton_Warrior; fitted to ~0.68 |
| `godot/dev/<creature>_vN/` (ghoul, zombie, goblin, rat, wolf, owlbear v2; bat, ooze, spider v1) | Generated in Tripo Studio (paid plan) in December 2026 from our own reference images, refined in Blender; sources in the private `godot/premium/art/source/` | Emberdelve | Owned; commercial use, no credit required | The humanoids are skinned to KayKit Rig_Medium by `art/tools/fit_to_kaykit_rig.py` and play its clips; the beasts ship their own clips under their game names. They replaced the first-pass `characters/tripo_*` models |
| `premium/runtime/characters/kaykit_orc_raider/` | KayKit Mystery Monthly Series 4, Orc Raider (1.1) | Kay Lousberg | CC0 1.0 | The hobgoblin; Rig_Medium. Texture A embedded by re-export (the shipped GLB had none). Carries `Orc_Axe` |
| `premium/runtime/characters/kaykit_orc_brute/` | KayKit Mystery Monthly Series 6, Orc Brute (1.1) | Kay Lousberg | CC0 1.0 | The ogre; Rig_Large. Carries `Orc_Axe_Large` |
| `premium/runtime/kaykit_weapons/` | KayKit Fantasy Weapons Bits 1.0 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Same scale as the KayKit characters; hung 1:1 on `handslot.r` (token.gd WEAPONS). dagger_A only so far |
| `premium/runtime/characters/kaykit_skeletons/` | KayKit Skeletons 1.1 (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | Skeleton_Golem and its axe, the brute; on Rig_Large |
| `premium/runtime/characters/kaykit_adventurers/dagger, staff` and `kaykit_cleric/Cleric_Mace` | KayKit Adventurers 2.0 and Mystery Monthly Series 6 Cleric (Complete KayKit Collection v8) | Kay Lousberg | CC0 1.0 | The rogue's dagger, the wizard's staff and the cleric's mace, hung on handslot.r |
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
