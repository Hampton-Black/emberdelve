# Emberdelve — Domain Glossary

The words this project uses, and what they mean. This file is the **vocabulary**; `AGENTS.md` is
the **rules**. Where they overlap, `AGENTS.md` wins.

Use these terms in issue titles, test names, commit messages and prose. Several of the "not this"
entries are listed because the drift caused a real bug.

## The spine

**Event** — the append-only record of something that happened (`dm.model.Event`, a sealed
interface). Every state change is an event. If a change didn't emit one, it didn't happen.

**Event log** — the durable sequence of events for a session (`EventLog`), written as JSONL to
`server/sessions/`. Refused, never upgraded, when its `SCHEMA_VERSION` is older than the build's.

**World state** — the current picture, and *only* ever a fold over the event log
(`dm.state.WorldState`). There is no second write path: no setter, no `put`.
_Not: "the model", "game state object"._

**Session** — one playthrough, from `SessionStarted` to the end of the log. From M6 phase 0
a session can hold several **delves**. The party spawns once and receives its supplies once.

**Replay** — re-running a session file through the engine with no network and no key, expecting
an identical event stream. This is the test harness, not a save/load feature.
_Not: "resume". Nothing resumes from a session._

**Fixture** — a session file kept in `server/src/test/resources/sessions/` that the suite
replays. Regenerated with `./gradlew recordFixture` after a schema bump.

## The turn

**Mechanics pass** — phase 1 of a turn, on `DM_MODEL_TOOLS`. Decides tool calls; any prose it
writes is discarded. This is the phase the <800ms budget applies to.

**Reconcile pass** — the second tool pass, where the narrator's already-written prose is matched
back to world changes. No dice here; the outcome has been narrated already.

**Narration** — the prose the player reads and hears, written by `DM_MODEL_PROSE` on the text
channel with `[[speaker]]` markers. Never a tool call.

**Tool call** — a validated, closed-enum request from the model to the engine. The seven are
listed in `AGENTS.md`. A dropped one is the project's characteristic **silent failure**: the
narration describes something the world never received.

**Fact** — a free-form assertion from the narrator (`assert_fact`, `dm.model.Fact`). The one
place model text enters the prompt. It makes a round trip into the next prompt and reaches no
roll, no legal move and no renderer.

**Directive** — a one-clause instruction the engine leaves for the narrator's next prose call: an
arrival, a sign, a torch relit. Directives wait in the order they were left, and the next narration
spends all of them — except that one left while a fight is already running is dropped. One left by
the action that started the fight is not. Each is about **a room** or about **the party**. A
crossing discards the ones about the room being left, because they have stopped being true, and
keeps the ones about the party, because a sign that is lost is a clock that went quiet.
_Not: a **fact**, which the narrator asserts and the projection keeps for good. A directive is the
engine's, and it is spent once._

**Projection** — the engine-authored markdown block of current state that goes into every DM
prompt (`DmService.worldState`). It **never truncates**, which is its whole point against the
six-turn transcript window. Room facts belong to the current site. Blocks are labelled and
visibly distinct from the prose because the model imitates the shape of what it is sent.
_Not: "the context", which is the projection plus the transcript window._

**Band** — a described state where a number would be read aloud: `barely marked` / `bloodied` /
`badly hurt` / `barely standing` (`BeatRenderer.condition`). One vocabulary, used by both the
combat beats and the projection. The rule that decides band-or-number: **a count that drives a
tool decision stays a count; a count that only describes state becomes a band.**

**Diff** — what the server sends the client after a turn (`dm.model.Diff`, sealed:
`EntityAdded`, `EntityRemoved`, `EntityMoved`, `StatChanged`, `PropRevealed`, `ModeChanged`,
`CombatChanged`). Scoped to the room the party is standing in — a diff never names a room.
The client applies diffs; it never derives them.

**Scene state** — the client's whole current picture of the world (`SceneState`): a `RoomView`
per room it may draw, plus the entities, blocked squares, mode and combat of the room the party
is standing in. *Not: the picture of one room* — it stopped being that when visited rooms stayed
on the board.

**Room view** — one room as far as the client is allowed to draw it (`RoomView`), current or not:
size, floor and wall type, its *current* lighting, exits, visible props, its covered walls, its
origin in the world frame, and whether it has been visited. One shape for every room, because the
shared-wall owner is decided by distance from the entrance rather than by where the party stands.
Entities never appear in one.

