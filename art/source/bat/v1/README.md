# Giant bat v1 · Tripo HD 3.1

[Watch the Godot preview](Bat-v1.mp4) · [Open the study](../../../../godot/dev/bat_v1/preview.tscn) · [Animated GLB](../../../../godot/dev/bat_v1/Bat_v1.glb) · [Packed Blender source](Bat_v1.blend)

![Hover at the top of the wingbeat](hover.png)

## Flight study

The bat stays airborne while alive. The rig carries its own lift so the scene can keep the model origin on the floor throughout the fall. The preview uses a 1.28-unit rest wingspan beside the 0.8-unit Knight. At this scale the lowest point during hover is about 0.31–0.40 units above the floor. The lifted chin helps the red eyes read from above.

| Key | Motion | Embedded clip | Duration | Playback |
| --- | --- | --- | --- | --- |
| 1 | Hover with five wingbeats, glances and ear flicks | `idle` | 2 s | Loop |
| 2 | Forward flight with tucked legs and a steeper lean | `walk` | ⅓ s | Loop |
| 3 | Draw back, lunge, snap the head down and recover | `attack-melee-right` | 0.8 s | Once |
| 4 | Recoil, fall onto the back, bounce and settle | `die` | 1 s | Once |

Press **A** to cycle, **Space** to pause, **Q/E** to turn the bat or **V** to switch between the table and a close view. The video moves the bat and camera together for the flight shot. In the GLB the flight loop stays in place for the token to move. The closed muzzle keeps both fangs exposed. The lunge reaches full extension around the 0.22 s impact cue. No live token mapping, collision or gameplay changes are included.

![Four camera corners at board scale](board.png)

## Rig and checks

The working mesh faces −Y in Blender. The original is hidden in the packed file. The duplicate retains the 1K texture and has 6,584 triangles and 3,290 welded positions. Shorter triangles across the thin membrane let it bend without cutting through itself. Twenty bones control the body, head, ears, legs, feet and five sections of each wing. Each vertex uses one to four normalized weights. All rigging and animation were done locally.

Blender opens on the hover. To re-export, unmute all four NLA tracks, select Bat and BatRig, and export only the selection in the active scene with Y up, forced sampling of NLA tracks at 60 fps and full clip ranges.

The embedded GLB check found one mesh, 8,390 vertex entries, 20 joints, four clips and one embedded image. Blender 5.2.2 reimported the export and sampled all four motions at 120 Hz. No nonadjacent triangle intersections appeared across 500 poses. Hover, flight and bite closed with identical vertex positions. The back lands at frame 29 and settles after a small bounce. The lowest point at rest is 0.001 model units above zero.

Godot 4.7.2 imported the GLB at 60 fps. The isolated scene check passed with 20 tracks per clip. It checks bone targets, wing movement, the bite at impact, fall height, loop seams, one-shot playback and preview controls. The project printed its existing Unicode warnings on startup. The 12-second preview contains 360 frames at 1280 × 720.

```sh
python3 .agents/skills/create-creature/scripts/check_glb.py godot/dev/bat_v1/Bat_v1.glb --rig embedded
godot --headless --path godot --script res://dev/bat_v1/check.gd
godot --path godot res://dev/bat_v1/preview.tscn
```

## Source generation

[Selected concept](concept.png) · [Original GLB](raw.glb) · [Generation settings and hashes](generation.json) · [Front render](front.png)

![Blender renders of the original bat from the quarter, side, elevated, front and back views](raw-views.png)

The input is a byte-for-byte copy of [cave bat #1](../refs/01-cave-bat.png). One HD 3.1 generation took 46 seconds with the giant rat v2 settings. Standard geometry, 16,000 requested triangles, standard texture, delight on, PBR and quads off. One 1K GLB export took 15 seconds. The Studio dashboard showed generation and texture charges with no separate export charge. The connector returned no credit totals.

The untouched export contains one static mesh with 15,368 triangles, 9,796 vertex entries, one UV map and one embedded 1024 × 1024 base color. It passed the static GLB check and imported in Blender 5.2.2 facing +X, measuring 0.230 deep, 1.000 across the wings and 0.476 tall. Joining coincident vertices within 0.0000001 on a temporary copy left 7,682 positions in one closed component. No nonmanifold edges, inconsistent winding, degenerate faces or nonadjacent triangle intersections were detected at rest.
