# Wren tests shorter combat introductions

2026-12-24 · [Hampton’s session](20261224-233038-062422b4.jsonl) · Region 920171732 · `emberdelve-m6o.29`

Wren fought five times, recovered the supplies and looted the hoard in the
Abandoned Mine. Wren got out with the objective (904–906), avoided two wolf
encounters (971, 1195) and finished on the road after five watches. Hampton
reported that combat started much faster.

## How soon an enemy acted

The median fell from **31.43 s to 6.44 s**, a saving of 25.00 s (79.5%).
Both logs record `CombatStarted` and the first enemy move or attack. We can
compare three [Isolde crossings](phase-4-isolde.md#what-still-waits) with
four here where enemies won initiative. This excludes player decision time.
Wren started the fifth fight with a typed command and went first (679–690).

| Wren’s lines | First enemy | Spoken line source | Estimated speech | Client hold | First enemy action |
|---|---|---|---:|---:|---:|
| 610–614 | Snikkit | DM, 76 characters | 4.65 s | 5.91 s | 7.02 s |
| 733–737 | Tatter | DM, 80 characters | 5.23 s | 7.78 s | 8.76 s |
| 773–778 | Brakk | Initiative order, 26 characters | 1.65 s | 3.05 s | 4.11 s |
| 828–834 | Rizzle | Initiative order, 18 characters | 1.23 s | 4.88 s | 5.86 s |

Godot’s new `[combat]` timer measured a median **5.39 s** from receiving
the fight to releasing it for the initiative animation. It includes any
earlier speech still playing. Isolde’s client lacked this timer. The server
advanced to the hero’s first turn after a median 32.19 s for Isolde and
7.21 s for Wren. Neither log measures the time from a click to player control.

The biggest change was how much the DM read aloud. Each of Isolde’s three
openings used three clips. Each of Wren’s used one. Estimated median speech
fell from **26.50 s to 3.15 s**. Both runs used ElevenLabs Flash v2.5.
The four clips above were 74,439, 83,634, 26,374 and 19,687 bytes in the
server log. Dividing by 16,000 bytes/s gives their approximate duration at
the requested 128 kbit/s. The first logged line arrived after a median
2.53 s for Isolde and 1.10 s for Wren. That first line can stay in the journal.

## How DeepSeek performed

The prose model changed from `gemini-helium` to
`deepseek-v4-1-flash-1214-unrestricted`. Both runs used low reasoning effort
and `claude-haiku-5-5` for tools. The server’s `COMBAT` lines time prose
**during** the fight. They exclude the opening and voice playback.

| Combat prose | Isolde · Gemini (20 calls) | Wren · DeepSeek (12 calls) |
|---|---:|---:|
| Median time to first token | 1.446 s | 0.858 s |
| Slowest first token | 3.560 s | 1.652 s |
| Median time to complete reply | 1.583 s | 1.284 s |
| Slowest complete reply | 3.728 s | 1.981 s |
| Median characters | 202.5 | 200 |

DeepSeek started 41% sooner at the median and finished all twelve replies
in under two seconds. Typed actions went the other way. Median prose time
rose from 1.71 s to 2.72 s. Including tools and reconciliation, Isolde’s two
turns took 4.95–5.49 s and Wren’s three took 4.23–7.03 s. Neither run had a
provider timeout or rate limit. The opening prompt, speech selection, hero
and encounters changed too. A repeat with Gemini under the same
[short opening rules](../../notes/voice.md#combat-introductions) would make
the model comparison more informative.

## Where the story matched the board

DeepSeek distinguished Snikkit’s miss from Pock’s hit (614–619) and
described Rizzle striking and backing out of reach (834–842). It lost track
of who was alive across rooms twice (`emberdelve-43t`).

* Wren killed Pock (689). The DM then described him lifting the supply
  chest (711). On returning to the entrance, it correctly described his
  body (892).
* Tatter died at 745. Only Rizzle faced Wren at 828. The journal said two
  goblins attacked (829). The sentence exceeded 96 characters, so the
  spoken line came from initiative and correctly said “You face a goblin.”
  The selector checks length and opponent terms. It does not verify counts.
  After Rizzle died (872), the DM added “Tatter stops grinning.” (876).

The server synthesized both the chest line and the last Tatter line.
Neither goblin returned to play. The pursuit issue also recurred before
Pock’s death. He fled (635) and was present on Wren’s return (667–673).
Combat waited for a second typed action after a Stealth check
(`emberdelve-c2p`). On another revisit the DM described the cache as
still shut (883) after Wren had opened it and recovered the supplies
(708–710, `emberdelve-3w5`).

## Replay

From `server/`, run
`./gradlew run --args='--replay ../docs/evidence/m6/20261224-233038-062422b4.jsonl'`.
All 1,209 compared events matched. Line numbers count all 1,308 records.
Replay checks engine outcomes. The timings and voice selections above come
from the live events and the server and Godot logs.
