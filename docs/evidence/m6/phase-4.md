# M6 phase 4 — From the Vale to the reliquary

2026-12-24 · [Recorded session](expedition.jsonl) · [Client and server](../../notes/overworld-exploration.md#the-integrated-journey-in-phase-4) · [Watch rules](../../notes/overworld-exploration.md#the-watch-loop-in-phase-2)

Hampton’s [live playtest with Corwin](phase-4-corwin.md) took the detour
through the mine and reached the abbey after the bell.

## Play the expedition

Run `cd server && ./gradlew expedition` for a local server and Godot without
model keys. Choose a hero, press M and select a road to preview the journey.
Choose **Start walk** to follow it. Space stops the walk. Click a landmark
to approach it and inspect it. Enter the site when the button appears.

This launch starts on region seed 1 and rolls ordinary dice. A normal
`./gradlew run` draws a fresh seed and uses the configured DM. It expects
the player to launch Godot separately.

## The recorded journey

Run `./gradlew expedition --args='--exercise'` from `server/` for the
automated Godot exercise. It drives the normal socket and both viewports.
The exercise speeds up walking, mutes the voice and scripts the dice. Every
step goes to the server. This run checks crossings and outcomes. It cannot
establish travel pacing, fight difficulty or the quality of live narration.

Wren, the Rogue, camped at the safe start for two watches. The survey showed
the mine and abbey. The pilgrim road preview priced 298 steps at 3.10 watches.

![The pilgrim road on the landscape with survey lines](expedition-survey.png)

Paw prints stopped the party at watch 3. Wren camped on the spot. A wolf
attacked on the first watch of the night. Wren shot it, finished the second
watch and returned to the same square at watch 5. The log contains one
`Camped` for each night.

![Wren faces the wolf before recovering](expedition-camp.png)

**Retreat follow-up, 2026-12-24.** The same exercise now checks the death
and caption before the return to camp. On a fresh run with speech off,
Godot measured 1,994 ms from observing zero HP to `Table.on_foot`. The
capture below is 0.8 s into that interval. All 687 compared events replayed.

![The shot kills Greyfang before the party returns to camp](expedition-victory.png)

Wren resumed the pilgrim road and inspected the abbey. The clock read
7.18 of 11 at the entrance. Leaving empty-handed returned Wren to the same
door. On the second visit she took the reliquary, heard three knocks and
carried it out.

![The entrance after the approach and inspection](expedition-abbey.png)

The ledger counted one completed site, zero loot and seven whole watches.
Four of those watches were spent in camp. New Expedition returned to hero
selection. The next hero, a Fighter, set out in region 2 at watch zero.

![The completed contract and expedition ledger](expedition-ending.png)

## Shared travel controls

2026-12-24 · `emberdelve-yya` · Same seed, Rogue and route as above.

The [original survey](expedition-survey.png) grouped the clock, hero and
supplies on the left. In the new view the party stays on the left, WATCH
stays in the centre and the quiet bar shows supplies and the journal on
the right. Both surveys priced the pilgrim road at 298 steps and 3.10
watches. M keeps the landscape, the drawn course and the camera.

![Wren checks the pilgrim road after two watches in camp](travel-survey.png)

At watch 3 the exercise clicked the book. The journal held the commission,
Nell’s message and the sign. The warning and the way to avoid the meeting
remained above the panel. Keep this one journal and the current subtitle.
The full transcript can stay closed while choosing a path.

![The sign, journal and subtitle together on the road](travel-journal.png)

At the [original abbey entrance](expedition-abbey.png) the entry action sat
between the supplies and the inspection. The travel bar now offers entry
beside Camp. The clue stays below the party ring. The eighth segment shows
the part of a watch already spent at 7.18 of 11.

![The abbey inspection and travel actions](travel-door.png)

The Godot exercise sent window clicks for Camp, Survey, Journal and entry,
closed the journal with L and crossed the abbey door twice in each direction.
The 1920×1080 and 1280×800 runs both reached extraction and replayed all 687
events. These captures are from the larger window. Speech was off.

## Checks

From `server/`, run
`./gradlew run --args='--replay ../docs/evidence/m6/expedition.jsonl'`.
All 687 compared events matched. The same exercise in a separate checkout
with only public assets also reached extraction and replayed 687 events.
`ExpeditionTest` checks the replay, ledger,
party and camps. It also covers a typed exit, the mine's exit watch and a
fatal attack in camp. The client exercise checks the same dungeon, Vale
and terrain instances through each crossing. `test_expedition.gd` checks
the camera, separate 3D worlds, redraws and a client joining after defeat.

A separate loopback check launched `dm.App` without model keys and read the
first frames from its WebSocket. With no site flag, choosing the Wizard at
the title gave a walking view at watch zero with two known sites.
`--site authored` opened in `crypt`. Both `--site generated` and `--generate 7`
opened in `entrance`.
