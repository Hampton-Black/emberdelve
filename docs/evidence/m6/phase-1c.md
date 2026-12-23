# Walking the Drowned Vale from the old survey

**2026-12-23 · M6 phase 1C · [Regional exploration](../../specs/2026-12-16-m6-overworld-design.md#13-a-playable-region-before-the-watch-loop-2026-12-22) · `emberdelve-m6o.9`**

Run `cd server && ./gradlew region` from the repository root. The local server
opens Godot on seed 6 at 96 squares per hex. It needs no model keys. Close the
window to end the session and check the replay in `server/sessions/region/`.

## A first walk

Head for the Drowned Abbey. Before opening the map, Shift-click the road.
When the valley opens, what catches your eye first? At the crossroads, which
way would you go? Notice where you first consider two ways onward and what
makes you choose one.

Open M and compare what you saw with the old survey. Try a road, turn
aside on foot and find your way back. Rebuild the same seed to try the
other way. Try seeds 1, 2 and 8 for different approaches. Rebuild starts a
fresh walk and clears your observations, pin and elapsed time.

| Control | What to try |
|---|---|
| Point and click | Preview a path over known ground, walk, redirect or inspect an object. |
| Hold Shift over a road | Preview the indicated course. Shift-click to follow it. The party waits at an unchosen major fork. |
| Space or Stop | Interrupt the walk. Only completed steps count. |
| Option / Alt | Show labels for nearby discoveries. Release to hide them. |
| Right drag, wheel, Q / E | Orbit, zoom or turn. Take control during the pullback at the crest. |
| F at the crest | Stop to look around. Click a landmark or a spot on the landscape to mark it. F or Escape returns. |
| M | Switch between the walk and the survey. An active walk continues. Zoom with the wheel and drag to pan. |
| Click on M | Mark a spot for the compass. Right-click clears it. Marking a spot leaves the current order alone. |
| Road name or **Retrace to pin** | Preview the journey. Choose **Start walk** or **Cancel**. Retracing needs explored ground all the way. |

The world spans 37 hexes in one continuous field. Crossings cost only the
steps taken. One prototype watch is twice the selected width in travel
units. A road step costs 2, ordinary ground 3 and brush or a ford 4.
The destinations stand for areas to reach. Site entrances and local
stories follow in 1D. The deadline and travel rolls come later.

## First regional walk

On 2026-12-23 Hampton [walked seed 6](region-play.jsonl) at 96 squares.
The lake caught his eye first. He took the bridge road, noticed clues and
turned towards the mine. The [playtest findings](../../playtest-findings.md#m6-drowned-vale)
record the order of discoveries and his feedback on the overview.
`RegionWalkTest` replays all 905 steps, nine inspections and 2,336 travel units.

## Scripted comparisons

These are captures from Godot with the loopback server. The exercise speeds
up the figure between steps.

| [Old survey](region-map.png) | [Preview before departure](region-plan.png) |
|---|---|
| ![The party between two known destinations](region-map.png) | ![A gold course from the woods towards the abbey](region-plan.png) |

| [After reaching the bank](region-scouted.png) | [After walking the detour](region-retrace.png) |
|---|---|
| ![The changed shoreline and a pin without a known path](region-scouted.png) | ![Retracing the way upstream and down the other bank](region-retrace.png) |

| [Seed 1](region-vista1.png) | [Seed 2](region-vista2.png) |
|---|---|
| ![Looking across the lake towards the bell tower](region-vista1.png) | ![Looking along the shore towards the dam](region-vista2.png) |

The regional exercise ran with `cd server && ./gradlew region --args='--resolution 1248x780 -- --exercise --shot=/private/tmp/canopy.png'`.
For a run without captures use `./gradlew region --args='--headless -- --exercise'`
from `server/`. Each row counts the completed `Arrived` events and sums their
charges between starts.

| Seed | Width | Steps | Units | Observed result |
|---|---:|---:|---:|---|
| 6 | 96 | 462 | 1,242 | The bridge road stopped at step 132. A pin across the river gave no automatic route. After scouting, the return preview took 165 steps through the ford and matched the walk. |
| 1 | 96 | 32 | 64 | The party recognised the bell tower. A distant pin stayed at the selected cell on M. |
| 2 | 96 | 23 | 46 | The party recognised the dam. Looking around and marking the far shore left the position, time and explored ground unchanged. |
| 8 | 128 | 353 | 706 | The valley pass stopped at the outer ring. The survey shows where the road continues. |
| 8 | 64 | 204 | 408 | The party followed the bridge road all the way to the abbey. |

The launcher replayed the log and matched the final state. The server tests
also replay the bank detour and the two roads from the dam independently.
[RegionWalkTest](../../../server/src/test/java/dm/woodland/RegionWalkTest.java)
checks roads and reachable landmarks on seeds 1–20 at 64, 96 and 128 squares.
It compares identical surveys over different crossings, walks a hidden
passage both ways and checks that seeing both entrances leaves the unseen
middle out of a retrace. The [exploration note](../../notes/overworld-exploration.md#the-regional-walk-in-phase-1c)
describes how the two views use the same observations.
