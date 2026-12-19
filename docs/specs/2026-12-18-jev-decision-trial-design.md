# Jev decision trial

**Question:** can a decision model answer the DM's small closed choices faster than the tools
model, and as well, without becoming the rules authority?

**Status:** Draft, 2026-12-18. Groundwork built on branch `claude/project-thread-a881ny`. Run
live and played on 2026-12-19 (`docs/notes/decisions.md` has the numbers). Two questions open (§8). Not a milestone: a
trial alongside M6, epic `emberdelve-jev`.

Builds on the M5 spec §8 (the stance pass), §14 Q7 (free text in combat) and the M6 spec §8 Q8
(eventful watches). Changes no ADR. ADR-0007 (Venice as the one provider) still holds: Jev is a
second provider only while `DM_STANCES=jev` is set by hand, and adopting it in any slot needs a
new ADR (§7).

---

## 1. What Jev is

Jev is TypeSafe AI's "System One" decision model (launched September 2026). It reads a `state` and
a set of typed questions and returns a typed answer for each: no prose, no tool calls.

| | |
|---|---|
| Endpoint | `POST https://api.typesafe.ai/v1/systemone`, `Authorization: Bearer <key>` (docs.typesafe.ai/api, read 2026-12-18) |
| Also served by | OpenRouter (`https://openrouter.ai/api/v1/systemone`, model `typesafe/jev-1.14`), AIML API, Vercel, Kong, Portkey |
| Models | `jev-latest`, pinned `jev-1.14`, `jev-1.13` |
| Questions | `noul` (yes/no, answer is P(yes)), `choice` (1 to 255 keyed options; answer is a key, a confidence and a probability per option), `score` (2 to 10 ordered levels; a probability-weighted position), `box` (images, not used) |
| Errors | 400 and 422 with a `detail` field; Kong reports a bad key as 403 |
| Speed | 70 to 500 ms per call, by TypeSafe's figure; more questions in one call add tokens, not time |
| Price | $0.042 per million input tokens, output free, $5 of free credit a month (Zapier, 2026-12) |
| Accuracy | 67.8% overall by TypeSafe's figure; weak at numbers and double negatives; says so itself |

Two consequences shape everything below. It **picks, it does not call**: the server builds the
options from its legal sets, so a pick can only name something the engine already allows. And it
is **weak at numbers**, so the state is written in words: hit points as the narrator's bands,
distance as "beside it" or "3 squares away".

## 2. What exists today

- The stance pass (M5 phase 4) is one tools-model call per enemy round, `set_stances` with closed
  enums, a 1.5 s deadline and no retry (`DmService.chooseStances`, `WsHandler.setStances`). A miss
  plays every monster's role. `StanceSet` records what was played, `fromModel` false on a miss,
  and a replay reads it back.
- Free text in combat reaches the DM and spends no turn. M5 §14 Q7 settled that it should map onto
  an existing action through one closed-enum mechanics tool; that tool was never built.
- M6 is approved and unbuilt. Its Q8 settled that the server decides which watches are eventful
  from its own facts; the DM narrates only those.
- `prompts/dm.md` holds the narrator's hard rules. Nothing checks prose against them after the
  fact.

## 3. Uses, and how each is wired

Four uses, in the order of the Dec 17 discussion. Only the first touches play.

1. **Monster stances (wired, opt-in).** `DM_STANCES=jev` hands the stance pass to Jev. One `choice`
   per living hostile; options `press`, `hold`, `fall_back`, `flee` and `protect:<ally id>` for each
   other hostile; the dm-stance guidance once, in the state. Same deadline, same fallback, same
   `StanceSet`. `CombatEngine.setStances` validates every pick as it does the LLM's
   (`dm.decide.StanceQuestions`, `JevStances`).
2. **Typed player intent (format only).** Three questions in one call: is this an action
   (`noul`), which verb of `CombatView.actions()` or `none` (`choice`), at which of the legal,
   ranged or push targets or `none` (`choice`). A non-action, `none`, or a pick under the floor
   hands off to the tools model. This is Q7's tool, answered by a picker; it waits for Q7's tool to
   exist to be compared against (`IntentQuestions`).
3. **Watch weight (format only).** Q8 already decides *whether* a watch is narrated, so Jev is not
   asked that. It is asked how much narration an eventful watch deserves, a `score` from one line
   to a full scene. Waits on M6 phase 2's `WatchSpent` (`WatchQuestions`).
4. **Tone check (format only).** One `noul` per checkable rule in `dm.md` (the player's mind,
   asking what next, game terms, coordinates) and an overall `score`. A soft check: logged and
   counted, never used to hold back a line, because of the 68% (`ToneQuestions`). Runs over
   narration already in `server/sessions/`.

**Decided here, as defaults** (2026-12-18, while building; any can be reopened):

- **Stances first, and only stances in play.** It is the one use with a deadline that Jev's speed
  serves, a closed set the server already validates, and a harness to measure it in.
- **The confidence floor is 0.2** (0.5 until 2026-12-19, when it left Jev pressing every round) (`JEV_MIN_CONFIDENCE`), per pick. A monster whose pick is under
  it plays its role; a round where every pick is under it is a miss. Tune it from the trial.
