# M5.5 camera review with the integrated HUD, 2026-12-17

**Initial study, emberdelve-m55.1.** See the follow-up decision below. The original study kept four fixed
isometric corners. The review question was whether to accept proposed ADR-0016
for a bounded perspective orbit with wheel zoom and Q/E to recover the diagonal.
The experiment kept the four bearings and the existing camera controls.

![Full HUD with three views of exploration, movement and Burning Hands](m55-camera.jpg)

## Framing

The first column uses the unmodified `CameraRig`. Both perspective previews use
a 35° elevation and aim 0.45 units above the party square. Moderate biases the
focus up to two units towards the existing room clamp. Close follows the party
directly. The exploration spans are vertical distances at the focus plane.

| View | Projection | Exploration span | Exploration | Movement | Burning Hands |
| --- | --- | ---: | ---: | ---: | ---: |
| Current | Orthographic, 35.3° elevation | 10.8 | 61 / 68 | 46 / 51 | 46 / 51 |
| Moderate | 25° vertical field of view | 9.2 | 72 / 80 | 44 / 58 | 72 / 84 |
| Close | 35° vertical field of view | 7.2 | 93 / 103 | 46 / 61 | 75 / 101 |

Each pair gives the median height in pixels of a vertical one-unit line at the
hero's feet, first at 1440 × 810 and then at 1200 × 900. Godot rendered the
corresponding world views at 1920 × 1080 and 1920 × 1440. This measure excludes
the bar, pose and equipment.

Combat compares framing policies as well as projections. The current camera fits
the room. Both previews fit combatants and the server's legal moves or the union
of aim squares and spell footprints between the initiative plate and bottom
panels. The preview fits once per action. It keeps the same view across aims.
In the wide window, movement needs enough space that the closer exploration
camera gives little size advantage. The spell's smaller area allows a closer view.

## Pointer checks

| Probe | Current | Moderate | Close |
| --- | ---: | ---: | ---: |
| Door centres in frame and routed, wide | 48/52 | 38/52 | 27/52 |
| Door centres in frame and routed, 4∶3 | 39/52 | 30/52 | 23/52 |
| Move centres clear of HUD rectangles, wide | 3021/3056 | 3056/3056 | 3056/3056 |
| Move centres clear of HUD rectangles, 4∶3 | 3055/3056 | 3056/3056 | 3056/3056 |
| Aim centres selecting the intended square, per window | 192/224 | 192/224 | 191/224 |
| Aims reached with additional samples, per window | 224/224 | 224/224 | 224/224 |

For each camera and window, 140/140 body points and 56/56 nearby floor probes
returned the expected entity or move. The door denominator is 13 exits across
four corners in exploration. Every in-frame leaf or lowered threshold centre
routed to the correct exit. An off-screen centre can still leave part of a door
in view. The move coverage check compares projected centres with visible control
rectangles. It measures layout, independent of what the ray hits.

The harness sent mouse motion through the window, checked delivery to
`WorldView.gui_input` and inspected `World.pick_at` and `BoardOverlay.intent`.
It issued no gameplay commands. For the separate sweep of move centres it used
direct world picks. At 1440 × 810, figures intercepted 35, 43 and 47 of those
3056 movement rays respectively. The eastward Burning Hands preview matched the
server footprint count in all 168 spell captures.

For a failed aim centre, a finer test sampled points inside its square at 0.04
unit intervals from −0.48 to +0.48 until the intended aim was found. In the
hoard, the golem intercepted the centre of (6,4) in corner one and (6,2) in
corner two. Both perspective previews also missed those aims on a coarser
3 × 3 grid at offsets of 0 and ±0.32. See `emberdelve-m55.18` before treating
the new framing as ready for play.

## Setup and limits

Godot 4.7.2, client `de821bb`, local private art `f67b62e`. The offline study
mounted `chrome.tscn` with its real controls, a settled combat opening and
sample text for the subtitle and log. The Java engine supplied the rooms, legal
moves and spell footprints. The gallery followed a crossing from the crypt.
Each generated room from seed 158 was loaded first in its own copy of the
site. Positions and opponents were fixed for comparison. Exploration used the
fighter alone. Combat used the fighter for movement and the wizard for aiming.

| Room | Hero | Combat opponent |
| --- | --- | --- |
| Ashen Crypt | 6,4 | Skeleton at 6,6 |
| Long Gallery | 5,6 | Skeleton at 5,8 |
| Entrance | 4,3 | Skeleton at 6,4 |
| Depth | 4,4 | Bat at 5,4 |
| Depth 2 | 4,5 | Rat at 5,5 |
| Objective | 7,4 | Skeleton at 9,5 |
| Hoard | 6,3 | Skeleton golem at 7,3 |

Seven rooms, two window shapes, three views, four bearings and three HUD states
gave 504 captures. The local viewer is `server/build/reports/camera/index.html`.
These are settled stills. Dragging, wheel input, moving HUD transitions and
perspective-aware occlusion were outside that study.

## Follow-up decision, 2026-12-17

Hampton chose option 4 for integrated playtesting after trying orbit, zoom and combat
transitions in a second offline study on f90b7a8. At 1440 × 810 the same vertical unit in
the crypt measured 61.24 px in the original view, 76.55 and 85.73 px in the two closer
orthographic views and 76.55 px in perspective. The last two frames across the projection
switch at 30 fps moved the top of that unit by under 0.1 window pixels. This is one point
in one room. The comparison used Java-generated positions and preview combat.
[ADR-0016](../adr/0016-bounded-orbit-keeps-a-tactical-view.md) records the decision.

## Integrated camera checks, 2026-12-17

The hybrid client on this branch rendered the crypt at 1440 × 810 and seed 158's depth-2
and hoard at 1200 × 900. The harness mounted Chrome, fed the same Java scenes to Table,
sent a right drag and wheel input, then entered and left combat at 30 fps. The initial
vertical unit measured 76.55 px in the crypt. Every sampled move corner, foot and bar top fell inside
the usable rectangle. The crypt had 448 samples, depth-2 had 296 and the hoard had 492. No outbound intents were recorded. These were fixture transitions, independent
of the played gate.

Before the area fix the three rooms each previewed only seven of eight Burning Hands aims
at square centres on the first diagonal. The hoard regression also reproduced the wrong
cone when the golem intercepted a ray. With area aiming tied to the floor, the full-HUD
sweep checked all eight centres in each of seven rooms from four corners at both sizes.
All 448 previews matched the ordered footprint squares from the server. All centres were
inside the HUD opening. The live HUD regression in `test_chrome.gd` also checks the
outbound cast coordinates and ordinary figure picking after disarming.
