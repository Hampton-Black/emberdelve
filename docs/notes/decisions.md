# Decision models (Jev)

How the server asks a decision model for a pick, and how to run the trial. The decisions and the
open questions are in `docs/specs/2026-12-18-jev-decision-trial-design.md`; this is the how.

## The call

`dm.decide.JevClient` posts one JSON body to `JEV_URL` (default
`https://api.typesafe.ai/v1/systemone`) with `Authorization: Bearer $JEV_API_KEY`:

```json
{"model": "jev-latest",
 "state": {"monsters": [{"id": "skeleton", "health": "bloodied", "nearest hero": "beside it"}]},
 "questions": {"stance.skeleton": {"type": "choice", "instructions": "What does Vessk mean to do?",
                                   "criteria": {"press": "Close in and fight.", "hold": "..."}}}}
```

and reads `answers.<key>`: a choice's `choice`, `confidence` and `probabilities`; a noul's `noul`;
a score's `score`. A non-200 throws `DecisionFailed` with the status and the API's `detail`. The
key is never logged. Every question key comes back, so one call answers every monster.

Write the state in words. Jev is weak with numbers: hit points go in as
`BeatRenderer.condition` bands (with "unhurt" for full), distance as "beside it" or "N squares
away". Options come only from the server's legal sets, so a pick can never name a move the
engine would refuse, and the engine checks it again anyway.

Do not name a default in the wording. Measured 2026-12-19 on 11 saved sessions at a 0.2 floor, three
runs each: with "press is the default and right for most monsters most rounds", Jev left press in 3
or 4 of the 11 monster-rounds where `claude-haiku-5-5` did. Without it, 10 of 11, but wounded
skeletons and golems retreated too (25 to 27 extra). With a `temperament` phrase per kind as well,
10 of 11 and 15 or 16 extra, the mindless pressing. That is the request now. Those are the rounds the
wording was judged on, so a played session decides it.

## The stance pass on Jev

`DM_STANCES=jev` with a key: `App` gives `DmService` a `JevStances`, and `chooseStances` asks it
instead of the tools model. Same 1.5 s deadline (`emberdelve.stanceDeadlineMs`), same fallback. A
pick under `JEV_MIN_CONFIDENCE` (0.2) leaves that monster on its role. The call is logged as
`ToolCallIssued(STANCE, "jev.stances", <response body>, accepted, "<model> <ms>ms, n of m picked,
lowest confidence c, floor f")`; the played stances are the `StanceSet` after it, `fromModel`
true. Grep a session for `jev.stances` to see every pick's probabilities.

## Commands

```bash
cd server && ./gradlew jevProbe --args='--print'   # the four request bodies, nothing sent
cd server && ./gradlew jevProbe                    # one live call per use; bodies in build/jev-probe/
cd server && ./gradlew stanceTrial                 # play Jev, ask the tools model alongside, 5 sites
cd server && ./gradlew stanceTrial --args='--fake-jev --shadow none'   # no key: plumbing only
cd server && ./gradlew stanceTrial --args='--saved'                    # Jev on every saved enemy round
```

`--saved [DIR]` (default `server/sessions/`) plays nothing. It folds each saved session up to every
`StanceSet`, asks Jev about that board, and compares the pick with what was played, at several
confidence floors (`dm.decide.SavedStances`). Each round stands alone: it does not say how the fight
would have gone after. Sessions at an older schema, or already played on Jev, are skipped. It writes
`docs/evidence/jev-saved-games.md`.

`stanceTrial` options: `--play roles|jev|llm`, `--shadow jev,llm|none`, `--sites N`,
`--deadline MS`, `--floor X`, `--dice SEED`, `--fake-jev`. It writes
`docs/evidence/jev-stance-trial.md`; rename it before a second run if you want to keep both.

## Measured

On 2026-12-19, from Hampton's Mac:

- **Latency.** 82 simulated rounds on the first wording: median 92 to 97 ms, slowest 391 ms, none past
  the 1.5 s deadline. `claude-haiku-5-5` on the same boards: median 902 to 943 ms, 12 of 82 missed
  (`docs/evidence/jev-stance-trial.md`, `jev-stance-trial-haiku-played.md`).
- **Outcomes.** 86 simulated fights with the present wording: 11 monsters fled, hero health left 82%
  on average against 80% with every monster on its role.
- **Played.** `docs/evidence/jev/20261219-062509-c3589ab9.jsonl`, four fights, 12 calls, 14 picks, 4 of
  them not press: two goblins fell back at 3 and 4 of 10 hit points, a hobgoblin held twice, a golem
  pressed throughout. Slowest call 247 ms.
- **A score counts from 0** at the lowest level, as the code assumes: the live `legend` says so.

Not settled: whether a hobgoblin gives ground too early. In the saved rounds Jev pulls it back at
"bloodied"; in the played session it died from full health. The fixtures in
`server/src/test/resources/decide/` are still hand-built (`emberdelve-jev.1`).
