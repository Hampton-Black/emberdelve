# Dice and sound

Moved out of `AGENTS.md` on 2026-12-14. Read before changing `godot/dice/`, `godot/audio/`, the dice tray or anything gated on a roll. Every number here was measured; retune by measuring again. The decision is ADR-0005.

> Parts of this were written for the retired Vite/React client (ADR-0006). Where a line names a browser or a web API, the rule carried over to Godot and the mechanism did not.

The dice are not decoration. They are what makes a ~6s prose latency tolerable: something with
weight happens at ~1s, and the narration lands while the player is still watching it.

- **The server decides, the animation displays.** Tumbling faces are noise; the instant a die
  settles it shows `result.faces[i]`. `godot/dice/tumble.gd` is pure and holds this rule
  in one line. No physics library — see the design doc §7 on why most of them are the wrong
  direction.
- **Narration is held until the dice land** (`Clock.hold` from `Table`). Timer-based, not
  driven by the tray node, so the gate still opens if the tray never mounts. Today the
  prose model is slow enough that ordering is never in doubt; a faster one would otherwise
  announce the outcome over a die still in the air.
- **The sidebar log is also gated,** and so are diffs. A record that arrives before the throw
  finishes spoils it, and a hit point bar that empties while the attack die is still in the air
  has answered the question the die was asking. When no roll is in flight the gate is open and
  everything passes straight through, which is what keeps click-to-move inside 100ms.
- **Not every roll animates** — `isDramatic()`, and it keys off *purpose*, not off who rolled.
  Attacks, saves and skill checks throw; damage and initiative go straight to the log. An
  incoming attack is the tensest die in the game and the skeleton throws it, so "animate the
  player's rolls" would gate out exactly the wrong ones. Damage animating after to-hit makes one
  swing read as two; initiative is every combatant at once and the tray throws one roll at a time
  (T12 owns that beat).
- **The tray leaves faster in combat.** Out of combat a roll is a question the DM is about to
  answer, so the tray waits for the answer. In a fight the blow is the answer, so the swing
  dismisses the tray exactly as narration does — the readout dissolves as the sword comes down,
  which is what moves the eye from the tray back to the board. `COMBAT_HOLD_MS` (3s) is only the
  backstop for rolls with no swing behind them.
- **The blow waits for the result to be read** (`IMPACT_BEAT_MS`, 650ms after `revealAt`). The
  swing used to start on the same frame the readout began wiping in — and the wipe itself takes
  260ms — so the player was asked to read "HIT" and watch the hit at once, and got neither. The
  beat is applied to the **gate**, not to the swing alone: the hit point bar, the damage line and
  the blow are all consequences of one roll, and delaying only the animation would have the bar
  emptying before the sword moved.

  Measured, click to swing: dice land 1060ms, total legible 1460ms, readout finished 1720ms,
  swing 2120ms, impact 2340ms. The result stands alone for about 400ms.
- **Everything a blow causes waits for the blow** (`IMPACT_SECONDS`, 220ms — a little past halfway
  through the 417ms swing clip). That gates the hit point drain *and* the drop: a creature that
  falls as the sword starts moving has died of something the player never saw land.
- **Audio carries most of the satisfaction.** Rattle at 0ms, throw at 240ms, one clack per die
  staggered 130ms apart. Every clip gets random pitch jitter; without it the clatter sounds
  canned by the third roll.
- The stakes are drawn from the first frame — you can read "ATHLETICS CHECK · DC 20" while the
  die is still in the air. That is most of the tension.

## Sound

Layer counts, measured. Every layer is scheduled on the **audio clock**, not with `setTimeout` —
a sting is layers a tenth of a second apart and timers smear them together.

| Moment | Layers | What it is |
|---|---|---|
| Exploration walk | 1 per step | three footfalls per world unit, triggered as the figure travels |
| Combat move | 4 | footfalls spread across the slide, capped at four |
| Prop revealed | 2 | a catch, then a short scrape |
| Sarcophagus opens | 5 | stone grinding, the catch letting go, the slab landing, a sub under it |
| **Combat begins** | 4 | three drums and a sub |
| Attack, miss | 4 | three dice, then the blade through air |
| Attack, hit | 6 | + chop and a metal ring, 220ms later |
| Killing blow | 9 | + body, cloth and a sub, 430ms later |

- **A stinger is a transient over a weight.** The metal hits are the transient; `drop()` in
  `godot/audio/sfx.gd` is a baked falling-sine wav, because nothing in these packs is low or long
  enough to sit under an impact. Without it the combat sting is a loud clang rather than an event.
- **`rate` is doing real work.** `boom` and `thud` are only ever played far below speed — a heavy
  metal hit at a third speed is a struck bell, and the creak at half speed stops being timber and
  becomes stone under its own weight. Several "families" are the same clips at different speeds.
- **A hit is three clips and a miss is one.** The blade moves either way; what separates them is
  whether anything is there when it arrives. An explicit "miss" noise would say out loud what the
  silence already says.
- **Consequences wait for the blow** — 220ms, the same delay the hit point bar and the death
  animation use, so the chop, the bar and the drop all land together instead of on the wind-up.
- **The lid is hung off a hostile arriving**, which in M0 is the only way anything ever appears.
  If a second spawn point is ever added, this has to become a property of the prop instead.
- **`Sfx.move_seconds` sets combat slide duration and footstep spacing.** In exploration
  `Token._advance_walk` measures distance between steps so a redirect leaves no queued steps.

**Kenney's fighter voiceover pack was deliberately not used.** It is an arcade announcer — "FIGHT",
"ROUND 1", "FLAWLESS VICTORY" — which is the wrong genre for a crypt, and it would put a second
speaking voice against the narrator. If that flavour is ever wanted it is a whole-game tone
decision, not a sound effect.

Still silent: there is no ambient bed at all. The braziers burn without a sound.

`debug → roll d20` sends a real roll down the real path with no model in it, which is how the
feel gets tuned without burning a turn or an API key.
