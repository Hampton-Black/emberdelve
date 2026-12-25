# M6 — The overworld: is where you go next a decision?

**Gate question: is where you go next a decision?** (§8 Q1, settled 2026-12-16) Today a session is one
delve: the title screen, one generated site, an ending, and DESCEND AGAIN throws the hero away and
lays out a fresh site. This milestone asks whether a small hex region with several sites in it, and
a journey between them that costs something, gives the player a choice that matters before they
ever open a door.

**Status:** Approved by Hampton, 2026-12-16. §10 applied to `AGENTS.md` the same day.
On 2026-12-22 Hampton expanded phase 1 to a playable region after the woodland trial
(§§11–13). The two-hex walk is the intermediate checkpoint. On 2026-12-24
Hampton chose a wetter Vale and split phase 5 into environment work followed
by regional creatures (§§14–15). Epic `emberdelve-m6o` tracks
the phases in §5. The original twelve decisions are in §8. Two calls
were marked as Claude's to confirm in review and stand as approved: Q9 (the win lands on leaving the
required site) and Q11 (the required site is one of the two known at the start, and each site keeps
one objective).

**Order against M5.5.** M5.5 passed on 2026-12-18. The camera decision
(`emberdelve-m55.1`, ADR-0016) is in place for the on-foot prototype and phase 4.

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
  advance time. Each travel watch and each night in camp includes an encounter check,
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
- **Two worlds** (§8 Q7, Q10 and §13). Create the region and dungeon worlds once and
  fade between them. The overview shows the landscape with survey lines. Use KayKit
  pieces for scenery on foot and for the clearing's ground and solid edge.
- **Two endings** (§8 Q9): the hero dies, or leaves the required site with its objective.

## 4. Recorded and measured

**Events.** A region is a fold over the log like a site (invariant 8, ADR-0002), so `Event.SCHEMA_VERSION`
goes from 10 to 11 and the fixture is re-recorded. Names are proposals, settled in each phase's
bead:

- `RegionLaidOut`: the seed, the hexes and their terrain, the three sites with their seeds and
  hexes, which are known, the party's starting map (§13) and the lore id. Like
  `SiteLaidOut`, it records the generated layout so replay never regenerates it.
- `TravelOrdered` records accepted orders. `OnFoot` records the field, movement, observations
  and actions. The field includes the current paths behind the pre-flood survey.
- `WatchSpent` records activity, from and to hexes and cost. `ClockTicked` advances the
  deadline until it fills. The party keeps spending watches after the deadline.
- `EncounterChecked`, `SignShown`, `EncounterAvoided`, `ReactionRolled` (the 2d6 faces,
  invariant 5) and `HexRevealed` record the evidence for the narrator.
- `ClearingEntered` records the generated room, opponent and which watch of camp
  was interrupted, if any. `ClearingLeft` returns the survivors to their position on foot.
- `Camped` records recovery at the end of a night the party survived.
- `SiteChosen` identifies the entrance. A site's own events sit between `SiteEntered` and
  `SiteLeft`, so one log holds several delves. `DelveEnded` keeps its meaning for one site.
  `EquipmentRecovered` records either share of the mine supplies. `RelicHint` records the
  observation on lifting the reliquary.
- `RegionEnded`: won (left the required site with its objective) or lost (the party died).

**Harness.** `./gradlew sim --args='--region'` runs scripted routes across generated regions,
including each delve. Phase 2 counts hostile meetings. Phase 3 plays the fights outdoors.
The harness reports runs lost, runs that reach the required site before the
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

**Phase 1 — Explore the region on foot (§13).** Build on the woodland study (§12).

- **1A — Generate the region on the server.** The hex model, terrain enum,
  `RegionGenerator`, `RegionRules`, the lore file and its prompt block,
  `RegionLaidOut` and `--dump-region <seed>` beside `--dump`. Dump and read twenty
  seeds. Every layout must pass §8 Q4 and replay from the recorded geography.
- **1B — Walk between two neighbours.** Take two adjoining areas from a generated
  region. Test automatic road following, interruption and the return journey in
  §13 before expanding to the rest.
- **1C — Explore the region and plan from above.** Extend the walk to the traversable
  areas of the 37-hex region. Show the same geography in a simplified regional
  overview. Check that discoveries agree between the two views.
- **1D — Discover places along the way.** Place the three site entrances and
  a handful of local stories that fit the regional history. Leave quiet stretches
  between discoveries. Check §11's discovery rules and run `RegionRules` again
  on the finished routes. Play from the safe start across several hexes to a
  site entrance and replay the journey.

**Phase 2 — The watch loop.** Moves, the `WATCH` clock and its consequence at the required site,
encounter checks, reaction rolls, signs, reveals and camping; quiet-watch lines; the DM narrating
eventful watches; the two endings. The harness's region run. *Check:* a scripted region run from
the start to each ending, replayed identically, and its log read for narration with no event behind
it.

