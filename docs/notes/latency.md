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
