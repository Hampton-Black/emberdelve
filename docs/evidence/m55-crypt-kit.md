# Crypt kit reimport, 2026-12-17

The north doorway of the 12 × 12 authored crypt and the 15 × 16 entrance
from seed `318242053` share the same replacement stone. The two new bays
are the staggered blocks on either side of the original door assembly.
The exterior stand holds the fighter and pillar at walking height for
comparison. It belongs only to the inspection scene.

![Authored and generated north walls, inside and outside, at 25 and 58 degrees](m55-crypt-kit.jpg)

## What changed on the second import

Blender 5.2.2 exported ashlar, edge, basalt and scree at 540, 188, 52 and
52 triangles respectively. The first wall read warmer than the adjacent
grey kit stone under the same raking light. Changing the three stone
materials to cooler slate and exporting only `ashlar` changed its GLB
SHA-256 prefix from `95625dbb37dd` to `f7b4109ebd80`. Its binary geometry
chunk was identical. The other three files kept their hashes. Godot 4.7.2
reported one GLB reimport.

Both imports passed 168 assertions in `test_crypt_kit.gd`. The tests check
the four local bounds within 0.0001 units, materials, absence of lights and
collision objects, pillar fit, the replaced spans and continuity of the
edge and wall runs. The doors stayed at (0.5, 0, −6) and (0, 0, −8).
The crypt leaves 1.5 and 0.5 units of return. The entrance leaves 0.5 on
each side. At both 25° and 58° the lip met the wall and the new stone
showed courses on both faces. The brighter inspection light makes the
joints visible. This is a geometry check, separate from judging the
darkness or extent of the eventual surrounding ring.

The same eight views rendered in a fresh copy of the public Git index
with no private assets. The Knight replaced the Champion. Door positions,
replacement counts and fitted pillar dimensions matched the full checkout.
See the [recipe and sockets](../notes/environment-art.md).