**Phase 3 — Road fights.** The clearing from the room generator, outdoor KayKit ground and a solid
edge, M5's combat in it, and the return to the map. *Check:* a road fight that never reads as a
crypt room, and no edge the player tries to walk through.

**Phase 4 — The region world in the client.** The second world has its own camera, sky
and light. Walk on the landscape and plan on the survey (§§11–13). Fade into and
out of a site. Show the region's ending page. *Check:* a region played in the client.

**Phase 5A — Landscape and atmosphere (§15).** Use the first integrated
journey from phase 4 to test a darker, wetter Vale with the existing roster.
Build a small reusable environment kit around the evidence of the flood.
Can the player tell where the water used to reach and still pick
out the routes and clues?

**Phase 5B — Inhabitants of the Drowned Vale (§14).** Introduce a small first
group of creatures in the landscape from 5A. Repeat the same journey and
compare what the party notices and how it responds.

Play **the milestone gate** in the real client after phase 5B.

1. §1's criterion: a choice between two known sites or routes for a reason the map gave, a cost
   carried into the next delve, and an identical replay.
2. §1's second check, answered by Hampton after the session.
3. No narrated sign, meeting or reveal without the engine having produced it.

## 6. What this spec does not build

Resume from a log (§8 Q2; its own roadmap item). The campaign layer, fronts and the synthesis agent
(on the roadmap); the lore is hardcoded (Q11). A town, shops or an economy (Q4). Navigation, getting
lost and supplies (Q5). New DM tools (Q8). A walk home after the win (Q9). The project's own hex
look, which replaces KayKit under the art pipeline (Q10). The open map for each site (on the roadmap).
The full creature library (§14). Passive perception (§8 Q12, bead `emberdelve-pp4`).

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
   **Settled 2026-12-22, phase 1.** Terrain can divide a hex. Trace routes between the
   party's start and the actual site entrances through connected ground. A route can
   leave a hex and re-enter it on the opposite bank. Count each change of hex in
   `d`, including a return to a previously visited hex. The two banks can therefore
   be two hex steps apart even when they share a hex. Travel time follows §11.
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
   **Settled 2026-12-16, applied in phase 2 on 2026-12-24.** The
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
    **Revised 2026-12-24 (§13).** Keep the actual landscape and survey lines on M.
    KayKit supplies scenery on foot and the clearing.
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
    **Settled 2026-12-16, applied in phases 1 and 2.** The abbey is one of the two sites
    known at the start. Each site keeps M4's one objective. §11 records the effect of
    reaching the abbey late and the prison's ward.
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
- **Q10 (revised 2026-12-24 in §13).** The overview keeps the landscape and
  survey lines. The scenery and clearing use KayKit first.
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

**Settled direction.** Explore the region freely on foot. A river, reservoir or ridge
can divide a hex into parts that connect only through neighbouring hexes (§8 Q4).
Roads, rivers and terrain line up across shared edges. The regional view remains
available for planning. Each hex represents six miles across the flats.

**Internal boundaries.** Make them as hard to notice as possible. Let a walk carry
on across passable ground with the same heading, camera framing and selected route.
Keep the landscape, sightlines and route preview continuous across the edge. Crossing
alone calls for no border marker, prompt, pause or extra click. The prototype can
load areas separately while preserving the option of seamless travel later. The
outer limit of the region still applies (§13).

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
2. Place major landmarks and the three sites. Lay out roads according to the
   journeys people made when those places were in use (§13).
3. Select narrative archetypes that fit those places and their connections.
4. Use the stories to shape local terrain, trails, structures and scenery.
5. Check the finished landscape. Roads, rivers and terrain must meet across hex boundaries.
   Each crossing must work as the story describes. Run `RegionRules` on the resulting
   routes to verify that all three sites are reachable, visiting the known optional
   site first still adds at least one hex step (§8 Q4) and the direct journey to the
   abbey still offers the route choice in §13.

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

**Example.** In [The Borrowed Light](../evidence/m6/hex/story-prototype.html)
someone moved a guide lamp. One possible library entry covers any moved trail marker.
It needs a place the marker belongs, a place it was moved to, the usual route and the
destination it now points towards. Matching traces connect the two places. Evidence on
the two routes lets the player judge the mover's intent. A missing bridge deck requires
a real alternate crossing if the bridge was the only way to a site (§8 Q4).

