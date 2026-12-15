# Goblin v2 · shared humanoid rig

[Concept](concept.png) · [Tripo preview](tripo-preview.webp) · [Godot motion study](Goblin-v2.mp4) · [Final GLB](../../../../godot/dev/goblin_v2/Goblin_v2.glb)

![Original goblin, Knight and revised goblin in Godot](idle.png)

## Design and source

The first reference supplied the angular face, level arms, buckled vest and boots. The second suggested an ear notch and the third a sewn patch. A single new T-pose gives both hands the same open grip. The tooth gaps and ear span survive the board camera. The patch and notch are secondary details and the eyes become small under torchlight.

Tripo HD 3.1 produced a textured model in 88 seconds. The first export remained queued during review. A separately approved 1K GLB export reused the same model. See [generation settings and hashes](generation.json). One generation was approved at an estimated 25 Studio credits. The account charge and export price were unavailable. No additional generation or paid rigging was used.

## Blender

[Raw GLB](raw.glb) has 15,034 triangles. Testing a weld at 0.000001 reduced 9,092 imported vertices to 7,519 positions in one closed component. The 3,008 original boundary edges came from split seams. Keep the UVs on corners.

Map source +X facing to Blender −Y. Fit the hips from 0.332 to 0.519 and shoulders from 0.585 to 1.107 in Z with a piecewise warp. Narrow the lower stance and align the arms to the original goblin's unchanged 23-bone KayKit rest pose. Protect the face and ear tips during reduction, split shading at 24° and flatten the bottom 0.01 units of the soles.

The [packed study](Goblin_v2.blend) contains the hidden source and fitted figure. For another export in isolation, name the armature object `Rig_Medium`, the mesh `Goblin_v2` and the base color image `goblin_basecolor`. Select the armature and mesh in the active scene, export GLB with Y up and animations disabled. The working session used unique temporary object names to avoid collisions.

| Metric | Original game goblin | V2 |
| --- | ---: | ---: |
| Triangles | 6,580 | 6,000 |
| GLB bytes | 728,688 | 567,360 |
| Animation source | Shared medium | Shared medium |

V2 has one closed surface, 3,002 welded vertices, zero non-manifold edges, no unweighted vertices and at most three influences. UV and normal splits give 7,812 exported vertex entries. One 1024 × 1024 base color is embedded.

## Deformation regression

The first weight pass tapered the arm influence above the lowest part of each palm. Some vertices followed the chest and stretched into points as the hands dropped. Expanding the full arm band down to Z 0.89 and up to 1.22 fixed the palms. These heights depend on this mesh. The scene test checks 294 and 273 hand samples in the imported mesh for stray influences. All passed after the fix.

## Godot 4.7.2

Run [preview.tscn](../../../../godot/dev/goblin_v2/preview.tscn) with F6. Use 1–4 to select a clip, A to restart cycling, Space to pause and Q/E to turn. Original and v2 stand 0.52 units high beside the 0.8-unit Knight. The recording uses 214 engine frames at 24 fps with the attack repeated.

| Pose | Resolved tracks | Bones with changed global transforms |
| --- | ---: | ---: |
| [Idle](idle.png) | 54 | 22 |
| [Walk](walk.png) | 25 | 22 |
| [Attack](attack-melee-right.png) | 28 | 22 |
| [Death](die.png) | 54 | 22 |

The [headless check](../../../../godot/dev/goblin_v2/check.gd) passed track paths, motion, looping, controls and hand weights. The desktop render used the same GLB and a staged copy of the original goblin because the editor was connected to a separate checkout. Headless tests used the art project. Startup emitted Unicode warnings. This is a preview. Gameplay stride, equipment and encounter behavior remain untested.

[Pipeline and test commands](../../../ASSET_PIPELINE.md)
