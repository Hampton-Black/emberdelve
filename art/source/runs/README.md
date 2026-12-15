# V2 running cycles

[Godot comparison video](Wolf-and-Owlbear-Runs.mp4) · [Tabletop scale beside the Knight](Lineup.png)

The movie shows the approved walk on the left and the new run on the right at full speed, then half speed. The wolf starts at 0:00 and the owlbear at 0:05.6. At 0:11.2 both run over a moving floor at the same travel speed. The camera switches to the tabletop angle at 0:15.

| Creature | Source | Export | Cycle at 30 fps | Preview height | Matched travel at 1× |
| --- | --- | --- | --- | --- | --- |
| HD giant rat | [Blender](../rat/v2/Rat_v2.blend) | [GLB](../../../godot/dev/rat_v2/Rat_v2.glb) | 10 frames, 0.333 s | ~0.38 | 1.41 units/s |
| HD wolf | [Blender](../wolf/v2/Wolf_v2.blend) | [GLB](../../../godot/dev/wolf_v2/Wolf_v2.glb) | 16 frames, 0.533 s | 0.5 | ~1.43 units/s |
| Refined quadruped owlbear | [Blender](../owlbear/v2/refined/Owlbear_refined.blend) | [GLB](../owlbear/v2/refined/Owlbear_refined.glb) | 21 frames, 0.700 s | 1.0 | ~1.41 units/s |

[Giant rat run video](../rat/v2/Rat-Run.mp4) · [Rat stride and validation](../rat/v2/README.md#run)

The rat comparison starts with a walk and run at full speed and switches to half speed at 3.33 seconds. The wolf and owlbear join the rat on a moving floor at 6 seconds. The tabletop view starts at 9.33 seconds. The rat uses 20 frames at 60 fps in Blender, equivalent to 10 at the table’s 30 fps. Its preview scale comes from a nose-to-tail length of 0.94 units.

The wolf pushes off with the hind legs and reaches forward with its head low and tail lifted. All four paws clear the ground twice per stride. The owlbear has longer contacts, more weight over the forelegs and one short airborne phase. Both use the existing rigs without new generation costs.

In Blender 5.2.2, mute idle and enable the run NLA track to review either file. Use frames 0–15 for the wolf or 0–20 for the owlbear when looping. The following frame repeats the start pose for export. Enable all five tracks for the full export. In Godot set the embedded run animation to loop linearly. It plays in place. The shared moving floor travels at 1.41 units/s with a small adjustment to the wolf's playback speed.

## Wolf and owlbear validation

- Mesh attributes, triangle indices, inverse bind matrices, embedded images and the input and output buffers for every channel of the four previous clips matched the earlier exports. Both files passed the embedded GLB check.
- Reimported runs had no detected self-intersections between nonadjacent triangles in 129 wolf and 169 owlbear poses sampled at 240 Hz. Endpoint positions matched within 0.000001 units. Between baked frames the deepest brief floor penetration measured 0.00192 Blender units on the wolf and 0.00074 on the owlbear.
- Godot 4.7.2 resolved all 39 wolf and 40 owlbear tracks. Both loops passed checks for motion, matching endpoint poses and playback across the seam. The existing preview controls and four earlier clips passed in the isolated comparison project. The engine printed its existing Unicode startup warnings.
- The comparison uses a separate review scene. Live token selection and movement are unchanged. Match playback to actual travel when integrating with encounters.
