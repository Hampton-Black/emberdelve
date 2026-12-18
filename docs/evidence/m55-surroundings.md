# Dungeon surroundings, 2026-12-17

This art study for `emberdelve-m55.4` compares three ways to end a room
beyond its playable floor. Read across each row. The camera, room,
lighting preset and figure positions stay fixed.

![The Abyss, the Buried Crypt and the Sunken Vault in three generated rooms](m55-surroundings.jpg)

**The Abyss** sets the foundations on steep, faceted rock with chains
descending into blue haze. **The Buried Crypt** embeds the walls in soil,
roots and collapsed masonry. **The Sunken Vault** puts the foundations
in dark water with broken pillars, ripples and screen-space reflections.

## What was compared

Godot 4.7.2 loaded six of the Java-generated room views from the
[taller wall check](m55-taller-walls.md). Each fixture loads the named
room first and includes the neighbours supplied by the server. The
preview places scenery beyond the supplied floor rectangles.

| Seed | Room | Squares | Light | Bearing |
| --- | --- | --- | --- | --- |
| 118 | depth | 11 × 11 | Torchlit | 225° |
| 158 | depth-2 | 9 × 9 | Dim | 225° |
| 318242053 | objective | 11 × 11 | Torchlit | 315° |
| 118 | hoard | 8 × 10 | Dim | 135° |
| 158 | depth | 11 × 13 | Torchlit | 315° |
| 318242053 | entrance | 15 × 16 | Dim | 45° |

The sheet shows the first three overviews. The local gallery at
`out/m55-surroundings.html` contains 72 captures at 1440 × 900, with
the HUD hidden. Each room has three views and four surroundings,
including the current black background. Overview pulls back to 36°
elevation with a 25° field of view. Exploration uses the game camera
at 1.25× zoom. Combat shows a staged fighter and skeleton encounter
with the orthographic camera and the server's movement overlay.

The gallery is a local review artifact. The temporary Godot meshes and
shaders only appear in these previews. The Blender kit, reimport checks
and live changes to the visible footprint remain separate work. No
surroundings family has been selected.
