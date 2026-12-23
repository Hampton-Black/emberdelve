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
| Zoom to party / Show whole Vale | Centre the close view on the party or fit the region back on screen. |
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

## The dam road

On the [second walk](region-dam.jsonl) on the same seed and width,
Hampton inspected the fork, shore, dam and abbey in that order.
`RegionWalkTest.replayThePlayersWalkPastTheDamToTheAbbey` checks the
701 steps against the terrain saved in the log. The walk and four
inspections cost 1,531 travel units.

An independent check in headless Godot loaded the recorded heights,
heading and dam position into `landscape.gd`. At each arrival the check
compared the party's foot position with the bounds of the dam's 27 box
meshes in each mesh's local coordinates. Steps 154,
164 and 165 fell inside solid wall sections. The server recorded paved
road at all three cells (153389, 151358 and 151359). Stepping along the
dam is intended. Walking through its stonework is a bug (`emberdelve-m6o.21`).

## Terrain overview

[Watch the fog move on M](survey-mist.mp4). The nine-second Godot capture
shows seed 6 at 96 squares. The first 5½ seconds show the whole Vale before
departure. The last 3½ show the party at the crest after 31 steps. Each view
holds its position while wisps pass over the woods. The distant shore comes
into view on the walk. The dashed road stays visible through the fog.

The stills below show the first fog pass for comparison. The overview
uses the same 3D landscape as the walk. Clouds cover
unknown country. Gold dashes follow the old roads and blue dashes the old
river course. Seen stretches of road become solid. The old road disappears
where the party sees water. Try the same route on seed 6 and compare what
you can see at the start, from the crest and on the opposite bank.

| [At the start](terrain-start.png) | [After scouting](terrain-scouted.png) |
|---|---|
| ![The party and old survey surrounded by fog](terrain-start.png) | ![The path of the river and a known way back](terrain-scouted.png) |

| [Zoom to party at the crest](terrain-overlook.png) | [Zoom to party on the far bank](terrain-banks.png) |
|---|---|
| ![The party above the shore, with trees fading into mist](terrain-overlook.png) | ![The known return route through the ford](terrain-banks.png) |

The Godot exercise compares the party marker with the projected 3D position,
picks the same ground after zooming and dragging and checks that the server
view is unchanged. It runs at the start, the overlook, the far bank, the
outer edge at 128 squares and the abbey at 64 squares. The original flat
survey captures below are kept for comparison.

## Grey terrain comparison

Both opening views show seed 6 at 96 squares before the first step. In
the left capture, the exercise briefly draws today's water in grey. The
old trade road runs through the lake. On the right, the playable survey
shows the same valley as the mapmaker knew it before the flood. The
party can see the woods thinning out ahead. What happened to the road
is still a question.

| [Today's shoreline at the start, capture only](grey-shoreline.png) | [Old survey at the start](grey-start.png) |
|---|---|
| ![The dashed road crosses a dark lake](grey-shoreline.png) | ![The same road crosses an open valley](grey-start.png) |

| [At the crest after 31 steps](grey-overlook.png) | [After scouting the ford](grey-scouted.png) |
|---|---|
| ![The shore comes into view from the crest](grey-overlook.png) | ![A return route over ground the party has seen](grey-scouted.png) |

Use `./gradlew region --args='--resolution 1440x900 -- --grey'` from
`server/` and press M. Only this trial has the **Show fog** and **Show grey
terrain** button. The exercise switches appearances at both zoom
levels and with a return route selected. It checks that the server view
and route preview stay the same.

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
