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
The wilderness views and story below are studies, with on-foot play still under review.

**Exploration time.** The party spends time covering ground and undertaking substantial
activities. The [comparison](#what-spends-a-watch) explains why we chose both.

## Two views of one journey

The appeal of *Baldur's Gate 3* in this discussion was the freedom to notice something
in the distance, walk over to it and approach it from another direction. A traditional
hex crawl gives that walk uncertainty and a cost. Emberdelve's DM gives the player a
way to try something the scenery designer never anticipated.

| Planning the journey | Following a lead |
|---|---|
| ![Stock KayKit map with a Knight east of the tent](../evidence/m6/hex/stock-region.jpg) | ![Knight beside tracks at a woodland camp](../evidence/m6/hex/glade.jpg) |
| Read the region, locate the party, compare crossings and choose a destination. | Walk off the road, inspect the cart, follow the tracks or ask the DM who slept here. |

Hampton preferred the simple KayKit Medieval Hexagon pieces for the distant map. Their
board-game appearance fits route planning. The study uses one gold-rimmed Knight to
represent the party. At ground level the character stands among full-sized trees and
props. The camp is one small place inside a hex. The view of the
[miniature up close](../evidence/m6/hex/stock-near.jpg) shows why zoom alone cannot
provide that experience.

[Compare the three kits at matched camera distances](../evidence/m6/hex/prototype.html)
in a browser. The arrows switch styles. Hide the markers to judge the silhouettes.
The [hex study](../evidence/m6/hex-study.md) records the source pieces and visibility
measurements. Those measurements cover a single occupied forest tile.

### Crossing a boundary

**Chosen direction.** Every traversable hex is a freely explorable area. Follow a road
out of one area and arrive on the same road, facing the same way, in the next. A player
who leaves the road can cross elsewhere along a passable boundary. A dungeon entrance
should be somewhere the player can find again after coming back out, hurt and short
on supplies.

We considered keeping the party on the regional board, zooming in to click discoveries,
and opening isolated scenes only at selected landmarks. Connected areas preserve the
possibility of stumbling upon something from the wrong direction. A transition between
areas is acceptable for now. Matching roads, rivers and elevations at shared edges
keeps seamless travel possible later. The choice of how to load those areas is open.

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

The server supplies the available choices. The model proposes the particular history,
people, motives and connections within the archetype. The server checks that the result
fits the world and records the accepted version before play. A new telling on replay
could contradict a clue already found. The session log preserves the original.

Today's [site dress pass](../../server/src/main/java/dm/generate/SiteDresser.java)
writes words for a site whose contents are already fixed. Environmental stories would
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

The costs and the list of activities that take time remain open. A useful comparison
would be to walk straight to the bridge, follow the light to the ford, then repeat
the detour with a thorough search.
Would those costs give the player a reason to weigh daylight against curiosity?
Daylight, weather and evolving local threats are future possibilities.

The original watch also included advance signs, encounter checks, a reaction roll
before a meeting, DM narration for eventful watches and a short engine line for
quiet ones. The on-foot revision still needs to reconcile that rhythm with exploration,
where road fights happen, and how the map and wilderness fit the two persistent worlds.
The existing [project rules](../../AGENTS.md) apply while those questions are open.
