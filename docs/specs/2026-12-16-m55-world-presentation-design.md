# M5.5 — World presentation

> Does the dungeon feel like a place?

**Status:** Built; gate passed 2026-12-18 ([evaluation](../milestones/m5.5-evaluation.md)). The
camera, approved for integrated playtesting on 2026-12-17, was accepted at the gate as
[ADR-0016](../adr/0016-bounded-orbit-keeps-a-tactical-view.md). Epic `emberdelve-m55`.

Builds on [M1](../milestones/m1-evaluation.md), [M5](2026-12-12-m5-combat-rules-design.md) and
[Ember & Filigree](https://github.com/Hampton-Black/emberdelve/blob/d1290a67d4fa61af4e8e46f3ac53f6963a510997/docs/specs/2026-12-13-chrome-ember-and-filigree-design.md) §§4, 7 and 12. The
[M5 evaluation](https://github.com/Hampton-Black/emberdelve/blob/d1290a67d4fa61af4e8e46f3ac53f6963a510997/docs/milestones/m5-evaluation.md)
and Chrome are on the M5 branch. Use that client for the baseline.

## 1. Why here

A generated room has a layout, light and a history. At the current distance a new monster can be
too small to recognise, and the floor ends in black. Come closer and the nearest wall hides the
party. This is one problem to solve together. Decide what the player sees before paying to make
a library of walls and props for the wrong distance.

M5 passed on 2026-12-16. First check the integrated HUD in play. Then change the view on the
same five-room sites. The player should be able to turn towards a doorway, recognise the figure
standing beside it, cross, look back and still know where they are. When a fight starts the
same doorway and figure should make sense on a grid.

The study tried a closer view, bounded rotation and a doubled section of the crypt. It showed
how easily a foreground wall can hide a figure. It did not exercise live picks, every shared
wall or the combat HUD. Those are the expensive assumptions to test first.

## 2. The camera and the space Chrome leaves it

Keep the one `World` and its `CameraRig` in `godot/world/camera_rig.gd`. Facing, pitch,
distance and easing live there as local view preferences. `Table` remains the source of game
state. No wire fields, events, save data or changes to replay.

| Input or transition | Behaviour |
|---|---|
| Enter exploration | Follow the acting party member. Start at a diagonal, about 35° above the floor, in perspective. Aim for 1.25× the current figure size at the party. |
| In exploration hold right mouse over the world and drag | Horizontal motion orbits continuously. Vertical motion tilts between 25° and 58° above the floor. Stop at either limit. No roll, free flight or panning into another room. |
| Wheel over the world in exploration | Ease the distance towards or away from the party. Clamp before clipping the figure or exposing the far edge of the scenery. Keep the focus on the party. |
| Q/E or quiet-bar arrows | Go to the next diagonal in that direction and return to the starting pitch. From a diagonal this is 90°. Keep zoom. A drag interrupts a snap. |
| Cross and return | Follow the arrival square, keeping world bearing, pitch and exploration zoom. A new delve starts at defaults. |
| Enter a fight | Align to the nearest diagonal at isometric elevation. Ease out to a four-corner orthographic view that fits the decision. Q/E rotates by 90°. A combat hello settles immediately. |
| Leave a fight | Restore exploration zoom, pitch and bearing. A deliberate turn in combat selects the new diagonal for exploration. |

Option 4 in the [camera review](../evidence/m55-camera.md) uses a 25° vertical field of view,
a span of 8.64 units at the focus plane and a focus half a unit above the party. Zoom ranges
from 1× to 1.85× relative to the old 10.8-unit span. Narrow the lens while pulling back to
keep the change to parallel projection small.

**Chrome owns screen space.** Use `emberdelve-chr.16` for the usable rectangle in each mode.
Exploration gets the open view. In combat, respect the rails, action bar and plates as the
frame animates. Measure the actual controls on resize. Give the rig the rectangle in WorldView
coordinates and use the same transform for the rendered frame, pointer and projected labels.

**Combat owns the minimum view.** Include the server-supplied legal targets or aim squares for
the selected action and the hovered area footprint. Fit before the player aims. Keep the framing
steady as the pointer crosses candidates, for example by fitting the union once on selection.
Keep this fit when turning between corners. An automatic adjustment must never move the intended square
out from under a click. The rig has no opinion on range, line of sight, cover or legality.

## 3. A click still means what the player sees

Chrome forwards world gestures through `WorldView.gui_input` in SubViewport coordinates.
Scroll a journal and it scrolls. Type Q or E and it types. A reaction prompt, panel or overlay
that consumes input keeps it. Releasing a drag outside the view, losing focus or opening a
modal ends the gesture. A drag or wheel event sends no gameplay command.

Project and pick through the same live camera. In `World.pick_at`, keep the nearest living
token first, then the active door if nearer than the floor. A floor ray names a square only
when `room_at` says it is in the current room. Keep the existing server refusal for a solid
square. Re-evaluate hover under a stationary pointer while the camera or frame moves, including
the door tag, target plate and area preview. Clear stale hover when leaving the view.

Today `World._target_under` uses the visual bounds of a door. Doubling the frame would let a
lintel intercept a click intended for the floor. Give the visible leaf or threshold a dedicated
pick region tied to the active exit ID. When the leaf is cut away, keep a visible threshold
marker with a matching hit region. No invisible wall-sized target.

## 4. Taller architecture, continuous cutaway

**One square is still one world unit.** Keep floor coordinates, figure scale, blocking squares,
wall planes and exit centres. Build a measured kit in `room.gd` around those anchors. The study
used a roughly 1 × 1 × 0.25 wall and a door leaf about 0.50 wide by 0.69 high next to a
roughly 0.8-high Knight. Aim for a 2 × 2 × 0.5 wall module and a 1 × 1.38 leaf. Match window
and trim proportions. Check the opening against large figures and keep the walkable side clear.

1. Work in wall intervals in the entrance-anchored world frame. Honour the server's
   `coveredWalls` omissions. Reserve openings at the given centres before packing solid runs.
2. Place two-unit bays where they fit. Use short masonry, jambs and corner returns for the
   remainder. A half-unit end is a real case. At close doors share trim or narrow the surround.
   Never round an exit onto a module boundary or stretch the whole room.
3. The nearer-to-entrance room owns shared stone. The current room hangs the one actionable
   door, even on a run it omits. Check both directions of a crossing, unequal widths and odd
   lengths. Track a missing owner on the wire separately under `emberdelve-xgg.9`. Scenery must
   never conceal a broken wall seam.

For example, take a 12-unit run from −6 to +6 with the door centred at +0.5. A two-unit
door bay occupies −0.5 to +1.5. That leaves 5.5 and 4.5 units of stone. Two full bays on
each side leave a 1.5-unit return and a 0.5-unit return. Check that the opening still lines
up from the other room.

**Every wall can become foreground.** Continuously test wall spans between the camera and the
active floor or figures, including spans owned by other drawn rooms. Lower the obstructing
upper parts together with their windows, trim and attachments. Keep a continuous stone base
(start near 0.3 units), distinct thresholds and the exit cue. Restore the far side to full height.
Ease the change across corners so two adjacent spans can be low together. It must work while
dragging, after release and through a snap. Avoid a one-frame opaque flash or floating handle.

The cut is visual only. A solid boundary still reads as solid at walking height. Only a real
exit reads as a way through. The same rule covers tall scenery. No extra sight, actors, light,
targets or movement become available through the cut.

## 5. One environment kit and a backdrop for generated rooms

**Make one crypt kit first.** Keep the existing playable floor and props as controls. Use one
floor edge, the wall family above, one existing prop appearance and a small rock or broken
masonry set to prove the process. The artist should be able to replace a piece and preview it
in a real generated layout without editing that room.

| Stage | Contract |
|---|---|
| Source | Record provenance, licence, reference figure and intended dimensions. Use Blender for pieces that must join. Tripo is optional for an isolated irregular form. No paid generation is required. |
| Blender | Work against a one-unit square. Use a ground pivot at the documented socket, consistent facing, applied scale and matching end profiles. Check both faces, corners, normals and materials under raking light. |
| Godot | Export GLB with its textures, keep kit folders separate and check imported bounds against the socket. Use existing appearance mappings for props. Keep licensed sources private and a working public fallback. |
| Review | Show a straight run, short return, shared door and figure in the same light at both pitch limits. Capture the piece in an authored room and a generated one. Record export settings and the repeatable preview procedure in the environment art note. |

**Surround the visible footprint.** First meet the authored-room test in `emberdelve-chr.18`.
For generated sites, take the union of floors already drawn, including dim and near-black
neighbours. Place dressing only beyond its exposed edges. Fill outside corners once, keep
inside corners clear and remove overlapping decoration when another room appears. Never ask
for hidden layouts. A missing room is no evidence of a passage.

The [matched comparison](../evidence/m55-surroundings.md) and the 2026-12-17 playtest
support keeping all three treatments. Choose one backdrop per generated site from its seed
on an independent stream. Keep the Abyss, Buried Crypt or Sunken Vault through crossings,
backtracking and replay. Consecutive sites may draw the same treatment. The authored crypt
uses the Abyss. These are visual variations outside the floor. They convey no terrain
or information about occupants. Vary pieces by stable world edge, position and kit,
independent of draw order. Rebuild affected edges on a footprint change, clear on a
new site, and keep unchanged edges stable on backtracking. A camera turn changes visibility,
never which rock was chosen.

Keep the ring darker than visited rooms, fading into the background before its outer edge is
visible at maximum zoom-out. Preserve `LIT`, `DIM` and `BLACK` room treatment. No real spill
lights, exit colours, collision, pick shapes, navigable tiles or interactable silhouettes.
Test against void from the same pose. The first thing to catch the eye should still be the party.

## 6. Order of work

| Phase | Gate before moving on |
|---|---|
| 0. Integrated baseline | Play the M5 client with Ember & Filigree, save matching views and input cases, and settle §9 before changing the camera. Resume Chrome T3 (`chr.16`) against that baseline. |
| 1. Camera and picking | T3 passes. The closer view, drag, wheel, snaps, combat fit and pointer tests pass at intermediate bearings before larger geometry enters play. |
| 2. Architecture | Walk both ways through a shared doorway. Orbit a full turn beside a wall at each pitch limit. No hidden figure, false exit, doubled door or stolen click. |
| 3. Environment kit | A second import reproduces the joins and scale in §5. The public checkout works without private art. Resume Chrome T12 (`chr.18`) with that kit and the working T3 frame. |
| 4. Generated surroundings | The authored ring passes T12. Generated outer edges stay dressed through reveal, return and rotation with no information leak. |
| 5. Played gate | Record the player's verdict and evidence under §7. A screenshot alone cannot settle the question. |

## 7. What earns a pass

Use the authored crypt and gallery as a repeatable control, then a mixed odd/even generated
layout with a partial shared wall. M1 seed `15265905` is a useful layout reference. Build a
current fixture if needed. Never resume or upgrade an old log.

**Regression evidence.** Run `godot/test.sh` from the repository root and `./gradlew test` from
`server/`. Project known visible points
and pick them back in both HUD modes, at two window shapes, at diagonal, straight-on and
intermediate bearings and both pitch and zoom limits. Include a moving frame and a still
pointer. Check a live token, adjacent tile, door from both sides, visited floor, decorative
edge, area preview and reaction prompt. Record wrong IDs, lost clicks and unexpected commands.
Any reproducible mismatch blocks the gate. Camera-only gestures leave the event log unchanged.

**Play evidence.** Explore two unfamiliar generated sites in the desktop client. Include a
close-quarters fight and a caster aiming an area. Cross and return, rotate near a corner and
zoom to inspect a figure. Ask the player where they can go, what they recognise on return,
and whether the surrounding space feels like part of the dungeon. Record any need to fight
the camera to select a square, read a threat or recover orientation.

Pass when the player recognises a place on return and judges the world convincing, with clear
exits and readable fights in both runs. No exposed hidden content, false routes or loss of
combat information. Save seeds, client revision, window sizes, matched before/after views,
a rotation clip, test results and the player's words in `docs/milestones/m5.5-evaluation.md`.
Record exceptions explicitly. Update the roadmap and carry unresolved findings to Beads.

## 8. Scope and decisions

1. **Where does it land?** Settled 2026-12-16. After the M5 gate and a check of the new HUD,
   before environment production at scale and the overworld. Existing character work can continue.
2. **How much freedom?** The study favoured bounded vertical motion, continuous yaw, wheel zoom
   and taller walls with a view-dependent cut on every side. Preserve a predictable diagonal
   recovery view. The hybrid in §2 was chosen for playtesting on 2026-12-17.
3. **Does looking farther change exploration?** No. Keep room crossings, clocks, prompts,
   darkness and the server's current legal sets. Continuous traversal and fog belong to the
   later open-map spec. Terrain, cover, hazards, new prop types, additional biomes, a full
   tileset replacement and a lighting overhaul are out of scope.

## 9. What approval changes in AGENTS.md

Hampton chose option 4 for the integrated playtest on 2026-12-17. ADR-0016 replaces the
camera portion of ADR-0006. The regression checks in §3 and the played gate in §7 still apply.

| Area | Replacement |
|---|---|
| Look | Stylized 3D at native resolution with KayKit-class meshes, linear filtering and real lights. Keep figures and the combat grid legible. |
| Camera | Bounded perspective orbit and wheel zoom in exploration. Four orthographic isometric corners in combat. Q/E and quiet-bar buttons recover diagonals. ADR-0016 |

Server authority and [ADRs 0009–0011](../adr/README.md) stand. The world keeps its entrance
anchor, the server assigns shared stone, and only the current room can be addressed.
