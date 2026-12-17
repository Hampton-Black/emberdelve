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
keeps its fixed half-height. No room dimensions or production model sizes changed.
