# Owlbear v2 motion study

[Before and after in Godot](Owlbear-motion-comparison.mp4) · [Knight lineup](Lineup.png) · [Packed Blender scene](Owlbear_refined.blend) · [Animated GLB](Owlbear_refined.glb)

The left figure plays the [archived quadruped](../Owlbear_v2.glb). The right figure plays the new clips on the same 43-joint skeleton. Both start each action together at native speed. The lineup uses a 1.0-unit owlbear beside the 0.8-unit Knight. The movie moves closer for footwork and changes to a tabletop angle for the second view of each action.

| Movie | Embedded clip | Length | Motion |
| --- | --- | --- | --- |
| 0:00 | idle | 4.0 s | Two breaths, a glance and a head tilt. The four paws stay planted. |
| 0:04 | walk | 1.2 s | Four contacts nine frames apart. The shoulders and hips shift over each supporting pair. |
| 0:10 | attack-melee-right | 1.0 s | Brace on three paws, sweep the right claw, plant it ahead and recover. Full extension at frame 7 (0.233 s) is close to the 0.22 s impact cue. |
| 0:12.8 | die | 1.4 s | Recoil, fold the forelegs before the hindquarters, roll onto the shoulder and settle on the side. |

## Run

[Watch the walk and run comparison](../../../runs/Wolf-and-Owlbear-Runs.mp4) · [Stride and validation notes](../../../runs/README.md)

The fifth clip is a 21-frame in-place bound at 30 fps. The owlbear comparison begins at 0:05.6. The earlier motion study above covers the original four actions.

## Source and playback

The starting file was [Owlbear_v2.blend](../Owlbear_v2.blend). The new file keeps the geometry and packed color map. Skin weights were rebalanced around the limb joints, paws, collar and neck to accommodate the new ranges of motion. No new Tripo jobs or charges. The original study and the separate upright asset are unchanged.

Blender 5.2.2 uses 30 fps. Solo one NLA track at a time to review it. Idle is enabled on opening. To export, enable all five tracks and select the rig and skinned mesh only. Use the active scene, GLB, Y up, NLA tracks, full frame range and forced sampling. Loop idle, walk and run in the player, play the swipe once and hold the last death pose.

## Checks

- The embedded GLB check passed with one mesh, 6,000 triangles, 6,895 vertex entries, 43 joints, one embedded image, five clips and no external dependencies.
- Reimporting the GLB in Blender and sampling the initial four actions at 120 Hz gave 916 poses including endpoints. No intersections between nonadjacent triangles were detected after welding coincident positions for the test. The lowest vertex ranged from −0.0011 to +0.0045 units relative to the floor, with the largest variation during the roll. Idle and walk endpoints matched to within 0.000001 units.
- An isolated Godot 4.7.2 comparison resolved 40 tracks per revised clip. Motion, loop seams, one-shot modes, pause, view changes, quarter turns and cycle wrap passed. The preview used the embedded players and the project Knight. The engine printed the existing startup Unicode warnings.
- This study leaves live gameplay unchanged. The walk is in place. Check stride against token travel and confirm swipe timing in an encounter before integration.
