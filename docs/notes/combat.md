# Combat: how a fight is shipped, paced and shown

Moved out of `AGENTS.md` on 2026-12-14. This describes combat as built through M4 and M5 phase 1. M5 (`docs/specs/2026-12-12-m5-combat-rules-design.md`) replaces the rules part as its phases land; the presentation rules here are expected to survive it.

> Parts of this were written for the retired Vite/React client (ADR-0006). Where a line names a browser or a web API, the rule carried over to Godot and the mechanism did not.

Initiative, movement, one melee attack, and since M5 phase 1 (spec §15, beads `m5c.2`–`m5c.8`)
an action economy: one action, one bonus action and one reaction a round. The action can be
Attack, Shove (SRD 5.2: the target's STR or DEX save against DC 8 + STR + proficiency; knock
prone, or push 5 ft only where there is room), Dash, Disengage or Dodge; the bonus action is a
potion, which heals 8. Leaving a foe's reach provokes an opportunity attack, taken automatically,
one per foe per move. Three effects only — prone, dodging, disengaged — kept on `CombatRecord`
and ended at turn boundaries or with the fight. A prone creature stands for half its speed
before it can move. Stat blocks derive the hero's attack (`CombatStats`); damage carries a type
and defenses apply. No reach weapons, no cover, no other conditions, no spells: those are later
phases, each arriving with the content it adjudicates.

**The client lights what the server offers.** `CombatView.actions` lists the verbs open this
turn; `provokingMoves` marks the squares that draw an opportunity attack; `pushTargets` the foes
a push can move; `effects` what is on whom. The combat bar greys every verb not in the list and
the board tints a provoking square differently, and nothing on the client decides either.

**The server ships the legal sets, not the inputs to compute them.** `CombatView` carries
`legalMoves` and `legalTargets` already decided. Nothing on the client knows about speed,
blocking props or reach; `intent()` in `godot/world/overlay.gd` asks whether the clicked square is in a list
that arrived over the wire, and that is the entire client-side movement rule. This is invariant #1
taken literally, and it is why M1 can add difficult terrain without touching the client.

- **`CombatChanged` replaces the whole picture.** A fine-grained "movement decremented" diff would
  let the client's idea of the legal set drift from the server's, which is the one thing
  invariant #1 exists to prevent.
- **Terrain belongs to the room** (`RoomDefinition.isObstructed`), not to combat. Walking into the
  sarcophagus is impossible whether or not anyone has rolled initiative.
- **Both metrics are Chebyshev.** Diagonals cost one square, matching `Entity.isAdjacentTo`. Two
  distance metrics in one combat system is how "why can it hit me from there" bugs start.
- **The skeleton's turn is paced by the server** (`WsHandler.BEAT_MS`). This looks like a layering
  violation and is not: the beat between "it reaches you" and "it hits you" is the DM's, not the
  renderer's. `runAutomaticTurns` takes the beat as a parameter, so tests spend none of it.
- **Death leaves a body.** The entity stays in the repository at 0 hp, the token clamps on its
  `die` clip, and the DM's world state marks it `[dead]`. Tokens revive if the server ever reports
  hit points above zero again — dead is what the server says now, never what it once said.

**Health bar colour is allegiance, not health.** Green is yours, red is theirs; the bar's *length*
carries the hit points. The player's bar used to also warn by going amber then red as it emptied,
and the moment enemies went red that made one colour mean two things — a short red bar was you in
trouble, a long red bar was a healthy skeleton. One meaning per colour. If the danger signal turns
out to be too quiet, the fix is a pulse, not a hue.

**The roll log names who rolled.** Names come from `scene.entities` (the server is the authority on
what a creature is called); the colour comes from the `VOICE` table, so a creature reads the same
whether it is speaking or rolling. Laid out as a grid rather than wrapping flex, so the log scans
vertically — every actor in one column, every total in another.

`debug → start combat` runs the whole fight with no model in the path, for the same reason
`debug → roll d20` exists.
