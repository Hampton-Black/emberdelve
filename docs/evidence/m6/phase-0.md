# M6 phase 0 — One hero across delves

On 2026-12-19 the [played session](../../../server/src/test/resources/sessions/two-delves.jsonl)
crossed two generated sites on one connection. I drove the headless Godot client interactively
against the local server with `--demo` and no model keys. The debug bar actions revealed the
alcoves, spawned one rat and started combat. The client confirmed each extraction and used
DESCEND AGAIN between sites.

| Site seed | Entrance square | HP on entry | HP on exit | Fights | Caches taken | Loot on exit |
|---|---|---|---|---|---|---|
| 332235493 | (1, 1) | 28 | 21 | 1 | 1 | 1 |
| 390407871 | (2, 1) | 21 | 21 | 0 | 1 | 2 |

Both sites called their starting room `entrance` and their prize `cache`. The second site
opened without the title. Its ledger counted one prize and zero fights. One `PartySpawned`,
one `ConsumablesGranted` and two `DelveEnded` events are in the schema 11 log.
`--replay` matched all 33 compared events. The [wire finding](../../playtest-findings.md#leaving-a-site)
covers the final voice acknowledgement.

## Transition harness

`cd server && ./gradlew test --tests dm.sim.DelveTransitionTest` ran the four pregens
through 20 pairs of generated sites each. A pair starts at seed 1 through 20 and continues
at that seed plus 20. The hero uses one potion and rolls two natural ones before leaving.
All 80 transitions landed on the next entrance square with one potion, LOW light and a
fresh check history. All 80 logs replayed identically.

`DelveEndingTest` also covers a wizard who spent a spell slot and Arcane Recovery,
the per-site supply ledger, leaving with an objective, and death. The region simulation
arrives with the watch loop in phase 2.
