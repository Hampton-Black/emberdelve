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
[third and fourth corners](m55-pillar-occlusion.jpg) show this remaining issue,
tracked in `emberdelve-m55.11`.
