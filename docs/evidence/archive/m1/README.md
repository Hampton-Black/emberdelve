# M1 gate: played generated-site sessions, 2026-12-13

Four delves Hampton played on `--site generated`, each on a seed nobody had dumped or read
beforehand. They are the played half of the M1 gate (`emberdelve-m1s.9`).

| File | Seed | Site | Typed turns | Rooms | Ending | Replay at 489ba54 |
|---|---|---|---|---|---|---|
| `20261213-214515-9529e6b9.jsonl` | 15265905 | Yarnash Hollow Cache | 10 | 5 of 5 | EXTRACTED_WITH_OBJECTIVE | identical, 200 events |
| `20261213-223119-7249ca12.jsonl` | 982182159 | Torvulun Strongroom of the Ashen Lamp | 2 | 4 of 5 | EXTRACTED_WITH_OBJECTIVE | identical, 110 events |
| `20261213-225833-5a19c35f.jsonl` | 510762227 | Ashcor Barrow of the Lost Thane | 1 | 4 of 5 | PARTY_LOST | identical, 123 events |
| `20261213-231059-48068866.jsonl` | 970347603 | Vane Hesk Strongroom | 0 | 4 of 5 | EXTRACTED_WITH_OBJECTIVE | **diverges** (see below) |

`20261213-231059-48068866` was recorded before 7993ca9, which made a skeleton that wanders in
on ALERT start a fight. On its last crossing ALERT drew SOMETHING_WANDERS_IN; the session
recorded no initiative, and the engine now asks for one, so replay stops with "the engine
asked for roll 1 and the session recorded 0". That is the rule change, not a fault in the log.
It stays here as evidence of the run, and is not replayed by the suite.

Two other generated sessions from the same evening are left out: `20261213-221836-d6760a30` and
`20261213-224215-1e05c280` are DESCEND AGAIN openings that were never played (no crossings).

The first three replayed on every build (`ReplayRunnerTest.m1GateSessionsReplay`) until
2026-12-14, when M5 phase 1 took the schema to 6 (entities carry a stat block, attacks an economy
and a damage type). They are refused at schema 6 and moved here from `docs/evidence/m1/`, like
every gate session before them (`ReplayRunnerTest.archivedSessionsAreRefused`). The verdict is
`docs/milestones/m1-evaluation.md`.
