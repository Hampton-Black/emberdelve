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

## The stance pass on Jev

`DM_STANCES=jev` with a key: `App` gives `DmService` a `JevStances`, and `chooseStances` asks it
instead of the tools model. Same 1.5 s deadline (`emberdelve.stanceDeadlineMs`), same fallback. A
pick under `JEV_MIN_CONFIDENCE` (0.5) leaves that monster on its role. The call is logged as
`ToolCallIssued(STANCE, "jev.stances", <response body>, accepted, "<model> <ms>ms, n of m picked,
lowest confidence c, floor f")`; the played stances are the `StanceSet` after it, `fromModel`
true. Grep a session for `jev.stances` to see every pick's probabilities.

## Commands

```bash
cd server && ./gradlew jevProbe --args='--print'   # the four request bodies, nothing sent
cd server && ./gradlew jevProbe                    # one live call per use; bodies in build/jev-probe/
cd server && ./gradlew stanceTrial                 # play Jev, ask the tools model alongside, 5 sites
cd server && ./gradlew stanceTrial --args='--fake-jev --shadow none'   # no key: plumbing only
```

`stanceTrial` options: `--play roles|jev|llm`, `--shadow jev,llm|none`, `--sites N`,
`--deadline MS`, `--floor X`, `--dice SEED`, `--fake-jev`. It writes
`docs/evidence/jev-stance-trial.md`; rename it before a second run if you want to keep both.

## Not yet measured

Every number in the spec's §1 table is TypeSafe's or a reviewer's, not ours. The fixtures in
`server/src/test/resources/decide/` were built from the docs, not recorded. Two things to check on
the first live run: whether a score counts from 0 at the lowest level (the code assumes it does;
the response's `legend` says), and whether `jev-latest` answers within the 1.5 s deadline from
your network, not only from TypeSafe's.
