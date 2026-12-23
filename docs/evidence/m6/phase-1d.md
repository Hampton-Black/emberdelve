# What happened in the Drowned Vale?

**2026-12-23 · M6 phase 1D · [Environmental stories and entrances](../../specs/2026-12-16-m6-overworld-design.md#13-a-playable-region-before-the-watch-loop-2026-12-22) · `emberdelve-m6o.10`**

Run `cd server && ./gradlew region`. The isolated server opens Godot on
seed 6 at 96 squares per hex. Read the order's commission and Nell's message.
Head for the abbey or make a detour. The trial ends at the entrances. The
watch counter measures exploration time. There is no deadline yet.

## A first walk

Press **M** to read the old survey. Select a road to preview it and
**Start walk** to set off. On foot, hold **Shift** over a road to see how
far following it will take you. **Space** interrupts the walk. Try leaving
the road when something catches your eye.

Hold **Alt** (Option) for nearby labels. Click a label or the object to
inspect it. The party walks over first. You can go back and read something
again. If you find supplies, opening the bundle and taking it are separate
choices. Close the window to check the replay in `server/sessions/region/`.
**Rebuild** starts a fresh walk. Try the same destination on seed 5.

## Questions for the player

- After the brief, what would make a trip to the mine worth the time?
- At the first fork, where do you think each road went? What gave it away?
- What did you spot without stopping? What changed when you looked closer?
- What do you think is inside the entrance? Would you go in? Does the
  other seed change your answer?
- What do you think happened to the missing crew? Which clues make you
  confident, and which leave you guessing?

## Hampton's walk

On 2026-12-23 Hampton visited all three entrances in one walk on seed 6
at 96 squares. He said the clues rewarded exploration and gave the region
the beginnings of a quest line. He wanted to find the prison and thought
the missing people might be there. The [recorded walk](region-stories.jsonl)
and [interactive map](vale-walk.html) include spoilers.

<details>
<summary>How the search unfolded, including the final discovery</summary>

[![The path to the abbey in gold and the return along the shore in blue](vale-walk.png)](vale-walk.html)

Open the map in a browser and select a stretch to read the observations
in order. The lines join recorded arrivals on a north-up sample of the
terrain. The dashed lines show roads from the starting survey.

| Step | What the party learned |
|---|---|
| 49–77 | The brass plate described seven stones. At the sixth, the old road disappeared under water. |
| 158–197 | The cart ruts led to the mine. The party read the rendezvous note twice, identified wolf tracks, read the shift slate and took the outside bundle. The mine drawing showed the breach and flood mark. |
| 369–374 | The gauge put the flood mark at the height of the gallery roof. The initials at the wheel matched the names on the note. The sketch pointed east. |
| 452–457 | The grooves on the silted steps matched the sketch. On step 457, the ground at the doorway was visible five squares away. Spotting the door required four. |
| 621–625 | The salvage ledger connected the abandoned silver to the stretcher at the dam. The miners' account of hearing Pell while he stood above ground put the report of Nell's voice in doubt. The party identified signs of bats and examined the abbey door. |
| 726–749 | On the return from the south, the party spotted a sealed doorway. The boot prints identified goblins at 744. The site stayed unnamed until inspecting the seal at 749. Its damage matched the mine drawing. |

Hampton said he went back to follow the steps or the dam sketch. He
already knew about the prison. This walk shows that the evidence could
guide a search and suggest a reason for another site. Whether a newcomer
would think to look for one remains open. The crew's location and fate
are still unknown.

</details>

There were 141 movement orders, all directed on foot. The party spent
1,718 units on 749 completed steps and 108 on 18 distinct inspections.
The second reading of the note cost zero. At 192 units per prototype
watch, that puts the abbey inspection at 7.76 watches and the end at 9.51.
The walk used no deadline or encounter checks.

The log ends at cell 169041 with one torch and one potion. Reissuing
the orders and arrivals against the recorded field produced the same
912 events and final state. `RegionWalkTest.replayThePlayersReturnToTheShoreAfterTheAbbey`
checks every step, its cost, the order of inspections, the two approaches
and the supplies on replay.

## Scripted comparisons

<details>
<summary>Spoilers for the mine, the dam and the third entrance</summary>

### Before investigating the mine

| Seed 6 | Seed 5 |
|---|---|
| ![Paw prints on the track beside the split slate](vale-camp6.png) | ![Gnawed wood outside a different mine](vale-camp5.png) |

The mine on seed 6 has wolves. Seed 5 has rats and no wolves. The two
approaches gave different visible signs. Hovering and holding Alt left
the interpretation, the signatures on the post and the bundle contents
unknown. Clicking the sign identified the animal. Repeating the preview
beside it cost zero. The client inspected the note and oilcloth, clicked
the take button, visited the entrance and returned to empty oilcloth.
Those walks took 181 and 284 steps respectively. Each party packed one
torch and one healing potion.

### Straight to the abbey

![An open book and abandoned silver on the approach to the abbey](vale-abbey.png)

On seed 8 at 64 squares, following the bridge road took 204 steps.
The silver, the book and the marks on the ground were visible without
inspection. The party missed the hidden passage and skipped the mine.
Inspecting the ledger and the entrance took it to step 210. The ledger
records an attempt to rescue Nell. Her fate remains open.

### Along the dam

![The party inspecting the tally beside the sluice wheels](vale-sluices.png)

The [264-step walk](region-shore.jsonl) began on seed 6 at 96 squares.
The party paused at the crossroads on step 60. Clicking a wheel brought
the party to the dam at step 151. It inspected the gauge at 154 and the
silted steps at 258. It never visited the mine. Replay finished at cell
169039 after 580 prototype time units.

The old [701-step walk](region-dam.jsonl) crossed stone at steps 154,
164 and 165. With the same seed and width in this build, a headless
Godot check compared each recorded foot position at the new ground height
and the centres of 1,385 open squares around the junction with the wall
meshes' local bounds. None overlapped. The new walk includes all three
former overlaps. The server also tested following and retracing the
road in both directions.

### On the exposed shore

| Step 261, on approach | Step 264, after inspecting the seal |
|---|---|
| ![The survey marks a sealed doorway](vale-sealed.png) | ![The survey identifies the Ancient Prison](vale-identified.png) |

The party stopped when it noticed the doorway. The entrance sign remained
unexamined even after identifying the prison. The map at the start had
named only the Drowned Abbey and the Abandoned Mine.

</details>

## Reproducing the walks

Run these from `server/`. Each exercise uses the actual client and the
server's movement and inspection requests. For captures, replace
`--headless` with `--resolution 1440x900` and add
`--shot=/private/tmp/vale.png` after `--exercise`.

```sh
./gradlew region --args='--headless -- --exercise --stories'
./gradlew region --args='--headless -- --exercise --shore'
./gradlew region --args='--headless -- --exercise'
```

[ValeStoryTest](../../../server/src/test/java/dm/woodland/ValeStoryTest.java)
compares both orders of reading the survey and seeing the changed shore,
and of finding the mine note and visiting the dam. It checks passing the
bundle, taking it, leaving and returning. It also follows the hidden cut
in both directions and checks that the trail of footprints alone grants
no route. No successful roll is required.

[RegionWalkTest](../../../server/src/test/java/dm/woodland/RegionWalkTest.java)
checks all three player logs and the scripted shore walk. The regular sweep
covers seeds 1–20 at 64, 96 and 128 squares. Extending it to seeds 1–120
caught 14 blocked ford markers. After placing them on open ground on the
finished banks, all 360 layouts passed. The suite keeps the three ford
examples on seeds 23 and 24. See the [exploration note](../../notes/overworld-exploration.md#environmental-stories-in-phase-1d)
for the discovery and placement rules.
