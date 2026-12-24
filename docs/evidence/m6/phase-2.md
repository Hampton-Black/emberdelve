# M6 phase 2 — The watch loop and the two endings

2026-12-24 · [Server rules](../../notes/overworld-exploration.md#the-watch-loop-in-phase-2) · [Harness report](phase-2-harness.md)

## Reading the two journeys

From `server/`, run `./gradlew sim --args='--region --record'`. It writes a pair of
sessions under `sessions/`, prints the relevant events beside each line of narration
and replays both. These are scripted server journeys on seed 6 at 96 squares per hex.
They use the engine's own sentences without a model or keys.

The ordinary `./gradlew run --args='--replay sessions/<file>.jsonl'` command also
matched all 795 compared events on the win and 794 on the loss. Replay skips prose.
I read both transcripts against the events in order.

| Moment | Recorded fact | What the party heard |
|---|---|---|
| First watch | `SignShown` for a wolf, walk paused | Fresh paw prints cross the path. |
| Second watch | `ReactionRolled` with faces 3 and 4, wary | A wolf watches warily and keeps its distance. |
| Third watch | `WatchSpent`, no meeting or sign | A watch passes on the road. |
| Approach | `HexRevealed` includes Drowned Abbey | In sight: Drowned Abbey. |
| Recovery only | `RelicHint` on taking the reliquary | Three knocks beneath the stone, then silence. |
| Extraction only | `SiteLeft` then `RegionEnded.WON` | The order's contract is fulfilled. |

The recovery route needed no investigation or skill check. It left the ledger,
the miners' account, the crew's fate and the reason for the flood unexplained.
The other fighter headed towards the hoard with misses scripted on every attack.
The bat killed the fighter in round five. `PARTY_LOST` and `RegionEnded.LOST`
followed the hit. There was no extraction.

## The optional sites

`WatchLoopTest` replays both collection orders and each share alone. After using
one potion and one torch underground, the party enters the abbey with two of
each from the outside-only route, three from the main cache alone or four from
both shares. The tests check the count brought into the mine separately. Taking
ordinary loot and returning to the mine cannot replenish the equipment.

An empty-handed departure still spends a watch. Retracing after a sign on that
departure avoids the meeting. A separate journey identifies the sealed doorway,
extracts the ward and arrives late at the abbey with one segment of ALERT.

## First tuning

The targets on `emberdelve-m6o.3` predate the runs. An eight-watch deadline left
every mine detour late on the first 20 seeds. At eleven watches, all 200 direct
journeys and 110 of 200 mine detours arrived early. The two routes averaged
1.50 delves. Six of 200 nights away from the start produced a hostile meeting.
The count follows the check that produced the warning, so a meeting from a sign
seen just before making camp belongs to the road. All 1,200 nights at home were safe.

The matched late route raised site fights from 50 to 70 in 200 journeys with the
same combat dice. No fighter died in any of the 600 objective-only runs. The pilot
skips the hoard and leaves wary guards alone. Hostile meetings outdoors cost no HP
until phase 3. Repeat this comparison with clearing combat before judging whether
the abbey needs more occupants. The server trial leaves that question open.
