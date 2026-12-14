# ADR-0015: The parser decides who speaks, not the model

**Status:** Accepted 2026-12-14 (back-filled; the rule has held since M0)
**Milestone:** M0

## Context

Narration is a text channel with inline `[[speaker]]` markers (ADR-0004), and each speaker has a
voice. The first design trusted the model to open and close markers around each line of dialogue.
Dry runs produced four distinct failures: opening with `[[skeleton]]` and never closing it, speaking
twice off one marker, putting the marker *after* the dialogue, and omitting the marker on a second
line. Prompt text was tried first against each one and none of it held reliably. A prompt line
telling the model to "return to `[[narrator]]` when the speech ends" made it worse: the model
obeyed and then never re-marked the skeleton, so every later line came out in the narrator's voice.

## Decision

`NarrationParser` decides who speaks, by one rule: **quoted runs belong to the marked creature;
everything else belongs to the narrator.** A marker names who is speaking and stays in force until
another marker; an unmarked quotation goes to the last creature that spoke. A blank line closes a
quotation, so one stray `"` cannot flip the parity for the rest of the turn. Any segment with no
letter or digit in it is dropped. `prompts/dm.md` describes markers in the same terms the parser
applies them, and never contradicts the parser's default.

## Consequences

- Marker failures are fixed in the parser and covered by its tests, not patched in prompt text.
- The prompt and the parser must agree. Any change to marker wording in `dm.md` is checked against
  the parser's rule first.
- An unmarked quotation has to be guessed at. Since the player's own voice became the narrator's to
  use, the guess is conditioned on whether the player's sentence says they spoke
  (`docs/playtest-findings.md`, *Since fixed*).
- Rejected: stricter prompt instructions (tried, unreliable), and a tool call per line of dialogue
  (breaks streaming, which is the reason for ADR-0004).

## Related

ADR-0004. `docs/notes/voice.md`, *Measured, and worth keeping*. `AGENTS.md` invariant #7.
