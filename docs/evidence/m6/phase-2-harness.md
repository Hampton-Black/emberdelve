# The watch loop in the Drowned Vale

Run `cd server && ./gradlew sim --args='--region'`. The full run takes ten dice
streams per route on each of seeds 1–20, at 96 squares across a hex. The fighter
follows the pilgrim road via the dam and takes only the objective branch underground.
On an uncharted stretch the pilot aims up to eight visible squares ahead.
The mine route takes both shares, leaves the mine and camps there before retracing
to the fork. The late control camps at the safe start until the deadline, then
repeats the direct route with the same combat dice.

All delves use the live engine with the M5 fighter policy. The pilot leaves
wary guards alone and continues after signs. Road and camp fights count hostile
meetings, counted against the check that produced the sign. Phase 3 supplies
the clearing, so these fights cost no HP here.
The late control is excluded from the combined row.

WATCH fills after 11 watches. A late party without the ward starts the abbey at ALERT 2.
The start was safe across all 1200 nights there. No encounter die was rolled.

Targets recorded on `emberdelve-m6o.3` before the run were under 25% lost,
at least 90% direct and 10–70% via the mine arriving before the deadline,
1.35–1.50 delves per run and 1–12% of nights away from home starting a fight.

| Route | Runs | Lost | Early arrivals | Delves/run | Camp fights/nights away | Other hostile meetings | Site fights |
|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECT | 200 | 0 (0.0%) | 200 (100.0%) | 1.00 | — | 10 | 50 |
| MINE | 200 | 0 (0.0%) | 110 (55.0%) | 2.00 | 6/200 (3.0%) | 38 | 100 |
| LATE | 200 | 0 (0.0%) | 0 (0.0%) | 1.00 | — | 10 | 70 |
| Combined | 400 | 0 (0.0%) | 310 (77.5%) | 1.50 | 6/200 (3.0%) | 48 | 150 |

## Arrival watches and losses by seed

| Seed | Direct watch | Mine watch | Direct losses | Mine losses | Late losses |
|---|---:|---:|---:|---:|---:|
| 1 | 3 | 12 | 0 | 0 | 0 |
| 2 | 3 | 11 | 0 | 0 | 0 |
| 3 | 3 | 12 | 0 | 0 | 0 |
| 4 | 3 | 11 | 0 | 0 | 0 |
| 5 | 3 | 10 | 0 | 0 | 0 |
| 6 | 3 | 8 | 0 | 0 | 0 |
| 7 | 3 | 8 | 0 | 0 | 0 |
| 8 | 3 | 10 | 0 | 0 | 0 |
| 9 | 4 | 13 | 0 | 0 | 0 |
| 10 | 4 | 11 | 0 | 0 | 0 |
| 11 | 3 | 10 | 0 | 0 | 0 |
| 12 | 3 | 10 | 0 | 0 | 0 |
| 13 | 3 | 10 | 0 | 0 | 0 |
| 14 | 4 | 9 | 0 | 0 | 0 |
| 15 | 3 | 12 | 0 | 0 | 0 |
| 16 | 3 | 8 | 0 | 0 | 0 |
| 17 | 3 | 12 | 0 | 0 | 0 |
| 18 | 3 | 10 | 0 | 0 | 0 |
| 19 | 3 | 10 | 0 | 0 | 0 |
| 20 | 4 | 11 | 0 | 0 | 0 |
