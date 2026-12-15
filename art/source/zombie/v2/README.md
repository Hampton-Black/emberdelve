# Zombie v2 · shared humanoid rig

[Concept](concept.webp) · [Raw views](raw-views.png) · [Godot comparison](Zombie-v2.mp4) · [Blender source](Zombie_v2.blend) · [Final GLB](../../../../godot/dev/zombie_v2/Zombie_v2.glb)

![Original zombie, Knight and revised zombie in Godot](idle.png)

## Design and generation

The supplied T-pose matches the [archived reference](../refs/zombie_image_5.png) byte for byte. The WebP copy uses the actual file format. The open arms and separated boots give clear outlines. In the original game figure the hair hides the eyes from above. V2 has a wider head and a 14° upward tilt so both pale eyes and the broken teeth show at the board angle. The original has a stronger hunch. Small stitches remain hard to see.

[Tripo HD 3.1](tripo-preview.webp) generated one mesh with a 16,000-face limit, standard geometry and texture, lighting removal enabled, triangles and no PBR maps. The first export still showed `submit` during review. The approved second 1K GLB export used the same model and succeeded. Studio charges were unavailable. [Settings, task IDs and SHA-256 hashes](generation.json) cover the concept, untouched [download](raw.glb) and final GLB.

## Blender

The packed file keeps the hidden Tripo original beside the fitted mesh and unchanged 23-bone KayKit `Rig_Medium`. Rotating the facing direction from +X to −Y and welding at 0.000001 preserved corner UVs. The raw mesh had 15,608 triangles and 9,947 imported vertices. After welding, 7,800 vertices formed one closed surface. All 4,010 boundary edges were split seams.

Fit hips from Z 0.350 to 0.519 and shoulders from 0.605 to 1.107. Protect the face, boots and hands through the 9,600 and 6,000 triangle reductions. Local smoothing removed intersections at a finger and boot. The final rest mesh passed boundary, winding, degeneracy and nonadjacent triangle intersection checks. Shading splits at 23°. A linear base color multiplier of (0.47, 0.99, 1.0) keeps the skin green under warm light. Roughness is 0.93 with no emission.

| Metric | Game zombie | V2 |
| --- | ---: | ---: |
| Triangles | 7,515 | 6,000 |
| GLB bytes | 492,136 | 610,124 |
| Preview height | 0.68 | 0.68 |

V2 has 2,996 welded vertices and 8,053 exported entries after UV and normal splits. It uses one 1024 × 1024 base color, one skin and one to three normalized influences per vertex. For export, select only the rig and fitted mesh, use GLB with Y up and disable animations. Godot supplies the shared clips.

## Godot 4.7.2

**Animation update.** Key 3 now plays the same [left or right claw swipe](../../claw_swipe/README.md) on both monsters while the Knight keeps the original chop. The earlier recording, attack still and track counts below document the original study.

Run [preview.tscn](../../../../godot/dev/zombie_v2/preview.tscn) with F6. Keys 1–4 select the clips in order. A restarts cycling, Space pauses or resumes and Q/E turn the lineup. The Knight stands 0.8 units high. The eight-second recording uses 192 engine frames at 24 fps with a repeated attack and a hold on death.

| Pose | Resolved tracks | Bones with changed global transforms |
| --- | ---: | ---: |
| [Idle](idle.png) | 54 | 22 |
| [Walk](walk.png) | 25 | 22 |
| [Attack](attack-melee-right.png) | 28 | 22 |
| [Death](die.png) | 54 | 22 |

The first skin check caught a sleeve vertex influenced by the chest and head. Correcting the weights cleared all eight violations across its exported copies. The [headless test](../../../../godot/dev/zombie_v2/check.gd) passed weight normalization, limb sides, 3,441 hand, boot and head samples, track paths, motion, loop modes and controls. Godot emitted Unicode warnings at startup. Run from the art worktree after import with Godot on PATH.

```sh
python3 .agents/skills/create-creature/scripts/check_glb.py godot/dev/zombie_v2/Zombie_v2.glb --rig Rig_Medium
godot --headless --path godot --script res://dev/zombie_v2/check.gd
```

The game still uses the original. Before promotion, compare the two silhouettes in the crypt and check foot contact against actual movement speed. The study plays the walk in place.
