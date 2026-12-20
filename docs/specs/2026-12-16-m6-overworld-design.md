# M6 — The overworld: is where you go next a decision?

**Gate question: is where you go next a decision?** (§8 Q1, settled 2026-12-16) Today a session is one
delve: the title screen, one generated site, an ending, and DESCEND AGAIN throws the hero away and
lays out a fresh site. This milestone asks whether a small hex region with several sites in it, and
a journey between them that costs something, gives the player a choice that matters before they
ever open a door.

**Status:** Approved by Hampton, 2026-12-16; §10 applied to `AGENTS.md` the same day.
On-foot exploration is under revision (§11). Phase 1 implementation is paused for that review. Epic
`emberdelve-m6o`, one child bead per phase in §5. All twelve questions in §8 are settled. Two calls
were marked as Claude's to confirm in review and stand as approved: Q9 (the win lands on leaving the
required site) and Q11 (the required site is one of the two known at the start, and each site keeps
one objective).

**Order against M5.5.** `emberdelve-m55` (*does the dungeon feel like a place?*, the camera and the
dungeon's surroundings) was opened on `main` on 2026-12-16 and its spec is not yet in the repo. M6's
server phases (0 to 3) do not touch the client's camera; phase 4 waits on M5.5's camera decision
(`emberdelve-m55.1`), and the region world's camera follows the `AGENTS.md` Camera row as it stands
then.

Builds on design §9 *The region* (`docs/ai-dm-system-design.md`), which has described the watch
loop since the first draft and deferred it in §16 *"until enough sites exist that travelling
between them means something"*. Since M1's gate every delve is a generated site, so that condition
is met. Where this spec and design §9 disagree, this spec is the newer reading; where either
disagrees with `AGENTS.md`, `AGENTS.md` wins until this spec is approved and §10 is applied.

---

## 1. Why now, and what it is for

M4 made a delve something you can lose. M1 made the site something the engine makes. M5 made a
fight a decision. Each of those is a decision *inside* a site. Nothing yet asks the player to choose
a site, and nothing makes the last delve's damage matter to the next one: the hero is rebuilt at
full strength every time.

Hampton's plan, in his words on 2026-12-15: after M5, *"artwork, chrome updates, and starting the
overworld/hex crawl"*, and after that the open map for each site (on the roadmap). The overworld is
also what the campaign layer, fronts and the synthesis agent (on the roadmap) need to stand
on: a cleared site has to be a fact in a world before a front can react to it (design §9 *Bounded
sites*).

### The success criterion

> **In a played session, the player chooses between at least two known sites or routes for a reason
> the map gave them, the journey costs something they carry into the next delve, and the session
> still replays identically.**

A second check, added by Hampton on 2026-12-16: **when the session ends, does the player want to
keep exploring this map, and mind that the next one is a fresh seed?** If they do, the region is
working, and it is also the evidence that resume (on the roadmap, left out of M6 by Q2) is the right
next step.

## 2. What exists today

| Area | Today |
|---|---|
| Session | One generated site per session (`SiteGenerator`, seeded). DESCEND AGAIN starts a new session and a new hero (`WsHandler`) |
| Party state | Hit points, consumable counts (`WorldState.consumables`) and spell slots (`WorldState.spellSlots`) live for one delve |
| Clocks | `Clock` with `ClockScale` `DELVE`, `WATCH`, `FRONT`; only `DELVE` is used, with kinds `LIGHT` and `ALERT` |
| Sites | Five rooms, a tree, one objective, a `Theme` (undead, goblins or beasts), `SiteRules` checked on every one |
| Endings | Extracted with the objective, extracted empty-handed, or lost. The ending page offers DESCEND AGAIN |
| Rendering | One 3D scene, created once (`AGENTS.md` invariant 4 before this spec). Rooms are placed in one world frame (ADR-0009) |
| Hex art | None in the repo. KayKit hex tile shape is the settled kit (design §14); hex mood-board sketches are on `claude/project-thread-week88` |
| Log | `Event.SCHEMA_VERSION = 10`. Nothing resumes from a log (ADR-0002) |

## 3. The shape of the change

- **A region** (§8 Q4, Q11): a generated map of 37 hexes (the start and three rings). Each hex
  spans six miles across the flats. The tileset defines the closed terrain enum (design §9).
  Three sites: two known at the start, one
  found on the road. The start hex is safe and has no services. A hardcoded lore file names one of
  the known sites as required and the other two as optional, each holding something that helps
  at the required one. Visiting the known optional site first adds at least one hex to the
  shortest route from the start to the required site. Mountains and deep water block movement.
  Rivers can be crossed only at crossings. `RegionRules` checks that all three sites can be
  reached from the start under those rules, including the site discovered on the road.
- **The watch loop** (§8 Q5, Q8 and §11): distance and terrain plus substantial activities
  advance time. Each watch includes an encounter check,
  a reaction roll before a meeting, signs a watch ahead of an encounter, and revealing what a hex
  holds. No getting lost, no supplies. The engine owns every roll and table; the DM narrates only
  a watch where something happened, and a quiet watch gets an engine-written line.
- **A `WATCH` clock**, the second use of the clock primitive (design §9 *One primitive, three
  scales*). It is the lore's deadline: filling it makes the required site harder and ends nothing.
- **One hero across sites** (§8 Q3): hit points, consumables, spell slots, loot and light carry.
  M4's rest is the short rest. A long rest is a camp in any hex: a night's watches and an encounter
  check, safe at the start.
- **Road fights** (§8 Q6): a hostile meeting becomes a one-room outdoor clearing made by the room
  generator. M5's combat runs in it unchanged, and the party returns to the map when it ends.
- **Two worlds** (§8 Q7, Q10): the region map is a 3D world of its own, beside the dungeon world,
  each created once; one is shown at a time with a fade between. Hex tiles, the clearing's ground
  and its solid edge are KayKit pieces first.
- **Two endings** (§8 Q9): the hero dies, or leaves the required site with its objective.

## 4. Recorded and measured

**Events.** A region is a fold over the log like a site (invariant 8, ADR-0002), so `Event.SCHEMA_VERSION`
goes from 10 to 11 and the fixture is re-recorded. Names are proposals, settled in each phase's
bead:

- `RegionLaidOut`: the seed, the hexes and their terrain, the three sites with their seeds and
  hexes, which are known, and the lore id. Like `SiteLaidOut`, the generated layout is recorded so
  replay never regenerates it.
- `WatchSpent`: from hex, to hex and the movement cost, with the `WATCH` clock tick as today's
  `ClockTicked`.
- `EncounterChecked`, `ReactionRolled` (the 2d6 faces, invariant 5), `SignShown`, `HexRevealed`.
- `Camped`: the long rest, with its encounter check.
- `SiteEntered` and `SiteLeft`: a site's own events sit between them, so one log holds several
  delves. `DelveEnded` keeps its meaning for one site.
- `RegionEnded`: won (left the required site with its objective) or lost (the party died).

**Harness.** `./gradlew sim` gains a region run: a scripted route across a generated region, every
delve and road fight in it. It reports runs lost, runs that reach the required site before the
`WATCH` clock fills, delves per run, and fights started by a camp. The camp encounter rate and the
clock's size are tuned here (Q3, Q11), against a target written into the phase bead before the run.

**The gate session** is a played region in the real client, kept in `docs/evidence/m6/` as M5's
are, and it replays identically.

## 5. Order of work

Each phase ends on the suite passing, every replay identical and a harness report, plus a manual
play check, and leaves the game shippable, as M5's phases did. Each gets a child bead when it
starts.

**Phase 0 — One hero across delves.** A session holds several delves: leaving a site no longer ends
the session, and the hero's hit points, consumables, spell slots, loot and light carry into the
next site. `SiteEntered`, `SiteLeft` and the schema bump. Without a map yet, the next site follows
the last. *Check:* two delves in one session, the second started hurt.

**Phase 1 — The region, on the server.** The hex model, the terrain enum, `RegionGenerator` and
`RegionRules`, the lore file and its prompt block, `RegionLaidOut`, and `--dump-region <seed>` beside
`--dump`. *Check:* twenty seeds dumped and read; every one passes `RegionRules`.

**Phase 2 — The watch loop.** Moves, the `WATCH` clock and its consequence at the required site,
encounter checks, reaction rolls, signs, reveals and camping; quiet-watch lines; the DM narrating
eventful watches; the two endings. The harness's region run. *Check:* a scripted region run from
the start to each ending, replayed identically, and its log read for narration with no event behind
it.

**Phase 3 — Road fights.** The clearing from the room generator, outdoor KayKit ground and a solid
edge, M5's combat in it, and the return to the map. *Check:* a road fight that never reads as a
crypt room, and no edge the player tries to walk through.

**Phase 4 — The region world in the client.** The second world: KayKit hex tiles, its own camera
and light, hex picking for a direction, the fade into and out of a site, and the region's ending
page. *Check:* a region played in the client.

**The milestone gate** is played after phase 4, in the real client:

1. §1's criterion: a choice between two known sites or routes for a reason the map gave, a cost
   carried into the next delve, and an identical replay.
2. §1's second check, answered by Hampton after the session.
3. No narrated sign, meeting or reveal without the engine having produced it.

## 6. What this spec does not build

Resume from a log (§8 Q2; its own roadmap item). The campaign layer, fronts and the synthesis agent
(on the roadmap); the lore is hardcoded (Q11). A town, shops or an economy (Q4). Navigation, getting
lost and supplies (Q5). New DM tools (Q8). A walk home after the win (Q9). The project's own hex
look, which replaces KayKit under the art pipeline (Q10). The open map for each site (on the roadmap). New
monster art beyond what `emberdelve-2dk` delivers. Passive perception (§8 Q12, bead `emberdelve-pp4`).

## 7. Risks

- **The overworld makes one sitting longer.** Several delves in one session means a crash or a
  restart loses more, and nothing resumes. Accepted for M6 (§8 Q2).
- **Two worlds drift apart.** The region map and the dungeon are lit and framed separately (§8
  Q7), so the fade between them can read as two games stitched together.
- **Travel can be dead time.** Design §9 borrows OSR procedure because every step is a roll and a
  table; a watch with nothing in it is a click with narration on it.

## 8. Open questions

Reviewed one at a time: the question, a recommendation, the pushback, then the settled answer and
its date, kept in place.

1. **The gate question.** Is it *"is where you go next a decision?"* with the criterion in §1?
   *Recommendation:* yes. It has the shape of M5's question and puts the decision before the door.
   *Pushback:* it does not ask whether travel is fun; a dull road could still pass it.
   **Settled 2026-12-16:** yes, that question and the criterion in §1.
2. **One sitting or several.** Does a region live for one session (no resume), or does M6 need
   resume first?
   *Recommendation:* one sitting. The M5 gate delves took 17 to 30 minutes each (first and last
   event in `docs/evidence/m5/`), so three sites and the road fit an evening. Resume brings
   snapshotting and schema migration, which the roadmap holds as its own milestone.
   *Pushback:* a region you cannot return to tomorrow can read as a demo, and a crash an hour in
   loses all of it.
   **Settled 2026-12-16:** one sitting. A region lives for one session; resume stays its own roadmap item,
   and `AGENTS.md`'s "do not build save/load" stands through M6. Hampton added §1's second check
   the same day: wanting to keep exploring when a session ends is the sign resume comes next.
3. **What carries between sites.** Hit points, consumables, spell slots, loot, light; and where the
   party can rest between delves.
   *Recommendation:* everything the party has carries. M4's rest stays the short rest, inside a
   site. A long rest (today the gap between delves, M5 spec §7) becomes a camp the party can make
   in any hex: it spends a night's watches and rolls an encounter check. The starting place is the
   one hex where a night is safe.
   *Pushback:* if a camp's encounter roll keeps turning into a fight, a wounded hero walks home
   every time and the road becomes a commute.
   **Settled 2026-12-16:** camp anywhere. Everything carries; a long rest is a camp in any hex at
   the cost of a night and an encounter check, and the start is safe. The encounter rate at camp is
   tuned in the harness, not here.
4. **The region's size and contents.** How many hexes, how many sites, and the place the party
   starts from (the campaign layer's starting zone on the roadmap).
   *Recommendation:* the start hex and three rings around it, 37 hexes. Three sites: two known when
   the party sets out, so the first move is a choice, and one found on the road. The start is a
   safe hex with no shop or services, a stand-in for the campaign layer's starting zone.
   *Pushback:* in 37 hexes the two known sites can sit a few hexes apart, and the choice becomes
   "the nearer one".
   **Settled 2026-12-16:** that size. Hampton added the same day that the region should carry
   authored lore naming required and optional objectives (Q11).
   **Settled 2026-12-19, phase 1.** The known optional site always costs a detour.
   Let `d` count hex steps along a shortest traversable route. `RegionRules` requires
   `d(start, knownOptional) + d(knownOptional, required) >= d(start, required) + 1`.
   The comparison counts hex steps before applying terrain costs in watches.
   **Settled 2026-12-19, phase 1.** Mountains and deep water are impassable. Rivers require
   a crossing. `RegionRules` rejects a layout if any site is unreachable from the start, then
   checks the detour using those same movement restrictions.
   **Settled 2026-12-19, phase 1.** Each hex is six miles across opposite sides. It is three
   miles from the centre to the middle of a side and six miles between neighbouring centres.
   The third ring is eighteen miles from the start along a straight row of hexes.
5. **The watch loop's scope.** Which of design §9's seven steps are in M6: navigation and getting
   lost, signs before encounters, reaction rolls.
   *Recommendation:* in: declare a direction, terrain-costed movement, an encounter check each
   watch, a reaction roll before the DM narrates a meeting, signs a watch ahead of an encounter, and
   revealing what a hex holds. Out: navigation and getting lost (a silent veer needs a map screen
   good enough to notice it), and supplies (rations would be a third counter beside potions and
   torches).
   *Pushback:* without either, a long road costs only time and encounters, so terrain matters
   less.
   **Settled 2026-12-16:** leave both out.
6. **An encounter on the road.** Where a fight on the road happens: a one-room generated site, or
   something new.
   *Recommendation:* a one-room clearing made by the room generator when the fight starts. The board
   swaps to it, M5's combat runs unchanged, and the party returns to the map when it ends. A
   friendly or wary reaction roll means no fight.
   *Pushback:* until there is outdoor art, the clearing looks like a crypt room, and a forest
   ambush inside stone walls breaks the road's feel.
   **Settled 2026-12-16:** a one-room clearing, and M6 includes outdoor art for it so it never
   falls back to a crypt room: outdoor ground tiles and an edge (trees, rocks) in place of walls.
   The edge must read as solid, not as a way out (the 2026-09-06 playtest finding that a hole in a
   wall reads as an exit). Where the art comes from is Q10.
7. **The scene.** The hex map in the one world scene, or invariant 4 amended.
   *Recommendation (first asked):* the same scene, with the map as another layer in `World`
   (`godot/world/world.gd` already holds every visited room at once and `world.tscn` swaps a
   `WorldEnvironment` per lighting level). Hampton asked which looks and feels better, with the
   spec free to amend the invariant, and the recommendation changed to two worlds.
   *Two worlds:* the map is its own 3D world with its own camera, sky, sun and colour, built once
   and kept alive beside the dungeon world; one is shown at a time, with a short fade (or a camera
   dive and fade) between them. The dungeon world stays as it is.
   *Pushback:* entering a site is a cut, not one unbroken camera move from the hex into the first
   room, and there are two looks to keep consistent as the art replaces KayKit.
   **Settled 2026-12-16:** two worlds. Invariant 4 becomes "each world is created once": neither is
   rebuilt on a chrome redraw or a crossing, which is the invariant's point. A road clearing is a
   room, so it lives in the dungeon world and brings its own outdoor lighting there. Whether the
   fade feels right is judged in play.
8. **The DM on the road.** Which tools the DM has between sites, and how often it narrates.
   *Recommendation:* the server runs every step of the watch (movement cost, encounter check,
   reaction roll, signs, what a hex reveals). The DM gains no tools on the road; the reconcile
   pass's existing tools keep its prose and the map in step. It narrates only a watch where
   something happens (a sign, a meeting, a site coming into view, a camp); a quiet watch gets one
   engine-written line and no model call. A typed turn's narration runs about 16 seconds of speech
   (mean of 315 characters, `docs/notes/latency.md`), so narrating every hex turns a three-hex walk
   into close to a minute of talk.
   *Pushback:* engine lines can read flat, and a road with no DM voice between events may feel like
   a menu rather than a journey.
   **Settled 2026-12-16:** only eventful watches. No new DM tools on the road, so `AGENTS.md`'s
   tool list is unchanged by M6 unless a later phase finds a need.
9. **How a session ends.** The party dies, every site is done, or the player goes home.
   *Recommendation:* two endings. The hero dies and the region is lost; or the hero takes the
   required site's objective and the region is won, at once, with no walk back to the start. The
   `WATCH` clock filling ends nothing (Q11). The ending page shows the sites done, the loot and
   the watches spent, and offers a fresh region. An optional site helps only if it comes first, so
   every detour is weighed against the deadline.
   *Pushback:* with no walk home, a wounded hero never has to plan the way back, and once the win
   lands the player cannot keep exploring the map, which is the feeling §1's second check looks
   for.
   **Settled 2026-12-16:** end on the objective. *My call, to confirm when phase 2 is written:* the
   region is won when the party leaves the required site with its objective, as M4's
   `EXTRACTED_WITH_OBJECTIVE` is today, so the walk out of the site stays and only the walk across
   the map is dropped. Leaving any site without its objective returns the party to the map.
10. **Art.** Whether hex tiles are KayKit's for M6, with the look work replacing them later.
    *Recommendation:* KayKit first. `docs/art-pipeline.md` (on the art branch) calls KayKit
    scaffolding that the project's own look replaces a whole biome at a time, and keeps KayKit's tile
    shape so a swap changes no map code. The hex tiles and the clearing's ground and edge come from
    whatever hex and nature pieces the KayKit packs hold.
    *Pushback:* the map's first impression is KayKit's and not the project's own, and the KayKit
    hexes are work that gets replaced.
    **Settled 2026-12-16:** KayKit first. The project's own look replaces it biome by biome under
    the art pipeline, outside this milestone. Which pieces the private `godot/premium` packs hold
    is checked when the art bead is written.
11. **The region's lore and objectives.** Added by Hampton on 2026-12-16: an authored, hardcoded
    premise for the region that explains its objectives, some required and some optional, so the
    road has urgency and direction. Open: what it says, which sites it makes required, what
    "urgency" is mechanically (a deadline on the `WATCH` clock, or nothing but prose), and how it
    reaches the DM.
    *Recommendation:* the lore names one site as required, the reason the party came; the other
    two are optional, and each holds something that helps at the required one (a ward against its
    occupants, a way past its door). The `WATCH` clock is the deadline: when it fills, the required
    site gets harder (more occupants, or ALERT already raised), and the run goes on. The lore is a
    hardcoded content file the DM reads as a fixed prompt block, as a site's premise is today.
    *Pushback:* hardcoded lore tells the same story every session on a different map, which is
    enough for the gate and thin soon after, until the campaign layer generates it.
    **Settled 2026-12-16:** required site and deadline, as recommended. *My call, to confirm when
    the region's rules are written:* the required site is one of the two known at the start, and
    each site keeps M4's one objective.
12. **Passive perception.** Added by Hampton on 2026-12-16 as a backlog item, bead
    `emberdelve-pp4`: a standing passive Perception score the engine compares against what is
    hidden or coming, so the DM may hint at a secret or foreshadow without the player asking for a
    roll, in a site and on the road. Open: whether M6 takes it in.
    *Recommendation:* not in M6. Q5's signs show whenever the engine rolls one, so the gate's "a
    reason the map gave them" never depends on a hidden check; `pp4` is its own small spec after
    M6, and the road's signs are its first consumer.
    *Pushback:* a sign that always shows is not something the hero noticed, and building the score
    once in M6 would serve both the road and the dungeon's hidden props.
    **Settled 2026-12-16:** keep it out. `emberdelve-pp4` gets its own small spec after M6.

## 9. Settled answers

- **Q1 (2026-12-16):** the gate question is *is where you go next a decision?*, with §1's criterion.
- **Q2 (2026-12-16):** a region lives for one sitting; no resume in M6.
- **Q3 (2026-12-16):** everything carries between sites; long rest by camping in any hex (a night's
  watches and an encounter check), safe at the start.
- **Q4 (2026-12-16):** 37 hexes (the start and three rings), six miles across the flats
  (2026-12-19), three sites, two known at the start and
  one found on the road, a safe start hex with no services. Visiting the known optional site
  first adds at least one hex of travel. All three sites must be reachable without entering
  mountains or deep water or crossing a river away from a crossing (2026-12-19).
- **Q5 (2026-12-16, revised 2026-12-19):** movement costs time by distance and terrain.
  Substantial activities take additional time (§11). The watch loop includes an encounter
  check, a reaction roll, signs a watch ahead and a reveal. No getting lost, no supplies.
- **Q11 (2026-12-16):** hardcoded lore names one required site and two optional ones that help
  there; the `WATCH` clock is a deadline that makes the required site harder when it fills.
- **Q7 (2026-12-16):** two worlds, the region map and the dungeon, each created once and kept
  alive, one shown at a time with a fade between; invariant 4 is amended to match.
- **Q8 (2026-12-16):** the server runs the watch; the DM gains no road tools and narrates only
  eventful watches, with an engine-written line for a quiet one.
- **Q9 (2026-12-16):** two endings, the hero dies or leaves the required site with its objective;
  the win ends the session at once, with no walk across the map.
- **Q12 (2026-12-16):** passive perception stays out of M6; `emberdelve-pp4` is its own spec later.
- **Q10 (2026-12-16):** hex tiles and the clearing use KayKit pieces first; the project's own look
  replaces them biome by biome, outside M6.
- **Q6 (2026-12-16):** a road fight is a one-room generated clearing with outdoor art (ground and a
  solid edge of trees or rocks), never a crypt room. A friendly or wary reaction means no fight.

## 10. What approving this changes in `AGENTS.md`

Applied 2026-12-16, on approval. Rows for work not yet built say which phase brings them.

- **Invariant 4** becomes *"Each 3D world is created once: the region map and the dungeon"* (§8 Q7).
- **Hardcoded shortcuts:** the Rooms row becomes a generated region per session, 37 hexes with three
  generated five-room sites; a Region row names the lore file and `RegionRules`; a Road fight row
  names the one-room clearing. Party, cast and attack rows stand.
- **Anti-goal** *do not generate past the authored site's shape* stands for a site; a region's shape
  is §3's and `RegionRules`.
- **Still deliberately absent** gains getting lost, supplies and towns; resume and save/load stay.
- **Assets:** KayKit hex and nature pieces join the kits, each in its own folder.
- **LLM tools:** unchanged (§8 Q8).
- **Where the project stands** is `docs/roadmap.md`, updated when the epic opens.

## 11. On-foot exploration revision, 2026-12-19

The [design discussion](../notes/overworld-exploration.md) preserves the examples,
interactive studies and alternatives behind this revision.

**Settled direction.** Each traversable hex is a freely explorable area. Walking across
a passable boundary takes the party into the neighbouring area, preserving the direction
of travel. Roads, rivers and terrain line up across the boundary. The areas can transition
separately for now. Their geography must also work if the transition becomes seamless later.
The regional view remains available for planning. Each hex still represents six miles
across the flats (§8 Q4).

**Settled prototype scale.** Start with 96 playable squares across opposite sides.
Compare 64 and 128 squares on the same layout. Changing the playable width leaves the
six-mile regional distance and the connections between neighbours unchanged.

**Settled direction for environmental stories.** Start with authored narrative archetypes.
An archetype defines the roles and relationships a story needs. The model proposes a
particular history, people, motives and connections using the choices the server supplies.
The server validates the result against the region and records the accepted story before
play. Free text stays in the prompt (ADR-0004). This leaves the region's authored
objectives in §8 Q11 intact.

The longer-term library can also hold handcrafted adventures and smaller narrative
elements. Several structures may eventually form a larger story through shared people,
places or events. A future model could propose original structures too. All sources
should face the same checks. The first prototype uses individual archetypes.

**Settled generation order.** Generate the landscape and its stories together in five stages.

1. Lay out the broad geography, including elevation, mountains, rivers and forests.
2. Place roads, major landmarks and the three sites.
3. Select narrative archetypes that fit those places and their connections.
4. Use the stories to shape local terrain, trails, structures and scenery.
5. Check the finished landscape. Roads, rivers and terrain must meet across hex boundaries.
   Each crossing must work as the story describes. Run `RegionRules` on the resulting
   routes to verify that all three sites are reachable and visiting the known optional
   site first still adds at least one hex step (§8 Q4).

**Settled discovery rules.** When the party has seen both clues, the DM can point out
an obvious match in either discovery order. Closer inspection can reveal further evidence.
An uncertain interpretation can call for an active skill check. The player can also draw
conclusions from the evidence without asking for a roll. Road signs still appear when
the engine rolls them. Passive perception remains deferred (§8 Q12).

Give each discovery needed to continue a story independent ways to reach it. A failed
check may cost the party a detail or a shortcut. It must never close the entire story.
When validating a story, check that the party can still reach each essential discovery
even if every relevant skill check fails. Repeating a failed check does not count as
an independent way forward.

**Example under review.** In [The Borrowed Light](../evidence/m6/hex/story-prototype.html)
someone moved a guide lamp. One possible library entry covers any moved trail marker.
It needs a place the marker belongs, a place it was moved to, the usual route and the
destination it now points towards. Matching traces connect the two places. Evidence on
the two routes lets the player judge the mover's intent. A missing bridge deck requires
a real alternate crossing if the bridge was the only way to a site (§8 Q4).

**Settled exploration time.** The server accumulates travel time from distance covered
and terrain, including movement within a hex. Crossing a hex boundary adds no separate
charge. Substantial activities such as a thorough search take additional time. Reading,
deliberating and moving the camera are free. The [comparison](../notes/overworld-exploration.md#what-spends-a-watch)
records the alternatives. Exact costs and which activities qualify remain open.

**Under review.** The original watch loop, road clearing and two-world decisions
(§8 Q5–Q8) need review against on-foot travel before implementation. The existing
`AGENTS.md` rules remain in force.