**Covered wall** — a perimeter segment a room must not draw, because a room nearer the entrance
already draws that plane (`Rooms.coveredWalls`, shipped as `RoomView.coveredWalls`). Two rooms
joined by a door share the wall it is in, and drawing both is two walls fighting for one depth.
Named per `WallSegment` — a square and one of its sides — never per wall, so a room keeps the
part of its perimeter that overhangs the shared run.

## The world

**Region** — the landscape around a session's three sites. `RegionLaidOut` records the
accepted geography, the sites and the party's starting **survey**. A landmark such as the dam
is part of the landscape. Visiting it keeps the party outdoors.

**Hex** — a six-mile span across the flats of the region map. A **hex step** changes hex
along a traversable route. Opposite banks of one river hex can be two steps apart if the
party has to go upstream and come back.

**Survey** — the geography on the party's map when the expedition sets out. A road on a
pre-flood survey describes its former course. Its present condition is a separate fact.

**Watch** — a unit of expedition time. Ground covered, terrain and first inspections
contribute to the next watch. A camp spends two watches and leaving an optional site
spends one. A sign on the road gives the party one watch to turn away from a meeting.

**Clearing** — the single outdoor room for a hostile meeting on the road or in camp.
The party fights within a solid bank and returns to the same spot on the road.
A clearing has no exits, costs no extra watch and adds no delve.

**Room** — one place, authored (`RoomDefinition`) or generated (`GeneratedRoom`). Terrain
belongs to the room, not to combat — `isObstructed` holds whether or not anyone has rolled
initiative.

**Exit** — a way out of a room (`Exit`, with a `Direction`). Taken via the `use_exit` tool,
which is mechanics-only and withheld in combat.

**Room role** — a room's job in a site (`RoomRole`: `ENTRANCE`, `PASSAGE`, `OBJECTIVE`, `DEPTH`,
`HOARD`). M4 §14's rooms-with-jobs as a closed set, so `SiteRules` can check a site and the dress
pass can be told what it is dressing. Authored rooms carry one in their file; the single
`--generate` room has none.

**Host** — the visible, solid prop a hidden alcove stands behind, recorded on the alcove as
`PropDefinition.host`. The reveal hint names it; `SiteRules` checks the board agrees.

**Lighting preset** — what a room's own fires are doing (`LightingPreset`: `TORCHLIT`,
`BRAZIERLIT`, `DIM`, `DARK`). A fact about the place, not about where the party is standing.
`BRAZIERLIT` is `TORCHLIT`'s air with no wall torches: the room is lit only by fires that stand on
its floor as props. The crypt is the one room that has it. **Folded state, not
authored content**: `RoomDefinition.lighting` is only the initial value, and an ALERT clock
filling puts the party's room's fires out (`fires.to` is always `DARK`). One-way — a room has
exactly two light states, ever, and only goes darker. Each light has one clock: ALERT owns the
room's fires, the torch clock owns the party's light, and a dead torch leaves the room's fires
burning (`emberdelve-ujz`).
_Not: the **render level**, which is a different axis and is about visibility rather than fire._

**Carried torch** — the party's own light, burning in a fighter's hand. The `torch` consumable is
both the spare and the refuel: spending one resets the LIGHT clock, which is how far the torch
currently in hand has burned down. One is lit at session start. It is never a click
target — it is spent from the exploration bar, because a thing at hand height in front of the
camera would shadow the things that do have something behind them.
_Not: a **wall torch**, which is the room's own fixture and belongs to its lighting preset. A torch
is the party's and the fires are the room's, which is why a torch relights nothing._
_Not: a **patrol's torch** either. What ALERT brings in (`PATROL_ARRIVES`, `SOMETHING_WANDERS_IN`)
carries a handheld torch, `Entity.carriesLight`: a small light on that token, and a sign that the
site is awake._

**Party light** — how much light the party is casting (`PartyLight`: `FULL`, `LOW`, `GUTTERING`,
`FAILING`, `OUT`). Folded from the LIGHT clock and never stored beside it, so there is one thing to
keep correct. The five names are that clock's own **sign** names, so what the DM narrates and what
the player sees are the same five words. The level is read from the clock's current segment; a sign
fires only on crossing upward, which is why spending a torch restores the light silently.
On the board it is a pool around the party that shrinks and reddens as the level falls. The dark
past its edge hides but never blocks: stone keeps its outline, a hostile shows only where light
reaches it, and every square is as reachable as it was.
_Not: the **lighting preset** or the **render level**. Those are both about the room; this is the
only one of the three the party carries with them._

**Traversal** — leaving a room and coming back to find it as you left it. The M3 gate.
_Not: "navigation", which was the M1 plan's word for a different, generator-shaped problem._

