# Owlbear v2 · custom quadruped

[Concept](concept.png) · [Generation manifest](generation.json) · [Raw GLB](raw.glb) · [Blender source](Owlbear_v2.blend) · [Rigged GLB](Owlbear_v2.glb)

![Quadruped comparison in the original Godot study](godot-idle.png)

The quadruped study is archived here alongside the goblin run. The original comparison used an earlier four-legged owlbear on the left, the Knight in the center and v2 on the right. This branch also contains an upright Rig_Large owlbear. Both designs can coexist. The quadruped GLB stays outside the Godot project for reference.

## Concept and raw source

The four-paw reference gave the pose. Two upright designs supplied the gold bib, stern brow and crown markings. The input combined these into one three-quarter view with distinct paws. Mixing different anatomies as multiview input would give contradictory limb positions.

> A single stylized low-poly owlbear, full body, turned 30 degrees to the left on four separated paws. Heavy chestnut bear shoulders, short tail, three graphite claws on each foot. Give the owl a stern brow above amber eyes, a closed charcoal beak, three dark triangles on its ochre crown and two broad tiers of golden feathers. Preserve a bold miniature silhouette. Use matte geometric planes, small bevels and soft neutral studio lighting. Plain cool gray background. No equipment, base, ground shadow, writing or extra views.

One textured Tripo HD 3.1 generation took 80 seconds. The 18,000-triangle request produced 17,638 triangles, a 2048 × 2048 base color and one UV set. A temporary weld at 0.000001 reduced 10,544 imported vertices to 8,821 positions in one closed component. The collar was shallower than drawn. The tail was long and off center.

## Cleanup and motion

Use foot centers to align facing. On this asset a −67.2774° Z rotation faced Blender −Y. Shorten the exposed tail behind Y 0.476 by 40% and curve it inward. Ease the soles to a shared floor. The first reduction damaged the pupil and crown, so protect the face and simplify again. Use a 19° shading split and preserve per-corner UVs. The result has 6,000 triangles, 3,002 welded vertices and 6,895 GLB vertex entries. The simplified mesh passed boundary, winding, degeneracy and nonadjacent triangle intersection checks.

Fit the previous quadruped's armature to the new joint centers. This study rotated its axes 18° about Z and scaled location channels by 0.698. Blend the spine, neck and four leg chains, keeping the face on the head. Every vertex received one to four influences. No paid rigging or animation was needed.

A foot initially sank 0.041 units. Sampled sole heights drove corrections to the limb bases. Opposite pairs lift 0.064 units on alternating half cycles. Ground the final pose on its shoulder. Across 126 sampled Blender frames, minimum height stayed within 0.00001 of zero. The in-place stride still needs comparison with gameplay speed.

Export active scene and selection, Y up, forced sampling and NLA track names. The working actions carry Blender suffixes. Exporting selection alone once included another rig. The final GLB is 910,396 bytes with one mesh, 43 joints and four animations.

| Clip | Seconds | Playback |
| --- | ---: | --- |
| idle | 2 | Loop |
| walk | 1 | Loop in place |
| attack-melee-right | 0.833 | Play once |
| die | 1.25 | Hold last frame |

## Review

Godot 4.7.2 resolved 25 tracks per clip in the original comparison. All four changed bone transforms. Idle and walk matched at endpoints. Pause, turns and cycle wrap passed. The brow and bib read well from above. Inspect the shallow ruff in profile and the death pose from other angles. Try a 1K texture before shipping since the 2K image has four times as many pixels.

For a fresh comparison, put a copy of the rigged GLB in a new dev scene and use its own AnimationPlayer. Check the branch's `Token._bind_clips` before integration. Keep the existing upright owlbear untouched. See [pipeline and validation](../../../ASSET_PIPELINE.md).
