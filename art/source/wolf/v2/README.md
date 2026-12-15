# Wolf v2 · Tripo HD 3.1

[Motion comparison](Wolf-v2.mp4) · [Godot preview](../../../../godot/dev/wolf_v2/preview.tscn) · [Rigged GLB](../../../../godot/dev/wolf_v2/Wolf_v2.glb) · [Blender source](Wolf_v2.blend)

![Smart Mesh on the left and HD 3.1 on the right, both at 4,128 triangles](profile.png)

Both wolves started from [wolf_image_2.png](../refs/wolf_image_2.png). The [input](concept.png) is a byte-for-byte copy. HD 3.1 gives the wolf a wider head, a sharper cheek and a fuller white bib. Smart Mesh has a smoother back and a narrower muzzle. Both reproduce the gold marks above the eyes. I kept the generated colors for comparison.

The [neutral render](neutral.png) shows the original Smart Mesh, the full HD result and the reduced HD mesh from left to right. This separates the generation from the change in shading and polygon count. [Raw views](raw-views.png) · [Tripo preview](tripo-preview.webp)

| Asset | Triangles | GLB bytes |
| --- | ---: | ---: |
| [Original Smart Mesh](../../../../godot/world/kits/characters/tripo_wolf/Wolf.glb) | 4,128 | 581,828 |
| [Untouched HD 3.1 export](raw.glb) | 15,318 | 253,592 |
| Fitted HD 3.1 | 4,128 | 594,812 |

## Generation and fitting

One HD 3.1 generation took 300 seconds. It used standard geometry and texture, a 16,000 face limit, delight on, quads and PBR off. One 1K GLB export took 29 seconds. The actual credit charge was unavailable. No additional Tripo jobs were used. The [manifest](generation.json) records both requests and hashes.

In Blender 5.2.2 the HD mesh measured 0.303 × 1.000 × 0.703. A weld at 0.0000001 units took 9,273 imported entries to 7,661 positions in one closed island. The raw mesh stays hidden in the packed file. On a duplicate, the reduction protected the muzzle, ear tips and paws. A 23° shading split keeps the large planes visible. The final 2,066 welded vertices have no open edges, inconsistent winding, degenerate faces or detected nonadjacent triangle intersections at rest.

The original wolf supplied the 23-bone rig, facing parent and motion. New weights blend the neck, leg chains and tail with one to four normalized influences per vertex. All 1,465 lower-leg entries checked after export carried only the corresponding limb's weights.

### Revised walk

[The walk comparison](Walk-comparison.mp4) shows the same wolf from the side, rear and tabletop angles, followed by a half-speed replay. The original Smart Mesh wolf retains its own walk in the interactive preview.

The earlier right hind paw swung under the chest and out to the side. The new walk gives each paw a planted phase covering 62% of its stride, with four staggered landings, lower lifts and a small weight shift. The hind knees bend forward and the hocks fold back. Three strides still take 76 frames at 30 fps. The walk is in place. At the preview height of 0.5, a speed of about 0.225 world units per second matches the planted paws at 1× playback. Travel in a live encounter remains untested.

I checked the reimported GLB at 305 evenly spaced points across the walk. The previous walk showed intersections between nonadjacent triangles in 49 samples and the new one in zero. The lowest point stayed within 0.00005 Blender units of the floor. Sideways travel of the right rear paw center dropped from 0.116 to 0.0035 units. The walk was approved in `0eec0f0`.

### Idle, bite and death

[Watch the previous and revised motions](Motion-comparison.mp4) on the same HD wolf at 30 fps. The left side uses the clips from `0eec0f0`. The right side uses the new clips. Both sides have the same mesh, skin and clip lengths.

- Idle keeps the paws planted during a breath, a brief glance and a small tail sweep. The front paw centers drift less than 0.0002 Blender units along the body, down from roughly 0.010.
- Bite braces the rear paws, takes a single step and drives the muzzle forward. Frame 7 at 30 fps is the first full reach, close to the 0.22-second impact cue in Token. The closed muzzle has no separate jaw bone, so the head and shoulders carry the snap.
- Death begins with a recoil. The legs fold at different times and the head and tail settle after the body rolls onto its side. The last five frames hold the pose.

On reimport, the approved walk matched at every sampled vertex across 305 samples. At 120 samples per second the revised idle, bite and death showed no intersections between nonadjacent triangles across 507 samples, including endpoints. The original bite had one affected sample and the original death had 40. Between baked frames the largest measured floor separation during the fall was 0.0059 Blender units, about 0.0042 world units at preview scale. The comparison uses in-place playback without a live target.

### Run

[Watch the walk and run comparison](../../runs/Wolf-and-Owlbear-Runs.mp4) · [Stride and validation notes](../../runs/README.md)

The fifth clip is a 16-frame in-place gallop at 30 fps. Select run in the animation player or solo its NLA track in Blender. The original Smart Mesh comparison below covers the four shared clips.

The file opens on idle. For export, unmute all five NLA tracks and select WolfFacing, WolfRig and Wolf_HD in the active scene. Use Y up, NLA tracks, forced sampling and the full clip ranges. The embedded GLB check found one skinned mesh, 4,544 split vertex entries, 23 joints, five clips and one embedded image without external dependencies.

## Godot 4.7.2

Run the preview with F6. V switches between the [Knight lineup](idle.png) and the close view. The wolves are 0.5 units tall beside the 0.8-unit Knight. Q/E turn the figures, Space pauses the wolves and A restarts the cycle. The [video](Wolf-v2.mp4) has 240 frames at 24 fps, with the bite repeated.

| Key | Clip | Seconds | Moving bones |
| --- | --- | ---: | ---: |
| 1 | [idle](idle.png) | 2.000 | 23 |
| 2 | [walk](walk.png) | 2.533 | 23 |
| 3 | [attack-melee-right](attack-melee-right.png) | 0.933 | 23 |
| 4 | [die](die.png) | 1.267 | 23 |

The [headless check](../../../../godot/dev/wolf_v2/check.gd) reported zero failures. Each clip resolved 39 tracks. The test compares bone poses at the start and 40% through each clip, checks both loop seams and exercises playback, turning, pause, view switching and cycle wrap. Godot emitted Unicode warnings on startup.

The cheek and chest are clearest in the [quarter view](quarter.png). At exploration zoom the difference is smaller. See the four cropped board views [one](corner0.png), [two](corner1.png), [three](corner2.png) and [four](corner3.png) under preview lighting. Live token selection and encounters are unchanged.
