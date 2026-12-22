# The Borrowed Light on foot

**Playable study · 2026-12-20 · [M6 §12](../../specs/2026-12-16-m6-overworld-design.md#12-playable-wilderness-prototype-2026-12-20)**

From the repository root, run `cd server && ./gradlew woodland`. This starts an
isolated loopback server and opens the Godot scene. Set `GODOT` to the executable
if it lives outside the usual macOS app bundle and your path. Closing the window
ends the session. The launcher replays its log in `server/sessions/woodland/`.
No model keys are needed.

Start with seed 7 at 96 squares. Find the crossing. Notice what first draws you off
the road. Try seed 24 at the same width, then rebuild one of them at 64 and 128.
Each rebuild starts the party afresh. All seven landmarks keep their story.

| Control | Action |
|---|---|
| Hover, then click ground | Preview the known route and its cost, then walk. Click elsewhere to redirect. |
| Click ◆ | Walk up and inspect. A hollow diamond lets you revisit a clue. |
| Space, Escape or Stop | Cancel the rest of the walk. |
| Right drag, wheel, Q or E | Orbit, zoom or turn to a diagonal. |
| M or Overview | See the whole hex with north at the top. The gold arrow marks the party. |
| Left click in the overview | Place or move the turquoise waypoint. This leaves the current walk unchanged. |
| Right click in the overview | Clear the waypoint. |
| C or the compass button in the overview | Switch between **On cue** and **Always** on the same walk. C also works on foot. |
| Hold Alt (Option on Mac) | Bring the compass back in **On cue** mode. |
| Rebuild or New seed | Reuse the entered seed or try a random one at the selected width. |

![The Knight approaches the ford on seed 7](woodland.jpg)

## Comparing the compass

On seed 7, open M and mark the far bank. Close M and turn the camera.
The [red needle](woodland-compass.png) points north. The turquoise line
points directly towards the [diamond on the map](woodland-waypoint.png),
even when the river lies in the way.

**Always** is the default. The compass stays in the upper right on foot.
Press C to compare **On cue** at the top centre. In that mode the compass
appears for three seconds after closing M, fading over the last 0.45 seconds.
Hold Alt to check it again.

Mark the verge and walk along the road past it. The [floating diamond](woodland-nearby.png)
appears within six squares when the party can see the spot. Within two
squares the waypoint clears, a [ring expands at the pin](woodland-arrival.png)
and the diamond fades over one second. The party keeps walking. Try a pin
on the watchtower wall. Approaching it counts, even though the party cannot
stand there. A pin across a barrier stays active. Right click on M to clear it.

The comparison uses a single hex. Rebuilding clears the mark. The
compass mode lasts until the study closes.

## Travel time

The server charges for completed squares. A road step costs 2 units, brush and
shallows cost 4, and other ground costs 3. A diagonal counts as one step. The
first inspection costs 6, and rereading is free. Twice the width in units makes
one watch. These values are for comparison. Try stopping mid-step and judge the
return to the last completed square. The bridge and hidden entrance pause a walk
on discovery. Watch for cases where that interrupts an unrelated trip.

## What the automated runs cover

`WoodlandTest` checks generation twice per seed for seeds 0 through 59 at all
three widths, including reachability of every landmark. It also exercises
redirection, hidden stepping stones, replay and both orders of the first clue pair.

From `server/`, run `./gradlew woodland --args='--headless -- --exercise'` for
the scene test. On seed 7 the scripted walk stopped after one road step at 2 units,
connected the empty hook and the lantern, crossed the ford, found the entrance
and reached the watchtower at 333 units. The test also rebuilt at the other widths
and returned to the original layout. These runs leave the feel of the controls
and the appeal of the detours for a player to judge.

The compass exercise marks a point due north, moves the mark, turns the
camera a quarter turn, checks fading and Alt, compares the two modes and
clears the mark. It then walks past a nearby mark, checks the arrival pulse
and rebuilds before the full walk. On the final approach it marks the same
watchtower support as the [played session](../../../server/src/test/resources/sessions/woodland-tower.jsonl).
`WoodlandTest` checks cover, barriers, inspection and arrival partway
through a longer walk. It also puts a waypoint on an
undiscovered ford and checks that placement leaves the route preview and
discoveries unchanged. Both placement and clearing survive replay.

Run `./gradlew woodland --args='--headless -- --exercise --idle'` from
`server/` to wait 35 seconds beside a marked spot with the compass faded.
The exercise checks that the connection stays open, the diamond stays
visible and the clock stands still before continuing the walk.

The story ends at inspection. There is no live DM, combat, dungeon transition
or travel into another hex in this scene.
