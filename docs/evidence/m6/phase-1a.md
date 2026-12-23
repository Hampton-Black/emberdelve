# M6 phase 1A — Twenty ways through the Drowned Vale

2026-12-22 · [Compare the maps](vale.html) · [How generation works](../../notes/overworld-exploration.md#the-server-layout-in-phase-1a)

The offline viewer holds the server's output for seeds 1–20. **Survey** shows
the order's old map. **Today** reveals the prison, the passage and the state
of the crossings. **Abbey routes** traces the two approaches selected for
each layout. Use the arrow keys to keep the same view while changing seeds.

## Three walks to compare

- **Seed 6** has a bridge on the old map at `(0,1)`. Today the span is gone.
  Follow the left bank to `(-1,2)`, ford the river and return on the right
  bank to `(0,1)`. The road then goes through `(1,1)` to the abbey at `(2,0)`.
  The alternative starts at the crossroads. Milestones pick out a line past
  the dam at `(1,-1)` and over the exposed flats at `(2,-1)`.
- **Seed 7** has two charted approaches. Both reach the dam at `(-1,0)`.
  Stay low or take the ridge through `(-1,-1)` and `(-2,0)`. The roads
  meet on the shore at `(-2,1)`. The mine adds just one hex step.
- **Seed 8** has an intact bridge at `(-1,0)`. The two banks connect
  there. Follow the bridge road to `(-1,-1)` and the abbey at `(0,-2)`,
  or follow the milestones past the dam on the other side of the reservoir.

## What varied

The party starts in woods, climbs to a crest and descends to a crossroads
in all twenty layouts. The crest stands at elevation 5–7 above the current
water level. The first view picks out the bell tower on nine seeds, the
sluices on six and old milestones on five. These are placements for the
walk. Seeing the view open up still needs a test on foot.

Every pre-flood trade road crosses the outer ring at both ends. A stretch
of it runs under today's reservoir. Every cart track leads to the mine, and
part of every pilgrim road has emerged from the water. Sixteen bridges have
fallen. The old survey records their original spans. The mine position and
survey coverage are chosen independently of the condition of the bridge.

**Lake** counts deep-water hexes. The alternative is paired with the exposed
shore route. The last three columns count hex steps on the shortest current
routes, including any usable shortcut. They give no measure of walking time.

| Seed | From the crest | Lake | Cue | Alternative | Direct | Via mine | Extra |
|---:|---|---:|---|---|---:|---:|---:|
| 1 | Bell Tower | 1 | Survey | High road | 3 | 8 | +5 |
| 2 | Sluices | 3 | Survey | High road | 4 | 7 | +3 |
| 3 | Sluices | 3 | Milestones | High road | 4 | 9 | +5 |
| 4 | Bell Tower | 3 | Milestones | High road | 4 | 7 | +3 |
| 5 | Milestones | 1 | Survey | High road | 3 | 6 | +3 |
| 6 | Milestones | 1 | Milestones | Upstream ford | 3 | 5 | +2 |
| 7 | Milestones | 1 | Survey | High road | 3 | 4 | +1 |
| 8 | Bell Tower | 1 | Milestones | Bridge | 3 | 6 | +3 |
| 9 | Sluices | 3 | Signpost | High road | 4 | 9 | +5 |
| 10 | Sluices | 3 | Milestones | Upstream ford | 4 | 8 | +4 |
| 11 | Sluices | 1 | Signpost | High road | 3 | 6 | +3 |
| 12 | Bell Tower | 1 | Survey | High road | 3 | 6 | +3 |
| 13 | Sluices | 1 | Milestones | Upstream ford | 3 | 6 | +3 |
| 14 | Milestones | 2 | Signpost | Bridge | 4 | 5 | +1 |
| 15 | Bell Tower | 2 | Milestones | High road | 4 | 9 | +5 |
| 16 | Bell Tower | 1 | Milestones | High road | 3 | 5 | +2 |
| 17 | Milestones | 1 | Signpost | Upstream ford | 3 | 8 | +5 |
| 18 | Bell Tower | 1 | Milestones | High road | 3 | 7 | +4 |
| 19 | Bell Tower | 1 | Milestones | Upstream ford | 3 | 6 | +3 |
| 20 | Bell Tower | 3 | Survey | High road | 4 | 7 | +3 |

The sample favours the high road. Seeds 1 and 16 share their main road
geometry despite different cues and mine detours. This first generator
fits one basin to the seed. It keeps a straight tributary and a single
upstream ford. The local walk will show how different those routes feel.

## Checks

From `server/`, run `./gradlew run --args='--dump-region 6'` to inspect a
layout without keys. For this comparison I ran the installed server's
`--dump-region` for each seed from 1 to 20 and checked the paths, approaches
and shorelines. Calling `RegionGenerator.generate` for seeds 1–500 also
completed without a rejection from `RegionRules`.

`./gradlew test --tests 'dm.region.*'` covers the geographic checks and
replay. The tests took all twenty layouts through three site entries each
using the recorded rooms. The full region, including each sign's supporting
occupant, matched after loading the JSONL. All twenty sessions replayed
identically. A separate test changed the identifying seed and kept the
layout. Replay still used the recorded geography.

The two-hex test isolates the banks at the broken bridge and the ford.
The shortest crossing takes two steps. Removing the ford disconnects the
banks. At 64, 96 and 128 squares, the two openings sit 8, 12 and 16 squares
respectively to either side of the channel. The server tests also reject a
site stranded on the far bank, a shortcut that reduces the mine detour to
zero and an abbey choice with a dead end or a secret-only branch.

A keyless server boot on `--generate 1` recorded one region before the
first site. `--site authored` recorded none. The CLI replay matched seven
and six events respectively. The prompt test uses scripted model replies.
The viewer was checked in WebKit across all 60 seed and layer combinations.
The client still opens indoors. The two-hex walk is phase 1B.
