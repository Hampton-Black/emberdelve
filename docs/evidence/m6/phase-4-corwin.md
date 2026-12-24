# Corwin’s detour through the mine

2026-12-24 · [Hampton’s session](20261224-203643-17ed2e34.jsonl) · Region 282905994 · `emberdelve-m6o.26`

Corwin set out alone, recovered both shares of the expedition supplies, camped
and brought the reliquary out of the abbey. From hero selection to victory took
53 min 35 s of wall time. The log contains 694 walking steps, 18 inspections
of 15 distinct clues or locations, nine typed turns and six fights.

The party spent eight whole watches travelling and inspecting, one on leaving
the mine and two in camp. The bell rang on watch 11. The abbey started with
two segments of ALERT (lines 2098–2100). Corwin still won. This is one late
win with a particular hero, route and set of dice.

## Where the walk stopped

| Lines | What the engine recorded |
|---|---|
| 209–222 | The first watch rolled 1 on 1d6. Fresh droppings signalled a bat. The route cleared immediately. Narration arrived 14.65 seconds after the sign. Walk, stop and walk orders then arrived within 3 ms of each other. |
| 436–464 | On the second watch the bat rolled 6 + 3, friendly. It cost no fight. The split slate inspection came 4.28 seconds after the roll. The first mine entrance inspection came 49.27 seconds after it, at line 477. |
| 790–834 | Leaving the mine gave wolf tracks. The party changed course and avoided this meeting. Camp restored the party once. |
| 1396–1410, 1619–1632 | New tracks appeared on watch 8. On watch 9 the reaction was 1 + 2, hostile. Greyfang entered the clearing. |
| 2034–2040 | The bell rang. No sign stopped the route. The first narration arrived 16.56 seconds after the watch tick. The next order followed within 3 ms. |

`WatchLoop.spend` can pause for a sign. Separately, `WsHandler.regional` waits
for `WatchLoop.act` to return before sending the view. The prose call in
`DmService.narrateJourney` runs inside that wait. Even the warning the player
needs to choose a direction arrives late. In a dungeon, `overlay.gd` holds
movement while `Table.actions_held()` is true, and `Table` queues diffs behind
the voice. Exploration doors already have an exception.

## Why chasing Snikkit felt different twice

Snikkit had 3 of 10 HP after Shatter and a grazing Fire Bolt. Jev chose
`FLEE`. The goblin dashed west into the hoard (564–570), ending the fight
without a spoken escape. Corwin followed. ALERT brought a patrol and the
initiative order included the same Snikkit (582–591).

| From the party crossing into the hoard | Elapsed time |
|---|---:|
| Combat started | 7.5 ms |
| First narration segment | 16.17 s |
| First enemy stance recorded | 52.25 s |
| Rizzle moved | 53.01 s |

The three arrival clips totalled 548,490 bytes, about 34.3 seconds of speech
at the configured 128 kbit/s. The client did not log actual playback duration.
`Table` holds combat during arrival and `WsHandler.handOffAfterVoice` waits
for the client to finish speaking before starting the enemy turn. The guard
protects timed reactions such as Shield.

Snikkit then disengaged and fled east back into the previously visited room
(603–612). The second flight was narrated. Corwin returned at line 698.
Snikkit was still alive there. No initiative followed. The narration mentioned
fallen goblins and missed the survivor. `GameEngine.crossExit` checks fresh
hostile spawns and entry clock effects. A returning escapee can satisfy neither.

Greyfang used `FALL_BACK`, disengaged and moved five squares (1651–1656).
Corwin’s next Fire Bolt missed, but Potent Cantrip dealt four damage and
killed the wolf (1657–1659). There was no `Fled` event. The retreat had no
line and `Beats.changedBoard` returned the party to the road before the usual
kill narration.

## What the player could learn

Nell’s bundle (418) promised white marks. None of the five mine dressings
contained that trail. The recorded exits at line 482 show exactly where a
mark would help. North from the entrance led to the passage. North again
led to the cache. West led to Snikkit and the hoard. Corwin went west first.
The hoard fight accounted for all 16 points of attack damage dealt to Corwin.
All three hits came from Rizzle’s shortbow. Across the mine, goblins made
nine ranged attacks and two melee attacks. The goblin description gives it
a shield and scimitar, the token equips a dagger and the prose at 656 names
a crossbow.

The journey prompt supplies the immediate facts and the phrase “the party”.
It omits the roster. The prose at 1406 and 1409 introduced Kaelin and Sorrel.
Only Corwin appears in `PartySpawned` (3). The same prompt described walking
during camp (827–831). In the abbey the DM announced fulfilment at 2237.
The contract actually ended on extraction at 2259.

## Timing evidence

The session header names `claude-haiku-5-5` for tools and
`glm-5-3-flash-uncensored` for prose. The server log records Jev 1.14.0
for stances. All 15 stance calls returned choices. Of 20 monster decisions,
11 were `FALL_BACK`, seven `PRESS` and two `FLEE`.

| Server log measurement | Samples | Median | Slowest |
|---|---:|---:|---:|
| Jev stance call | 15 | 0.215 s | 0.875 s |
| Combat prose to first token | 17 | 0.847 s | 17.575 s |
| Speech synthesis per clip | 180 | 0.403 s | 1.711 s |
| Typed turn through reconciliation | 9 | 6.304 s | 7.831 s |

The slowest measured combat reply followed Snikkit’s second escape. The first
narration in the deeper abbey fight also came 16.13 seconds after initiative
(2169–2170). Event gaps include queueing and parsing. Only the server metrics
above time individual calls. No provider timeout or rate limit appeared.
The one handler error was a move onto a solid square at (10, 8).

The last inspections preceded `SiteChosen` by 8.68 s at the mine and 16.99 s
at the abbey. Those gaps include player time. The entry click has no timestamp.
`Expedition.enter` dresses the rooms before recording entry. From entry to the
first logged opening line took 0.87 s and 0.78 s respectively. On leaving the
mine, the last travel line was logged 1.50 s after `SiteLeft`. Neither log
measures the time until the client draws the scene and accepts input.

## Replay

From `server/`, run
`./gradlew run --args='--replay ../docs/evidence/m6/20261224-203643-17ed2e34.jsonl'`.
All 2,027 compared events matched. Line numbers refer to the 2,260 original
JSONL records. Replay checks the engine outcomes. It skips the generated
narration and cannot reproduce network or playback delays.
