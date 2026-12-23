# The Drowned Vale on foot

**2026-12-22 · M6 phase 1B · [On-foot playtest](../../specs/2026-12-16-m6-overworld-design.md#13-a-playable-region-before-the-watch-loop-2026-12-22)**

Run `cd server && ./gradlew vale` from the repository root. A local Java server
opens Godot directly on the wooded road. No model key is needed. Closing the
window ends the session and checks the replay in `server/sessions/vale/`.
The normal dungeon launcher still opens indoors.

## Try it before looking at the results

Start on **Ridge road** with seed 6 at 96 squares. Point a few steps up the
road. Press and release Shift without moving the pointer, then Shift-click.
Try a stop or a turn as the valley opens. Decide where to go at the crossroads.
On a second pass, leave the road for something you noticed the first time.

**Try river walk** starts fresh at the bridge on the same seed and width.
Mark the watchtower on M. Find a way to reach it. Where, if anywhere, did
you notice the landscape change as you walked? What gave it away?

Both walks use two neighbouring hexes. The woods, bridge and upstream crossing
occupy three separate hexes in the [generated region](phase-1a.md). Switching
walks resets the party, discoveries, pin and travel measure. Within each walk
you can go back and forth without a loading screen. Try seed 8 for a different
bridge and the same seed at 64 or 128 squares to compare scale.

| Control | Action |
|---|---|
| Hover and click | Preview a known path, then walk or redirect. Click a discovered object to approach and inspect it. |
| Shift over a road | Extend the gold dots along its charted course. Shift-click commits. Release Shift to keep walking. |
| Space or Stop | Stop after the last completed step. |
| Hold Option / Alt | Label nearby discoveries, including ones you haven't inspected. Hover a single object for its name. |
| Right drag, wheel, Q / E | Orbit, zoom or turn. Taking over during the pullback keeps your framing. |
| F at the overlook | Pause the walk for a panorama. Click a spot to mark it. F or Escape returns to walking controls. |
| M | Open or close the overview. Click to mark a spot, right-click to clear. A pin leaves route choice open. |
| Rebuild or New seed | Start the selected walk again with the entered or a random seed. |

## Recorded walks

| [Ridge road](vale-overlook.png) | [River walk](vale-bridge.png) |
|---|---|
| ![Looking down the road to the exposed shore](vale-overlook.png) | ![The watchtower on the far bank](vale-bridge.png) |

On 2026-12-23 Hampton [played both walks](vale-play.jsonl) on seed 6 at 96
squares. He reported no noticeable transition. The log records five crossings
in 915 completed steps across four starts. The [playtest findings](../../playtest-findings.md#m6-drowned-vale)
include his two polish notes.

The runs in the table used scripted inputs in the Godot scene with its Java server.
The exercise speeds up the figure between orders to check behaviour and capture frames.

| Seed 6 at 96 squares | Completed steps | Travel units | Result |
|---|---:|---:|---|
| [Ridge road](../../../server/src/test/resources/sessions/vale-ridge.jsonl) | 132 | 264 | Paused at the unchosen fork. Continued past the tracks and stopped on seeing the broken bridge. |
| [Turn aside](../../../server/src/test/resources/sessions/vale-return.jsonl) | 146 | 313 | Stopped before leaving the woods hex, then followed the road, inspected the [tracks](vale-tracks.png) and returned across grass. |
| [River walk](../../../server/src/test/resources/sessions/vale-river.jsonl) | 131 | 399 | Followed one bank upstream and the other downstream. The pin cleared on arrival and the party [inspected the tower](vale-tower.png). |

A road step costs 2, ordinary ground 3 and brush or ford stones 4. The
first inspection costs 6 except at the free overlook. Divide by twice the
selected width to get the provisional watch display. No campaign clock runs.

## Reproduce the checks

From `server/`, run `./gradlew vale --args='--headless -- --exercise'`.
For screenshots use `./gradlew vale --args='--resolution 1248x780 -- --exercise --shot=/private/tmp/vale.png'`
on macOS. The exercise checks Shift with a stationary pointer, ordinary clicks,
stopping, redirecting, the fork, hover and Alt, pins, camera takeover and
returning to the original bank without replacing the terrain. It also rebuilds
seed 8 at the two other widths.

`./gradlew test --tests 'dm.woodland.ValeWalkTest'` replays all three logs.
A separate walk compares manual and automatic orders at each completed step.
Two copies of the same survey with different bridge conditions produce the
same previews until sight reveals the difference. Tests check that neither a
pin nor pathfinding discloses the ford and that all three widths allow the
detour. The regular terrain test covers seeds 1–60 at three widths on both
walks. Extending the same loop to seeds 1–500 for this check passed all 3,000
layouts for road grades, landmark sightlines and expected reachability.
