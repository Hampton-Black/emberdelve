# Models: the pick, and how a model earns a slot

Moved out of `AGENTS.md` on 2026-12-14. `AGENTS.md` keeps the current pick and the rule; this is the reasoning. The decision itself is ADR-0003 (two models) and ADR-0008 (picks come from played sessions).

**Current pick, signed 2026-12-13 on three played sessions (ADR-0008, "Re-signed"):**

```
DM_MODEL_TOOLS=claude-haiku-5-5
DM_REASONING_EFFORT_TOOLS=none
DM_MODEL_PROSE=claude-opus-5-5
DM_REASONING_EFFORT_PROSE=low
```

It replaced `qwen3-next-80b` + `gemini-3-8-flash`, the pick signed at the M2 gate and held through
M4. Played against DeepSeek and Sonnet 5.5 in the prose slot, Opus 5.5 was the only writer whose
inventions became threads it came back to. Its cost is length (median 439 characters a beat, over
the 400 ceiling on two beats in three) and money (~$2 an hour of play, against ~$0.25 for Gemini).
Haiku 5.5 made 76 tool calls across the three sessions with one harmless rejection.

The DM is **two models, not one**: phase 1 decides tool calls on `DM_MODEL_TOOLS` and any prose
it writes is discarded; phase 2 writes narration on `DM_MODEL_PROSE` while the dice are still
animating, which is what buys it permission to be slow. Never literals — always these config
strings. Narration stays on exactly one model; splitting *it* makes tone drift audible between
turns. Full reasoning and the measured end-to-end numbers: **ADR-0003**.

`DM_REASONING_EFFORT_PROSE=low` is what Opus 5.5 was played and signed at; its default (`medium`)
was never measured. For Gemini 3.x Flash it was **not optional** — it cannot turn thinking off and
took 9–15s to a first word at default, an empty screen the dice cannot cover. Leave it unset for
models that do not take the parameter — a bad value 400s the turn.

`DM_REASONING_EFFORT_TOOLS` is the same setting for the mechanics slot, and the dress pass that shares
its model. **It is not optional for the pick either:** at `low` Haiku 5.5 took ~2s to a first tool
call, at `none` ~0.5s, and first feedback in the Opus session was a 0.9s median. Unset only for a model that does
not reason, like the old `qwen3-next-80b`. The warning below about Claude with thinking disabled
writing a tool call as text has not been seen in 76 played calls — keep watching for it.

Four things to carry into any model change. The evidence for each is in **ADR-0008**:

- **A capability flag is a claim, not a behaviour.** Require both `supportsFunctionCalling` and
  `supportsResponseSchema`, then measure against the real tool schema — several models that
  advertise function calling narrate instead. Most `e2ee-*` models report `false` and are
  incompatible outright.
- **Judge the tail, not the median.** Two finalists were disqualified for multi-second stalls
  with no error and full quota. Bimodal is worse than consistently slow.
- **The pick's own tail is live.** `qwen3-next-80b` showed 14.3s and 15.5s tool phases in play
  that no benchmark caught, and `deepseek-v4-1-flash` stalled 17.9s once in a benchmark that its
  first round had passed clean. Haiku 5.5's worst first feedback in play was 1.9s, from the one
  session whose server log was kept — a small sample. Watch `FIRST FEEDBACK` in a real session.
- **A model that hallucinates props can hold the tools slot**, because its prose is discarded —
  `qwen3-next-80b` did for three milestones. That safety is void the moment anyone promotes it to
  prose.

**If you ever route to Claude directly:** never set `thinking: {type: "disabled"}` on Opus 5 — it can
write a tool call into visible text instead of emitting a `tool_use` block, with no error raised. Use a
low effort setting instead. A dropped tool call is the silent failure `AGENTS.md` warns about.

A candidate enters a slot on a **played session**, not a benchmark — single-shot numbers against
a multi-tenant provider measure a moment, not a steady state.