**Prop** — a thing in a room (`Prop`, with an `id`, a closed `PropType`, and `hidden`).
Revealed with `reveal_prop`.

**Dressing** — a room's words (`Dressing`): its name, overview, sensory line, prop
descriptions, secrets' hints, fire sentences and door signs. Recorded as `RoomDressed` the first
time the party stands in the room. Distinct from a prop: a prop can be addressed by a tool call,
a dressing cannot. The authored site's dressings are its content files; a generated site's are
the **dress pass**'s (`SiteDresser`): one site call, then one call per room in parallel, all
before the site is played. A dressing that fails twice fails the site with a visible error.

**Site dressing** — the site call's words (`SiteDressing`, recorded as `SiteDressed`): the
place's name, a two-sentence premise, and why the reliquary is here. The narrator sees it as
`## The site`. The authored site has none.

**Sign** — a dress-pass sentence on a door with danger behind it (`DmNotes.exitSigns`). Says
something is there, never what or how many. Shown in `## Ways out` while the room behind still
holds occupants it has not released or anything hostile standing.

**Entity** — anything alive or once-alive on the board (`Entity`). Death leaves a body: the
entity stays at 0 hp and the token clamps on its `die` clip. Dead is what the server says now,
never what it once said.

**Party member** — a player character (`PartyMember`). Always a `List<PartyMember>`, even though
there is exactly one. Every action carries an `actorId`.
_Not: "the player" as a singleton in code — the word is fine in prose._

**Clock** — a counter that ticks on a defined unit and fires a table when it fills
(`dm.model.Clock`, design doc §9). LIGHT and ALERT use the `DELVE` scale. The region's
deadline uses `WATCH`. `FRONT` is reserved. A threshold fires a **sign**, the fill fires the
consequence. Diegetic and unlabelled — never a segment counter on screen. Clocks cannot kill.
_Not: the **narration queue**, which the client's code calls `Clock`. Unrelated._

**Consequence** — what a clock's table holds (`ConsequenceId`). A named, pre-validated bundle of
events that already have an `Event` + `Diff` pair, never an effect language: **a consequence may
only do what a tool can already do.** Drawn where a table has several entries, fixed where it has
one — a one-entry table is a fixed consequence and is allowed to be.

**Sign** — a **consequence whose bundle is empty**: what a clock says at a threshold, before it
fills. Engine-fired, table-driven, narrated by the DM. A clock that speaks only at full is a jump
scare; one that speaks every tick is a counter with extra steps.
_Not: a separate kind of thing from a consequence. One enum, one firing path; the bundle is the
only difference._

**Disposition** — how a creature arrives (`Disposition`). `HOSTILE` starts a fight; `WARY` puts
the creature on the board and leaves the meeting open. A consequence **brings something in; it
does not decide how the meeting goes.** The delve-scale ancestor of §9's reaction roll.

**Doubt window** — the run of hit points where surviving the next room is genuinely uncertain
(40–70%). §9's gate is this window containing 5: *"stand in front of a door at 5 hit points and
genuinely not know whether to open it."* Its two owners are independent, and conflating them is
what makes attrition untunable: **the encounter decides where the window sits; max hit points
decide how much bar there is above it.**
_Not: a **band**, which is wound vocabulary the player hears. A doubt window is never spoken and
never rendered — it is a property of the numbers, measured in `docs/evidence/m4-attrition-sim.py`._

**Attrition** — the spending that gives the turn loop something to be about. The engine is the
only thing that can impose it, because **the model always says yes**. Session-scoped, never
room-scoped: hit points that reset at a threshold are not a cost.

**Ending** — how a delve finished (`Ending`: `EXTRACTED_WITH_OBJECTIVE`, `EXTRACTED_WITHOUT`,
`PARTY_LOST`). Descriptive, never a verdict: only `PARTY_LOST` is losing, and leaving empty-handed
is a cautious choice, not a failure. The delve is lost the moment no living party member remains —
there is no downed state in between. All three read the same way — one plain sentence saying what
happened, and a count of what was spent: rooms entered, potions and torches used, fights, and where
the objective ended up. The DM narrates the close; nothing else on screen passes judgement.
_Not: won / lost. Whether a delve went well is the campaign layer's question, not the delve's._

**Region ending** — `RegionEnding.WON` when the party leaves the required site with
its objective, `LOST` when no party member survives. The deadline changes the danger
inside the abbey. An empty-handed extraction leaves the expedition open.

**Delve** — one run through a **site**, from the party's first step inside to its **ending**. The
party carries hit points, consumables, class feature uses, spell slots, loot and LIGHT into the
next delve. ALERT, the objective and what the party has seen belong to the site.
_Not: a dungeon, or a session in general. A delve is bounded, and it always ends._

