# M6 phase 3 — A clearing on the cart road

2026-12-24 · [Road session](cart-road.jsonl) · [Camp session](cart-camp.jsonl) · [600 journeys](phase-3-harness.md) · [Watch rules](../../notes/overworld-exploration.md#road-fights-in-phase-3)

## Play the encounter

From `server/`, run `./gradlew clearing`. The trial starts its own loopback
server, opens Godot and replays the resulting log when the window closes.
It needs no model keys. Use Q and E to turn, click a highlighted square to
move, click the wolf to attack and use End Turn to let it act. After victory,
click to walk or press M to see the survey.

The pilot follows the ore carts in region 1 at 96 squares per hex. It stops
for the first sign, continues into a hostile meeting and hands control to
the player. The warning, reaction and first initiative are scripted. Attack,
damage and saves use a seeded roller. Subsequent encounter checks are quiet
so the trial can finish on the survey. This exercises one crossing back to
the road. Phase 4 connects the full journey to the main client.

![The first player turn on the cart road](cart-road.png)

Run `./gradlew clearing --args='--camp'` to make camp at the sign instead.
The wolf arrives in the first watch of the night. The party fights before
it recovers. After a victory the second watch passes and dawn restores
the party. A fatal attack ends the region.

![The camp variant at the first warning](cart-camp.png)

## Two played fights

I played the daylight trial in the Godot window at 1440 × 810. On the 8 × 7
board I could see a continuous bank from all four corners. The far trees
stayed up and the low foreground rocks stayed visible as the view turned.
Clicking the rocks on opposite sides gave no exit or move. The first move
in the log is the three-square approach from (5, 1) to (2, 4).

Roderick dealt 7 damage. Greyfang failed its save and fell prone. The wolf
stood up, hit Roderick for 8 and knocked him prone in turn. Roderick killed
the wolf in round two. The road opened at step 288, still on watch 3 with
20 of 28 HP. I walked three more squares and opened M. The explored path
and party marker were still on the cart road.

All 630 compared events matched. To check the recording separately, run
`./gradlew run --args='--replay ../docs/evidence/m6/cart-road.jsonl'`.

In the [camp trial](cart-camp.jsonl), the party stopped at step 192 after
two travel watches. The wolf struck three times for 4, 6 and 6 damage.
Roderick spent Action Surge to finish the fight in round four. At
`ClearingLeft` he still had 12 of 28 HP. The second camp watch passed
and a single `Camped` restored his HP and Action Surge. The road showed
28 of 28 HP, four watches and the same 192 steps. All 446 compared events
matched.

`WatchLoopTest` replays both sessions on every build. Other tests try
walking beyond each of the four sides, taking an exit and camping in combat.
They also cover two fights in one night and a fatal camp attack. I checked
the public fallback at the same four camera corners in a separate copy
without the private art. It keeps the stone bank and uses simpler trees.

## Pressure on the road

Across 200 direct and 200 mine runs, the fighter played 48 fights from
road checks and six from camp checks, taking 249 damage before healing.
The 200 late controls added ten road fights and 37 damage. All 600 runs
survived. The pilot took only the objective branch in each site. These
runs give a baseline for that route with one fighter and one creature per
clearing. They leave the extra abbey occupants in `emberdelve-m6o.25`
untested. The deadline stays at 11 watches.