- **No new event, no schema bump.** A Jev stance call is logged as `ToolCallIssued` in phase
  `STANCE`, named `jev.stances`, with the response body as its arguments: every pick, its
  confidence and every option's probability. `StanceSet` stays the record of what was played. A
  dedicated decision event waits until a second use goes into play, and rides M6's bump to 11.
- **TypeSafe direct by default.** `JEV_URL` switches to any gateway that speaks the same body.

## 4. The shape

`server/src/main/java/dm/decide/`:

| Type | What it is |
|---|---|
| `DecisionClient` | The seam: `decide(DecisionRequest) → Decision`. Not a `DmClient` (ADR-0003): it writes nothing and calls nothing |
| `JevClient` | `java.net.http` against `/v1/systemone`. Key from `.env`, never logged; an error carries the status and `detail` only |
| `DecisionRequest`, `Question`, `Answer`, `Decision` | The API's body as records: `Noul`, `Choice`, `Score` questions and answers; bounds checked before a call |
| `StanceQuestions`, `JevStances` | Use 1: the format, the reading, and the call against a deadline, logged |
| `IntentQuestions`, `WatchQuestions`, `ToneQuestions` | Uses 2 to 4: format and reading, not wired |

Config (`.env.example`): `JEV_API_KEY`, `JEV_MODEL` (default `jev-latest`), `JEV_URL`,
`JEV_MIN_CONFIDENCE`, and `DM_STANCES=jev`. With `DM_STANCES=jev` and no key, the server logs an
error and the tools model keeps the pass.

Tests (`server/src/test/java/dm/decide/`) run with no key: a scripted client, a local HTTP stand-in
for the endpoint, and response fixtures built by hand from the documented schema
(`src/test/resources/decide/README.md` says so). Jev's picks replay identically because a replay
reads `StanceSet` and never asks.

## 5. The trial

**First run** (`emberdelve-jev.1`): put the key in `.env`, then `cd server && ./gradlew jevProbe`.
It sends one request per use, prints each answer with its latency and tokens, and writes the bodies
to `server/build/jev-probe/`. `--args='--print'` shows the requests without sending. If a real body
differs from the hand-built fixture, the real one replaces it and the tests follow it.

**Stance trial** (`emberdelve-jev.2`): `cd server && ./gradlew stanceTrial`. Generated sites 1 to N,
every room with occupants, the scripted fighter from full health, the real `GameEngine`. Before
each enemy round one picker's stances are played and the others are asked on the same board and
only recorded. It writes `docs/evidence/jev-stance-trial.md`: outcomes as played, and per picker
the calls, p50, p95 and max latency, misses, mean lowest confidence, agreement with what was
played, the stance mix, and Jev's tokens and cost.

```bash
./gradlew stanceTrial                                          # play jev, ask the tools model too, 5 sites
./gradlew stanceTrial --args='--play llm --shadow jev'         # the other way round
./gradlew stanceTrial --args='--play roles --shadow jev,llm --dice 1'   # baseline, same dice
./gradlew stanceTrial --args='--fake-jev --shadow none'        # no key: checks the plumbing only
./gradlew stanceTrial --args='--saved'                         # ask Jev about every saved enemy round
```

Outcomes differ between runs as soon as stances differ, so compare outcomes across `--play` runs on
the same `--dice`, and compare picks with `--shadow`. A trial is a measurement, not a verdict: a
model takes a slot on a played session (ADR-0008). The played check is `DM_STANCES=jev` in the
real client, a delve with at least three fights, the session kept in `docs/evidence/`.

## 6. Out

- Jev in the mechanics, reconcile or prose passes, or anything that fills an argument: it cannot.
- Jev deciding legality, damage, a roll, or whether a watch is eventful (Q8 settled that).
- Holding back or rewriting prose on a tone reading.
- Images and `box` questions.
- Latency work on the DM path beyond the stance pass (AGENTS.md anti-goal).

## 7. What approving this changes in AGENTS.md

Nothing until a use is adopted. If the stance trial and a played session sign Jev for the stance
pass: a new ADR amends ADR-0007 for a second provider in that one slot; the stance line under
*LLM tools* names `DM_STANCES=jev`; *The DM's models* records the pick with its numbers in
`docs/notes/models.md`. The locked-decisions row for the LLM provider gains Jev for stances.

## 8. Open questions

**Q1. What does Jev have to show to take the stance slot?**
*Recommendation:* in the stance trial over 5 sites, no deadline misses and a p95 under 500 ms; a
stance mix that is not all `press` (the LLM's own mix is the reference); agreement with the tools
model of at least 70% of monster-rounds; then one played session where no monster does something
the fiction makes absurd (a fresh skeleton fleeing, a whole room falling back).
*Pushback:* the tools model is not ground truth. If Jev disagrees with it and the fights read
better, is agreement the wrong bar?

**Q2. After stances, intent or tone?**
*Recommendation:* tone first, as a read-only report over existing sessions: it needs no new tool
and no played session to learn whether Jev can see the narrator's rules. Intent needs Q7's tool
built first, which is its own bead and touches the mechanics pass.
*Pushback:* intent is where speed shows in play, and it is the use that grows into voice input
later. Is it worth building Q7's tool now for it?