**Settled exploration time.** The server accumulates travel time from distance covered
and terrain, including movement within a hex. Crossing a hex boundary adds no separate
charge. Substantial activities such as a thorough search take additional time. Reading,
deliberating and moving the camera are free. The [comparison](../notes/overworld-exploration.md#what-spends-a-watch)
records the alternatives and the initial tuning.

**Settled on foot, 2026-12-24.** A sign pauses a walk. It gives the party one watch
to turn away and avoid the meeting. Continuing brings a reaction roll before any
narration of the meeting. A night in camp has one check, safe at the start. Leaving
an optional site spends one watch, even empty-handed. LIGHT and ALERT handle time
underground. The party keeps any distance already covered towards the next watch.

**Movement during narration, settled 2026-12-24.** Show the new position, watch
and any sign immediately. A sign still stops the route. The player can give
the next walking order while the DM finds the words or speaks. If another
watch or discovery overtakes a line, finish the current sentence, keep earlier
facts in the journal and speak the newest cue. Entering a site ends the road
description the same way. In a dungeon, an ordinary walk can proceed once
the room is known and the rules have settled. Rolls, pending changes to the
board, reactions and the opening of combat keep their order.

**Combat introductions, 2026-12-24.** When a crossing opens a fight,
announce the immediate threat in one short sentence before initiative.
Keep additional observations and signs in the journal. A wary occupant
alone still gets ordinary exploration prose. The same speech rule applies
in a clearing. Preserve the existing wait for the voice and start any
timed reaction only when the player sees it.

**Pursuit, 2026-12-24 (M5 §8 and Q8).** Hampton chose to restart combat on
entering a room with a living enemy that fled, even after a detour. Keep
that creature’s identity, position and remaining HP. Release any first-visit
occupants and resolve entry clocks as usual. Roll initiative once for the
room. A wary occupant alone still allows conversation. The party must finish
its current fight before it can follow. A withdrawal in the same room is
different from an escape through a door. Make that difference audible and
let the last blow land before a clearing gives way to the road or camp.

The abbey starts two ALERT segments higher once WATCH fills. Bringing the ward
out of the Ancient Prison cancels one of those two segments. Keep the occupants
that left the entrance signs. Compare any additional hostiles in play before
changing that budget. The deadline never ends the run.

The [phase 2 trials](../evidence/m6/phase-2.md) use 11 watches to the deadline
and two watches per night.

**Interrupted camp, settled 2026-12-24.** Fight first with the resources the
party has. Survivors finish the night and recover once. A warning from the
road may come due in the first watch of camp. The second watch still happens,
including a meeting due from the night's own check. A fatal attack ends the
expedition immediately. The fight itself costs no extra watch.

The [phase 3 trial](../evidence/m6/phase-3.md) puts the creature behind the
sign in a generated clearing (§8 Q6). Phase 4 links the two persistent worlds (§8 Q7).

## 12. Playable wilderness prototype, 2026-12-20

**Settled scope.** Before resuming phase 1, try one freely explorable woodland hex
with procedural terrain and authored landmarks. Keep the story of *The Borrowed Light*,
the landmarks and their relationships fixed. The seed determines their placement,
the course of the river and road, trails, clearings and woodland cover. The prototype
needs no model call to generate the story.

**First interactions.** Click a discovered landmark to approach and inspect it.
Give each one a short authored observation. Finding related evidence in either order
can reveal a connection. Let the player revisit a clue. Leave open-ended questions,
rolls, combat and entering the delve for later. The [playable study](../evidence/m6/woodland.md)
records the controls and provisional costs.

**Settled terrain.** Combine gently rolling ground with distinct cliffs and explorable
plateaus. Keep the square grid for movement. Figures follow the ground height as they
walk. Provide a way up to each explorable plateau, such as a sloping trail around the
cliff face. Leave flatter ground for landmarks such as the camp and watchtower.

**Settled movement.** The player can preview a route before committing to a walk.
The server finds a legal path over visible ground and previously discovered routes,
including known crossings. It routes around ordinary obstacles. Previewing costs no
time and reveals nothing. The walk follows the same rules as the preview.

Seeing a watchtower above a cliff does not reveal the trail up. Until the party finds
an approach, the preview reports no known route. It gives the same answer whether a
hidden trail exists or not. After discovery, the trail can appear in later previews.

**Interrupting a walk.** The player can stop or redirect at any time. The server charges
travel time only for the ground actually covered, at its terrain cost. A new route
starts where the party stopped. The unused part of the old route costs nothing and
reveals nothing. Replay must reproduce the stopping point, discoveries and time spent.

**First playtest, subject to tuning.** Keep walking past distant landmarks, campsites
and footprints, with a quiet cue for nearby discoveries. Pause for a newly revealed
hidden entrance, a conversation or danger ahead. Stop for a hostile encounter.

On the same seed, walk past the camp, then try redirecting towards it as it comes
into view. Try stopping just before the entrance and again letting the discovery
pause the walk. Check whether the party stops where the player expects, which cues
they miss and when a pause makes them immediately repeat the same move. Compare the
travel cost with a walk ending at the same point along the same path.

**Settled visibility.** The server determines what the party can see from its position
and elevation. Nearby terrain is clear. Atmospheric mist and tree cover soften the
edge of unexplored ground. Distant ridgelines and tall landmarks can show through the
haze where sightlines allow. Explored geography stays known after the party moves on.
Creatures and NPCs require current line of sight. Hidden entrances and clues still
require discovery.

Foreground trees fade when they obscure the party. Camera movement and fading reveal
nothing new to the party. To test the distinction, orbit the camera at the foot of a
ridge, then walk up it. From the crest the party should see a landmark previously
hidden by the ridge, while its concealed approach stays out of route previews.

**Seed comparison.** Show the current seed and width. Let the player try another seed
or enter one again to reproduce the layout at the same width. Hold width at 96 squares
to compare seeds. Hold the seed fixed to compare 64, 96 and 128 squares (§11).

**Play question.** Does changing the seed change which landmark catches the player's
eye first, where they leave the road or how they reach the crossing? Compare the
routes players actually take. Varying tree positions alone would leave those choices
largely unchanged.

## 13. A playable region before the watch loop, 2026-12-22

**Settled scope.** After the [woodland playtest](../playtest-findings.md#m6-woodland),
Hampton chose to explore the whole region before introducing the travel rules.
This expands the original server-only phase 1 into §5 phases 1A–1D. Keep the
37-hex geography, impassable terrain and site requirements in §8 Q4. The point
of this playtest is to see what makes the player choose a destination, leave
the road or turn back while they are free to wander.

**Intermediate checkpoint.** Follow a charted road automatically into the
neighbouring hex. Spot something off the road, redirect the party to inspect it
and return across a different passable stretch of the boundary. Check that the
road, river and slopes meet, the party keeps its direction and earlier discoveries
survive the return. On the same seed, stop short of the edge and try again.
Only ground covered counts towards the prototype travel measure.
Changing areas costs nothing extra. Replay must agree on position, discoveries
and distance travelled.

**Upstream detour.** Try a broken bridge with a visible landmark across the
river in the same hex. Walk upstream into the neighbouring hex, find a ford
and return downstream on the far bank. Preserve the party's discoveries
and keep the waypoint until arrival. Check whether the player noticed
either crossing of the shared edge before showing them where it was (§11).

**Settled regional history.** Start with one authored history in the region's
lore (§8 Q11) and a handful of local stories. The history establishes who used
the land, what they built and what changed. Those facts hold across seeds.
The seed can vary where the evidence appears, how the roads run and which
local stories fit the landscape. An old survey, a site and a roadside clue
that refer to the same event must agree about what happened.

Some stories help the player piece together the region's past. Others can be
about earlier inhabitants or people passing through today, with no connection
to the required objective. Leave room for quiet stretches between discoveries.
Generating the regional history itself is a [future direction](../notes/overworld-exploration.md#generating-a-regions-past).

**First region — The Drowned Vale.** Decades ago a dam flooded the valley.
The water covered settlements, stretches of the old road and an abbey.
Now the water is drawing back. The cause is unknown to the party. Someone
has been lighting candles inside the abbey.

**Settled opening walk.** The party starts on a wooded road in the safe
hex. Trees and the crest of the hill screen the valley. As the party
walks out of the woods, the view opens across the reservoir and its
exposed shore. The road descends from the overlook to a crossroads
where the party can choose a direction. The player can leave the road
or turn back at any point.

Keep that sequence across seeds. Vary the bend of the road, the shape
of the shoreline and which distant landmarks stand out. The view must
agree with the generated terrain and the overview. Seeing a distant
landmark leaves its approach to be explored (§12). The overlook must
preserve the hidden entrance to the Ancient Prison. Compare the
[opening views](../notes/overworld-exploration.md#the-first-view-of-the-vale)
from the road on foot.

**Settled overlook camera.** As the party clears the trees, ease the
camera back and lower its angle slightly to bring the valley into view.
The player can keep walking, stop or turn aside throughout. A deliberate
orbit, zoom or Q/E turn immediately takes over from the current framing.
Keep the player's chosen view for the rest of that approach.

At the overlook, offer an optional interaction to take in the full
panorama. The player can look around or leave the view at any time.
Keep the bounded perspective controls (ADR-0016) and the M overview
available. Reaching higher ground can change what the party sees (§12).
Changing the framing costs no exploration time and reveals no additional
facts, creatures or paths.

**Settled navigation from the panorama.** Hover over a recognisable
landmark to see the name the party knows for it. The player can place
a waypoint on any visible part of the landscape, including an unnamed
stretch of shore. The waypoint marks the spot the player chose. Keep
that same spot on the M overview and use it for the bearing on foot.

Marking a spot leaves the party in place. If smoke rises beyond a ridge,
the player can mark the ridge without learning what lies behind it.
Never move the mark to a concealed destination or disclose its name.
The player still has to find a way there under the travel rules below.

**Settled compass design.** Keep a simple compass visible in the upper
right on foot. One needle points to magnetic north. A second line points
straight towards the waypoint when there is one. Both directions follow
camera rotation. The M overview shows the actual waypoint. Keep waypoint
names and distance readouts off the walking view.

**Settled arrival.** Show a floating diamond when the marked spot is
within six squares and in sight. Clear the waypoint when the party comes
within two squares on the same side of a barrier, even while walking past.
A pin on a solid object such as a watchtower support can clear on approach.
Seeing the far bank across a stream or the top of a cliff is insufficient.
Pulse the diamond and ring at the original spot for one second. Clearing
costs no time and leaves the rest of the walk intact.

**Settled recovery contract.** A religious order sent an expedition to
recover a sacred relic from the Drowned Abbey. The expedition stopped
reporting back. The order hires the party to finish the recovery and asks
for any news of the missing crew. Leaving the abbey with the reliquary
fulfils the contract even if the party never learns what happened to them.

The reliquary is the abbey's single objective. It holds the relic and the
original records of the abbey's part in the deliberate flooding of the Vale.
Keep that history out of the opening brief. One entry in the records reads

> All forty-three miners were accounted for by nightfall.
> We could still hear forty-three men calling from below.

**Settled reason to visit the mine.** Before the party chooses a route,
the order shares a message from Nell, a member of the first expedition.
Her crew used the Abandoned Mine as a staging ground.

> If we become separated, we'll regroup at the old mine. I've left the
> spare torches and healing draughts there.
>
> — Nell

The party can look for signs of the missing crew at the rendezvous and
recover spare torches and healing potions for the journey to the abbey.
Both reasons for the detour hold across seeds. The message establishes
where the crew agreed to meet. Whether Nell made it back remains open.

**Settled opening and clue readings, 2026-12-24.** At the start of a new
expedition the DM gives a short written introduction to the Vale and the
commission, then reads Nell’s message. The party can walk as soon as the
map appears. Keep the commission readable and the hidden history out of
the opening. Reconnecting or leaving a site keeps the current expedition.

Read each new clue in the DM’s voice when the party finishes inspecting it.
Use the words on the card, including any connection the party can now make.
Previews and repeat inspections stay quiet. A newer cue can take over at
the next sentence. Keep the full text in the journal. If the inspection
starts a fight, speak the threat and save the clue in the journal.

**Settled first placement.** Leave a small share of the expedition's
equipment at the camp outside the Abandoned Mine. The party can take it
and head for the abbey without entering the mine. Evidence at the camp
points to the larger cache underground. Recovering that cache is the
mine's single objective. The party can still choose whether to press on
to the hoard (§8 Q11).

Use the existing healing potions and spare torches. Each share can be
collected once, independently of the other. Taking the camp equipment
leaves the mine objective open. Keep this split across the first seeds
and tune the quantities in play. Phase 1D can test the choice at the
entrance before the party can go inside.

**Settled white marks, 2026-12-24.** Two white stripes mark the paving
inside each doorway to follow from the mine entrance to the equipment
cache. The same stripes mark the chest lid. Anyone can follow them on
their first visit. Until the party reads the oilcloth note, the DM can
describe the paint and leaves its meaning open. Reading the note lets
the DM connect the marks to Nell’s supplies even if the party leaves
the outside bundle behind. The paint on the paving survives the pickup.

**Later variation.** Let the expedition's circumstances determine where
the crew stowed the equipment. Generate the traces they left behind from
the same events, so the player can work out where to look on that seed.

**Settled direct route.** Even a party that goes straight to the abbey
encounters a small sign that something went wrong. Put it on the way to
the reliquary or in the act of recovering it, where it needs no detour,
inspection or successful roll. Following the lead is optional. The party
can carry the reliquary out without reading the miners' account. The first
epilogue closes the recovery contract and leaves the mystery open.

**Later epilogues.** Let the closing narration reflect the evidence the
party actually discovered during this journey. Use the server's recorded
observations (§11). Seeing the mine entrance tells the party nothing about
the contents of the shift book. Hearing a voice leaves the speaker's fate
unresolved. The ending conditions stay the same (§8 Q9). See the
[example journeys](../notes/overworld-exploration.md#the-drowned-vale).

**Settled destinations.** The three sites keep their roles across seeds.

| Site | Known at the start | Role |
|---|---|---|
| Drowned Abbey | Yes | Required. Leaving with its objective wins the region (§8 Q9). |
| Abandoned Mine | Yes | Optional. Going there first adds at least one hex step to the shortest legal route to the abbey (§8 Q4). |
| Ancient Prison | No | Optional. The party can find its entrance while exploring the region without entering the mine. |

Each optional site can help at the abbey (§8 Q11). The party can go straight
to the abbey and win without discovering what lies beneath the valley.

**Identifying the third entrance, 2026-12-23.** A party that finds the
entrance on foot sees *Sealed doorway*. Use that name for the marker on M
and for nearby labels. Inspecting the stonework identifies the *Ancient
Prison* and updates both views. Either lead or a chance discovery works.
No prior visit to the mine, check or second clue is required.

**Settled signs at site entrances.** Start with evidence of danger that
the party can observe on the approach, before deciding whether to enter.
An obvious sign needs no successful check. The server bases each sign on
the occupants actually placed in that site. Wolf tracks require wolves
in the generated rooms. A site with the beasts theme might have bats
and rats but no wolves. Keep the rooms and occupant list hidden and
respect the discovery rules for the Ancient Prison.

**Room descriptions, 2026-12-24.** Start the room dress pass when the
party first sees the entrance on the ground. Keep the words for that
expedition, including a return visit. The starting survey alone cannot
trigger the pass. Entering still requires the party at the identified
entrance. Entry owns the site events and any late ALERT.

**Settled investigation controls.** The player can click discovered
evidence to investigate it or ask the DM about it in their own words.
Both use what the party has observed. The player can describe what they
want to learn without naming a skill. For the same investigation by the
same party member, the server applies the same rules for access, time
and checks. Asking about an observation already made is free (§11).
Switching between click and conversation gives no extra roll.

**Later scouting.** The player chooses when to investigate further.
An uncertain interpretation can call for an active check under §11.
Failure leaves the original evidence available. Phase 1D tests visible
signs and click inspection. Active scouting and questions to the live DM
follow later. This decision adds no new road tools (§8 Q8). Passive
Perception (§8 Q12) and advance warning of a road encounter (§8 Q5)
remain separate.

The dam is an **overworld landmark**. The party can walk along it, inspect
the sluices and piece together what happened there. Exploring it stays in
the overworld and adds no fourth delve or required stop.

**Settled history, hidden from the party at the start.** Long before the mines,
an earlier civilisation built a prison beneath the valley. Miners searching for
ore accidentally damaged its seal. Something inside can imitate human voices,
including the cries of trapped workers. The dam's builders deliberately flooded
the workings to contain it after the original seal failed.

**Why the water is falling.** The order's expedition began salvaging valuables
from the abbey. Several members went missing during an excavation. The others
heard their companions calling from the flooded tunnels and began opening the
dam's sluices to reach them. The prisoner is using familiar voices to encourage
the rescue. Each attempt to save the missing crew weakens the very thing
keeping the prisoner contained. Whether anyone below is still alive remains open.

Let the player infer the prison's purpose, the miners' mistake and the reason
for the flood from separate discoveries (§11). The party can learn who opened
the sluices and why before learning what the dam protects. An account of a
familiar voice is evidence that someone heard it. It cannot establish the
speaker's presence.

Across seeds, the old roads and a survey made before the flood should agree.
Some stretches now lie under deep water. Others have just emerged between the
old high-water mark and today's shore. Check all three site approaches at
today's water level. See [possible evidence in the Vale](../notes/overworld-exploration.md#the-drowned-vale).

**Settled road network.** Give each road a reason to exist in the region's
history. Its course should make sense for the people who used it. A trade road
might follow a valley through the region while an overgrown cart track branches
off towards an abandoned mine. A secluded burial chamber may have no road at all.
Vary the approaches across seeds. At least one of the two known sites must have
a charted road the party can follow from the start towards it. The last stretch
may require exploration, particularly where the landscape has changed.

Some roads continue beyond the outer ring. Show their onward course where the
party knows it. In M6 the party can follow them only to the edge of the region.
Keep all 37 hexes and three sites within the existing scope. Automatic travel
stops at the outer edge. `RegionRules` must still find legal routes to all three
sites and verify the optional detour using only present-day routes inside the
region (§8 Q4).

**Settled choice on the way to the abbey.** Every seed gives a party heading
straight for the Drowned Abbey at least one meaningful choice of route, even
if it skips the Abandoned Mine. Both ways must lead onward to the abbey at
today's water level. They can share most of the journey and rejoin after
the choice. A dead end or two paths around the same tree cannot satisfy it.

Vary the location, scale and nature of the choice with the seed. On one
journey the party might choose which shore of the reservoir to follow.
On another it might choose between a ridge trail and a river crossing
within a single hex. The extra hex step for the mine remains a separate
requirement (§8 Q4).

**Settled route discovery.** Vary how the party can notice the alternative.
The starting map might show both ways. The party might reach an obvious
fork or spot evidence of another route in the landscape. In every seed,
an attentive player heading straight to the abbey has a chance to notice
the alternative in time to take it, without a successful roll. A clue can
suggest a direction while leaving the way through for the player to find.

The region can also contain genuinely hidden shortcuts. The party can
miss all of them and still have the choice above. Until the party discovers
a shortcut, keep it out of route previews and automatic travel (§12).
Include it when checking the shortest legal routes for the mine detour
(§8 Q4).

**Settled shortcut discovery.** Match discovery to the terrain. An overgrown
trail can become apparent up close. Inspecting ivy can uncover a passage.
Walking around a boulder can bring a gap into view. Either end of a hidden
passage can be the first one the party finds. Let the party follow it back
and emerge behind the ivy even if it never saw the footprints outside.

Track discovery of the way through separately from evidence about who
used it. Finding the passage leaves unseen clues available to find later.
Once the party has walked it, it can retrace the route in either direction
under the travel controls below.

**Mapping a passage in phase 1.** Finding one end reveals as much of the
passage as the party can see. Keep that ground on M as the party explores
from either end. A clue or survey can add what its source actually says.
Finding an entrance alone leaves the destination and any unseen bends
unknown. A hint gives the player a lead without opening the unseen stretch
to route previews or automatic travel.

**Later map treatment.** When evidence suggests a connection, draw a faint
dashed line on M using only the information the party has. Fill it in with
a solid trace of the actual path as the party explores. Leave unconfirmed
stretches dashed. Phase 1 tests discovery before adding this line.

**Settled starting map.** The party begins with a partially charted region. The
safe starting area is well mapped. Established roads reach into less familiar
country, with fewer details away from the roads. Remote wilderness fades into
uncertainty. Give the player enough information to weigh the two known sites
without disclosing the third site, hidden approaches or secret crossings.

Keep what the map shows separate from what the party has seen on foot (§12).
The server records the starting map and exploration fills in the gaps. Opening
the overview reveals nothing new.

**M overview trial, 2026-12-23.** Look down on the generated terrain. Let the
party see the land it has explored, silhouettes in the areas the survey describes
and heavy fog over the rest. Keep the old survey legible through the fog. Try
dashes for a reported course and solid strokes where the party has seen the road.
Lose the stroke where the party has seen that the water covers the road.
The dashes here trace a source the party has. Drawing a suspected passage
between two clues remains a later experiment.

After comparing the two views, keep fog on M for the regional prototype.
Let the nearby woods and hills retain some colour through the haze. Slow
movement in the fog must leave the extent of the party's knowledge fixed.

**Settled on-foot highlights.** Give a brief visual cue when the party
discovers something nearby, then let it fade. Highlight an interactive
object under the pointer. Holding Alt (Option on Mac) shows labels for
nearby objects the party has discovered and can interact with, including
ones they have yet to inspect. Release the key to hide the labels. Keep
persistent landmark markers on the M overview. The on-foot view has no
permanent floating markers.

Hover and Alt use the party's current knowledge (§12). A map reference
alone cannot reveal a local interaction. A label can say *Paw prints*
before inspection without identifying the animal. Neither hovering nor
holding Alt discovers a clue, performs an inspection, spends time or
reveals a hidden route.

**Settled map reliability.** Reliability depends on the source. Start with old
maps that were accurate when drawn. A feature can differ from its depiction
when something in the region's history changed it. The party can discover that
change on foot. Leave mistaken and deliberately misleading accounts for later.

For example, an old survey can show the bridge as it stood before a flood.
The survey alone cannot confirm today's crossing. Until the party learns what
happened, neither the overview nor the route preview should give away the
collapse or the hidden ford. `RegionRules` checks the routes that exist today.
The party's observations take precedence over an older account of the same place.

Later sources can include directions from NPCs and surveys of different ages.
The [exploration note](../notes/overworld-exploration.md#what-the-map-can-tell-you)
keeps examples for later.

**Settled travel controls.** The player can place a waypoint anywhere, follow a
charted road automatically or retrace an explored route. A waypoint gives a
bearing. Placing one reveals nothing and grants no passage. The player guides
the party through uncharted wilderness using the local movement rules in §12.

**On foot first (§5, 1B).** Hold Shift over a road to extend the golden
preview along its known course in the indicated direction. Shift-click
to follow the previewed road. Releasing Shift before clicking restores
the ordinary preview. A plain click still walks to the selected spot.
Previewing leaves the current walk, discoveries and travel time unchanged.

**Planning from M (§5, 1C).** Let the player select a known route on the
regional overview, preview it and explicitly start the journey. Placing
a waypoint alone never starts a walk. Both controls use the same server
rules for route knowledge, interruptions and travel cost.

The camera follows the party on foot as it walks, including across hex boundaries.
The player can stop or redirect at any time. Use §12's quiet cues for ordinary
discoveries so the player can choose whether to turn aside. Charge only for
ground covered and apply the same discovery and pause rules as a manual walk.

**Settled junctions.** When following a road automatically, pause at a
major fork before taking either branch if the player has yet to choose.
If the player already picked a route through that fork, follow it. A
waypoint beyond the fork gives a bearing and leaves the choice open.

Where the road continues past a smaller trail, keep walking. Give a quiet
cue when the party discovers the trail and let the player turn aside at
any time. Base cues and pauses on what the party knows. An undiscovered
shortcut must never give itself away by interrupting the walk.

A charted road gives the party a course to follow. The server checks each step
against the terrain as the party advances. If the party discovers the bridge
is out, pause the walk there. Never use the hidden ford to complete the route
or give away the obstruction through a preview.

**Phase 1 playtest.** Use the overview to choose between the two known sites,
then follow the terrain on foot. The third site stays hidden until discovered.
The overview and route preview must respect what the party knows. Keep the
96-square default and 64 and 128 comparisons. Test the simplified regional view
in the prototype. The two-world decision (§8 Q7) remains in force for phase 4.

**Phase 4, settled 2026-12-24.** Start a normal game on foot in the Vale after
hero selection. Keep `--site authored`, `--site generated` and `--generate <seed>`
as direct dungeon launches. Keep the actual landscape and survey lines on M,
with KayKit scenery on the ground. This supersedes the stock overview tiles
in §8 Q10. Use the same landscape and camera for planning and following a route.

**Boundary with later phases.** Keep the prototype travel readout for comparison.
The deadline, watch rolls, encounters, camping and live travel narration come
later. In phase 1 the party can find a dungeon entrance. Entering the site and
returning to the landscape remain outside the prototype.

## 14. Inhabitants of the Drowned Vale, 2026-12-22

**Settled direction.** Grow the creature library in small groups as regions
need them. Include regional variants of existing creatures, reusable creatures
from the SRD and original creatures unique to the Vale. This revises §6's
original exclusion of monster art beyond `emberdelve-2dk`. The larger library
will grow over multiple milestones. [Candidate inhabitants](../notes/overworld-exploration.md#inhabitants-of-the-vale)
illustrate the choices. The first group is still open.

**Phase 5B, settled 2026-12-24.** Play through travel, a road fight and a
delve with the existing roster in phase 4. Repeat the route in the wetter
Vale in phase 5A (§15). Use those walks to choose the first group for 5B.
Look for places where an encounter could tell the player something about
the landscape or change a decision on the road.

**Play check.** Repeat the route on the same seed and compare the two journeys.
Could the player recognise the creature at normal zoom and decide what to do
about it? For a new fight, check the cost to a single level 3 hero across the
four pregens and replay the session. The milestone question in §1 stands.

**Rules boundary.** This decision adds no creature kinds, roster placements
or abilities to the game. Once the first group is chosen, specify any changes
to the cast, rules and encounter tables here and apply the corresponding
`AGENTS.md` changes before implementing them (§10, invariant 10).

## 15. A wetter Vale, 2026-12-24

**Phase 5A.** Hampton chose option C after the [phase 1D walk](../evidence/m6/phase-1d.md#hamptons-walk).
Keep the wooded approach and the open view across the reservoir. Give the
Vale cooler, overcast light, darker water and low mist. Let the warm mine
lantern and abbey candles stand out. The landscape should show that the
flood lasted decades and the water has only recently begun to recede.

Use the old high-water mark, today's shore, slope and shelter to place
wetlands across hex boundaries. Cluster reeds and waterlogged trees along
established wet margins. Leave freshly exposed lakebed mostly bare, with
wet silt, stranded debris and sections of the old road emerging from it.
Keep the old survey true to its date and the prison hidden until discovered.

Start with the existing kits (§8 Q10). Reuse ground treatments, vegetation,
timber and masonry across the camp, mine, dam and abbey. The [kit examples](../notes/overworld-exploration.md#a-wetter-vale)
are candidates. Only the server's observations can establish a clue. This
pass leaves terrain costs, passability and discovery rules unchanged.

**Play check.** Compare the same seed and camera positions in the current
Vale (A), under overcast light with damp ground and mist (B), and with the
generated wetlands and flood traces added (C). Check a second layout.
At the overlook, ask where the lake used to reach. On foot, check which
signs the player notices before pressing Alt. Verify that the overview
preserves unknown ground and the recorded routes and discoveries replay.
