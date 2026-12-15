# Claw swipes · Rig_Medium

[Godot video](Claw-Swipes.mp4) · [Left contact](impact-left.png) · [Right contact](impact.png) · [Editable Blender actions](Claw_Swipe.blend) · [Animation GLB](../../../godot/world/animations/Claw_Swipe.glb)

Run [the comparison scene](../../../godot/dev/claw_swipe/preview.tscn) with F6. Press 1 for real time, 2 for quarter speed, 3 to pause at impact, L or R to replay one hand on both figures, Space to pause or resume, and Q/E to turn the figures. The 10-second recording shows both v2 figures at game speed, from a lower angle at quarter speed and from the opposite side at game speed. The comparison uses a 0.8-unit ghoul and a 0.68-unit zombie.

Each creature chooses a random starting hand for each pair of swipes, then uses the opposite hand. Two consecutive attacks can use the same side across a pair boundary. Three cannot. L and R override one preview swing without advancing the random sequence. The [original right-hand study](Claw-Swipe.mp4) remains available.

## Motion

The right shoulder draws back, the elbow leads the sweep and the claws cross the centerline at the existing hit cue. The opposite arm pulls back to balance the torso. Both feet stay planted through the weight shift. The right swipe finishes low on the left. The left swipe starts lower and follows a flatter arc across the chest. Both recover to the first pose of Idle_A.

| Frame at 50 fps | Seconds | Pose |
| ---: | ---: | --- |
| 0 | 0.00 | Guard |
| 6 | 0.12 | Windup |
| 11 | 0.22 | Contact |
| 14 | 0.28 | Follow-through |
| 22 | 0.44 | Retract |
| 40 | 0.80 | Guard |

Open the packed source in Blender 5.2.2. The ghoul is visible and the zombie is hidden. Toggle visibility in the Outliner to inspect either skin on the same armature. Each action has 13 keyed poses and uses the same timeline markers. Switch between them in the Action Editor. To update the GLB, select only Rig_Medium, export the active scene with animations, force sampling at one frame per sample over frames 0–40 and keep Y up. Use Actions mode, retain Claw_Swipe and Claw_Swipe_Left and keep the Godot import rate at 50 fps. The exported file contains one skeleton and two actions with no meshes or textures. No external generation or paid rigging was used.

## Binding and review

[Token](../../../godot/world/tokens/token.gd) binds attack-melee-right and attack-melee-left for the ghoul and zombie. Each token keeps its own SwipeOrder while sharing the same AnimationLibrary. Add a compatible clawed kind to CLAW_KINDS after checking its grip and reach. A model with an embedded idle still uses its own animation set. Large rigs and other medium figures keep their original attacks. Model selection and combat rules are unchanged.

Godot 4.7.2 resolved 21 tracks and moved 22 bones per swipe on each v2 rig. At 0.22 seconds the attacking hand is approximately (−0.013, 1.011, 0.919) for the right swipe and (−0.008, 1.058, 0.887) for the left in skeleton space. The [token tests](../../../godot/test/test_tokens.gd) exercise the original models through swing(), check the direction, height and timing of the sweep, verify the return to idle and check the armed library. The two v2 preview checks cover their imported tracks, motion, controls and weights.

Across 41 sampled Blender frames per action the largest sole movement was under 0.005 rig units. The forearms cleared the torso. Some triangles still intersect locally in bent joints and clothing folds at close range. The recording shows staged figures. The art branch leaves encounter model registration to the gameplay branch.
