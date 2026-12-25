# Corwin brings all three objectives home

2026-12-24 · [Hampton’s expedition](20261225-032354-b85d84e0.jsonl) · [Server and client timings](phase-4-corwin-glm-timings.txt) · Region 534384360 · `emberdelve-m6o.30`

Corwin took **48 min 51 s** from session start to victory. He fought ten
times, recovered the mine supplies, carried the ward out of the prison
and brought the reliquary out of the abbey. The 15 watches break down
into 11 walking, two leaving optional sites and two camping. The bell rang
during the first watch of camp (2306–2308). With the ward, Corwin entered
the abbey with one segment of ALERT (3002).

Hampton reported that the trip felt good, singled out the pursuit and
noticed an unexpected block of text after the long rest.

## Entering the three dungeons

All three passes finished during travel. Each entry logged `dress=ready`
and `wait_ms=0`. Match the request id across the [timings](phase-4-corwin-glm-timings.txt).
Lead is time from starting the pass until the server got the request.
Client times start at the click. The [measurement definitions](../../notes/latency.md#reading-a-live-crossing)
also cover internal doors, typed crossings and exits.

| Entrance | Request id | Lead | Dress pass | Server sent | Client ready | Can walk | First subtitle | Last clip ended |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Mine | 371974394 | 92.899 s | 6.253 s | 21 ms | 138 ms | 407 ms | 1.68 s | 29.26 s |
| Prison | 1220301746 | 40.675 s | 8.113 s | 2 ms | 86 ms | 406 ms | 0.87 s | 31.72 s |
| Abbey | 2429317675 | 1569.358 s | 6.444 s | 2 ms | 62 ms | 405 ms | 18.00 s | 43.85 s |

The pass ran for **20.810 s** in total. That estimates the wait avoided
if the same calls had taken as long at the doors. Older live clients
did not record the click. The [controlled comparison](../../notes/latency.md#controlled-comparison)
isolates the effect of changing when the pass starts.

Returning to the Vale took 407 ms and 404 ms to walking. Across ten
interior doors without a fight, the median was 89 ms. Corwin made four
moves on the return to the prison entrance before the first sentence at
11.14 s (2282–2291). At the abbey, the server waited 17.944 s for the
first prose token. Corwin had moved 2.93 s after entry (2999–3005).

## GLM Flash and DeepSeek

Compare [Wren’s mine run](phase-4-wren.md#how-deepseek-performed) with
Corwin’s full journey. Both used low reasoning effort and `claude-haiku-5-5`
for tools. The prose models were `deepseek-v4-1-flash-1214-unrestricted`
and `glm-5-3-flash-uncensored`. The hero, fights, prompts and number of
sites differed. The notes below compare these sessions only.

| Server measurement | Wren · DeepSeek | Corwin · GLM Flash |
|---|---:|---:|
| Combat prose calls | 12 | 25 |
| Median first token | 0.858 s | 0.788 s |
| Median complete reply | 1.284 s | 1.005 s |
| Slowest complete reply | 1.981 s | 12.523 s |
| Mean complete reply | 1.331 s | 1.573 s |
| Median characters per reply | 200 | 269 |
| Typed turns with timing records | 3 | 9 |
| Median prose time on those turns | 2.723 s | 1.209 s |
| Median total including tools and reconciliation | 6.719 s | 6.323 s |

`COMBAT` measures prose within a fight, excluding the introduction and
speech. GLM finished 24 of 25 replies inside two seconds. The exception
followed the killing Fire Bolt against Tallow (2026–2031). It took
12.133 s to start and 12.523 s to finish. Corwin moved during that wait.
There was no logged provider timeout or rate limit. The final socket
error followed the win and return to the title.

## Pursuit and time to act

Snikkit dashed south (2208–2215). The DM named him and the door. Corwin
followed at 03:55:57.361009 UTC. The same living goblin won initiative
at 03:55:57.362097, **1.09 ms** later (2217–2223). He disengaged,
moved and attacked. After Corwin killed him, the DM described his body
at the pillar (2238–2250). In the abbey the DM counted two bodies on
the return through the passage (3181). I found no invented companion.
The DM confirmed the contract only after extraction (3153–3193).

When an enemy won initiative, timing from `CombatStarted` to the first
enemy move or attack gives a median of **4.60 s** in six fights, down
from 6.44 s in Wren’s four. Corwin’s pairs are 685–690, 2073–2079,
2194–2199, 2223–2231, 3048–3053 and 3091–3097. The short spoken threat
came from the roster in seven of ten fights. The other three used the
model’s opening sentence. These timings include voice and game pacing.

The first usable hero turn took longer. In those six fights the median
click to `control_turn_ms` was **23.45 s**, range 20.56–28.72 s. In
the pursuit the client released initiative at 3.88 s. The server passed
the turn to Corwin at 5.50 s, then the DM described Snikkit’s retreat
and shot. The client unlocked the turn at 27.32 s. The three Shield
decisions elsewhere were recorded at 717, 729 and 3108. The event log
does not measure the time the reaction panel was visible.

## What happened after camp

The engine recorded one camp (2311). The first watch supplied the bell
and the second supplied recovery. The DM finished describing recovery
at 2319, then emitted three more segments of planning text (2320–2322).
They totalled **1,672 characters**. The last segment alone was 1,534.
The next longest anywhere else in the run was 242.

The three matching voice requests produced 49,362, 89,486 and 2,175,938
bytes (server 443–445). At the requested 128 kbit/s that is roughly
**145 seconds of synthesized audio**. The road has no per-line playback
completion stamps. We cannot tell how much played. The server accepted
another walk at 2323. No second rest or extra recovery occurred.

`VeniceDmClient.consume` forwards the response’s ordinary `delta.content`.
`DmService.narrateJourney` asks for one short sentence per fact and
streams to `NarrationParser`. That path has no enforced length limit.
The journal and voice both received the stray text. Two earlier road
sightings also echoed the hero’s identity (1348, 1947). See
`emberdelve-26g` for the regression case.

Two smaller continuity problems remain. The mine granted two potions
and two torches while the DM described a still-fastened chest (672–675).
Varr’s coins and amulet went into the narrated pack without a matching
pickup (3075–3082, `emberdelve-tmy`). The last return to the abbey stair
also ended mid-sentence (3188–3189, `emberdelve-ft9`).

## Replay

From `server/`, run
`./gradlew run --args='--replay ../docs/evidence/m6/20261225-032354-b85d84e0.jsonl'`.
All 2,840 compared events matched. Replay checks the game record.
The live logs supply the speech, model and control measurements.
