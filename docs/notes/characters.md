# Characters: tokens and kits

Moved out of `AGENTS.md` on 2026-12-14. Read before changing a figure, a kit or `godot/world/tokens/`.

The public figures live in `godot/world/kits/characters/` and `godot/dev/`.
`Token.model_spec` selects from `MODELS` and `OPTIONAL_MODELS` in `godot/world/tokens/token.gd`.
The full build uses the Champion fighter, Corwin the wizard, Isolde the cleric and the Skeleton
Golem. A public checkout uses the Knight, two tinted Knights and a larger Skeleton Warrior for
those roles.

Three things that are not obvious and cost an hour each if forgotten:

- **Each kit needs its own folder.** Kit GLBs reference textures by relative path; mixing kits
  in one directory silently paints one of them with the other's atlas.
- **One square is one world unit.** The party stands 1.00 unit tall, the skeleton 0.85 and
  the brute 1.35 in both builds. The brute still occupies one square. `Token._fit` measures
  the model before attaching equipment and puts the bottom of the fitted bounds at floor level.
- **Party tokens carry a faint emissive of their own albedo.** Hostiles do not —
  they show where the party's light reaches them. The crypt is genuinely dark away
  from the two braziers, which is right for the room and wrong for the figures
  standing in it. This lifts party tokens off the floor without touching scene
  lighting — do not "fix" the dark crypt by raising the ambient.

KayKit adventurers are skinned; the skeleton kit is the same clip set on a different mesh.
Godot's glTF import gives every instance its own `AnimationPlayer`, so two tokens of one
model do not animate in lockstep.

In exploration and combat, `EntityMoved.walk` carries the base `secondsPerUnit` and
intermediate points in `via`. `Diff.Walk.atSpeed` treats speed as feet per six seconds.
At 30 feet the figure walks one five-foot square per second and runs 2.25.
`Token.walk_to` walks routes up to two grid steps long. Longer routes use
`Token.RUN_SPEED` (2.25 times walking pace) for the whole move. This changes
animation and travel time only. The server still charges the same movement cost.
A diagonal counts as one step for choosing the gait. Travel time uses physical distance.
KayKit figures use `Walking_A` and `Running_A`. The wolf, rat and owlbear loop their own
run. Creatures without a run use their own movement loop at the faster cadence.

For an exploration click, `GameEngine.moveTo` records one event at the approved destination.
Visible blocking props and living figures cause detours. If they completely cut off the
destination, the figure walks straight there because exploration checks only the endpoint.

A second exploration click redirects from the figure's current position. The optional `moveTo.displayed`
square helps the server choose the bends and has no effect on the recorded move. If combat
opens during travel, `World` completes the position correction with a short slide.

`Token.GRIP_HEROES` lists the custom heroes, whose hands close on what they hold.
`Token.mount_weapon` fits their weapon to the closed palm: the Champion's axe at a world
scale of 0.35, Corwin's staff at 0.375, Isolde's mace at 0.35. Each hero names its own palms,
because Isolde's hands are smaller and close nearer the wrist. At 0.375 a spike of her mace
touched the wall in the guard pose; at 0.35 the closest approach is 0.0095. Beside a wall
Corwin keeps 20% of his wall offset at impact. Without it the butt of the staff entered the
wall by 0.022 units; with it the closest approach is 0.014, measured per frame over the strike.
The hobgoblin's axe tilts up 14° at the grip so the lower edge clears the floor during
the chop. `test_optional_art.gd` checks the equipped mesh vertices through each attack
in the full build. See the [melee captures and measurements](../evidence/m55-figure-scale.md#melee-at-the-adopted-scale).

`Token.pick_distance` tests a rounded body around the vertical centre line. Its
height follows the fitted figure and flight offset, with 0.04 units trimmed at
the crown. Its radius is 32% of fitted height, clamped to 0.30–0.40 units.
`World.pick_at` prefers the nearer living body and returns its server square.
Bars and weapons have no pick shape.

`Token._time_strike` retimes the shared KayKit chop and slash copies to the 220 ms
impact used for sound, health drain and the start of a fall. Creature-specific
clips keep their own timing. In the full build, `Token._pose_weapon` uses the
animation playhead to move the equipped figure into an adjacent strike. It reserves
space inside the room for the weapon and turns the large rig's follow-through away
from the wall. The token stays on its server square. See the
[combat comparisons](../evidence/m55-figure-scale.md#combat-polish-after-the-scale-change).
