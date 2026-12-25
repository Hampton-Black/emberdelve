# Latency: targets, measurements, and why they are not the gate

Moved out of `AGENTS.md` on 2026-12-14. The decision is ADR-0005 (the dice are the latency budget). Keep the table current so a regression stays visible.

**The gate is multi-turn consistency, not speed** (`m0-evaluation.md` §4.3). Every complaint from
both played sessions was the DM contradicting a world it had already established; not one was
about a wait. With a slow, natural voice, a pause reads as the DM thinking. Keep these numbers so
a regression stays visible, and do not propose latency work on the DM path unprompted.

| Path | Budget | Where it stands |
|---|---|---|
| Keypress → the UI acknowledges the input | < 100ms | no model in this path |
| Keypress → first mechanical feedback (dice in the air) | < 1.2s | **measured in play 1.1–2.5s**, median ~1.3s |
| Keypress → first spoken word, **gap filled** | < 8s | measured in play 4.0–10.2s end to end |
| Keypress → first spoken word, **nothing on screen** | < 2.5s | **missed — 2.5–3.6s.** See `m0-evaluation.md` §4.1 |
| Click-to-move → token starts moving | < 100ms | no model in this path. T10 |
| Full enemy round resolved and narrated | < 4s | **measured ~3s** — 1.5s to resolve, 1.3–1.6s to narrate |

## Dungeon crossings

On 2026-12-24 the three live Vale logs gave us a lower bound on how
long a room pass could run before an entry request. Measure from the
first `HexRevealed` observation of the entrance to the last inspection
of that entrance before `SiteChosen`. The old logs have no click time.

| Expedition | Site | Sighting → inspection (log lines) | Lead |
|---|---|---|---:|
| [Corwin](../evidence/m6/20261224-203643-17ed2e34.jsonl) | Mine | 371 → 480 | 124.94 s |
| Corwin | Abbey | 2033 → 2092 | 122.11 s |
| [Isolde](../evidence/m6/20261224-223250-48376849.jsonl) | Sealed doorway | 584 → 622 | 75.57 s |
| Isolde | Abbey | 1079 → 1142 | 31.34 s |
| [Wren](../evidence/m6/20261224-233038-062422b4.jsonl) | Mine | 508 → 590 | 43.43 s |

The median lead was 75.57 s. Wren also saw the abbey at line 69 and
never entered it. Preparing all six sightings would have spent one
five-room pass on a skipped site, plus any retries.

### Controlled comparison

