# Isolde walks while the DM speaks

2026-12-24 · [Hampton’s session](20261224-223250-48376849.jsonl) · Region 95283019 · `emberdelve-m6o.27`

Isolde recovered the ward from the Ancient Prison and brought the reliquary
out of the Drowned Abbey. The expedition took 24 min 42 s, seven watches and
five fights. Hampton reported that walking while the DM spoke felt much better.

## Walking in the Vale

The server recorded 343 steps. For the 285 pairs of consecutive `advance`
orders with no other travel order between them, the median interval was
0.377 s and the longest was 0.409 s. The first watch fell between two steps
0.396 s apart (lines 203–209).

| Lines | What happened before the first narration segment |
|---|---|
| 405–419 | The second watch showed wolf tracks and cleared the route. The server accepted a new route 0.275 s after the sign. Isolde took three steps before the line about paw prints arrived at 1.662 s. |
| 1072–1097 | Isolde spotted the abbey and walked the last seven steps to her destination in 2.56 s. The first line arrived 4.85 s after the discovery. |

In [Corwin’s earlier run](phase-4-corwin.md#where-the-walk-stopped), three
orders arrived together after a 14.65 s wait at the bat sign. This time the
sign still stopped the route as designed. Choosing a direction and following
it both worked while the words were pending.

## Walking inside

Two site entries and twelve door crossings produced ten arrivals without
immediate combat. On seven of those ten arrivals the server recorded at
least one move before the first line, nine moves in total. These are
`EntityMoved` events for the cleric with zero combat movement spent.

* On the way back to the Lantern Stair, Isolde moved three times before the
  first sentence at 3.45 s (863–873).
* At the abbey entrance, Isolde moved 2.93 s after `SiteEntered`. The first
  sentence arrived at 4.27 s (1145–1150).
* In the reliquary room, Isolde moved at 1.46 s and the first sentence arrived
  at 3.39 s (1222–1229). She moved eleven more times in the next 26.76 s
  (1232–1242). The three clips contained about 39 s of speech.

The client log lacks click and playback timestamps. The events prove accepted
movement while text was pending. The clip lengths and Hampton’s account support
movement during playback. We cannot count ignored clicks or measure the delay
from clicking Enter to gaining control. Site dressing precedes `SiteChosen`.

## What still waits

All four dungeon fights started within 7 ms of the crossing. In the three
where an enemy won initiative, the first move needed no player decision.
Times below start at `CombatStarted`.

| Lines | First enemy | First line | Estimated speech | First enemy move |
|---|---|---:|---:|---:|
| 641–647 | Greyfang | 2.53 s | 25.2 s | 29.01 s |
| 713–719 | Leatherwing | 1.41 s | 35.0 s | 39.20 s |
| 1170–1176 | Mother Grell | 2.91 s | 26.5 s | 31.43 s |

The bat room’s entire introduction was logged by 1.61 s. Its three speech
requests took 0.706–1.042 s each and returned 560,194 bytes. Speech estimates
use the matching clip sizes in the server log divided by 16,000 bytes/s
(`TtsClient` requests 128 kbit/s MP3). Actual playback can differ.

`Table._finish_narration` releases combat and sends `spoken` after the voice
queue reaches the end of the introduction. `WsHandler.handOffAfterVoice`
waits for that acknowledgement so a timed reaction cannot expire under the
description. The clip lengths account for most of the wait. A shorter opening
that names the immediate threat would be worth testing (`emberdelve-77c`).

Typed turns still hold walking through reconciliation. Inspecting the plaque
took 5.49 s to resolve (1214–1219) and lighting the last torch took 4.95 s
(1295–1300). `Table.end_narration` clears that hold before playback finishes.

The pursuit issue also recurred (`emberdelve-c2p`). Skreel fled into the
passage (793). Isolde returned at 830. The DM named the living bat at 834
and again at 860, with no new initiative roll.

## Server timings and replay

| Server log measurement | Samples | Median | Slowest |
|---|---:|---:|---:|
| Combat prose to first token | 20 | 1.446 s | 3.560 s |
| Speech synthesis per clip | 86 | 0.477 s | 1.078 s |
| Jev stance call | 22 | 0.201 s | 0.571 s |

[Corwin’s combat replies](phase-4-corwin.md#timing-evidence) had a faster
median of 0.847 s but a much slower maximum of 17.575 s. The prose model
changed from `glm-5-3-flash-uncensored` to `gemini-helium`. These runs cannot
isolate the cause of that difference. No provider timeout or rate limit
appeared. The socket closed after victory and the start of a new session log.

From `server/`, run
`./gradlew run --args='--replay ../docs/evidence/m6/20261224-223250-48376849.jsonl'`.
All 1,197 compared events matched. Line numbers refer to the 1,312 original
records. Replay checks engine outcomes and skips generated narration. Timings
come from the live session and server log.
