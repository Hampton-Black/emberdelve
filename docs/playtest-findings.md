# Playtest findings

What play has turned up, dated, with what was done about it. Moved out of `AGENTS.md` on 2026-12-14
(`emberdelve-v5o`). These are observations, not rules: when a finding hardens into a rule it moves
to `AGENTS.md`, an ADR, or the subsystem note in `docs/notes/` that owns it, and the line here says so.

Each milestone evaluation's own "carried out" section (`docs/milestones/m<n>-evaluation.md`) is the
full list for that gate. This file is the running log across gates. Open work lives in beads, not
here: a finding that needs doing gets a bead, and its id goes on the line.

New findings go at the top of the section they belong to, with the date and the session file that
shows them (`server/sessions/…`, copied into `docs/evidence/` if it is worth keeping).

## M6 Drowned Vale

**2026-12-24 · Corwin’s three-site expedition (`emberdelve-m6o.30`).**
Hampton [won with all three objectives](evidence/m6/phase-4-corwin-glm.md).
The [recorded session](evidence/m6/20261225-032354-b85d84e0.jsonl)
matched all 2,840 compared events on replay. Every entrance had its
descriptions ready. Walking took 405–407 ms from the click. Following
Snikkit through the south door restarted combat in 1.09 ms (2217–2223).
The narrator recognised his body after the kill (2250), kept Corwin
alone and confirmed the contract only after extraction (3190–3193).

