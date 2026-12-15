# Ghoul v2 · Tripo HD 3.1

[Godot comparison video](Ghoul-v2.mp4) · [Portrait](portrait.png) · [Packed Blender source](Ghoul_v2.blend) · [Rigged GLB](../../../../godot/dev/ghoul_v2/Ghoul_v2.glb)

![Original ghoul, Knight and revised ghoul under torchlight](idle.png)

## Art and generation

The [concept](concept.png) is an exact copy of [ghoul_image_3.png](../refs/ghoul_image_3.png), the image used for the original. The low brow, raised shoulders and long separated digits give both models a common starting point. The first and second drawings informed the darker eye sockets, claw tips and warmer cloth during cleanup.

One HD 3.1 generation took 123 seconds with standard geometry, a 16,000 triangle limit, standard texture, delight on, quads and PBR off. One authorized 1K GLB export took 71 seconds. Tripo did not report the actual charges. No additional generation, rigging or animation jobs were submitted. The [manifest](generation.json) records the settings, hashes and job IDs. [Tripo preview](tripo-preview.webp) · [Untouched export](raw.glb)

| Model | Triangles | GLB size in bytes |
| --- | ---: | ---: |
| Original rigged ghoul | 7,868 | 481,832 |
| HD 3.1 before fitting | 15,952 | 264,856 |
| HD 3.1 fitted | 6,000 | 679,252 |

## Blender 5.2.2

[Raw views](raw.png) · [Fitted views](fit.png)

Welding the raw seam splits at 0.000001 Blender units reduced 9,651 imported vertices to 7,978 positions in one closed component. The original is hidden in the packed file. The duplicate faces −Y. Its hips and shoulders map from approximately 0.38 and 0.642 in Z to 0.519 and 1.107 on the original 23-bone Rig_Medium. The upper arms and forearms rotate separately to bring the wrists into alignment. Lifting the gaze by 13° and lowering the jaw exposes the teeth at the board camera angle.

The reduction protects the face, fingers, cloth and feet. The result has 3,002 welded vertices, zero non-manifold edges, no reversed adjacent winding, no degenerate triangles and no detected nonadjacent triangle intersections in the rest pose. Shading splits at 29°. Each vertex has one or two normalized influences. The cooler skin, dark sockets, warm teeth and slate claws are baked into a 1024 × 1024 JPEG because Godot imported the color attribute with its albedo setting off.

Export the selected rig and fitted mesh in the active scene only, Y up, with animations disabled. The GLB check found one mesh, 6,510 split vertex entries, 23 joints, one embedded texture and no external references. The Godot texture sidecar comes from importing that GLB.

## Godot 4.7.2

**Animation update.** Key 3 now plays the same [left or right claw swipe](../../claw_swipe/README.md) on both monsters while the Knight keeps the original chop. The earlier recording, attack still and track counts below document the original study.

Run [preview.tscn](../../../../godot/dev/ghoul_v2/preview.tscn) with F6. Press 1–4 for [idle](idle.png), [walk](walk.png), [attack](attack-melee-right.png) and [death](die.png). A cycles all four, Space pauses and Q/E turn the lineup. The comparison uses 0.8 units for all three figures, shared KayKit clips and a 35.26° camera with additional fill. The video uses 214 frames at 24 fps with the attack repeated. The portrait uses a lower camera and cool rim light.

The [headless check](../../../../godot/dev/ghoul_v2/check.gd) passed in the art checkout. All 54, 25, 28 and 54 tracks resolved respectively. Each clip moved 22 bones. Both sides passed the hand test across 916 and 887 imported vertex entries. Loop modes, pause, resume, quarter turns and cycle wrap passed. Godot emitted Unicode warnings at startup.

At 17 evenly spaced samples per clip, the adjusted soles stayed within 0.008 world units of the floor during the walk. The deepest death overlap was about 0.011 and the final pose settled about 0.006 below the floor. The attack includes a brief lift. No runtime offset or clip edits were applied.

At exploration zoom (10.8 world units tall), the brow and hand silhouettes read better than the individual dark tips against the floor. See the four cropped views at [0°](corner0.png), [90°](corner1.png), [180°](corner2.png) and [270°](corner3.png). This study leaves the live token and original model intact. Movement speed and actual encounter lighting still need evaluation if the model is promoted.
