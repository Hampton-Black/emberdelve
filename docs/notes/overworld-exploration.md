# On foot in a six-mile hex

**Design discussion, 2026-12-19 · M6 overworld**

> At dusk, a blue lamp burns in the pines. The road runs straight past it.

The player can see the light from the road, leave the path to investigate, ask the DM
about the empty hook on a milestone, or keep walking. We want the decision to turn
aside to feel like the player's own. The world should have an answer if they do.

This note preserves the reasoning, examples and alternatives behind the
[M6 revision, §11](../specs/2026-12-16-m6-overworld-design.md#11-on-foot-exploration-revision-2026-12-19).
The spec holds the decisions. The examples here illustrate possibilities. The
[phase 0 session](../evidence/m6/phase-0.md) demonstrated one party across delves.
The wilderness views and story below are studies. Try the [playable woodland](../evidence/m6/woodland.md)
to test movement and discoveries on different seeds. The [phase 1 revision](../specs/2026-12-16-m6-overworld-design.md#13-a-playable-region-before-the-watch-loop-2026-12-22)
extends that trial to [two neighbours](../evidence/m6/phase-1b.md) and then the whole region.
For the normal client, see [the integrated journey](#the-integrated-journey-in-phase-4).

**Exploration time.** The party spends time covering ground and undertaking substantial
activities. The [comparison](#what-spends-a-watch) explains why we chose both.

## The server layout in phase 1A

[Compare twenty recorded layouts](../evidence/m6/vale.html) or run
`cd server && ./gradlew run --args='--dump-region 6'`. The dump starts with the
order's brief and the pre-flood survey. Everything below `SERVER ONLY` contains spoilers.
The [seed comparison](../evidence/m6/phase-1a.md) records how the routes were checked.

`dm.region.RegionGenerator` fits one authored basin to the seed. It turns and reflects the
valley, changes the extent of the water and varies the ridges, woods, roads and approaches.
The old trade road crosses the basin. The mine track carried ore and the pilgrim road
led to the abbey. A road can still appear on `Region.Survey` where a bridge has fallen
or the present lake covers the valley floor. Only the first ring and the start have
detailed terrain on that map. On-foot discoveries come later.

`Geography.Position` identifies connected ground. A river has two banks named facing
downstream. One `Link` describes both directions of a passage. On an edge shared by
two river hexes the river runs through the middle. `Link.edgeOffset` places each bank's
opening one eighth of the local width to either side. The three widths share the same
connections. The wooded approach, crest and crossroads use hundredths of the local
width along and across the bearing from the start to the lake.

`RegionRules` counts each change of hex once. An intact bridge or a ford connects the
banks within one hex for zero **hex steps**. Time spent walking is a different measure.
The detour calculation includes the hidden cut. Both direct routes to the abbey have to
work with that cut closed and without visiting the mine. The server keeps the two walks
and their cue for inspection. Showing those complete routes in play would give away
unexplored ground.

On a direct generated dungeon launch, `GameEngine.startInRegion` records `RegionLaidOut` before
`SiteLaidOut`. The first generated delve supplies the abbey's rooms. The regional
history in [drowned-vale.json](../../server/src/main/resources/content/regions/drowned-vale.json)
supplies its public premise to the room dress pass. `DmService.worldState` adds the order's
brief to the projection. The hidden history and the evidence outside other sites stay
out of the prompt. Each sign records the supporting room and occupant. `WorldState` keeps
the region across delves and `ReplayRunner` reads the recorded layouts directly.

In that launch mode DESCEND AGAIN after extraction generates an independent
delve. The [watch loop](#the-watch-loop-in-phase-2) and normal client use
the three surveyed layouts and their individual objectives.

## The two-hex walk in phase 1B

`cd server && ./gradlew vale` opens the [Drowned Vale playtest](../evidence/m6/phase-1b.md).
It reuses the woodland scene and `Journey` log. The regular game and
`./gradlew woodland` keep their own starting points.

`ValeTerrain` takes the opening, orientation, bridge road, current span and
upstream ford from `RegionGenerator`. Ridge road joins the start to the bridge.
River walk joins that bridge hex to its upstream neighbour. These are separate
starts. Each samples two hexes into a single north-up grid. The grid's stride
can exceed the selected hex width. Travel uses the selected width. Neither a
load nor an event happens just for changing hexes. `ValeWalk.hex` identifies
which side a step reached for the tests.

`Trails.route` uses party knowledge for ordinary walking. `ValeWalk.follow`
traces the surveyed road to a fork or along an explicitly chosen branch.
The survey can be out of date. `Journey` checks the next step against the
ground and ends the order on discovering a broken span. Unseen bridge decks
and ford stones share the surface and height of water in the client data.
Previews, camera movement and labels add no events. `Departed` records the
chosen course, `Arrived` the completed step and its charge. A stop discards
the remainder. The launcher's replay compares the recorded terrain and final
state, including visibility, discoveries, waypoint and unfinished route.

The scene reads `Table.woodland`. M uses the same geometry and party position.
The skyline beyond the playable shore is scenery. It suggests the generated
opening's landmarks and has no picking surface in this two-hex trial.

## The regional walk in phase 1C

`cd server && ./gradlew region` opens the [regional playtest](../evidence/m6/phase-1c.md).
`RegionTerrain` projects the generated Vale onto one north-up field. The field
includes the 37 hexes, both river banks, the reservoir, the ridge and the road
courses. Width is still 96 squares across a hex by default. The two named
destinations stand for areas to reach. Phase 1D places the entrances.

`Atlas.Chart` contains the old survey. Only the seven hexes nearest the start
have terrain on the survey. The old roads, river sketch and two known sites
extend beyond them. The phase 1C logs keep the generated field and survey
together in the prototype's version 3 `Started`. The client gets a surface with water
over undiscovered crossings and rocks over undiscovered passage cells.
The server sends observations as half-open runs of cell indices in
`View.explored`. The panorama and M use the same cell indices for pins as the
on-foot compass.

The [M overview](../evidence/m6/phase-1c.md#terrain-overview) looks down on
the existing 3D landscape from the south. `survey.gd` shares one scale and
centre between the camera, ink, fog and picking. Seen ground contributes its
height to picking. A pin in unknown country sits on the survey plane. Closing
M returns to the walking or panorama camera.

`survey_fog.gdshader` reads the region outline, the reported terrain and the
old road courses from one texture. A second texture carries the party's
observations from `landscape.gd`. Clouds obscure unknown country. The old
survey gives a rough impression of woods and hills. Today's water, paths and
small details require a sighting. Gold dashes follow the surveyed course,
blue dashes the river sketch and solid gold the road the party has seen.
The heavier preview line comes from the server.

On the [current map](../evidence/m6/survey-mist.mp4), broad banks and
finer wisps drift at different rates. Their coordinates are in hex widths
so they stay over the same country during a pan or zoom. Only the colour
of the fog changes with time. The survey and sight textures determine how
much of the landscape shows through. The party sees muted greens near
the edge of explored ground and full colour where it has a clear view.

In the [grey terrain trial](../evidence/m6/phase-1c.md#grey-terrain-comparison) (`--grey`),
**Show grey terrain** on M replaces the clouds with a desaturated view of
the same landscape. `survey_fog.gdshader` gives surveyed ground more
contrast and keeps observed ground in colour. It runs before the map lines
and pins are drawn. The terrain still hides today's water and unsurveyed
paths until the party sees them. **Show fog** restores the default view.

`Atlas.plan` handles both Shift and the map. A direction on foot follows the
road until the next unchosen major junction. A selected survey course can
continue through it. A preview prices the surveyed road as drawn. Seeing a
broken bridge interrupts the walk. Retracing uses `Trails.route` over known
ground, excluding any undiscovered part of a ford, bridge or hidden passage.
The party can reach the same hex again on the opposite bank. Nothing fires
just for crossing a hex boundary.

`landscape.gd` samples distant relief and trees from the same field. It builds
detailed 40-square patches around the party and retains them for the return
walk. The distant ridgelines beyond the region have no picking surface.
The scene reads `Table.woodland` throughout. Opening M, orbiting and looking
out from the crest leave discovery to the server.

## Environmental stories in phase 1D

The [entrance trial](../evidence/m6/phase-1d.md) runs in the same isolated
scene. The prototype's version 4 `Journey.Started` records `Atlas.stories`
with the terrain. The older two walks keep their original layout and
discovery rules. The campaign event schema is unchanged.

`RegionTerrain` puts the bell stones on the pilgrim branch, cart ruts on
the mine road and the survey plate on the approach to the fork. It reserves
the dam, abbey and mine fronts beside their roads before placing the clues
around them. The road junction remains open. A click on the building routes
to the ground in front of its centre. The wall behind that square is solid.
`story_landmarks.gd` uses the server's origin, orientation and dimensions
to place masonry and a picking volume. The picking volume has no role in
legal movement. The ford and the steps on the exposed shore use gaps in
the finished scenery, so they leave no clearing on the survey.

`ValeStories.validate` checks the generated region, the actual routes after
placement, the approaches and the independent sources for each story.
Every clue must be reachable with the hidden cut closed. The footprints can
suggest a passage. Inspecting the ivy exposes the entrance. Someone coming
from the other side can find the gap by walking up to it. `State.passage`
records the part seen in either direction independently of reading the clues.

`Walk.State.found` drives the initial labels. `Inspected` adds to `read`.
The first inspection costs six prototype units. Returning to an observation
only costs the walk. Matches between accounts require reading both sources
and work in either order. The chart still names two sites. The third gets a
marker when the party sees the sealed doorway within four squares. Only
inspecting the stonework changes its name on M and on foot.

Each site contributes its generated `Region.Sign`. The room and occupant stay
in the log. Godot receives a visual detail such as paw prints and the label
the party knows. Hold Alt to click a nearby label. The same server preview
supplies the hover description and inspection cost. `Walk.BundleTaken`
records one torch and one healing potion after an explicit choice beside
the opened bundle. The prototype displays the packed supplies until a
rebuild. Taking them leaves the underground cache untouched.

## The watch loop in phase 2

Run `cd server && ./gradlew sim --args='--region --record'` to record and replay both
endings without keys. [The trial](../evidence/m6/phase-2.md) includes the narration
check and the [harness results](../evidence/m6/phase-2-harness.md). The Godot entrance
trial still uses `./gradlew region`. The integrated journey uses `./gradlew expedition`.

`Walk` holds the rules shared by the trial's `Journey` and the server's `WatchLoop`.
The trial keeps its original log names. A region session records the survey and
the actual terrain, then accepted orders and their effects in the same log as each
delve. `WorldState.travel` keeps the expedition across sites. `ReplayRunner` uses
the recorded field, layouts, orders and dice. A preview or stale advance writes nothing.

`HexRevealed` records a new hex and each group of observations as they come into view.
Small discoveries appear in the walking view. A site sighting can be narrated
mid-watch. The [opening and first inspections](voice.md#the-commission-and-inspections)
use the written commission and the party’s own evidence. The bell stones and
crossroads currently share an inscription. The DM reads it at the first of
the two the party inspects. Both cards remain available.
`WatchLoop.Observation` keeps the activity with the facts of that
moment. `DmService.narrateJourney` adds the party identity and tells the prose
model whether this is travel, camp or a return above ground. There are no
tools, hidden premises or dialogue on this pass.
The engine writes the quiet watch and the recovery line at dawn.
[Road narration](voice.md#on-the-road) keeps one short description per fact,
using the original words when a description is missing or unusable.

On unsafe ground a 1 on 1d6 produces a sign. Grass and woods give wolf tracks,
the hills and mountains a bat roost, and the shore and river goblin prints. The
walk pauses. At the next watch the party avoids the meeting if back in the safe
hex or moving back towards the approach. `WatchLoop.turnedAway` compares net
directions on either side of the sign. A single sidestep around a rock has no
special effect. Otherwise the reaction is hostile on 2–5, wary on 6–8 and
friendly on 9–12. `ReactionRolled` records both dice before narration. Only a
hostile reaction opens a clearing.

`Travel.atEntrance` requires the party to stop at the approach. The sealed doorway
also needs identification. The mine's outside bundle adds one potion and one
torch when explicitly taken. Taking the main cache adds two of each immediately.
Only extraction with the cache completes the mine. Both shares are independent,
and a return visit preserves the items already taken. Ordinary alcove caches
and the optional hoard count as loot. `EndingReport` subtracts recovered supplies
when calculating what the party brought in.

`Travel.readNellsNote` checks the inspection of the oilcloth bundle in
`walk.read()`. The [white marks](room-interiors.md#white-marks-in-the-mine)
are visible on every trip. Reading the note lets the DM explain where they
lead even if the party leaves the outside share behind. The party can take
the underground cache without reading the note.

At watch 9 the falling water gives warning. At 11 the bell sounds once. The
expedition continues. The next abbey entrance starts at ALERT 2, or ALERT 1 if
the party brought out the prison ward. The other entrances start at ALERT 0.
Taking the reliquary produces three knocks. Only leaving with it fulfils the
contract. An empty-handed exit returns the party to the Vale. The last party
member's death ends the region immediately.

## Road fights in phase 3

Run `cd server && ./gradlew clearing` for the [cart road trial](../evidence/m6/phase-3.md).
Add `--args='--camp'` to make camp at the tracks. Both paths use the same
watch loop, combat engine and session writer as the [region harness](../evidence/m6/phase-3-harness.md).
The trial hands the surviving party back to the phase 1D survey.

`WatchLoop.spend` stops the walk and hands a hostile reaction to
`RoomGenerator.clearing`. Each approach has a repeatable board from the region
seed and the cell. `ClearingEntered` records the whole room, the creature from
the sign and `CampStage`. `ReplayRunner` supplies the recorded boards in order.
The only rolls after the reaction are the usual watch check when due and the
fight's own rolls. The edge uses no playable squares.

`Travel` keeps the expedition's position, partial watch, survey and completed
sites during the fight. Victory emits `ClearingLeft`. A road fight leaves damage
and resource use in force. If the meeting falls on an optional site's exit
watch, `GameEngine.crossExit` collects the site's report before the board
changes. The fight belongs to the road and costs no additional watch.

In camp, `FIRST_WATCH` resumes the second watch,
which can itself bring a second fight. `SECOND_WATCH` finishes the night.
Only one `Camped` event grants recovery after the last victory. Defeat emits
`RegionEnded.LOST` with no recovery. A clearing never starts or ends a delve.

The [last blow](voice.md#retreats-and-clearing-victories) stays on the
clearing board through the short verdict. The server sends the next watch
or the return to the road in the usual order. No exploration turn opens
between the fight and that return.

## The integrated journey in phase 4

In a normal launch (`cd server && ./gradlew run`), choose a hero to start on
foot in the Vale. For the same client with a local server and no model keys,
run `cd server && ./gradlew expedition`. The [recorded journey](../evidence/m6/phase-4.md)
starts on seed 1. The earlier `--site authored`, `--site generated` and
`--generate <seed>` options to `run` still take the party straight into a dungeon.

`WsHandler` sends `regionTitle` until the player chooses a hero. On `begin`,
`Expedition` generates a region and `WatchLoop.start` provisions the party once
at 96 squares per hex. `WatchLoop.picture` sends the public landscape when
the party sets out or a client connects. Subsequent updates carry the view,
members, supplies, elapsed watches, deadline and available actions. The
server answers route previews without changing the log. Movement, inspections,
camp and entry all carry the acting party member's id.

The [movement pass](voice.md#on-the-road) separates a walk from the time it
takes to describe it. `WatchLoop` records the stop for a sign and collects
the observations of that order. `WsHandler` sends the new view before the
prose call. The next order can turn the party back while that call is still
running. The newest watch or discovery gets the next spoken sentence.
Open the book or press L to read earlier observations in the same journal
on foot or in a dungeon.

Choose Survey or press M to plan on the landscape. Click a road for a preview,
then follow it or close the map. On foot, click to walk or inspect, hold Alt
for labels and press Space to stop. Camp while stationary. A sign pauses
the walk and leaves the party free to turn back. At a discovered entrance
the server offers entry. The room layout is the one that supplied the
entrance signs. With a DM, `SiteDresser` gets that layout and the Vale premise.

`WatchLoop.reveal` tells `Expedition` when the abbey, mine or sealed
doorway first comes into view. Each sighting starts one background pass
for that site's five rooms. A label on the starting survey or a route
preview cannot start it. The worker sees only the surveyed rooms and
premise. The sealed doorway still needs inspection to identify it.

`GameEngine.requireEntrance` validates the approach and actor before
waiting for any unfinished work. Only entry records the choice and
dressing, applies the current deadline and ward, and sends the board.
Revisits reuse the same descriptions. A failed pass surfaces at the door
and a second entry request can retry it. Returning to the title discards
the preparations. Replay reads the recorded words. See the
[crossing measurements](latency.md#dungeon-crossings).

`travel_hud.gd` uses the [shared controls](../evidence/m6/phase-4.md#shared-travel-controls)
in the expedition. The standalone walks keep their seed and size controls.
The party ring and quiet bar read the members and supply counts from
`Table.woodland`. The counts are read-only on the road. Each segment of
WATCH fills as the party spends a watch. The number keeps counting after
the bell. A sign holds the space below WATCH until the server clears it.
Clues appear below the party. The current subtitle sits above the route
preview and travel bar. Hover previews start with the first mouse movement
after a crossing.

`Table.woodland` holds the survey while `Table.scene` presents the active board.
`Table.world_changed` switches the two [viewports](camera.md#the-vale).
Leaving a site by click or through `use_exit` returns the party to its approach
unless the exit triggers a fight or fulfils the contract. At the end of combat
the server checks the destination again, including any remaining camp watch.
The last blow plays before the next board or the return to the road.

Only `regionOver` opens the expedition ledger. `Expedition.report` reads the
completed sites, loot and whole watches from the fold. New Expedition returns
to hero selection. The next `begin` starts a fresh survey and log.

## Two views of one journey

The appeal of *Baldur's Gate 3* in this discussion was the freedom to notice something
in the distance, walk over to it and approach it from another direction. A traditional
hex crawl gives that walk uncertainty and a cost. Emberdelve's DM gives the player a
way to try something the scenery designer never anticipated.

| Planning the journey | Following a lead |
|---|---|
| ![Stock KayKit map with a Knight east of the tent](../evidence/m6/hex/stock-region.jpg) | ![Knight beside tracks at a woodland camp](../evidence/m6/hex/glade.jpg) |
| Read the region, locate the party, compare crossings and choose a destination. | Walk off the road, inspect the cart, follow the tracks or ask the DM who slept here. |

In the initial study Hampton preferred the simple KayKit Medieval Hexagon pieces
for the distant map. Their board-game appearance fits route planning. The study uses
one gold-rimmed Knight to represent the party. At ground level the character stands
among full-sized trees and props. The camp is one small place inside a hex. The view of the
[miniature up close](../evidence/m6/hex/stock-near.jpg) shows why zoom alone cannot
provide that experience.

[Compare the three kits at matched camera distances](../evidence/m6/hex/prototype.html)
in a browser. The arrows switch styles. Hide the markers to judge the silhouettes.
The [hex study](../evidence/m6/hex-study.md) records the source pieces and visibility
measurements. Those measurements cover a single occupied forest tile.

In the [2026-12-22 playtest](../playtest-findings.md#m6-woodland), Hampton liked
seeing the actual landscape from above with M. The woodland study shows one hex
from above. After trying the flat regional survey on 2026-12-23, he preferred
the generated landscape with the survey lines retained. Phase 1C now tests
that view across all 37 hexes. On 2026-12-24 Hampton kept that landscape
and its survey lines for the main client (§13). KayKit scenery appears on foot.

### The first view of the Vale

Follow the wooded road to the crest before opening the map. On one seed
the first thing the player might see is the abbey bell tower across a
narrow inlet. On another, a pale strip of old road runs down the exposed
bank and disappears into the lake. The dam is just visible through the
mist. At the crossroads, ask what caught the player's eye and which way
they want to go. Walk that way and check the view against the shore.

**Camera framing to test.** The [woodland camera](../../godot/dev/woodland/woodland.gd)
starts at a 42° pitch. At its existing 25° lower limit, much more of the
landscape can fit above the party. With the camera 16 units from a point
0.7 above the ground and a 38° vertical field of view, the top centre ray
meets level ground about 15 squares ahead of the party at 42° and 56 at
25°. These are geometric estimates using
`(0.7 + 16 sin(pitch)) / tan(pitch − 19°) − 16 cos(pitch)`.
Terrain, trees and mist affect the actual view. The server still decides
which details the party can see.

**Try the same crest twice.** Walk straight through the opening in the
trees once. The view should widen enough to see the water while keeping
the downhill road in sight. On the second walk, turn towards the trees
or zoom in halfway through the pullback. Release the controls and keep
walking. Check that the camera stays where the player put it.

At the crest, try *Take in the view* to frame the whole valley. The
usual hover and Alt cues can make the interaction easy to find. Compare
the panorama with the M overview. The tower on the far shore should be
recognisable in both if the party knows it. The path behind it can still
be a mystery. Try the same interaction later at a ridge or watchtower
where the elevation opens a different view.

**Marking a distant place.** From the overlook, hover over the familiar
abbey tower, then mark an unnamed gravel spit across the water where
smoke is rising through the pines. Walk downhill until the trees hide
the far bank. The bearing still points towards the spit. Following it
straight ahead leads to deep water.

Try the walk on two layouts that look identical from the overlook.
One has a ford hidden around the bend. The other has none. The waypoint,
its label and the route preview should agree until the party learns
something different on foot. Finding the ford can change the route
without moving the waypoint.

### A compass on foot

The red needle follows magnetic north, represented by the top of the
regional map. The turquoise line points from the party towards the
waypoint. Its diamond tip matches the mark on M. The two ends have
different shapes and lengths so they are distinguishable even when
the destination is due north. Turning the camera rotates both directions
together. A detour changes the bearing as the party walks around the
obstacle. The compass gives no distance, destination name or route.

After [comparing the two settings](../evidence/m6/woodland.md#comparing-the-compass),
Hampton chose the persistent upper-right compass. The woodland study keeps
the centred, fading version available with C for comparison. In the expedition,
C switches between persistent and fading in the same corner, clear of WATCH.

In the study, `Journey.View.waypointNearby` means the party can see the
marked square and it is within six steps, counting a diagonal as one.
`waypoint.gd` draws the turquoise diamond there even if the compass has
faded. On each completed step, the server checks the party's sight and
`Trails.atWaypoint`. Two squares count as arrival even while walking past.
The first step of a two-square approach must be walkable on known ground.
The last can touch solid scenery. Both respect the usual height and
diagonal restrictions. A stream, cliff or unknown ford can keep a nearby
pin active. Marking a tower support never makes the support walkable.

`Journey` records the clear with `WaypointSet`. The response carries the
original spot in `reachedWaypoint` for a one-second pulse. Manual clearing
skips the pulse. Neither changes the route or its cost.

### Finding things to investigate

The woodland study uses a floating diamond for each discovery. The next
on-foot playtest will try a brief cue, a highlight under the pointer and
labels while Alt (Option on Mac) is held. Known landmarks stay on the
M overview. In the study's terms, `Journey.State.found` means the party
has noticed something, while `Journey.State.read` records inspection.
The player should be able to find a clue again between those two moments.

Try walking past the expedition's camp. Once the cue fades, hold Alt
to find the *Oilcloth bundle* and *Pinned note* again. Neither label
should give away what's inside the bundle or whose name is missing.
Release Alt and hover over the note to pick it out on its own. At the
river, try the same controls before and after discovering the ford.
The first hint of stepping stones must come from exploring.

### What the map can tell you

**Chosen direction, 2026-12-22.** The starting map is most detailed near home.
An established road might continue across three hexes while the forest a short
walk to either side is blank. The two known sites give the player destinations.
Walking the country fills in the details between them.

**Historically accurate maps.** In *The Borrowed Light*, a survey made before
the flood could show the road crossing the bridge. At the river, the party sees
the missing span. Now the road on the old map helps explain why someone moved
the lamp. A player who finds the survey after crossing the ford gets the same
clue in reverse. Their map still remembers the crossing they used.

Another old map might show a mill in what is now woodland. A dry channel and a
line of cut stones give the player a way to recognise the mill site. The bend
in the river is still a useful landmark even if the building is gone.

**Later sources.** A survey found in a ruined tower could trace the old road
along the north bank. A shepherd might add a much smaller piece of information,
“Look for the split oak downstream of the mill.” The player now has a reason to
follow that bank. The mist can still cover the ground around the oak, and
the party can still find the ford without meeting the shepherd.

**Mapping the shepherd's passage.** From the pasture, the party sees
the path turn behind a boulder. Open M there. The path ends at the bend.
A note in the shepherd's hut might mention a way to the tollhouse.
That tells the player where to look. It leaves the intervening ground
unexplored. This is the first version to try.

Later, let that note suggest a faint dashed line towards the tollhouse.
Compare two seeds with the same note and visible bend. One path turns
north inside the ridge, the other south. The dashed line should look the
same on both until the party learns more. As the party explores from
either end, the solid line follows the turns they discover. If they turn
back halfway, the gap between the known stretches stays dashed.

The [woodland prototype](../evidence/m6/woodland.md) gives `Trails.route` the
party's explored squares. Adding a surveyed road directly to that set would
let the preview test the bridge against its current condition from miles away.
Compare two layouts with the same survey, one with the bridge intact and one
with it broken. Before the party learns the difference, the previews should
agree, including any cost or warning they show.

### Reading the history of a road

Imagine a road wide enough for two wagons running along the valley floor.
It enters the region at one end and continues over a pass at the other.
The road forks by a ruined weigh house. The narrower branch takes a long,
gentle climb around a hill even though a footpath runs straight up it.
Deep wheel ruts on the downhill side suggest heavy loads coming down.
Someone following that branch could guess there was a quarry above the
trees before they saw the first cut face.

The road's width, grade and wear all follow from what it carried. An old
survey might still name the quarry. A player without the survey can read
the ground. A useful playtest question is what the player thinks lies at
the end of the branch before any marker or narration names it.

### Following a road

**Try the two-hex walk first.** Point at the road a few steps ahead.
The golden trail ends under the pointer. Hold Shift without moving the
pointer. The trail now follows the road around the bend as far as the
party knows to go, stopping at an undecided major fork. Release Shift
and the short preview returns. Shift-click to follow the longer route.
Once the party sets off, release Shift and let them keep walking.

When the regional overview is ready, try planning the same journey on M.
Preview the course and start it explicitly. Compare the two walks at the
same fork. A waypoint alone should leave the party free to choose there.

Mark the watchtower on the far side of the valley and follow the charted road.
The camera stays with the party. A blue lantern comes into view between the
trees. The party keeps walking. The player can let the light pass or click
beside it and leave the road in mid-stride. Only the ground covered counts.

**Try the same fork twice.** Mark the abbey and follow the valley road.
At the tollhouse, one road climbs the ridge and the other follows the
shore. With only the abbey marked, the party waits at the fork. Choose
the ridge road. On a second walk, pick that road in advance. The party
should pass the tollhouse without breaking stride.

On the climb, a narrow trail leads down to an abandoned boat. Let the
discovery cue fade on one walk. On the other, turn aside when the boat
comes into view. Compare where the party turns and how much ground it
actually covers. A concealed passage behind the tollhouse should have
no effect on either walk until the party finds it.

In the woodland study, a click sends a destination to the server. In the region
prototype the player can also choose to follow a road. That choice matters at
the washed-out bridge. A survey shows where the road went, while the party
learns whether the crossing still stands by walking there. Once the party has
found and used a way across, it can retrace that route automatically.

### Crossing a boundary

**Chosen direction.** Every traversable hex is a freely explorable area. Follow a road
out of one area and arrive on the same road, facing the same way, in the next. A player
who leaves the road can cross elsewhere along a passable boundary. A dungeon entrance
should be somewhere the player can find again after coming back out, hurt and short
on supplies.

**The upstream detour.** A ruined watchtower stands across the river, close
enough to see from the broken bridge. Mark it on M. Follow the near bank
upstream until stepping stones come into view. Cross there and follow
the far bank downstream. The tower comes back into view from behind.
The compass should keep pointing to it even as the river takes the party
away from it.

For this example the bridge and tower are in one hex, the ford in its
neighbour. `RegionRules` must distinguish the two banks. The shortest
walk to the tower crosses the shared edge twice. Each crossing counts
as one hex step in the detour check. The party pays only for the ground
covered at its terrain cost. Remove the ford from this example and the
tower becomes unreachable unless another crossing exists.

**What to watch in play.** The bend of the river, the ford and the tower
should orient the player. Try to spot the shared edge from a camera jump,
a line in the mist, a gap in the route dots or a break in the party's
stride. Keep the choice of how to load neighbouring areas open.

### Scale and pacing

One regional hex spans **six miles across opposite sides**. Its centre is three miles
from the middle of a side. Neighbouring centres are six miles apart. The third ring
is eighteen miles away along a straight row. The playable landscape compresses that
distance. The regional distance stays fixed when we compare playable widths.

| Width across the playable area | Straight, uninterrupted run |
|---|---:|
| 64 squares | 28 seconds |
| **96 squares, starting size** | **43 seconds** |
| 128 squares | 57 seconds |

These are estimates from width divided by the current Fighter's
[2.25 squares per second](characters.md) on a long, straight move. They measure
animation time. They say nothing about watches spent. The suggested playtest targets
were 45–90 seconds along an uneventful road, 3–5 minutes for a detour and 10–20 minutes
to explore an unusually rich area, excluding a delve. Quiet stretches matter too.

One proposed comparison uses the same road, river, camp and dungeon entrance at all
three widths, with a second connected hex beyond the crossing. Can the player spot
a reason to leave the road, find a way back and recognise where they are after a delve?
Holding the landmarks fixed makes the effect of distance easier to judge.

## How a story shapes the landscape

**One regional history, several local stories.** In M6 the authored lore fixes
what happened across the region. The landscape can show the same history in
different ways. Suppose a quarry supplied stone for a bridge. One seed might
take the player past a split block beside the cart track first. Another might
show the mason's mark on a surviving pier long before the party finds the
quarry. An unrelated story about a shepherd searching for a lost dog could
unfold along the same bank.

**Chosen direction.** Geography and stories take turns shaping the region. Consider
how [The Borrowed Light](../evidence/m6/hex/story-prototype.html) could fit the five
stages in §11. Open the study in a browser, visit the four places in any order and
switch histories with the arrows. The table below gives away both histories.

| Stage | Example |
|---|---|
| Broad geography | A river cuts through a wooded valley. |
| Roads, landmarks and sites | A road crosses the river on its way to one of the three sites. |
| Choose a compatible archetype | A crossing and a fork in the road give someone a reason to move a guide lamp. |
| Shape the immediate surroundings | In one history a flood took the bridge. The keeper marked a ford with blue wool. In another the bridge is sound. Robbers moved the lamp to draw travellers past a trip cord. |
| Validate the finished landscape | A ford must actually cross the river. A broken bridge must block passage. Test the resulting paths across area boundaries and all the way to each site. |

The start and three rings make 37 hexes. The safe start has no services. The required
site and one optional site are known at the outset. A third site is discovered on the
road. Mountains and deep water block movement. Rivers require crossings. Even the
undiscovered site must be reachable. Visiting the known optional site first must add
at least one hex step to the shortest legal journey to the required site, before
terrain costs. A new ford could accidentally erase that detour.

### The Drowned Vale

The first region has an old shoreline, a lower shoreline today and a road
older than either. A traveller following a survey made before the dam might
find a row of milestones in the mud. The last few run straight into the lake.
The same road reappears beside the abbey on the opposite bank.

**Two journeys straight to the abbey.** On one seed, a hillside road
follows the long curve of the shore. The tops of old milestones trace a
shorter causeway across the exposed flats. On another, the party follows
a single valley road until it reaches a bend in the river. A trail climbs
to a lookout above the trees. Crossing the river leads past the remains of
the expedition's boats. The paths meet again at the abbey orchard.

Try each journey without visiting the mine. Before the player commits,
ask what draws them one way or the other. Then walk the other branch on
the same seed. A seed dump can establish that both ways reach the abbey.
The walk tells us whether the player saw a reason to choose between them.

**Spotting a way across.** Try the causeway on different seeds. One
starting map shows the stone road as it stood before the flood. Elsewhere
the hillside road forks at a tollhouse, and one branch descends to the
flats. On a third walk the only hint is a gap in the roadside wall. Look
through it and the milestones line up with a matching gap on the far bank.
The player can follow that line and see how far the stones go.

There might also be a shepherd's cut through the ridge behind the
tollhouse. The high road and causeway still give a choice to a party
that never finds the cut. Compare the walk with and without it. Before
discovery, clicking the far side of the ridge should give the same route
and cost in both versions.

**Finding the other end first.** On the road side of the ridge, muddy
boot prints lead to a curtain of ivy. Inspecting the ivy reveals the
shepherd's passage. On the pasture side, a narrow gap comes into view
as the party rounds a boulder. A player following an old stone wall
could walk into the gap and come out through the ivy above the road.

Try both directions on the same seed. On the second walk, leave the
footprints unexamined. The party can now use the passage to get back
to the pasture. Inspecting the prints later might reveal a triangular
gap in the heel of one boot, a detail the party could recognise in
tracks at the expedition camp.

**A possible trace of the rendezvous.** Nell's message in the opening
brief gives the party a reason to follow the cart track to the Abandoned
Mine. At the entrance, a torn page from the expedition's ledger is pinned
to a timber. Three people have signed beneath a note in a different hand
from Nell's.

> Nell, leave your mark below ours if you get back. We're trying the dam
> again at first light.

The paper is blank below the third name. Someone has tucked a stub of
charcoal under the nail. A party that found the salvage ledger first
already knows why the crew went to the dam.

**A possible find at the camp.** Rain drips through a split in the
canvas. A small bundle wrapped in oilcloth hangs from the ridge pole.
The straw in the packing crate below it is soaked. Nell has pencilled
a message on the inside of the lid.

> Left enough up here to get you home. Moved the rest below to keep it
> dry. Follow the white marks.

The first white stripe is visible on a timber just inside the mine.
The party can take the bundle, look at the way in and decide whether
to follow the marks. In a later variation, a flooded store might have
forced the crew to move the chest uphill. A trail of wet sacking and
fresh scuffs on the steps could tell that story instead.

**Reading the entrance.** Suppose the generated mine holds a pair of
wolves. Paw prints cross the party's path at the first white stripe.
That gives the player a reason to stop even if they never investigate.
The server can check the sign against the occupants in
`SiteGenerator.GeneratedSite.rooms`. [Theme.fill](../../server/src/main/java/dm/generate/Theme.java)
chooses beasts room by room, so another mine might have a bat roost
and no wolves.

**Two ways to investigate.** Click the prints and choose *Examine tracks*
or tell the DM “I study the tracks to see how many went in.” A clear
trail might answer the question outright. Where the tracks overlap, a
successful check might distinguish two sets. Failure leaves the player
with the direction of travel and an uncertain count.

After inspecting the prints, the player can ask “Which way were they
going again?” The DM can answer from the same observation. A more
specific question such as “Do the paw prints cross the crew's boot
prints, or is it the other way round?” can lead to a different detail if
the site contains that evidence. Show the time a closer look would take
before the player commits to it.

Survival is a candidate for reading tracks. The current
[`Skill` enum](../../server/src/main/java/dm/model/Skill.java) has no
Survival entry.

**Possible ways to find the Ancient Prison.** At the dam, a mason's sketch
marks a flight of steps that disappeared under the reservoir. From the ridge
above the lake, the party can see the first few steps emerging from the mud.
Either lead gives the player a reason to walk down to the shore. The steps
climb to a door cut into the cliff. The party could find it before ever
hearing about the miners' breach.

**Possible evidence of the prison.** The mine survey ends at a wall of fitted
stone. A later sketch shows a narrow cut through the wall where the ore vein
continues. Beside the cut is a stone door. The sockets for its heavy bar
are on the miners' side. Whoever fitted it could lock the door from outside.

**Possible evidence of the voices.** Two entries in the shift book are in
the same hand.

> Second bell. Heard Pell calling from below the new cut. Sent for picks.
>
> Third bell. Pell came up from the wash house. We stood together for an
> hour listening to him beg us to dig.

The book can be found before or after the sketch. An old rescue notice at
the lift could offer another lead. It asks crews to count everyone above
ground before answering a call from below.

**Possible evidence for the dam's purpose.** A brass line crosses the water
gauge at the dam. The instructions beside it tell the keeper to ring the abbey
bell whenever the water falls **below** the line. The lake is a hand's breadth
below it now.

An old section drawing in the mine office labels that same elevation as the
roof of the highest gallery. A player who finds the drawing first might read
the gauge very differently. Another trail could lead to the old pumps. Someone
removed the drive wheels and mortared the drainage channels shut.

**Possible evidence of the rescue.** A salvage ledger at the abbey lists
the weight of silver recovered each day. Halfway down the last page the
handwriting changes.

> Leave the silver. Take both ropes to the dam. We heard Nell again.
> She says another foot will give them room to crawl out.

At the sluices a wet blanket covers a stretcher made from the lid of a
salvage crate. Each turn of the wheel is chalked on the wall beside the
names of the missing crew. A party arriving here first might understand
the rescuers' intentions long before finding the miners' shift book.

**A possible journey straight to the abbey.** Since the flood, the order
has carried an empty bier in its annual procession. This year the water is
low enough to recover the relic. At the abbey the first crew has already
packed the reliquary for the journey home. Scrawled across the wrapping in
charcoal are the words *Leave it. I can hear Nell.*

The party can finish the job. The order pays the agreed fee and this year
the bier carries the relic. That payment could be part of the closing
narration (§6 excludes an economy). Someone who went straight to the abbey
can understand why the crew would drop everything for a friend. Someone
who read the miners' shift book has reason to fear what they heard.

**How the same ending could change later.** The procession can close both
journeys. If the party saw the message on the wrapping, the last image
might be a line of charcoal on the linen. If they also read the abbey's
account of the miners, the epilogue could put the two lines side by side.

> In the abbey's careful hand, “We could still hear forty-three men calling
> from below.”
>
> On the linen, in charcoal, “Leave it. I can hear Nell.”

Keep the second line on its own if the party carried the records out unread.
The player gets to decide what the echo means. The woodland study already
distinguishes spotting a landmark (`Journey.State.found`) from inspecting
it (`Journey.State.read`). In the Vale, a single place can hold several
clues, so the relevant question is which words the party actually saw.

These are examples for the [M6 premise](../specs/2026-12-16-m6-overworld-design.md#13-a-playable-region-before-the-watch-loop-2026-12-22).
The present shoreline is enough to test the walk. Whether the water changes
during a session is a separate question.

### A wetter Vale

**[Phase 5A, chosen 2026-12-24](../specs/2026-12-16-m6-overworld-design.md#15-a-wetter-vale-2026-12-24).**
Could a player at the [overlook](../evidence/m6/vale-overlook.png) tell where the lake used
to reach? Keep the wooded ridge green enough to frame the view. Try slate
water, overcast light and low mist in the hollows. Let the mine lantern and
abbey candles keep their warmth.

The flood lasted decades. The drawdown is recent. Use the two water levels
in `Geography`, the slope and shelter of each bank to suggest that difference.
Try reed beds in sheltered shallows along the old margin and pockets of
waterlogged woodland at the river bends. Leave newly exposed ground mostly
bare, with slick silt, stranded timber and the tops of old paving stones.
A pale stain across a pier and a dead trunk at the same elevation could
connect the two sides of a road that now ends in water.

**Pieces to try together.** The public ruins kit has dead trees, carts,
bridge sections and broken arches. The optional KayKit Forest Nature and
RPG Tools packs include cliff sections, bare trees, rope, tools and journals.
Check their size beside the party and keep a public equivalent for each
optional piece. The [crypt kit](environment-art.md#sockets) shows how to
give interchangeable parts a common size and attachment point.

| Pieces | One use in the Vale | Another use |
|---|---|---|
| Blended mud, gravel and worn stone, plus bank edges | An old road emerging from silt | A quarry track or river ford |
| Reeds, rushes, bare roots and broken stumps | A drowned orchard | A millpond or flooded wood |
| Post, beam, brace, pulley and chain | A mine hoist | A sluice gate or dock crane |
| Wall span, pier, cap and steps | The dam face | A bridge abutment or abbey landing |
| Canvas, poles, rope, crate and removable lid | Nell's supply cache | The stretcher described at the dam |
| Mud prints, ruts, chalk marks and scraps of paper | Signs on the mine approach | Evidence at a camp or crossing |

An expedition camp could tell different stories with the same pieces.
A crew that left in a hurry might leave the tent open and a pot overturned.
At a flooded camp the canvas might have collapsed, with driftwood caught
between the poles. Choose the arrangement from the history of the place.

In the [mine trial](../evidence/m6/phase-1d.md#before-investigating-the-mine),
seed 6 has paw prints and seed 5 has gnawed wood. Both can share the same
wet ground. Only the sign supported by the generated occupants belongs
there. Keep story evidence separate from random dressing. Compare what a
player notices before using Alt, what inspection adds and what remains
hidden on M.

### Inhabitants of the Vale

The [phase 5B roster decision](../specs/2026-12-16-m6-overworld-design.md#14-inhabitants-of-the-drowned-vale-2026-12-22)
leaves individual creatures open. Consider what the player could learn on
the walk from the exposed shore to the old workings.

| Candidate | What the player might notice | What to try first |
|---|---|---|
| Drowned miner, a zombie variant | A lamp bracket on its helmet matches those in the mine office. | Reuse the zombie's rig and rules. Check the silhouette against the muddy bank. |
| Giant crab, an SRD creature | A shell moves among the cobbles of the newly exposed road. | Test whether players can spot the danger and choose a path around it. |
| The Echoed, a Vale original | A figure on the far bank keeps calling, “Another foot. We can crawl out.” | Find out whether players recognise the words from the salvage ledger without being told whose voice it is. |

Other possibilities include ravens, a will-o'-wisp near the ford, shrieker
fungus in the workings and the Bellkeeper at the dam. The gray ooze and
ghoul already have figures and rules for debug play. Consider whether one
of those fills a gap before commissioning another model. Use the
[creature pipeline](../../art/ASSET_PIPELINE.md) for new figures and compare
them in the landscape where the player will meet them.

## Writing a library entry

**Chosen direction.** Begin with individual authored narrative archetypes. Each
defines relationships that can survive a change of cast, location and motive. Here
is a possible entry for *The Relocated Landmark*, the idea behind both lamp stories.
The field names and file format remain open.

| Authoring question | Example answer |
|---|---|
| What must be true? | A traveller expects a marker in one place. Someone has moved it to point elsewhere. |
| What roles need filling? | The mover, marker, original position, new position, usual route and suggested destination. |
| What can vary? | A keeper protects travellers, robbers deceive them, or villagers conceal their home. A cairn or a painted trail marker could serve the same purpose as the lamp. |
| What evidence belongs together? | A chip in the lamp matches glass on the road. A knot at the ford matches wool on the empty hook. |
| What can the player infer? | The marker was moved deliberately. Evidence along both routes helps the player judge why. |
| What could change? | Finding the ford might save a detour. Restoring a marker would require a supported action and a recorded change. |

For a large library, useful ways to find an entry include biome, terrain requirements,
available assets, scale, tone, danger, number of locations and ties to a site or
another story. Tracking recent use could help avoid repeating the same mystery.

### Who decides what happened?

When a model fills a local archetype, the server supplies choices consistent with
the authored regional history. The model proposes the local events, people,
motives and connections within the archetype. The server checks that the result
fits the world and records the accepted version before play. A new telling on replay
could contradict a clue already found. The session log preserves the original.

Today's [site dress pass](../../server/src/main/java/dm/generate/SiteDresser.java)
draws the site's original purpose from its own seed. When a region supplies that
purpose, the dress pass will need to respect it. A cart track leading to a mine
should still lead to a mine when the party enters. Environmental stories would
go further by letting validated choices influence local placement. A sentence about
a ford cannot create a crossing. Free text stays in the prompt. The server owns legal
movement, rolls and consequences under [ADR-0001](../adr/0001-server-is-authoritative.md),
[ADR-0002](../adr/0002-state-is-a-fold-over-an-event-log.md) and
[ADR-0004](../adr/0004-narration-is-a-text-channel-not-a-tool.md).

### Three ways to read a story

The [campaign quest graph](../ai-dm-system-design.md#the-quest-graph) describes what
the party can do. An environmental story can exist even when nobody offers a quest.
The following distinctions helped us reason about what the DM needs to know.

| Perspective | The quarry example |
|---|---|
| History | Miners opened a tomb. The workers fled. The foreman tried to seal the entrance. |
| Evidence | A broken pickaxe at camp fits a fragment wedged in the entrance. The party can find either half first. |
| Consequences | The party might enter the tomb, seek the miners or finish sealing the opening. Each would need support in the game. |

The player can piece together a history and walk away. A forgotten shrine, a child's
hideaway or an old picnic spot can be worth finding without combat, loot or a new task.

### What a failed roll can cost

**Chosen direction.** Show obvious connections once the party has both observations,
in either order. Let inspection uncover more evidence. Use active checks for uncertain
interpretations. Leave room for the player to work out the larger story. The DM can
point out matching glass without announcing who moved the lamp or why.

For example, a successful Survival check might lead directly to a cave. On failure
the party could still find a map at camp, follow a returning patrol or walk up to
the cave from the other side. Those alternatives have to exist in the generated area.
An essential discovery must remain reachable even if every relevant roll fails.
Two clues behind the same failed check still leave a single point of failure.

Road signs appear when the engine rolls them. Passive perception remains deferred
under M6 §8 Q12. The clickable study exercises four locations in two histories.
All 48 visit orders were checked for interaction behaviour. Whether people draw the
intended conclusions is a separate playtest question.

## Ideas to return to

### Generating a region's past

Eventually the geography could suggest who settled here and why. A navigable
river and exposed stone might support a quarry and a landing. A change in the
river's course could strand the landing. That sequence explains why an older
map puts a quay in today's meadow and why heavy cart tracks lead away from the
present river. A player can work backwards from those traces.

One way to try this later is to generate a short sequence of events between
the broad geography and the placement of roads and sites. Keep the accepted
history in the session log. Draw older surveys from what existed at the time,
place surviving evidence where it fits today and check the final routes.
The M6 prototype uses the authored history for that purpose.

### Combining local stories

**Later possibilities.** A collection could include handcrafted adventures, reusable
archetypes and smaller pieces that combine through shared places, people or events.
Eventually the model might propose whole structures subject to the same validation.

One larger story could connect *The Abandoned Expedition*, *The Forbidden Excavation*
and *The Failed Containment*. The camp in one hex belongs to the miners who opened
the quarry in another. The undead on the road are the consequence of the breach.
A player who meets them first might recognise the connection much later. Shared
facts give all three stories the same answer about who opened the tomb.

Other candidates from the discussion included a displaced predator, an interrupted
ritual, a missing caravan, a hidden garden and a forgotten shrine. Some stories are
old traces, some are still unfolding, and some could arise from encounters during
play. The [campaign layer and fronts](../ai-dm-system-design.md#fronts-and-clocks)
could eventually react to what the party did or left alone. M6 still has authored
regional lore, a required objective and a deadline.

## What spends a watch?

**Chosen direction, D.** Doubling back to the lamp costs time according to the distance
and terrain. A thorough search there takes additional time. Reading the description,
considering the evidence and rotating the camera are free. Filling `WATCH` makes the
required site harder. Camping takes a night's watches and is safe at the start.

| Option | What advances time | Trade-off |
|---|---|---|
| A · Crossings | Entering another hex | Long searches within one area are free. Stepping back over an edge can be expensive. |
| B · Distance | Ground covered, adjusted for terrain | Detours count naturally. A lengthy search while standing still costs nothing. |
| C · Activities | Explicit actions such as travel, investigation and rest | Costs can be shown up front. Free wandering needs a definition of travel. |
| D · Hybrid | Distance and terrain, plus substantial activities | Both detours and searches matter. Avoid charging twice for the same journey. |

**First tuning, 2026-12-24.** `Travel.watchCost` is twice the hex width in squares,
192 units at the usual 96. `Woodland.cost` charges 2 for road or bridge, 4 for
a ford or brush and 3 elsewhere. The first inspection costs 6 except at the
crest. Re-reading and taking the opened bundle are free. A hex boundary has
no charge. Stopping, camping or entering a site preserves partial progress.

Leaving the mine or prison takes one watch with or without the objective.
Only LIGHT and ALERT run inside a site. Camping takes two watches with one
encounter check for the night. A sign from that check appears in the first
watch and resolves in the second. `Camped` restores living members' hit points,
feature uses and spell slots. It leaves LIGHT, loot and carried supplies alone.
