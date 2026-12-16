# Prose benchmark harness (throwaway)

`dm.Bench` plays one 30-turn delve through the authored five and back out, through the real
`DmService`, against a tools/prose model pair. Doors are crossed as clicks, fights are played by a
dumb auto-fighter, d20s come from `BenchDice` so the hero survives. Used for the 2026-12-15 DeepSeek
v4.1 flash 1214 vs Opus 5.5 comparison (see the "DM model shootout" doc, Round 3).

The scripts carry absolute scratch paths from that run: edit `S`/`W` before reusing them.
`run.sh` needs `cp.txt` (the runtime classpath) and `analyze.py` needs `models.json` from
Venice's `/models?type=text`. The worktree needs `.env` reachable within four directories up.
