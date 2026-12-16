# M6 — The overworld: is where you go next a decision?

**Gate question: is where you go next a decision?** (§8 Q1, settled 2026-12-16) Today a session is one
delve: the title screen, one generated site, an ending, and DESCEND AGAIN throws the hero away and
lays out a fresh site. This milestone asks whether a small hex region with several sites in it, and
a journey between them that costs something, gives the player a choice that matters before they
ever open a door.

**Status:** Draft, 2026-12-16. Chosen as the milestone after M5 by Hampton on 2026-12-16. §8 Q1 to Q8, Q10 and Q11 are
settled; the rest are open, and nothing else here is settled until it says so.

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
overworld/hex crawl"*, and after that the open map for each site (roadmap item 7). The overworld is
also what the campaign layer, fronts and the synthesis agent (roadmap items 4 and 5) need to stand
on: a cleared site has to be a fact in a world before a front can react to it (design §9 *Bounded
sites*).

### The success criterion

> **In a played session, the player chooses between at least two known sites or routes for a reason
> the map gave them, the journey costs something they carry into the next delve, and the session
> still replays identically.**

A second check, added by Hampton on 2026-12-16: **when the session ends, does the player want to
keep exploring this map, and mind that the next one is a fresh seed?** If they do, the region is
working, and it is also the evidence that resume (roadmap item 3, left out of M6 by Q2) is the right
next step.

## 2. What exists today

| Area | Today |
|---|---|
| Session | One generated site per session (`SiteGenerator`, seeded). DESCEND AGAIN starts a new session and a new hero (`WsHandler`) |
| Party state | Hit points, consumable counts (`WorldState.consumables`) and spell slots (`WorldState.spellSlots`) live for one delve |
| Clocks | `Clock` with `ClockScale` `DELVE`, `WATCH`, `FRONT`; only `DELVE` is used, with kinds `LIGHT` and `ALERT` |
| Sites | Five rooms, a tree, one objective, a `Theme` (undead, goblins or beasts), `SiteRules` checked on every one |
| Endings | Extracted with the objective, extracted empty-handed, or lost. The ending page offers DESCEND AGAIN |
| Rendering | One 3D scene, created once (`AGENTS.md` invariant 4). Rooms are placed in one world frame (ADR-0009) |
| Hex art | None in the repo. KayKit hex tile shape is the settled kit (design §14); hex mood-board sketches are on `claude/project-thread-week88` |
| Log | `Event.SCHEMA_VERSION = 10`. Nothing resumes from a log (ADR-0002) |

## 3. The shape of the change (sketch, to be settled by §8)

- **A region:** a small generated hex map, terrain from a closed enum the tileset defines (design
  §9), with a few sites on it and a place the party starts from.
- **The watch loop:** design §9's per-watch procedure, or the part of it §8 Q5 keeps: declare a
  direction, move, an encounter check, a reaction roll, reveal what the hex holds, spend supplies.
  The engine owns every roll and table; the DM narrates what they produced.
- **One hero across sites:** what the party has at the end of one delve is what it walks into the
  next with.
- **A `WATCH` clock**, the second use of the clock primitive (design §9 *One primitive, three
  scales*).

## 4. Recorded and measured

To be written once §8 settles: the events a journey adds (a schema bump), what the harness measures
about a region (delves lost across a run, not per site), and what the gate session records.

## 5. Order of work

To be written once §8 settles. Each phase gets a child bead when it starts.

## 6. What this spec does not build

Proposed, each to be confirmed in §8: resume from a log (roadmap item 3); the campaign layer, fronts
and the synthesis agent (items 4 and 5); a town with shops or an economy; the open map for each site
(item 7); new monster art beyond what `emberdelve-2dk` delivers.

## 7. Risks

- **The overworld makes one sitting longer.** Several delves in one session means a crash or a
  restart loses more, and nothing resumes. §8 Q2 decides whether that is accepted for M6.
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
   snapshotting and schema migration, which roadmap item 3 holds as its own milestone.
   *Pushback:* a region you cannot return to tomorrow can read as a demo, and a crash an hour in
   loses all of it.
   **Settled 2026-12-16:** one sitting. A region lives for one session; resume stays roadmap item 3,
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
   starts from (roadmap item 4's starting zone).
   *Recommendation:* the start hex and three rings around it, 37 hexes. Three sites: two known when
   the party sets out, so the first move is a choice, and one found on the road. The start is a
   safe hex with no shop or services, a stand-in for the campaign layer's starting zone.
   *Pushback:* in 37 hexes the two known sites can sit a few hexes apart, and the choice becomes
   "the nearer one".
   **Settled 2026-12-16:** that size. Hampton added the same day that the region should carry
   authored lore naming required and optional objectives; that is Q11. Whether the generator must make the two known sites differ by
   something the map shows is left to Q5 (signs) and the region's rules when they are written.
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

## 9. Settled answers

- **Q1 (2026-12-16):** the gate question is *is where you go next a decision?*, with §1's criterion.
- **Q2 (2026-12-16):** a region lives for one sitting; no resume in M6.
- **Q3 (2026-12-16):** everything carries between sites; long rest by camping in any hex (a night's
  watches and an encounter check), safe at the start.
- **Q4 (2026-12-16):** 37 hexes (the start and three rings), three sites, two known at the start and
  one found on the road, a safe start hex with no services.
- **Q5 (2026-12-16):** the watch loop is direction, terrain-costed movement, an encounter check,
  a reaction roll, signs a watch ahead and a reveal. No getting lost, no supplies.
- **Q11 (2026-12-16):** hardcoded lore names one required site and two optional ones that help
  there; the `WATCH` clock is a deadline that makes the required site harder when it fills.
- **Q7 (2026-12-16):** two worlds, the region map and the dungeon, each created once and kept
  alive, one shown at a time with a fade between; invariant 4 is amended to match.
- **Q8 (2026-12-16):** the server runs the watch; the DM gains no road tools and narrates only
  eventful watches, with an engine-written line for a quiet one.
- **Q10 (2026-12-16):** hex tiles and the clearing use KayKit pieces first; the project's own look
  replaces them biome by biome, outside M6.
- **Q6 (2026-12-16):** a road fight is a one-room generated clearing with outdoor art (ground and a
  solid edge of trees or rocks), never a crypt room. A friendly or wary reaction means no fight.

## 10. What approving this changes in `AGENTS.md`

To be written once §8 settles. Likely: the current milestone line, the hardcoded-shortcuts table
(rooms, party, sessions), and invariant 4, which becomes "each world is created
once" (§8 Q7).
