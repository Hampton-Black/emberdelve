# Figure scale with taller walls, 2026-12-17

The columns show current size, +15% and +25%. The fighter stands 0.80, 0.92
and 1.00 world units high. Each pair of rows shows exploration and combat.
The crops keep the original pixel scale.

![Three figure scales in a store, a hoard and a small objective room](m55-figure-scale.jpg)

## What was compared

Godot 4.7.2 rendered the private kit on `46c4282` at 1440 × 810. The Java
engine loaded each generated room first with its original exits, props and
lighting preset. The test placed the fighter and the room's monster types and
counts at fixed inspection squares. The fighter faces a monster and acts
first. Combat shows the server's legal moves. These are offline views without
the HUD or narration.

| Seed | Room | Grid | Opponents |
| --- | --- | --- | --- |
| 118 | Depth | 11 × 11 | Two skeletons |
| 158 | Hoard | 15 × 13 | Skeleton golem |
| 118 | Hoard | 8 × 10 | Skeleton golem |
| 7 | Objective | 8 × 8 | Two goblins |
| 318242053 | Depth | 14 × 14 | Two wolves |
| 158 | Depth-2 | 9 × 9 | Giant rat |
| 5 | Depth | 11 × 16 | Hobgoblin |
| 158 | Depth | 11 × 13 | Two giant bats |
| 118 | Passage | 11 × 16 | Skeleton |

The capture script scaled each equipped `Pivot/Figure`, adjusted the token's
height and bar position and held the idle animation at 0.32 seconds. Eight
encounters put a monster next to the fighter. The passage put the skeleton
two squares across and one up. Each scale used all four corners and both
modes, giving 72 views per scale. The camera framing, positions, legal move
counts and projected body pick results matched within each triplet.

## Readability and spacing

| Measure | Current | +15% | +25% |
| --- | ---: | ---: | ---: |
| Median fighter height in exploration | 56 px | 65 px | 70 px |
| Median fighter height in combat | 42 px | 48.5 px | 53 px |
| Views with any overlapping figure pixels | 0 / 72 | 0 / 72 | 4 / 72 |

The capture script rendered each equipped figure alone in white against black,
without bars, walls or props, using the same pose and projection. It measured
the pixel height and intersected the masks at a red-channel cutoff of 0.55.
At +25% the fighter and rat shared two pixels in corner four, and the fighter
and one wolf shared one pixel in corner two, in both modes. Attacks, movement
and weapon swings still need a check before adopting a scale.

At every scale, 8 of 176 projected `Token.body_point()` picks selected the
nearer monster in a diagonal pair (`emberdelve-m55.14`). Bat health bars also
crossed the wings (`emberdelve-m55.15`). Both occur at current size.

## Room dimensions

Keep the existing grid ranges for this comparison. Adjacent squares remain one
unit apart at any room size. `ShapeGenerator` draws each dimension independently
from the kit range, 8–14 for Halloween and 10–16 for ruins and crypts.

For 1,010 generated rooms (seeds 1–200, 15265905 and 318242053), applying
`CameraRig._combat_half_height` at a 16:9 diagonal with two extra squares on
each axis predicted a median 9.9% reduction in projected figure height. This is
the ratio of the original to enlarged combat framing for each room. Exploration
keeps its fixed half-height. The comparison left room dimensions and production sizes unchanged.

## Melee at the adopted scale

`emberdelve-m55.16` adopts the +25% column with one exception. The skeleton golem
stands 1.35 units tall, 35% taller than the player. The grid and camera stay the same.

![Golem attacks in two hoards, the fighter chopping at a skeleton and the hobgoblin swinging its axe](m55-strikes.jpg)

The offline capture used the same inspection squares as the comparison. Godot played
the fighter and first opponent's strikes at 30 fps from all four corners of the two
hoards, the objective and the depth rooms from seeds 5, 118 and 318242053. It repeated
seed 158's hoard with public art. All 56 strikes returned to idle. The columns show
frames 0, 14, 18 (20 for the chops) and 26. The poses illustrate the swing, independent
of damage timing.

In both exploration and combat, the fighter and brute were selectable at their
projected body points in every view. All 136 picks matched the earlier +25% trial,
including eight picks that selected the nearer of two monsters (`emberdelve-m55.14`).

A separate sweep advanced each of the 17 figures through an attack at intervals of
at most 1/60 second. For each of the eight equipped figures it measured the mounted
weapon vertices in world space relative to the centre of the attacker's square.
The hobgoblin axe went 0.042 units below the floor. Tilting it 14° about the grip
gave 0.035 units of clearance, the smallest margin after adjustment.

| Weapon | Minimum height | Maximum forward reach | Maximum sideways reach |
| --- | ---: | ---: | ---: |
| Fighter axe | 0.180 | 0.519 | 0.351 |
| Golem axe | 0.238 | 1.190 | 0.856 |
| Hobgoblin axe | 0.035 | 0.624 | 0.302 |

The fighter's chop can fall short of a slim opponent. The golem's slash crosses
the side of its square and can overlap the fighter in projection.

For a separate wall check in seed 158's hoard, the client placed the brute at
(0,6) facing the fighter at (0,5) and hid the movement overlay. The axe crosses
the west edge of the square from 0.63 to 1.44 seconds. The upright wall hides the
blade in corners one and two. Turning to corners three and four lowers the wall
and reveals the swing. `emberdelve-m55.17` tracks both contact issues.

## Combat polish after the scale change

![Fighter impact, golem recovery against the west wall and bat flight before and after the fixes](m55-combat-polish.jpg)

These checks reused the generated rooms and inspection squares above, with the same
fixed camera. The fighter comparison uses the nearest old frame (233 ms) and the new
220 ms impact frame. The golem row compares the follow-through at 833 and 367 ms.

**Contact (`emberdelve-m55.17`).** In seed 158's hoard the client sampled eight mounted
weapons at 60 fps including the exact damage cue. Each swung straight and diagonally
in the open, both ways along the west wall, away from the wall and diagonally away
from it. Across 48 swings the nearest weapon vertex at impact was within 0.184 units
of the target square centre in the floor plane. The smallest clearance was 0.021
units from the nominal inside wall face and 0.036 from the floor. The golem's axe
cleared that wall by 0.069 units in the original problem pose. These measurements
cover the wall plane and floor. Individual wall ornaments and freestanding props
can still intersect a weapon.

The full build replayed both attackers from all four corners in six rooms and
the separate west wall case. All 56 attacks returned to idle. The poses used
`World._on_strike` and manual playback, with the time of impact taken from
`Token.IMPACT_SECONDS`. No combat rules or square positions changed.

**Flight (`emberdelve-m55.15`).** At (5,4) in seed 158's depth room, the highest
rendered bat pixel within the width of the bar cleared its lower edge by at least
four pixels. The test used the isolated silhouette at 1440 × 810, all four corners,
and idle, walk and bite poses at 30 fps.

**Picking (`emberdelve-m55.14`).** Both builds returned the intended ID on all
176 projected body points in the original nine encounters. In seed 118's depth
room and seed 318242053's depth room, no pixel in the isolated, equipped skeleton
or wolf masks picked the other monster. The masks include extremities outside the
pick volume. A click there can still resolve to the floor. The regression test
checks three heights on each body and a nearby floor square from all four corners
in exploration and combat.