GLM Flash’s median combat reply took 1.005 s against DeepSeek’s
1.284 s. One kill took 12.523 s. The abbey opening took 17.944 s to
first token while Corwin was already free to move. After the long rest,
1,672 characters of planning text went to the journal and voice
(2320–2322, `emberdelve-26g`). Replaying the camp order at 2305 with the
recorded replies now gives the bell and the written recovery line.
`ExpeditionTest` also feeds the planning text into the
[road narration check](notes/voice.md#on-the-road) on its own and after
valid sentences. The mine supplies and the narrated
contents of Varr’s pouch also need a check against the actual pickups
(`emberdelve-tmy`). A return description broke off at 3189
(`emberdelve-ft9`).

**2026-12-24 · First sight to first step (`emberdelve-77c`, `emberdelve-b7q`).**
Across [Corwin](evidence/m6/phase-4-corwin.md), [Isolde](evidence/m6/phase-4-isolde.md)
and [Wren](evidence/m6/phase-4-wren.md), the five entrances came into view
31–125 seconds before their last inspection. Wren also saw an abbey she
never entered. The [scripted comparison](notes/latency.md#dungeon-crossings)
used a 1.5 s room pass. Starting it at first sight brought the first
abbey click to walking from 1.95 s to 0.41 s. Corwin’s live check is above.

**2026-12-24 · Shared travel controls (`emberdelve-yya`).**
After [Corwin’s expedition](evidence/m6/phase-4-corwin.md), Hampton asked
for familiar controls on the road. In the [scripted comparison](evidence/m6/phase-4.md#shared-travel-controls)
Wren opened the dungeon’s journal at the paw prints. The sign, subtitle
and travel actions stayed visible. Both window sizes reached extraction.
The next live playtest will check how the layout reads while walking.

**2026-12-24 · The commission and inspections (`emberdelve-s3j`, `emberdelve-foh`).**
[Corwin’s first expedition](evidence/m6/phase-4-corwin.md) began with a
silent card. `ExpeditionTest` repeated his 18 inspection orders from the
recorded positions. Fourteen new readings matched their cards. The three
revisits and the second copy of the branch directions stayed quiet
(`emberdelve-m6o.23`). In two branches from line 415, four extra steps put
the bat meeting on the bundle inspection. A friendly bat and a new sign
preceded the reading. A hostile bat left the note in the journal and had
the only spoken line before initiative.

`test_expedition.gd` held a sentence open while the player inspected and
walked. With voice off, the same test file caught a request to prepare
speech. The queue now skips that request. The keyless Godot expedition
checked the commission, Nell’s message and the abbey card in the journal.
All 687 compared events matched on replay. The [readings](notes/voice.md#the-commission-and-inspections)
still need a listen in play.

**2026-12-24 · Nell’s white marks (`emberdelve-4ny`).** In
[Corwin’s expedition](evidence/m6/phase-4-corwin.md) the oilcloth note
at 418 promised marks missing from all five mine rooms. Rendering that
survey again shows stripes at the north door twice. At the
[fork](evidence/m6/mine-white-marks.png) (508) west still leads towards
the hoard. North leads to the [striped chest](evidence/m6/mine-equipment-cache.png)
(726). `ContinuityTest` checks the chest at 713, its removal at 728 and
the surviving paint back at the fork at 733. `SiteDresserTest` followed
the paint on region seeds 1–60, covering all four directions and routes
of one and two doors. `ExpeditionTest` enters before reading, then reads
the note, leaves the bundle and returns. Live narration still needs a listen.

**2026-12-24 · Narration continuity (`emberdelve-isc`, `emberdelve-43t`,
`emberdelve-3w5`, `emberdelve-efb`).** `ContinuityTest` folds
[Wren’s expedition](evidence/m6/phase-4-wren.md) up to the escape, the
pickup, Rizzle’s fight and the return to the cache. Pock is dead at the
pickup. Rizzle is the sole opponent beside Tatter’s body. The closed chest
and the original description of untouched stores are gone on return.
`ProjectionTest` also covers the authored chapel.

In [Corwin’s expedition](evidence/m6/phase-4-corwin.md) the first watch
in camp supplied “You leave the trail behind” to the narrator (822–831).
The cue now says the party camps clear of the trail. The watch and the
sign at 1399 identify Corwin as the only traveller. At 2233 the narrator
gets an open contract, including through the next search. The test checks
both death inside and the recorded extraction at 2259.

The comparison counted solo rests in `docs/evidence` and `server/sessions`
once per session filename. It looked for the hero’s name in narration
between `Rested` and the next action. GLM named the hero in 3 of 14 rests
across 10 sessions. Opus did so in 0 of 8 across 6. Naming alone does not prove
a perspective slip. Two of the three followed Arcane Recovery, whose cue
named the wizard separately. `ExpeditionTest` repeats the rest at 678 in
Corwin’s Vale session and checks the second-person cue for the recovered
level 2 slot. [ADR-0008](adr/0008-model-picks-come-from-played-sessions.md)
estimated Opus at about $2 per hour of play. These logs have no comparable
GLM billing data. The model choice is unchanged.
The [new cues](notes/voice.md#who-and-what-is-here)
and speaker assignments have automated coverage. Fresh prose and journal
wording still need a played check.

**2026-12-24 · Pursuit and retreats (`emberdelve-c2p`, `emberdelve-b6r`).**
`StanceTest` tries the live crossing at the recorded positions of
[Snikkit](evidence/m6/phase-4-corwin.md) (582, 698),
[Skreel](evidence/m6/phase-4-isolde.md) (830, 854) and
[Pock](evidence/m6/phase-4-wren.md) (667, 888). Each living escapee joins
one initiative roll, including when ALERT brings a patrol. Pock’s body
at 888 starts no fight. The original recordings still replay as played.

`ExpeditionTest` resumes the checks from the positions before Corwin’s
turns at 562 and 1649. The narrator names the west door Snikkit used.
Greyfang falls back, then the graze from Fire Bolt kills the wolf before
the road returns. The [scripted camp fight](evidence/m6/expedition-victory.png)
checks the caption and the return with speech off. A held test voice checks
the order of the final line, board change and next introduction.

**2026-12-24 · Wren tests short combat introductions (`emberdelve-m6o.29`).**
Hampton [played the mine](evidence/m6/phase-4-wren.md) and reported that
combat started much faster. In four fights where an enemy went first, the
median time from `CombatStarted` to its first action was 6.44 s, down from
31.43 s in Isolde’s three. Estimated median opening speech fell from 26.50 s
to 3.15 s. DeepSeek’s 12 combat replies reached their first token in a median
0.86 s against Gemini’s 1.45 s over 20 replies. The DM had Pock lift the
chest after he died and treated Tatter as alive during Rizzle’s fight
(`emberdelve-43t`). All 1,209 compared events
[replay](evidence/m6/20261224-233038-062422b4.jsonl).

**2026-12-24 · Isolde walks while the DM speaks (`emberdelve-m6o.27`).**
Hampton [played the prison and abbey](evidence/m6/phase-4-isolde.md) and
reported that walking during speech felt much better. All 1,197 compared
events [replay](evidence/m6/20261224-223250-48376849.jsonl). Isolde took
three steps before the DM described the wolf tracks and moved before the
first line on seven of ten dungeon arrivals without combat (`emberdelve-zlr`).
In the three fights where enemies won initiative, their first moves took
29–39 seconds while the opening description played (`emberdelve-77c`).
Skreel fled, survived and drew no initiative on return (`emberdelve-c2p`).

**Combat introduction follow-up, 2026-12-24 (`emberdelve-m6o.28`).**
`CombatIntroductionTest` fed the four recorded dungeon introductions back
through the [new speech selection](notes/voice.md#combat-introductions).
All four needed the roster line. The original 404, 545, 441 and 267 characters
stayed in the journal. The spoken lines were 16, 24, 18 and 20 characters.
The old return at line 1261 ended at “clutching a notched” (`emberdelve-ft9`).
The test measures the handling of the old replies. [Wren’s run](evidence/m6/phase-4-wren.md)
measures the new prompt and time to initiative with live speech.

**2026-12-24 · Corwin’s first live expedition (`emberdelve-m6o.26`).**
Hampton [played the mine and abbey](evidence/m6/phase-4-corwin.md) and won
after the bell. All 2,027 compared events [replay](evidence/m6/20261224-203643-17ed2e34.jsonl).
The first sign took 14.65 seconds to reach narration while movement appeared
stuck (`emberdelve-zlr`). In the hoard, initiative started in 7.5 ms but the
first enemy moved after 53 seconds (`emberdelve-77c`). The entrance click
and time to control still need separate measurements.

**Movement follow-up, 2026-12-24.** `ExpeditionTest` replays Corwin's session.
With a deliberately stalled narrator it also checks that a sign shows up,
the party can head back and late prose cannot enter the next room.
`test_expedition.gd` and `test_overlay.gd` hold the voice mid-sentence to check
the journal, walking and combat hand-off. See [voice](notes/voice.md#on-the-road).
Isolde’s expedition above was the first live test of the change.

Hampton liked seeing wounded enemies change tactics. Snikkit’s second
escape left a live goblin in a visited room without triggering initiative
on return (`emberdelve-c2p`). Greyfang’s retreat and death looked like an
escape (`emberdelve-b6r`). Nine of eleven goblin attacks used shortbows.
The weapon shown and spoken did not match (`emberdelve-m5k`).

Nell promised white marks that were absent inside the mine (`emberdelve-4ny`).
The narrator invented two companions (`emberdelve-isc`) and closed the contract
before extraction (`emberdelve-efb`). A return line ended at “Somewhere behind”
(`emberdelve-ft9`). Hampton suggested a spoken brief and clue readings
(`emberdelve-s3j`), shared travel controls (`emberdelve-yya`) and a later
backdrop pass for clearings (`emberdelve-1yt`).

**2026-12-24 · The first integrated expedition (`emberdelve-m6o.5`).**
The first automated Godot run reached extraction but tried to give the
completed site's row an empty node name. The ledger now names that row for
the site. `test_expedition.gd` checks both the displayed list and the row names.
The [recorded run](evidence/m6/phase-4.md) includes a camp interruption,
an empty-handed exit, extraction and a fresh hero selection.

**2026-12-24 · Recovering after a camp attack (`emberdelve-m6o.4`).**
In the [moonlit fight](evidence/m6/cart-camp.jsonl) Roderick reached 12 HP
and spent Action Surge. He recovered both HP and the feature at dawn. The
fight took four combat rounds inside a two-watch night. `WatchLoopTest`
checks the fold just before and after `Camped`.

**2026-12-24 · The edge of a clearing (`emberdelve-m6o.4`).**
In the [cart road trial](evidence/m6/phase-3.md), flattening the nearest
trees left broad discs across the foreground. Shrinking the canopy in all
three axes left a continuous bank of stones visible from all four combat
corners. Clicks on the rocks at the left and right ends produced no move
or exit. The [recording](evidence/m6/cart-road.jsonl) includes the fight
and the first three steps after it.

**2026-12-23 · How wet should the Vale look? (`emberdelve-m6o.24`).**
After the [seed 6 walk](evidence/m6/region-stories.jsonl), Hampton suggested
trying darker, greyer wetlands and expanding the reusable environment kit.
In the [mine comparison](evidence/m6/vale-camp6.png), the observation
describes paw prints in mud while the ground looks dry and sunlit.
On 2026-12-24 Hampton chose [option C](notes/overworld-exploration.md#a-wetter-vale).
Phase 5A adds overcast light, generated wetlands and traces of the receding
flood. Phase 5B follows with the first regional creatures (`emberdelve-m6o.11`).

**2026-12-23 · A reason to return to the shore (`emberdelve-m6o.10`).**
Hampton [walked to all three entrances](evidence/m6/phase-1d.md#hamptons-walk)
on seed 6. He said that exploration felt rewarding and the clues suggested
a further site where the missing crew might be. He already wanted to find
the prison. After passing one square outside its discovery range, he
returned from the abbey to follow up on the dam sketch or the steps.
He identified the site on his 749th step. The [recording](evidence/m6/region-stories.jsonl)
preserves what the party actually inspected. The crew's whereabouts are
Hampton's theory.

**2026-12-23 · The same directions three times (`emberdelve-m6o.23`).**
Reissuing the [recorded orders](evidence/m6/region-stories.jsonl) produced
the same sentence on spotting the bell stones at step 52, inspecting them
at 60 and inspecting the crossroads at 67. Each inspection cost six units.
Keep the passing cue and give the two stops different details about the road.

**2026-12-23 · Through the dam wall (`emberdelve-m6o.21`).**
On the [second regional walk](evidence/m6/region-dam.jsonl) Hampton
followed the shore to the dam and walked through the masonry. He inspected
the dam at step 162 and the abbey at step 352. The old survey with moving
fog looked good to him for now. [Checking the recorded steps in Godot](evidence/m6/phase-1c.md#the-dam-road)
placed the party inside the wall on three steps. The server marked those
squares as paved road. In [phase 1D](evidence/m6/phase-1d.md) the server
reserves two rows of stone and sends their location to Godot. Testing the
same 701 foot positions against the new meshes found no overlap. A separate
walk visited the three affected squares, inspected a sluice wheel and
continued along the road.

**2026-12-23 · A softer edge to the survey (`emberdelve-m6o.20`).**
After comparing grey terrain and fog, Hampton preferred fog over unknown
country and faded colour in the nearby woods. He wanted more texture and
subtle movement. The [new fog pass](evidence/m6/survey-mist.mp4) keeps the
survey lines still while the mist curls over the terrain.

**2026-12-23 · A glimpse of the flood on M (`emberdelve-m6o.19`).**
Hampton asked to try grey terrain after the fog pass. In the
[scripted comparison](evidence/m6/phase-1c.md#grey-terrain-comparison)
on seed 6, showing today's lake in grey exposed the flooded road before
the first step. The playable trial keeps the shoreline off the old survey
until the party sees it. Whether the visible tree line gives away too
much of the approach still needs a walk.

**2026-12-23 · The lake and the mine detour (`emberdelve-m6o.9`).**
On the [first regional walk](evidence/m6/region-play.jsonl), the lake drew
Hampton's eye first. He followed the bridge road and took a detour towards
the mine after noticing clues. On seed 6 at 96 squares he inspected the
broken bridge at step 192, the cart tracks at 219, the camp at 255 and
the mine at 321. He went on to find the ford, tower and abbey. He preferred
the earlier view of the actual terrain on M and wanted to keep the survey
lines with heavier fog over country the party knows little about.

**2026-12-23 · Five crossings on foot (`emberdelve-m6o.8`).**
Hampton didn't notice any change of hex on the [seed 6 walk](evidence/m6/vale-play.jsonl)
at 96 squares. The recorded positions cross the shared edge three times on
Ridge road and twice on River walk. He reached the tower by the ford.
He noticed awkward diagonal detours around some objects (`emberdelve-m6o.16`)
and slopes with open sides above large bodies of water (`emberdelve-m6o.17`).
The route issue still needs diagnosis. Try a cliff face where a high bank
meets the water. Both are for a later polish pass.

**2026-12-22 · The view from the road (`emberdelve-m6o.8`).**
On the scripted [seed 6 approach](../server/src/test/resources/sessions/vale-ridge.jsonl),
trees obscured the party at the fork and screened the reservoir. The generator
now thins trees along the sightline and starts the descent earlier. The client
fades whole foreground trees. The [river walk](../server/src/test/resources/sessions/vale-river.jsonl)
initially framed the bridge with the tower off screen. The starting view now
includes the tower, and the near wall cuts away when the party reaches it.
The [recorded runs](evidence/m6/phase-1b.md#recorded-walks) include the
updated views. The first player impression is recorded above.

## M6 woodland

**2026-12-22 · Two squares worked on the next walk (`emberdelve-m6o.15`).**
Hampton was happy to keep the upper-right compass and wider arrival radius
for now. On seed 7 at 96 squares, the party marked square 4556, cleared
it two squares away at 4362 and kept walking to 4459. The local session
`server/sessions/woodland/dbd86fb1-59ae-453e-9c28-2c8fb6981151.jsonl`
records the steps and the clear.

**2026-12-22 · The pin on the watchtower (`emberdelve-m6o.15`).**
Hampton chose the persistent upper-right compass and liked the arrival
animation. In the [seed 7 walk](../server/src/test/resources/sessions/woodland-tower.jsonl)
the last mark landed on a solid tower support at square 2564. The party
inspected the tower and finished one square away at 2661 with the pin still
active. Replay preserves that outcome. New walks clear a visible pin within
two squares on the same side of a barrier, including on a pass by the spot.
The [pulse](evidence/m6/woodland-arrival.png) stays at the marked spot.

**2026-12-22 · The compass returned while idle (`emberdelve-m6o.14`).**
The client for the [compass walk](../server/src/test/resources/sessions/woodland-compass.jsonl)
logged repeated `1001 Connection Idle Timeout` warnings. Reconnecting rebuilt
the scene and showed the on-cue compass again. Socket events are absent from
the journey log. `WoodlandTest.replayTheCompassWalk` checks the final position,
time, inspections and cleared waypoint. The [idle exercise](evidence/m6/woodland.md#what-the-automated-runs-cover)
reproduced the disconnect while waiting with a nearby waypoint. `WoodlandDemo`
now keeps the local socket open through pauses and stops the server when
the Godot window closes.

**2026-12-22 · Spotting the waypoint on approach.** After trying the compass,
Hampton suggested the upper right for the persistent version and a floating
marker nearby. He chose automatic clearing with a short visual cue on arrival.
The local log `server/sessions/woodland/c5738285-3fc3-406c-a798-26656f5a38ae.jsonl`
records waypoint changes and manual clearing. The layout feedback comes from
Hampton. The [revised study](evidence/m6/woodland.md#comparing-the-compass)
tries both positions and an arrival pulse (`emberdelve-m6o.13`).

**2026-12-22 · The first walk through [The Borrowed Light](evidence/m6/woodland.md).**
Hampton said the on-foot view and feel matched what he had in mind. He especially
liked the M overview and wants to consider that look, possibly simplified, for the
region. M currently shows one hex. A whole region in this style remains untested.

The local log `server/sessions/woodland/e876a9f6-114f-4c4d-97d9-d1a01e687d5c.jsonl`
records all seven landmarks inspected on seed 7 at 96 squares. On seed 9569781
at 96 squares, Hampton inspected the lantern and ford without inspecting the bridge.
At 64 squares on the same seed he inspected the bridge before the lantern and ford.
These are orders of inspection from the log. They do not tell us what he noticed first.

**Later polish (`emberdelve-m6o.7`).** Keep the trees, rocks and other dressing.
Hampton disliked the tiled look of the ground and the circular cutout in front of
the figure. Keep the party visible when scenery gets in the way. The treatment
is open. Keep the greying and mist, with room to refine them. These visual
observations come from Hampton's report. The log does not record the camera.

## Leaving a site

**2026-12-19 · The last voice acknowledgement raised an error toast.** After each extraction
in [two delves](../server/src/test/resources/sessions/two-delves.jsonl), the keyless server
answered `spoken` with “The delve is over.” The session records the extractions. The error
was visible on the socket. `emberdelve-rod` fixed this in `WsHandler`. The wire test
`CloseOnWireTest.finalVoiceAcknowledgementIsNotAnAction` checks that the acknowledgement is
silent and rest is still refused.

## Exploration movement

**2026-12-18 · A small increase after the second run.** Roderick's longer moves
still felt slow to Hampton. `emberdelve-lll` raised the run multiplier from 2 to 2.25.
Two live client runs against a local scripted server on seed 732734247 used
the same routes with voice and DM off. Counts are rendered frames at 30 fps
with `Token.walking()` true, excluding dice, narration and attack animations.

| Route | 2× | 2.25× |
|---|---:|---:|
| Two-square walk from (7, 1) to (7, 3) | 61 | 61 |
| Four-square run to (7, 7) | 60 | 54 |
| Fighter in combat to (5, 4) | 58 | 52 |
| Skeleton in combat from (1, 8) to (4, 5) | 64 | 57 |

Both skeleton strikes started after travel ended. The comparison measures time.
The player has yet to judge the new pace.

**2026-12-18 · Long walks felt slow.** In [Corwin's delve](evidence/m55/20261218-161124-7e7ba74b.jsonl)
16 of 40 exploration moves spanned at least four squares. The median straight-line distance
between recorded endpoints was 3.16 squares. Redirects and detours change what the player
actually sees. In a separate Godot comparison on that seed, the wizard covered (9, 7) to
(2, 7) in 210 frames with `Walking_A` and 105 frames with either `Running_A` or `Running_B`
at 30 fps. The comparison let the move finish. In play Hampton redirected it after about a
second. Hampton chose Running A (`emberdelve-0oi`). On the same seed with scripted
dice the fighter walked two squares, ran four, then ran in combat. The skeleton
finished its run on frame 412, the attack die appeared on that frame and the swing
began on frame 475 (`emberdelve-rcf`).

**2026-12-18 · Floor clicks looked like teleports.** Hampton reported that exploration
moves ended almost immediately. The long click in
[`tiled-entrance.jsonl`](../server/src/test/resources/sessions/tiled-entrance.jsonl)
used the combat slide, capped at 0.75 seconds. After `emberdelve-qg2`, a live Godot
run on the same seed (`318242053`) took 85 frames at 30 fps from (12, 1) to (10, 3).
A second click redirected the fighter mid-stride. The walk from (7, 10) to (7, 12)
went around the sarcophagus in 121 frames.

## M5.5 camera playtest

**2026-12-18 · The Fox Vigil after the placement fix.** On seed 159595563 the
recess now sits on the north wall at (6, 15) beside the pot. In seeds 1–200
interior alcoves fell from 341 of 1,000 to zero (`emberdelve-3xb`).
The [full](evidence/m55/fox-vigil-wall-cache.jpg) and
[public](evidence/m55/fox-vigil-wall-cache-public.jpg) views show the same
search before reveal, with the bag and SIGIL, and after pickup. These are
reconstructions with a scripted marker on the new square. The bag was selectable
at nine bearings in each build. Returning left the sill empty.

**2026-12-18 · Jorvan Ethric Tomb-Hall.** Roderick extracted with the objective
and a coin bag in [seed 159595563](evidence/m55/20261218-172932-044c3c6d.jsonl).
Hampton found the door markers and name tooltips helpful, used orbit and zoom to
inspect the room and reported no camera frustration. Running was a big improvement
and still felt a little slow (`emberdelve-lll`). The [gate review](milestones/m5.5-evaluation.md)
records both runs, the picking checks and a reconstruction of the floating alcove.

Hampton wanted the statues to stand taller beside a character. The [matched views](evidence/m55/statue-scale.jpg)
place Roderick beside each statue in the same generated rooms, with the previous
scale above and the larger scale below. All three still fit one square and fade
when they obscure him in exploration and combat (`emberdelve-m55.22`).

In The Fox Vigil, 16 against DC 15 revealed the alcove and bag beside the chair,
one square away from the wall (`emberdelve-3xb`). Hampton suggested putting the
bag on the table. After he took it the SIGIL still described a full recess but
inspection correctly narrated it empty (lines 241–249, `emberdelve-iqn`).
He also noticed lit wall fixtures in a room he heard described as dark. The
standing lantern and wall fires have different descriptions (`emberdelve-mal`).
Old Tamsin passed four Undead Fortitude saves in succession. The two sentences
at lines 123–124 repeated verbatim at 135–136 (`emberdelve-3o6`).

**2026-12-18 · Jornev Trench-Grave Below Hallow.** At `3d625d2`, Hampton played
[seed 732734247](evidence/m55/20261218-161124-7e7ba74b.jsonl) as Corwin. He said the exploration
camera and subtle backdrop “definitely felt more like a place I went into rather than
a diorama.” He explored all five rooms, crossed back through the entrance, aimed Burning
Hands and Shatter at Brakk and escaped with the reliquary and gold chest. The server
refused one move onto the hoard pillar at (2, 5) after the chest pickup. Hampton confirmed
he clicked the pillar accidentally and the refusal was correct. This is one site toward
`emberdelve-m55.6`.

The bookshelf Investigation succeeded with 15 against DC 10. Reconcile anchored the
unfinished tally to the bookcase and put a SIGIL on the same square. Hampton noticed
the purple marker and inspected it (lines 17–34). On the return the narrator remembered
the empty spot where the reliquary had stood and the fox from the opening. The narrator
also treated Corwin as a companion during a solo rest (line 82, `emberdelve-isc`) and
ended an arrival sentence on “scimitar low and” (line 225, `emberdelve-ft9`).
The return lines total 273 characters. `SentenceCap` can stop at a word break near
`DmService.RETURN_MAX_CHARS` (280). The original stream is unavailable. This session
records `glm-5-3-flash-uncensored` for prose. Hampton had not noticed the perspective
slip with Opus 5.5 and suggested comparing quality and cost across played sessions.
The discovery epic `emberdelve-iqn` takes the unfinished tally as its example.

**2026-12-17 · Surroundings in motion.** Hampton liked the added depth while
orbiting in exploration. The backdrops looked a little strange in the orthographic
screenshots. The live [surroundings preview](evidence/m55-surroundings.md) covered
the Abyss, Buried Crypt and Sunken Vault. Sessions included seed `769585918`
(`20261218-032335-38ab45d7.jsonl`), `39850017` (`20261218-033748-708376a3.jsonl`)
and `246339379` (`20261218-034307-dbfeb175.jsonl`). The client handled backdrop
selection and camera movement locally. Hampton suggested trying quiet sounds,
small movements and particles later. Those ideas are tracked in `emberdelve-b6t`.

**2026-12-17 · Keep option 4 for now.** Hampton reported that the transition into
orthographic combat felt good after playing with perspective exploration. The local
playtest logs under `server/build/reports/camera/zoom/sessions/` recorded one fight and
two area casts on seed `948922094` (`20261217-214029-66a27ea9.jsonl`) and four fights on
seed `980636947` (`20261217-214413-d2373a67.jsonl`). Camera motion itself is local to
the client. This feedback covers the [hybrid camera](notes/camera.md). The surroundings
still need their own playtest after exterior dressing lands.

## Since fixed — kept because the reasoning survives the fix

**2026-12-17 · Steps and candles across the entrance.** Seed `318242053` had one candle
prop. Rendering the recorded 15 × 16 entrance produced 191 more groups from the decorated
floor mesh. Aligning the wick tips to the grid dropped the stone by 0.3115 world units.
`emberdelve-m55.7` aligned the paving and removed the decorated mesh. The played log
`20261217-060719-f0b808d3.jsonl` is now
[`tiled-entrance.jsonl`](../server/src/test/resources/sessions/tiled-entrance.jsonl).
The [room interiors note](notes/room-interiors.md) covers the related wear and placement changes.

**The player's dialogue was the model's to write, in the end.** It was listed here as a defect —
the prose model putting words in the player's mouth, which `dm.md` forbade outright. The rule was
wrong, not the model: a DM voicing a player's shouted taunt is a DM doing its job. `dm.md` now
says the player's *voice* is the narrator's to use while their **decisions** and **feelings** stay
untouched, which is the line that actually matters. What remains is the parser problem this
created — an unmarked quotation has to be guessed at, and the guess is now conditioned on whether
the player's own sentence says they spoke.

**A dead player character used to be only a dropped token.** Combat ended, the mode pill flipped
back to EXPLORATION, and nothing said what had happened — with the input box refusing text and the
board refusing clicks, that reads as a crash rather than a death. `ui/Defeat.tsx` was that mark
for a death. The ending page is that mark now, for all three endings — extracted with the
objective, extracted empty-handed, and lost. DESCEND AGAIN throws the session away and lays the
site out again, which is what restarting the process did, without the terminal.

**The opening used to be silent on a cold load.** Browsers gate audio behind a user gesture and
the narration arrived before the player had made one, so the DM described the room to a page that
could not make a sound. Fixed definitively by the title beat rather than by a patch: `ui/Title.tsx`
sends `begin` from inside the click that unlocks audio. See *The opening* in `docs/notes/voice.md` — the ordering
inside that handler is the whole mechanism.

## Known, unfixed

**Attacking during an enemy-turn narration drops the kill's own narration** (`emberdelve-ftv`). The
fight stays correct and goes silent, which reads as the DM losing interest. The window is about a
second and a half. Decide whether the board locks during narration or the beat queues.

**The narrator can describe a world change nothing can back.** A player asked for the skeleton to
become "an immense, steaming hotdog" and the narrator obliged; there is no transformation tool, so
the reconcile pass correctly declined to invent a mechanism and the skeleton went on fighting.

*Partly answered by M2.* `assert_fact` now records assertions the board cannot hold, so the DM at
least stays **consistent** about its own hotdog rather than forgetting it next turn. What it
cannot do is make the board agree. The M2 gate produced the same class of thing with a straight
face: a copper key in a lamp's fat, asserted, durable, and turning a lock in a door that still
cannot open (`m2-evaluation.md` §4). The M3 session did it again: breathing inside a shut
sarcophagus, never spawned (`m3-evaluation.md` §4).

## Carried out of M2 — findings, not tasks

The full list is `docs/milestones/m2-evaluation.md` §8. The ones that will bite first:

- **Talking to yourself can start a fight.** A spoken aside on turn 11 of the gate session had the
  mechanics model spawn Vessk and call `start_combat`. The two-failure escalation rule in
  `dm-tools.md` is doing that. It ate the parley the session needed. Did not recur in the M3
  gate session (no spawn, no `start_combat`, no `use_exit`).
- **`roll_check` twice on one action** still happens despite the tools prompt. M3 turn 1 did it.
- **Grid coordinates leak into `## Established`** (`alcove at (9,6)`). They will be read aloud the
  moment a writer is sloppier than Gemini, against the standing "never say a grid coordinate" rule.
- **Invented content is now durable**, which is the spine working and a content problem. The north
  door opens now; the copper key is no longer a slab that cannot move. Invented lanterns still
  travel (`m3-evaluation.md` §4).

## Carried out of M3 — findings, not tasks

The full list is `docs/milestones/m3-evaluation.md` §8.

- **`reveal_prop` can beat the sentence** (`emberdelve-ecp`; still true at M4, `m4-evaluation.md`
  §8). A look-around was enough to put the gallery niche on the board before the prose named it.
- **Authored secrets still have no spawn.** Listening at the lid produced a fact and no skeleton.
  M4 kept the crypt's skeleton a model decision behind the lid (`m4-evaluation.md` §8).
- ~~**Dark neighbour unread.**~~ **Read on 2026-09-07, and DIM stands** — see the playtest section
  below. Kept as a line because the reason it sat unanswered for a day is worth remembering: a
  headless gate cannot settle a question about what something looks like.
- **Generated rooms have nothing to find** (spec §12a). `PropPlacer` marks nothing hidden, so
  `reveal_prop` is never offered. A generated room has no alcove and no niche. The wrong fix is
  free-form dress-pass secrets with no mechanism; the right fix is hidden props the generator
  already knows how to place.

## Carried out of M4 — findings, not tasks

The full list is `docs/milestones/m4-evaluation.md` §8. Playtest leftovers are standalone beads,
not children of the epic.

- **The doubt window was never reached, and spec §11 criterion 3 is not met.** The lowest HP at
  any door was 10; seven skeletons dealt 16 damage in five fights. The vault death was a tail roll
  from 16 HP (14–25%), not a window, and nothing before the door announced the brute
  (`emberdelve-8xh`). Encounter still places the window, but the sim that places it gives every
  foe a free approach turn (`emberdelve-q8o`) — fix that before a generator budgets fights with
  it. Re-measure on a generated site; do not tune the authored rooms for it.
- **Failed talk starting a fight is the game.** Look-around no longer does. Do not patch a wary
  skeleton that draws steel after a failed persuasion.
- **Each light has one clock** (`emberdelve-ujz`, M1 spec §16, reversing the widening of
  `emberdelve-4f9`). Coupling the torch to the room's fires read as confusing in play, because
  two clocks moved one set of wall torches. ALERT owns the room's fires: a fill puts them out and
  nothing ever relights them. The torch clock owns the party's light only: `LIGHT_OUT` leaves the
  room's fires burning, and its clause says what still burns. What ALERT brings in carries a
  handheld torch (`Entity.carriesLight`). The chapel now starts lit and goes dark.
- **Every recorded gate session is archived.** Schema 4 renamed the mob kind from `goblin` to
  `skeleton`, so the M2, M3 and both M4 sessions sit in `docs/evidence/archive/` and are refused,
  not replayed. Only `crypt-fight.jsonl` replays until new sessions are recorded (`emberdelve-dv3`).
  Schema 6 (M5 phase 1) did the same to the four M1 gate sessions: they are in
  `docs/evidence/archive/m1/`, and `crypt-fight.jsonl` was re-recorded.
- **ALERT's band and ALERT's fill cannot both be true as written.** `on you` is dead while a fill
  zeros the clock.
- ~~**Every skeleton is Vessk.**~~ Fixed: the first is Vessk and every later one draws an unused
  name from `skeleton.json` (`emberdelve-5yj`). ~~Copy says goblin in front of a skeleton mesh.~~
  Fixed everywhere, kind included: the content id, `spawn_entity`'s enum, entity ids, the voice
  key and `ELEVENLABS_VOICE_SKELETON` (`emberdelve-87x`, schema 4). An `.env` that still sets
  `ELEVENLABS_VOICE_GOBLIN` is read as a fallback.
- ~~**Generated rooms still have nothing to find, and now they also have no occupants.**~~ Built
  in M1: every generated room has a hidden alcove and a budgeted occupant. Each generated alcove
  now holds a takeable cache, found with the alcove and counted on the ending page as loot
  (`emberdelve-0sg`, M1 spec §7f). The authored five's alcoves still hold words only.

## Fixed after the M3 gate — playtest 2026-09-06

Three complaints from the first played session on the traversal branch, and what each one turned
out to be.

- **A hole in the wall is a way out, and there are no other holes.** The CARVED wall mix hashed
  `wall_gated`, `wall_doorway` and `wall_archedwindow_open` around the perimeter, so the crypt
  grew openings that led nowhere and the real door was one of several. All three are gone from
  the mix; `room.gd` places a `wall_doorway` at the squares the server's `exits` list names and
  nowhere else. `wall_window_open` stays — a small barred opening high on the wall reads as a
  window, and a window is allowed to lead nowhere.
- **The door is the wall, not a prop standing in front of it.** KayKit's `wall_doorway` arrives
  with a banded wooden door already hung in it, so the `DOOR` prop drew a second door in the same
  hole — visibly, as two ring handles. `DOOR` is out of `prop_table.tres`; the prop still exists
  server-side because the DM and the `Exit` both address it by id, and the wall segment carries
  that id as an `exit_id` meta so the pointer addresses the same thing. **The thing you see and
  the thing you click are one object.**
- **A door is clicked, not walked onto.** `pick_at` resolves the doorway under the ray and
  returns its id; `Table.exit_at(square)` is gone. A target the overlay has no intent for falls
  through to the floor square, so nothing can swallow a move.
- **Only things you can act on are pick targets.** The first cut made every prop a target, on
  the theory the seam would be wanted later. It broke the door on the first real room: picking
  takes the nearest hit, and `brazier-east` — a 1x1 box around a narrow bowl, standing between
  the camera corner and the north wall — won the ray, had no intent to offer, and fell through
  to a square that was `null` because the ray had already left the room. The click did nothing
  and the failure was silent. **A thing with nothing behind it must not shadow a thing that has
  something behind it.** Props get added to `_target_under` when they gain actions, ranked
  against each other deliberately — not on spec.
- **A marker has to leave the warm end to be seen.** The exit marker was first drawn amber,
  `0xd8994a` — which is (0.85, 0.60, 0.29), against a torchlit floor that renders at about
  (0.85, 0.60, 0.35). An unshaded quad at 60% alpha over a ground it already matches is an
  invisible quad. The markers are cool now: teal for a door, red for a solid square. Anything
  that must read against these floors has to be picked against the floor, not in isolation.
- **Where you cannot walk is shipped, not derived.** `SceneState.blocked` carries the squares the
  player can see are solid, for the same reason `CombatView` ships `legalMoves` — the client owns
  no movement rule (invariant #1). It cannot be read off `props` either: an alcove is a prop you
  can walk into. **Visible props only** — a hidden prop that blocks would put a marker on the
  board exactly where a secret is. The click is still sent and the server still refuses it in its
  own words; the marker only says so a moment earlier. The quad stays *under* whatever stands on
  the square: drawn over the top it reads as paint on the object rather than a mark on the square.
- **A one-prop fixture will not find a picking bug.** The test that missed this held only the
  door, so nothing was ever in front of it. `DOORWAY` in `test_overlay.gd` now carries the
  crypt's real furniture, and re-adding props to the picker turns it red.
- **The room nearer the entrance owns the shared wall.** The server places a neighbour so
  the two doors line up, which puts both perimeters on one plane. Drawing both is two walls
  fighting for one depth — it showed as a door with two handles, then as texture noise across the
  seam. The plane is drawn once, by whichever of the two rooms is fewer doors from the entrance,
  ties broken by `roomId`. *Not* by which room the party is standing in: that was the rule until
  `Rooms.coveredWalls()`, and it stops working the moment more than one room is on screen — a
  middle room has shared walls on both sides, and two rooms the party is standing in neither of
  would each leave the wall between them to the other.
- **Omission is an interval overlap, not a direction match.** A neighbour used to omit the whole
  wall run its answering door is in, on the grounds that matching segment against segment can
  half-work when the rooms' widths differ in parity. It loses the part of a perimeter that
  *overhangs* the shared run — two 1-unit holes at the crypt's north corners, seen from the
  gallery, and a hole in a wall is a way out. `coveredWalls()` compares 1D intervals on the shared
  plane using absolute origins, and drops a segment only when the owner's run contains it whole.
  The parity worry was about segment *centres*: two rooms whose widths differ in parity do sit
  half a square out of step, but `beside` offsets by half the width difference too, which puts
  their segment *boundaries* back on one lattice. So a partial overlap means something upstream
  is wrong, and overlapping stone reads as noise where a half-square gap reads as a way through.
- **The stone is the server's; the door is the party's.** `RoomView.coveredWalls` carries
  `Rooms.coveredWalls()`' answer for one room and `room.gd` omits exactly those segments, so both
  rules above are now what is on screen — the crypt's north corners are stone from the gallery,
  and every plane is drawn once by the same room from either side. The doorway is the exception,
  and it has to be: a door is one object that two rooms address by two ids, and `_target_under`
  only ever scans the current room's walls. So the room the party is standing in hangs the door
  and every other room draws nothing at its own exits, which leaves the opening open — which is
  also what the far side of a doorway should look like. Hang it anywhere else and you get a door
  you can see and cannot open, which ends a crossing one way.
- **Withholding the torches did not make a neighbour dark.** The ambient still lifted the kit
  textures far enough to read, so the gallery looked like somewhere already visited. A room built
  at `Room.Level.BLACK` has every surface painted near-black and **unshaded** — shaded, the crypt's
  own torches would light the far room by degrees as the party walked up to the door.

**`TurnMetrics` mislabels its counter** — see `docs/notes/latency.md`. One line; left alone so the
numbers in `m0-evaluation.md` match the logs as they were written.

## Judged in play — playtest 2026-09-07

Two played sessions, in the real client, against the list in `emberdelve-xgg.8`. The logs are
`server/sessions/20260907-030629-e6571025.jsonl` and `20260907-195254-82a68212.jsonl`.

**DIM stands, and the darker end is the better-looking one.** A visited room stays at
`Room.Level.DIM` and the fallback to LIT is not taken. The design predicted the ambient drift
between the two directions and accepted it as a cost — standing in the gallery puts the crypt under
`EnvDim`'s 0.7, standing in the crypt puts the gallery under `EnvTorchlit`'s 1.1. Play inverted
that: 0.7 was judged the better look, and the crypt is the room it was judged on. The cost was not
a cost. **`EnvTorchlit`'s 1.1 is now the suspect number, not `EnvDim`'s 0.7** — recorded, and
deliberately not acted on, because the anti-goals in `AGENTS.md` timebox lighting and one observation is not a
tuning session. `emberdelve-27l` if it is ever worth an evening.

**ADR-0011 held where it mattered.** A click in a non-current room resolved to nothing and
swallowed no move; the door back stayed clickable; `brazier-east` did not shadow it. A skeleton left
alive in the crypt was not drawn from the gallery and read as absence rather than as a bug. That
moved the ADR from Proposed to Accepted — the confinement had compiled since `xgg.5` and had never
been clicked at.

**Nobody missed the narration on a crossing (M3 judgement, reversed for M4).** On 2026-09-07, 15 of
the 17 crossings across both sessions produced no narration, and neither player remarked on it —
clicking a door and walking through *is* the honest path, and in M3 a crossing cost nothing.
M4 ticks both clocks on every entry and a crossing can start a fight; every crossing narrates now
(`emberdelve-xgg.12`, spec §8d).

**What was missing was knowing whether a door could be crossed at all.** `crossExit` refuses
exactly one thing, leaving mid-fight. There is no locked, no barred, no stuck — and every authored
door description said otherwise ("no handle on this side", "shut on a dark stair-head"), while
`waysOut()` listed a door and said nothing about its state and `use_exit`'s instruction closed
"when in doubt, do not". The model reconciled that afresh every turn, which is what the player
felt. **Both sessions independently invented an ATHLETICS DC 20 to kick a door that was never
shut**, and one then spent two turns trying a key found on a corpse against a lock that does not
exist. Fixed by the prompt telling the truth: `## Ways out` now states the exits are open and
names the fight as the only exception. A real door state is `emberdelve-ql3` and wants the content
that justifies it.

**A rule the model reads two ways is a rule that decides nothing (M3 finding, rule gone for M4).**
Both sessions opened on the identical move — inspect the sarcophagus, failed check, the first of
the session. One spawned the skeleton and let five turns of parley run. The other spawned it and
called `start_combat` in the same response, putting the player in initiative before they had done
anything hostile. `dm-tools.md` used to say the situation must change on the *second* consecutive
failure; both escalated on the first. `emberdelve-vy7`. The two-failure rule is gone:
`start_combat` is provoked fights only, and ALERT is the only unprovoked fight.

**`roll_check` twice did not recur.** Carried out of M2 and out of the M3 gate; absent from both
of these sessions. Not called fixed on two sessions, but worth knowing it moved.

**Rejections are doing their job quietly.** A duplicate `spawn_entity` was refused twice and a
stale `move_entity` once, and no turn was visibly damaged by any of it.

**Latency held.** First feedback median 1.3s over 26 typed turns, range 1.0–2.6s. Three turns were
tool-free — 12%, against M0's 42%, which is the number that made the dead-air question worth asking
in the first place.

**Still not exercised: a prop revealed and then crossed away from.** Neither session managed it.
One revealed nothing at all; the other found the crypt alcove after its last crossing. The gallery
niche was never found in either — its `revealHint` is on the west wall and both players searched
the brazier and the pillars. So the room-qualified `PropRef` is correct by test and untried by
hand.
