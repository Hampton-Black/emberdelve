# Taller walls with the fixed camera, 2026-12-17

The left column shows `3777958`. The right shows the fixed-camera part of
`emberdelve-m55.3`. Compare the two thresholds in 158's entrance, the store in
118's depth room and the tomb in 318242053's objective room. All three pairs
use the first corner and the combat framing of each build.

![Original and taller walls in three generated rooms](m55-taller-walls.jpg)

## How the views were checked

The same Java-generated room views went through both Godot builds. Each room
loaded first in the engine with its own exits. Captures use Godot 4.7.2 at
1440 × 810, offline without the live HUD or narration. The lighting preset
stays the same. Bracket positions and the distribution of the wall lights
change with the architecture.

Five rooms per seed, four corners and five views gave 300 images each for the
original client, the revised client and the revised public checkout. The views
show the whole room, exploration, arrival after a return, movement and Burning
Hands. The test fight uses a skeleton and a fighter granted the spell. The
server supplied the moves and spell footprints. Their counts matched across
all three builds in every room.

| Projected checks in each revised checkout | Result |
| --- | ---: |
| Active leaf or lowered threshold returned its exit ID at arrival, exploration and movement | 324 / 324 |
| Centre of the door square and each adjacent square along the wall avoided that exit ID | 972 / 972 |
| Fighter and skeleton returned their entity IDs at combat zoom | 120 / 120 |
| Exit and prize centres returned their target IDs at combat zoom | 132 / 132 |
| Room details matched after displaying a different room and returning | 15 / 15 |

## Scope of the camera check

`test_room.gd` checks half-square coverage, adjacent exits, an odd wall with
partial cover and the 12-wide crypt beside the 10-wide gallery. It changes
rooms in both directions and projects the active doorway and nearby floor.
A fighter beside the shared wall stays clear of wall bounds through 48 samples
of a full Q/E turn. Separate geometry checks trace rays every 5° at 25° and
58° from a body point beside the gallery return.

## Option 4 follow-up, 2026-12-17

At 25° the raised brass cap could intercept a ray to a floor centre. The new
regression in `test_room.gd` reproduced it on both sides of the shared doorway.
`WallBay.set_view` now limits the cap's reach into the room to 0.44 squares.

A Godot 4.7.2 run at 1200 × 900 passed right drags and wheel input through
WorldView in the integrated HUD. The two-room fixture went from crypt to
gallery and back with the fighter against the shared edge, four squares
beside the door. Each stop covered full rotations at 25° and 58° at both
1× and 1.85× zoom. At 5° intervals the script projected world points through
the active camera and called World.pick_at, including points beyond the
viewport. All 864 leaf or sill centres, 864 fighter body points and 2,592
floor centres (the door square and both neighbours) returned the expected
IDs or squares. The camera gestures sent no commands. The headless test also
checks wall occlusion, frame and leaf alignment, and recovery to full height.

The separate case of a missing stone owner on the wire remains `emberdelve-xgg.9`.