**Site** — the bounded place a delve runs through: a handful of rooms, one **objective**, and a
**way out**. The entrance is the way out, so a site is walked twice — in, and back. Finite on
purpose: a site that has been cleared is a fact something can later act on, and a hole that goes
down forever never produces one.
_Not: "level" or "floor". Nothing generates downward._

**Way out** — the one exit that leaves the site. Crossing it ends the delve as an extraction, and
whether the party is carrying the **objective** decides which of the two extracted endings it is.
_Not: any other **exit**, which can be crossed back through._

**Objective** — the thing a delve came for. An engine-owned **prop**: it has an id, taking it is an
event, and the way out checks for it. There is exactly one, and the narrator is told not to invent a
second. Something worth more may sit deeper, and that is the greed decision.
_Not: a **fact**. An objective the narrator asserted would be a copper key — durable, consistent,
and with nothing on the board behind it._

**Rest** — the pressure valve: an action that trades clock segments for hit points. Allowed only in
a room with no living hostile, it ticks LIGHT and ALERT one segment and restores a fixed amount.
Never a roll — how much you recovered is not a question the DM answers.
_Not: a free reset. Healing is scarce because the model always says yes._

**Camp** — a long rest outdoors. One night restores living party members' hit points,
class feature uses and spell slots. The party keeps its remaining light and consumables.
Only the starting hex guarantees a safe night. An interrupted party fights with its
current resources. Survivors finish the night before recovering.

**Square** — one grid cell (`Square`). Distance is **Chebyshev everywhere**: a diagonal costs
one. Two metrics in one combat system is how "why can it hit me from there" starts.

**World frame** — the single coordinate space every room is placed in, anchored at the entrance
(`Rooms.origins()`, `RoomOrigin`). The entrance is at `(0, 0)` and never moves; a room's origin is
composed breadth-first from `RoomOutline.beside` offsets, server-side, so there is one
implementation of the arithmetic and it is testable without a renderer.
_Not: "the offset", which was the one-hop, party-relative thing this replaced._

## The table

**Table** — the client-side owner of game state (`godot/autoload/table.gd`). Chrome and World
both subscribe to it. Game state never lives in a `Control` or a `Node3D`.

**Chrome** — the 2D UI layer: transcript, roll log, hit points.

**World** — the 3D scene. One scene, created once.

**Token** — a KayKit figure on a base representing an entity (`godot/world/tokens/token.gd`).

**Render level** — how much of a room is drawn (`Room.Level`): `LIT` for the room the party is in,
`DIM` for one they have visited and left, `BLACK` for one only ever glimpsed through a doorway.
Chosen by a single policy function, `Room.level_for`. Only a `LIT` room contributes lights, which
is what keeps `MAX_TORCH_LIGHTS` a per-room budget however far the dungeon runs.
_Not: the **lighting preset**, which is what the room's own fires are doing. The name collision on
`DIM` is real and the axes are independent — a `LIT` room can be `DARK`._

**Narration queue** — the ordered queue that speaks one line at a time, in arrival order
(`godot/autoload/clock.gd`, so the code calls it `Clock`). `Clock.hold` is what gates the
transcript behind a dramatic roll.

_Not: "the clock", which is the delve-side counter below. The two are unrelated; the name
collision is in the code, not in the domain._

**Dramatic roll** — a roll that animates, decided by `isDramatic()` and keyed off *purpose*, not
off who rolled. Attacks, saves and skill checks throw; damage and initiative go to the log.

**Roll result** — `RollResult`, whose `faces` is a `List<Integer>` and stays that way. Crits key
off the natural d20, not the sum.

**Beat** — a deliberate pause carrying meaning: the server's `BEAT_MS` between "it reaches you"
and "it hits you", `IMPACT_BEAT_MS` before the swing, `IMPACT_SECONDS` before what the swing
causes. A beat is the DM's timing, not the renderer's.

**Stinger** — a layered sound event: a transient over a weight. Scheduled on the audio clock,
never with a timer.

## Process words

**Gate** — the question a milestone has to answer in played sessions, recorded in
`docs/milestones/m*-evaluation.md`. A gate is passed or not; it is never partially passed.

**Invariant** — one of the ten numbered rules in `AGENTS.md`. Each is expensive to unwind. They
are not style preferences.

**Shortcut** — something deliberately hardcoded, listed in `AGENTS.md` with the gate that retired
it or the reason it's still in force. A shortcut is not technical debt; it's scope.

**Anti-goal** — a thing not to build yet, with the milestone that changes the answer.
