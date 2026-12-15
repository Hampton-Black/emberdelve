# Giant spiders · Tripo HD 3.1

[Watch both spiders in Godot](Spiders-v1.mp4) · [Open the animation preview](../../../../godot/dev/spider_v1/preview.tscn) · [Static comparison](#static-reduction-study)

## Animation study

The Widow feels ahead with a raised foreleg and takes a high, deliberate step. The Hunter taps twice, keeps its body low and makes a longer lunge. In the film the camera tracks their movement at the same time so the Hunter catches and passes the Widow.

| Spider | Packed Blender source | Animated model | Triangles | Walk speed at preview scale |
| --- | --- | --- | ---: | ---: |
| Red-Kneed Widow | [Widow_v1.blend](widow/Widow_v1.blend) | [Widow_v1.glb](../../../../godot/dev/spider_v1/Widow_v1.glb) | 7,200 | 0.452 units/s |
| Cave Hunter | [Hunter_v1.blend](hunter/Hunter_v1.blend) | [Hunter_v1.glb](../../../../godot/dev/spider_v1/Hunter_v1.glb) | 7,800 | 0.866 units/s |

Use **1–5** to play a clip, **A** to cycle, **Space** to pause, **Q/E** to turn the spiders and **V** to show the Knight for scale. Both spiders span 1.24 units. Only idle and walk loop.

| Key | Action | Embedded clip | Widow | Hunter |
| --- | --- | --- | ---: | ---: |
| 1 | Scan, feel and flex fangs | `idle` | 2.60 s | 2.00 s |
| 2 | Alternating groups of four feet, in place | `walk` | 0.70 s | 0.433 s |
| 3 | Gather, pounce, bite and recover | `attack-melee-right` | 0.80 s | 0.80 s |
| 4 | Brace, lift abdomen and cast | `web` | 1.00 s | 1.00 s |
| 5 | Roll backward, curl, twitch and settle | `die` | 1.20 s | 1.20 s |

The jaws reach the target around the 0.22 s impact cue. At frame 20 of 60 the web cast releases from the `Spinneret` bone. The GLBs contain the body animation and socket. [Silk](../../../../godot/dev/spider_v1/silk.gd) draws a short-lived net at a fixed distance in the preview. Gameplay targeting, token mapping and combat rules are unchanged.

![Side view of the silk cast](cast.png)

Each 30-bone skeleton has a root, thorax, abdomen, spinneret, two jaws and three bones per leg. The leg bends were solved against foot targets and baked to 60 fps. Use one NLA track at a time in Blender. The idle track is active and the original unbound reduced mesh is hidden. The original 1K color textures are packed. All rigging and animation work was local.

Both GLBs passed the structural check. A Blender reimport sampled 2,826 poses at 240 Hz with zero nonadjacent triangle intersections. Idle, bite and web return to the starting pose. The walk loops close with at least four feet in stance. The preview adds 0.001 units of ground clearance for fractional-frame interpolation. The [Godot check](../../../../godot/dev/spider_v1/check.gd) verified durations, skeleton paths, loops, leg movement, jaw reach, silk release, death pose and controls. Run from the repository root with `godot --headless --path godot --script res://dev/spider_v1/check.gd`.

[Final curled pose](curl.png)

## Original models

![Red-Kneed Widow, Knight and Cave Hunter in Godot](table.png)

[Close comparison](pair.png) · [From behind](rear.png) · [Reference prompts](../refs/prompts.md)

The Widow carries its weight high over arched legs. The Hunter has a long, low abdomen with paired chevrons and orange knees. In this static Godot 4.7.2 study each spider spans 1.24 units beside the 0.8-unit Knight. The tabletop camera looks down 35.26°. Scale is provisional.

| Reference | Tripo download | Static working copy | Triangles, raw → fitted | Blender views |
| --- | --- | --- | ---: | --- |
| [03 Red-Kneed Widow](widow/concept.png) | [Original](widow/raw.glb) | [Widow.glb](widow/Widow.glb) | 15,468 → 15,468 | [Raw](widow/raw-views.png) · [Fitted](widow/views.png) |
| [02 Cave Hunter](hunter/concept.png) | [Original](hunter/raw.glb) | [Hunter.glb](hunter/Hunter.glb) | 15,488 → 16,780 | [Raw](hunter/raw-views.png) · [Fitted](hunter/views.png) |

## Generation and fit

One HD v3.1-20260211 generation per reference, standard geometry and texture, 16k requested triangle limit, delight on, PBR and quads off. One 1K GLB export each. Tripo did not report the account-specific credit total. The [Widow manifest](widow/generation.json) and [Hunter manifest](hunter/generation.json) record hashes, settings and task IDs.

Both downloads face +X in Blender. The working copies face −Y and retain their embedded 1024 × 1024 base colors. The Widow's rear toes floated about 20% of its width off the floor. Adjusted the body angle and lowered the legs to plant all eight tips. A fine light texture seam is visible on the side of the head at close range.

The Hunter arrived with seven legs. Mirrored the complete half along the body centerline, joined the seam, separated the fang tips and lifted the abdomen clear of the floor. The mirrored sides share texture coordinates. The restored leg accounts for the higher triangle count.

## Validation

The raw and fitted GLBs passed the project static check. Each fitted mesh has eight separate floor contacts. Blender 5.2.2 reimport found one connected surface after welding coincident seam vertices in each copy, with 7,732 unique positions on the Widow and 8,392 on the Hunter. Neither had non-manifold edges, inconsistent winding, zero-area faces or intersecting nonadjacent faces. The Godot images use these same corrected GLBs in an isolated project.

## Static reduction study

Run [compare.tscn](../../../../godot/dev/spider_v1/compare.tscn) in the Godot editor from this checkout. It loads the fitted original on the left and the reduced copy on the right directly from this directory. Both panels use identical lights, scale and orthographic cameras with automatic LOD changes disabled. **1 / 2** select a species, **Q / E** turn both models in 15° steps, **V** cycles through tabletop, face, overhead and profile, and **R** resets the view.

| Spider | Fitted triangles | Reduced triangles | Welded positions | Godot captures |
| --- | ---: | ---: | ---: | --- |
| Red-Kneed Widow | 15,468 | [7,200](widow/WidowLow.glb) | 3,598 | [Tabletop](widow/compare.png) · [Face](widow/detail.png) |
| Cave Hunter | 16,780 | [7,800](hunter/HunterLow.glb) | 3,902 | [Tabletop](hunter/compare.png) · [Face](hunter/detail.png) |

![Four corners at the game camera's 10.8-unit height, cropped at 1080p](corners.png)

Blender's weighted collapse preserved the face, foot tips and dorsal markings. The Hunter keeps extra geometry for the cheek, abdomen and knee tufts. Split normals at 32° give the knees and fangs sharper edges. Each reduced GLB embeds the same JPEG bytes as its fitted original, including the Widow's red eyes and the Hunter's amber eyes.

After reimport, both reduced meshes retained all eight ground contacts and a single closed surface with no inconsistent winding, zero-area triangles or nonadjacent face intersections. Both passed the static GLB check. Godot 4.7.2 verified the triangle counts, texture dimensions, matched transforms and view controls. These are unrigged review models. No animation or gameplay changes are included.