From `server/`, run the [Godot exercise](../evidence/m6/phase-4.md#the-recorded-journey)
with a fixed delay in place of the five parallel calls. The first command
starts at the door. The other two start at first sight.

```sh
./gradlew expedition --args='--exercise --dress-ms=1500 --at-door'
./gradlew expedition --args='--exercise --dress-ms=1500'
./gradlew expedition --args='--exercise --dress-ms=16000'
```

One run each on seed 1, windowed at 1920 × 1080 with the exercise's
screenshots enabled and voice off. All three replayed 689 events
identically. Times below are milliseconds from the **first abbey entry
request**, except lead (work before the request) and wait (time blocked
on the pass). The client and server each measure from their own request
boundary. The scene is ready when the client finishes installing it.
Walking also waits for the fade.

| Start and delay | Lead | Wait | Server sent | Client received | Ready | Can walk |
|---|---:|---:|---:|---:|---:|---:|
| Door, 1.5 s | 0 | 1509 | 1514 | 1516 | 1675 | 1949 |
| Sighting, 1.5 s | 12638 | 0 | 5 | 13 | 168 | 407 |
| Sighting, 16 s | 12605 | 3402 | 3407 | 3416 | 3571 | 3840 |

In the second run, returning to the Vale took 417 ms to control and
revisiting the abbey took 420 ms with zero dress wait. The two interior
doors took 97 and 105 ms. This exercise measures overlap with travel.

### Live comparison

[Corwin’s three-site expedition](../evidence/m6/phase-4-corwin-glm.md#entering-the-three-dungeons)
recorded 6.253 s, 8.113 s and 6.444 s of room dressing. Each pass finished
before entry. Click to walking took 405–407 ms. At the abbey the prose
model took 17.944 s to start and Corwin moved during the wait.

### Reading a live crossing

Match the client's `[crossing]` and server's `CROSSING` by `id`. The
client generates it when it sends `travel` with `enter`, `enterExit` or
`freeText`. Only a reply that changes the board produces a crossing.
`DRESS` records the place, seed and total duration. At entry
`dress=ready`, `running`, `cold`, `failed` or `off` describes the pass at
the door. `scene_sent_ms` includes the wait. The id is only for joining
logs. The event log and replay need no timing fields.

`received_ms` and `ready_ms` bracket the client handoff. `first_narration_ms`
is the first incoming line for speech, `first_subtitle_ms` its reveal
and `playback_end_N_ms` the voice backend finishing sentence N. Muted
lines report `silent_ms`. `narration_end_ms` is the server's end marker
and can precede playback. A watch on exit can arrive after that marker.
An exit without a cue has no speech stamps.

`control_walk_ms`, `control_turn_ms` and `control_ending_ms` mark the
first usable frame for walking, the hero's turn or the ledger. An incoming
fight shows **Initiative pending** in place of the text prompt until
`initiative_ms`. A reaction offered before the hero's turn gets its own
`reaction_ms`. The existing `spoken` and `reactionShown` messages still
govern the handoff and reaction window.

## Why these are not the numbers in `docs/milestones/m0-build-plan.md`

The plan's targets — first token < 800ms, first spoken word < 1.5s — come from a text-chat mental
model, where the first token *is* the experience and silence before it is the whole cost. This
game is not that. There are dice on the table and a voice talking, and those change what the
player is actually waiting through.

Two consequences:

- **"First token" is the wrong thing to measure.** What matters is the first moment something
  *happens* — a die leaving the hand. That is a tool-phase number, not a prose number, and it is
  why `TurnMetrics` logs `FIRST FEEDBACK` in preference to everything else it records.
- **Speech latency is only expensive when nothing covers it.** With dice tumbling for ~1.5s and
  the tray holding until narration starts, a seven-second wait for the first word does not read as
  a wait. With an empty screen, two seconds does. Hence one budget split into two.

## What T13 decided — measured over two played sessions

Both questions are answered in `docs/milestones/m0-evaluation.md` §4, against 12 typed turns of real play
rather than the dice-building sample the question warned about. In short:

1. **How often is a turn tool-free? 42% of turns — 5 of 12 — showed the player nothing**, and the
   2.5s row is missed on every one of them. The cause is structural: the mechanics phase runs *in
   front of* the prose phase, so a turn that requests no tools pays the whole tool latency as dead
   air and buys nothing with it. A rejected call is the same silence with a round trip behind it.
   **Judged in play to be a non-problem** — neither player remarked on a wait, and against a
   spoken narrator a pause reads as the DM thinking. Recorded, not scheduled. If it is ever worth
   fixing: a speculative prose call started in parallel and discarded if tools fire, or a visible
   thinking beat. Never a faster prose model; prose was never the problem.
2. **Is ~20 seconds of speech per turn too long? No, but the ceiling is at the limit.** Mean typed
   turn measured **315 characters, ~16 seconds**; the two 25-second outliers were the skeleton-spawn
   beat (which earns it) and the since-fixed replay bug. No change for M0. Re-measure after the
   repeat fix has a real session behind it.

**Read `TurnMetrics`' counter with care.** It logs `n/m turns used dice` but increments on
`toolCalls() > 0`, so it counts a turn whose only call was rejected and a turn whose call produced
no dice. `FIRST FEEDBACK` is the honest signal — over the same 12 turns the counter said 8 and the
feedback line said 7.
