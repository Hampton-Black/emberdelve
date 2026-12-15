# Gray ooze v1 · Tripo HD 3.1

[Watch the four motions](Ooze-v1.mp4) · [Godot preview](../../../../godot/dev/ooze_v1/preview.tscn) · [Animated GLB](../../../../godot/dev/ooze_v1/Ooze_v1.glb) · [Packed Blender source](Ooze_v1.blend)

![Suspended remains beside the Knight](idle.png)

## Animation study

Open the preview in Godot and run the scene. Press **1–4** to play a clip, **A** to cycle, **Space** to pause, **Q/E** to turn or **V** to switch between the tabletop and a close view. **M** shows the static Tripo comparison and returns to the same point in the animation.

| Key | Action | Embedded clip | Length | Playback |
| --- | --- | --- | --- | --- |
| 1 | Two pulses with a sideways sway and drifting debris | `idle` | 2.4 s | Loop |
| 2 | Reach forward along the ground, pull the crown after the base | `walk` | 1 s | Loop |
| 3 | Draw back, extend a pseudopod, sag and retract | `attack-melee-right` | 0.8 s | Once |
| 4 | Heave, collapse and leave the remains in a puddle | `die` | 1.2 s | Once |

The creep stays in place so the token can move it. The video translates the model and camera together to show travel. The strike reaches full extension at frames 13–14 at 60 fps, covering the 0.22 s impact cue. The preview scales the ooze to about 0.92 units wide beside a 0.8-unit Knight. Gameplay and live token mappings are unchanged.

![Pseudopod at impact](strike.png)

## Construction

The Blender file contains the hidden HD original and an editable armature with four NLA tracks. Idle is active. The new gel shell follows radial samples of the Tripo mesh, smoothing away the attached debris and pits. The two long bones and jaw came from the light regions of the original mesh. Their exposed faces were closed, remeshed and reduced. Seven faceted stones replace the fused bumps and depressions.

One skin contains 11 disconnected closed pieces. The 17 joints include a root, six controls for the gel and one rigid joint per fragment. The exported GLB has a translucent fallback material. The [Godot gel shader](../../../../godot/dev/ooze_v1/gel.gdshader) samples the opaque debris and floor, using the depth behind the surface to soften distant fragments. The preview uses a matching shadow caster so the whole silhouette casts a shadow.

![The remains settle in the puddle](puddle.png)

## Validation

The structural check found one skin, four named animations, 6,756 triangles, 7,616 exported vertex entries and no external dependencies. The mesh has 3,400 unique positions and at most four influences per vertex. The reimported GLB was sampled at 120 Hz across 652 poses including clip endpoints. No body self-intersections or fragment-to-fragment collisions were detected. The fragments only crossed the shell during death. Each lands within 0.002 units of the floor. Both loops and the strike return to their starting pose.

Godot 4.7.2 imported all four clips with 32 tracks each. The [headless check](../../../../godot/dev/ooze_v1/check.gd) covers track targets, durations, loop flags, seams, movement, impact timing, collapse and preview controls. Run it from the repository root with `godot --headless --path godot --script res://dev/ooze_v1/check.gd`.

## Source and inspection

The fourth reference, ooze_image_2.png, contained WebP data. [source.webp](source.webp) preserves the exact bytes. [concept.png](concept.png) is the 1024 × 1024 PNG conversion submitted to Studio. One HD 3.1 generation used standard geometry and texture, a 16,000 triangle target, delight enabled, PBR and quads disabled. One GLB export used a 1024 × 1024 base color. [generation.json](generation.json) records the requests and hashes. The connector reported no account-specific credit total.

Blender 5.2.2 imported the [original](front.png) facing +X, measuring 0.994 × 1 × 0.7345. A disposable weld at 0.0000001 units reduced 9,212 vertices to 7,708 positions in one connected shell with no nonmanifold edges, winding breaks or nonadjacent intersections. The bones and stones are attached to that shell. The two dark spots on the front are recesses.

Godot 4.7.2 rejected the compressed export with KHR_mesh_quantization and EXT_meshopt_compression. The static comparison uses a duplicate rotated to face Blender −Y and exported without compression. Both files passed the static GLB check with 15,424 triangles, one embedded image and no external references. The preview copy has 9,593 vertex entries. Godot imported it successfully. The original material study is preserved in the stills below.

[Unmodified export](raw.glb) · [Six views](raw-views.png) · [Godot-compatible static copy](../../../../godot/dev/ooze_v1/GrayOoze.glb) · [Opaque comparison](opaque.png) · [First gel test](gel.png) · [Original close view](close.png)
