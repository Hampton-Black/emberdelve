# Giant rat v2 · Tripo HD 3.1

[Watch the 10-second comparison](Rat-v2.mp4) · [Open the Godot scene](../../../../godot/dev/rat_v2/preview.tscn) · [Rigged GLB](../../../../godot/dev/rat_v2/Rat_v2.glb) · [Packed Blender file](Rat_v2.blend)

![Original Smart Mesh on the left and HD 3.1 on the right under the same lights](profile.png)

I prefer HD 3.1 for this rat. The angular brow, heavier incisors, high back and stepped pink tail come closer to the [drawing](concept.png). The original has a smoother tail and more pronounced tufts on the legs. At [tabletop scale](idle.png) the outline carries most of the difference. Check the [quarter view](quarter.png) and the four board crops [1](corner0.png), [2](corner1.png), [3](corner2.png), [4](corner3.png).

## What changed

Both started from the [same PNG](../refs/rat_image_1.png). The two finished models have 6,114 triangles and a 1K base color each. The preview sets both rats to 0.94 units from nose to tail beside the 0.8-unit Knight. I chose that length to fit a square. The rig, weights, motions and shading also differ, so use the neutral render to judge the generation itself.

![From left to right, original Smart Mesh, untouched HD 3.1 and reduced HD 3.1 in their rest poses](neutral.png)

| Model | Triangles | GLB vertex entries | Bytes |
| --- | ---: | ---: | ---: |
| [Original Smart Mesh](../../../../godot/world/kits/characters/tripo_rat/Rat.glb) | 6,114 | 9,996 | 788,052 |
| [Raw HD 3.1](raw.glb) | 15,692 | 9,664 | 233,476 |
| Fitted HD 3.1 | 6,114 | 6,896 | 699,592 |

One HD 3.1 generation took 63 seconds with standard geometry and texture, a 16,000 face limit, delight on, PBR and quads off. One 1K GLB export took 30 seconds. Tripo did not report the account charge. The [manifest](generation.json) records settings, identifiers and hashes. All rigging and animation were done locally.

## Blender 5.2.2

The [raw mesh](raw-views.png) faces −Y and measures 0.276 × 1.000 × 0.408. Welding at 0.0000001 joined the UV seams into one closed island of 7,848 positions. The original stays hidden in the packed file. On the duplicate I protected the face, ears, toes, tail tip and a flank tuft that crossed itself on the first reduction. The final 3,059 positions retain per-corner UVs with a 21° shading split. No boundary edges, inconsistent winding, degenerate faces or nonadjacent triangle intersections were detected at rest.

The custom 27-joint rig has independent forelegs and hind legs, a nine-joint tail and a rigid muzzle. The four clips match the original durations. Idle includes a double sniff and a glance. The walk alternates diagonal pairs with staggered footfalls. The bite uses the shoulders and neck with a closed jaw. The fall rolls onto one side and settles the muzzle and tail near the floor. To re-export, unmute all NLA tracks and select RatRig and Rat_HD only. Export the active scene and selection with Y up, forced sampling, NLA tracks and full clip ranges at 60 fps.

## Verification

The embedded GLB check found one mesh, one skin, four clips and one image with no external dependencies. Each vertex has one to four normalized weights. All 1,986 reimported lower-leg entries checked below 0.10 carried weights from the correct limb. After reimport, 514 samples at 120 Hz including clip endpoints had zero detected intersections between nonadjacent triangles. The lowest point stayed within 0.00083 Blender units of the floor. Idle paw centers stayed planted and each walking paw lifted about 0.031 units.

Godot 4.7.2 imported the exact GLB in an isolated project copy. The [headless check](../../../../godot/dev/rat_v2/check.gd) reported zero failures for track targets, motion including all four walking paws, durations, loop seams and playback controls. Godot emitted Unicode warnings at startup. The video contains 240 frames at 24 fps and repeats the bite from a second angle.

| Key | Clip | Seconds | Moving bones at 40% | Tracks |
| --- | --- | ---: | ---: | ---: |
| 1 | [idle](idle.png) | 1.667 | 26 | 40 |
| 2 | [walk](walk.png) | 0.667 | 26 | 40 |
| 3 | [attack-melee-right](attack-melee-right.png) | 0.833 | 26 | 40 |
| 4 | [die](die.png) | 1.083 | 27 | 40 |

Run the scene with F6. V switches views, Q/E turn the figures, Space pauses the rats and A restarts the cycle. This preview leaves gameplay unchanged. Check travel speed against the in-place stride and bite timing against a live target before integration.
