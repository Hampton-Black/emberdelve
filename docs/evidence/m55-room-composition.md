# Room composition, 2026-12-17

The left column shows `2ce0d2e`. The right shows `emberdelve-m55.10`.
From top to bottom, compare the entrance of 318242053, the depth room of 118 and
the hoard of 158. The camera, inspection point, lighting preset and kit draw are
the same on both sides. The green light moves with the existing braziers.

![Before and after views of a burial chamber, a store and a hoard](m55-room-composition.jpg)

## What changed across seeds

I compared `SiteGenerator.generate` for seeds 1 through 200, 15265905 and 318242053.
All 1,010 rooms kept their IDs, dimensions, exits and ordered prop IDs in this sample.
These counts measure geometry. They do not score how well a player recognizes a room.

| Check | Before | After |
| --- | ---: | ---: |
| Tomb rotation matches the entry wall | 152 / 314 | 314 / 314 |
| A brazier two squares from the tomb on a cardinal axis, excluding hoards | 1 / 252 | 252 / 252 |
| Ruins with all visible furniture and ordinary containers connected by shared edges | 1 / 358 | 353 / 358 |

## Four-corner review

I loaded each of the 15 rooms first in the Java engine and displayed its scene in
Godot 4.7.2 at 1440 × 810. Captures cover the whole room, exploration, the doorway,
legal moves and Burning Hands from each corner, before and after. The combat fixture
puts a skeleton two squares east and one north of a fighter with test spellcasting.
The engine supplied the movement and spell squares. The HUD and narration were off.

On return from a different scene in the same World, all 15 rooms restored their prop
transforms, flagstone variants, transforms and border placement. In shuffled, untitled
doorway shots the two crypts in 158 had a clear distinction. One pair of fires framed
the tomb and the other framed the gold chest. The doorway alone gave fewer clues in
118's store, where a stag was visible before the table, and in 318242053's shrine room,
where the far wall was outside the frame. In its DARK depth-2 room, most of the
landmark and exits stayed beyond the party light. Recheck these approaches in the
M5.5 camera and wall review. Player recognition remains a playtest question.

No extra doorway stood out in these views. At combat zoom, projecting the character
points and the centres of exit and prize bounds into `World.pick_at` returned the
intended IDs in 120 of 120 character checks and 132 of 132 exit and prize checks.
The movement overlay showed 69–158 squares and the eastward spell showed 5–7.

Picking alone missed an obstruction in the first draft. In 158's hoard, corner four,
a pillar at (5,3) hid the fighter at (6,4). The wider spacing moved it to (5,2).
The bottom right view shows the corrected angle. Moving the fighter one more
square to (6,3) reproduced the obstruction at the new pillar position. The
[third and fourth corners](m55-pillar-occlusion.jpg) show the obstruction before
`emberdelve-m55.11`.

## Foreground props

The [comparison](m55-foreground.jpg) shows the old view on the left and the fade on
the right. The first two rows show the fighter and skeleton behind decorated pillars
in 158's hoard. The last two show each figure behind the stag in 118's depth.
The base marks the prop's square even with movement or Burning Hands on the floor.

For each generated room, the Java engine loaded that room first with its original
exits. The fighter and a test skeleton stood at (6,3) and (8,3), then exchanged
places. A third room, 158's depth, used (2,1) and (2,3) by a bookcase and a stag.
The fighter had a test grant of Burning Hands aimed at the intervening square.

Godot 4.7.2 captured all four corners in exploration, movement and spell targeting
at 1440 × 810, giving 72 offline views per build without the live HUD or narration.
With and without the private assets, `World.pick_at` returned the intended figure
at 144 of 144 projected body points, the intervening square 72 of 72 times and
the intended exit or prize at 96 of 96 projected centres. The move counts (64–122)
and spell footprints (3–6 squares) matched the original build in each setup.
