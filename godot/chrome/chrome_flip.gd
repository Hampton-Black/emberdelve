class_name ChromeFlip
extends RefCounted

## The flip from the veil to the filigree (spec §6.6), the part of it that is a choice rather than
## a fact. The rest of its timing is combat_bar.gd's constants, which stay where they were.

## The "COMBAT" word under the cards, for the sting. Open question 4: cut it if it competes with
## the cards, and this is the one line that does.
const COMBAT_WORD := true
## How long the word holds once the chrome has risen, and how long it takes to leave.
const WORD_HOLD_MS := 900
const WORD_OUT_MS := 420
