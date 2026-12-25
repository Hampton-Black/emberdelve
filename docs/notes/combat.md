# Combat: how a fight is shipped, paced and shown

Moved out of `AGENTS.md` on 2026-12-14. This describes combat as built through M4 and M5 (gate passed 2026-12-16). The rules came from `docs/specs/2026-12-12-m5-combat-rules-design.md`, phase by phase; the presentation rules here survived it.

> Parts of this were written for the retired Vite/React client (ADR-0006). Where a line names a browser or a web API, the rule carried over to Godot and the mechanism did not.

Initiative, movement, one melee attack, and since M5 phase 1 (spec §15, beads `m5c.2`–`m5c.8`)
an action economy: one action, one bonus action and one reaction a round. The action can be
Attack, Shove (SRD 5.2: the target's STR or DEX save against DC 8 + STR + proficiency; knock
prone, or push 5 ft only where there is room), Dash, Disengage or Dodge; the bonus action is a
potion, which heals 8. Leaving a foe's reach provokes an opportunity attack, taken automatically,
one per foe per move. Effects are kept on `CombatRecord` and end at turn boundaries, at a round
limit, on a repeat save, or with the fight. A prone creature stands for half its speed before it
can move. Stat blocks derive the hero's attack (`CombatStats`); damage carries a type and
defenses apply.

**M6 road fights** use that same initiative order, legal moves, actions and enemy
turns. The [clearing](overworld-exploration.md#road-fights-in-phase-3) has no
exits. `GameEngine.onFightStart` skips the dungeon ALERT tick. On victory,
`CombatEngine.settle` closes combat before `WatchLoop.wonFight` resumes the road
or the interrupted night. On death only the region ends.

**Pursuit** (M6 §11, `emberdelve-c2p`). `Fled` moves the enemy to another
room and raises ALERT. The party still has to finish the fight before it can
follow. On a live crossing, `GameEngine.fugitiveHere` checks the current
site’s flight events against the living creatures in the destination.
Detours do not clear hostility. Death ends it and the next site starts
with its own cast, even where ids repeat. A wary occupant alone still
allows conversation.

First-visit occupants arrive as usual. If an entry clock starts combat,
that initiative order already includes the fugitive. Otherwise a living
escapee starts one fight with the same HP and position. Replay follows
the recorded `CombatStarted` events so a log from before the fix still
reproduces its original decisions. See [retreat cues](voice.md#retreats-and-clearing-victories).

**Since M5 phase 2** (spec §16b, beads `m5c.9`–`m5c.15`): saving throws name their ability (schema
7) and go through one path, `CombatEngine.savingThrow`. A stat block may carry `onHit` effects,
read by a small interpreter (`Effect`: apply a condition, or make a save that branches), and
`conditionImmunities`. The nine SRD 5.2.1 conditions are effects: blinded, frightened, grappled,
incapacitated, paralyzed, poisoned, prone, restrained, unconscious, each read from the rules
glossary rather than memory; paralyzed and unconscious *bring* incapacitated, derived when asked.
A paralyzed or unconscious creature fails STR and DEX saves with no die thrown, and a hit from
beside it is a crit. A hero who cannot act still has the turn and ends it by hand, so the lost turn is seen. **Grapple** is an
action beside Shove: same save, `GRAPPLED` sourced by the grappler, dragged at double cost,
escaped with Athletics (or a DEX check standing for Acrobatics), released for free, ended when
the grappler is out of reach or incapacitated. The **ghoul** (SRD 5.2.1 numbers, claw only, its
paralysis until the end of the target's next turn) is on the debug bar and nowhere else: the
generator does not place it and `spawn_entity` does not offer it. A condition reaches the
narrator as a plain beat and as a tag in the world state, never with a duration. No reach
weapons, no ranged attacks, no line of sight, no spells, no concentration: those are 3a and 3b,
each arriving with the content it adjudicates.

**Since M5 phase 3a** (spec §16c): the hero is a level 3 pregen picked on the title screen,
Fighter (Champion) or Rogue (Thief), with class features read from a closed `Feature` enum on the
stat block. Second Wind and Action Surge are counted and come back on M4's rest; Sneak Attack is
its own die on the attack. Rules tests that predate the features build their engine with
`ContentLoader.featureless()`.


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
- **Combat travel follows the resolved path.** `CombatEngine.stepAlong` sends the intermediate
  squares and the actor's current pace for each stretch between reactions. Dragged figures
  slide in the same batch. The server retains its enemy beat (`WsHandler.BEAT_MS`).
  `Clock.hold_for_motion` waits for the moving figure before revealing rolls, attacks or
  subsequent moves. `Table.actions_held` keeps the player from acting on stale legal sets.
- **Death leaves a body.** The entity stays in the repository at 0 hp, the token clamps on its
  `die` clip, and the DM's world state marks it `[dead]`. Tokens revive if the server ever reports
  hit points above zero again — dead is what the server says now, never what it once said.

**Health bar colour is allegiance, not health.** Green is yours, red is theirs; the bar's *length*
carries the hit points. The player's bar used to also warn by going amber then red as it emptied,
and the moment enemies went red that made one colour mean two things — a short red bar was you in
trouble, a long red bar was a healthy skeleton. One meaning per colour. If the danger signal turns
out to be too quiet, the fix is a pulse, not a hue.

`Token` places the bar 0.30 units above a grounded figure's fitted height. Bats need
0.85 units to clear their flight poses. The condition caption follows the bar. At
1440 × 810 in seed 158's depth room, the minimum gap below the bar was about five
pixels across four corners, sampling idle, flight and bite at 30 fps.

**The roll log names who rolled.** Names come from `scene.entities` (the server is the authority on
what a creature is called); the colour comes from the `VOICE` table, so a creature reads the same
whether it is speaking or rolling. Laid out as a grid rather than wrapping flex, so the log scans
vertically — every actor in one column, every total in another.

`debug → start combat` runs the whole fight with no model in the path, for the same reason
`debug → roll d20` exists.
