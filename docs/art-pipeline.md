# Art pipeline — decisions so far

Settled with Hampton on 2026-12-12, one question at a time. This is the starting point for any
session doing art work, live in Blender or headless. Where it and `AGENTS.md` disagree,
`AGENTS.md` wins; nothing here changes an invariant, a locked decision or an anti-goal there.

Sketch work lives on branch `claude/project-thread-week88`: `tools/blender/` (scripts, README),
`tools/blender/rooms/` (room templates as JSON), `godot/dev/sketches/village/` (village kit and
scene). Renders are on the "Emberdelve tile sketches" page.

## Look

- **KayKit is scaffolding, not the end state.** It is replaced a whole biome at a time, once a
  replacement passes a feel test in play. Never mix styles inside one biome.
- **Keep KayKit's tile shape** — hex size, pivot, facing, scale, `KAYKIT_MODULE = 4` — so the
  Godot map and room code does not change when a biome's art does.
- **Style: chunky bevel plus stepped, terraced height, kept KayKit-simple.** Hampton is fine with
  KayKit's own look for now; what he wants more of is variety in how pieces are used.
- **Blender only for reference.** No reference images; react to blockouts.
- **Sites use a modular kit** (floors, walls, doors, pillars, props) laid out by the M1 site
  generator. The same pipeline should stretch to crypts, cemeteries, dungeons, caves, villages and
  cities.

## Files and variation

- **Commit both the scripts and the accepted glTF.** Explore on throwaway branches; only accepted
  sets land. Move to Git LFS if the models get heavy (the repo holds ~15 MB of KayKit today).
- **Scripts are headless Blender Python** (`bpy` from pip works). Live exploration in Blender is
  fine, but anything kept is frozen into a script in the repo that exports glTF.
- **Variation is a mix:** 3–5 baked variants per tile, plus rotation, tint and prop scatter chosen
  at runtime in Godot from the seed.

## Rooms: hand-made templates, varied by seed

Generic pieces assembled procedurally were set aside in favour of **whole hand-laid rooms with
spots that vary**. Pieces are the vocabulary; rooms are data.

- A **template** is the game's room JSON (the Room Preview dock's format: size, `floorType`,
  `wallType`, `lighting`, props in the server's prop format) plus:
  - `slots` — a few spots per room, each with two or three options; an option is a small group of
    props using only existing types and appearances (`content/appearances.json`);
  - `doorSockets` — places a door may be cut; a seed opens some of them;
  - `scatter` — small dressing (bones, pots, cobwebs) placed by the seed.
- A seed resolves a template into a room: one option per slot, doors at chosen sockets, dressing.
  The generator picks templates and joins them at sockets; the LLM dress pass may pick slot
  options.
- **Rooms are not baked Blender scenes.** Good details become reusable chunks later (an alcove
  slot holding altar / collapse / bone pile) once they have been seen.
- Hidden options carry a `revealHint`, so a generated room has something to find (the M3 finding
  that generated rooms have nothing to find).
- First set: six crypt rooms in `tools/blender/crypt_rooms.py` (ossuary, pillared hall, shrine,
  fallen tomb, embalmer's room, founder's tomb), three slots each.

## Previewing in the Godot editor

Goal: see and tweak art in the editor without a full build and play.
The Room Preview dock (`godot/addons/room_preview`, `godot/dev/preview_room.gd`) is the base. Plan
to extend it with:

- overworld hex preview;
- generated sites — **a fresh site from the running backend by seed**, with no game session;
  **layout only by default**, the LLM premise and dress pass behind a toggle;
- a game-lighting toggle;
- live reimport of changed glTF.

## Backdrops: past the playable tiles

Settled with Hampton on 2026-12-14. A backdrop that reaches past the playable area lifts the whole
look. It comes from the same split as the tiles: **Blender scripts make the pieces, Godot places
them from the seed.** Nothing is hand-built per room.

- **Interiors are carved out of solid rock.** Dark rock at wall-top height surrounds every room
  that is drawn and fades into the background colour about ten squares out, with a sparse seeded
  scatter (rubble, roots, broken masonry) along the outside of the walls. Not rooms floating over
  a drop.
- **One rock look per biome**, not per room template. Templates gain no field; a whole crypt
  shares one rock so rooms join without seams.
- **The overworld fades into fog.** Four to six rings of hexes past the map edge continue the
  nearby biome by seeded noise, cheaper the further out, and fade to the fog colour. No terraced
  edge, so Blender needs no skirt pieces.
- **Blender (scripted, beside `tiles.py`):** rock caps and rim scatter pieces, 3–5 variants each,
  per biome.
- **Godot:** placement only, from the room outlines the client already has and the room-id hash
  the floors use. A view layer like camera facing: no server change, nothing in `Table`.

Constraints that come from the code as it is:

- **Never a pick target.** `World.pick_at` is a plane and AABBs, so a backdrop mesh cannot steal a
  click as long as it stays out of `_target_under` (ADR-0011; the brazier lesson in `AGENTS.md`).
- **Darker than an unvisited room.** `Room.UNLIT_TINT` is what a BLACK room reads as; rock at or
  above it stops the fog of war reading.
- **Only around drawn rooms**, so the rock never gives away the shape of rooms not yet seen.
- **Width:** the exploration camera shows a few squares past the walls, combat up to about ten
  (`CameraRig` clamp and half heights). Size the falloff to that.
- Shading the rock and the fade counts against the one-evening lighting timebox in `AGENTS.md`.
- Use a distance falloff in the material rather than leaning on Godot's fog: the camera is
  orthographic, and that path is unmeasured here.

Rough effort: interiors about two evenings, one of them the Blender kit. The overworld waits for
the hex map, then two or three days. The Room Preview dock gets a backdrop toggle.

## Characters

- **Adventurers:** KayKit body and rig. New archetypes come from swapping heads, gear and palette.
- **Gear:** separate meshes attached to hand, back and head bones, made by headless Blender
  scripts in the same style.
- **Monsters:** base mesh generated in **Tripo** (chosen 2026-12-14 over Meshy, whose free-plan
  owlbear had holes under the body and by the tail), using a KayKit character render as the style
  reference. Every monster then goes through a **cleanup step** — reduce polygons, remap to
  KayKit's flat colour atlas, fix scale — so styles never mix. Hampton is on a paid Tripo plan:
  paid outputs are his, stay his after cancelling, and are not used for training (Tripo terms
  §5.2.2, §5.3, updated 2026-11-13). Keep models private. The full steps are *Monster pipeline*
  below.
- **Rigs:** a handful of shared body types — humanoid, four-legged, winged, crawler, blob — each
  with one rig and one animation set. Plus a few fully custom signature monsters (e.g. a dragon,
  a beholder).
- **Animations:** KayKit's set for humanoids. For every other body type, Claude-made keyframed
  loops in Blender: idle, walk, attack, hit, death, plus cast, ranged attack, dodge and interact.
  Emotes later.
- **First build: an owlbear, end to end** — AI base mesh, cleanup, four-legged rig, animations, and
  into the Godot editor. Done live in Claude Code on the Mac through the Blender MCP. The Tripo base
  mesh exists (2026-12-14) and passes on shape beside the Knight in Godot; under torchlight its own
  texture goes red-orange and its flat facets read as crumpled, both of which cleanup fixes.

Remember `AGENTS.md` § Characters: each kit in its own folder, figures sit under the wall
(~0.8 units on a 1.0 square), `Token` measures the bounding box, and swapping a model is one entry
in `MODELS` in `godot/world/tokens/token.gd`. A new monster is new art, not a new entity type —
`AGENTS.md` invariant 10 still governs what the engine knows about.

## Monster pipeline

Agreed 2026-12-14. Hampton generates; Claude runs Blender and Godot. Each step done by hand on the
owlbear is frozen into a headless script under `tools/blender/`, so the rest of the roster runs as
a batch.

1. **Monster sheet.** One row per monster in a small data file in the repo: body type, size class,
   palette colours, pose, and how to remake it (prompt, reference image, Tripo task id).
2. **Reference image.** ChatGPT or Nano Banana, with a KayKit Knight screenshot attached and the
   same prompt template every time. Neutral stance, legs apart and clear of the body; A-pose for
   humanoids. Add a side view when backs come out wrong — Tripo builds from several views.
3. **Tripo, image to 3D.** Two or three versions, keep the best. Leave texturing on: its colours
   are the guide for step 5, not the final look.
4. **Fewer triangles.** Tripo smart low-poly or a Blender decimate, to about 6,000–8,000 triangles
   (KayKit's Knight is 5,800 in nine parts; the Skeleton Warrior 5,934 in ten). The owlbear decides
   which of the two is cleaner.
5. **Blender cleanup.** Scale to size class, feet on the ground, facing forward, transforms applied;
   fix holes and flipped faces; smooth shading with an angle limit. Then snap each face's Tripo
   colour to the nearest swatch of the KayKit palette atlas. That snap is what keeps every monster
   in one style.
6. **Rig in Blender.** Fit the body type's shared rig: bones move to fit, names and hierarchy stay,
   so every animation of that body type plays on it. Humanoids go on KayKit's own rig
   (`kaykit_animations/Rig_Medium_*`) and get KayKit's clips for free.
7. **Animate in Blender.** The nine clips (idle, walk, attack, hit, death, cast, ranged attack,
   dodge, interact) once per body type; every monster of that type reuses them.
8. **Godot.** Export glTF into the monster's own kit folder, add it to `MODELS` in
   `godot/world/tokens/token.gd`, and check it under the game camera and torchlight from all four
   corners, beside the Knight.

**Why not Tripo's rig and animations.** Each Tripo rig is a new skeleton, so its motions are per
monster, paid per monster per clip, and in Tripo's style rather than ours. Shared rigs mean five
clip sets cover the whole roster. Tripo's rig stays a fair shortcut for a one-off signature
monster.

**The M5 roster by body type** (spec §8, `2026-12-12-m5-combat-rules-design.md`):

| Body type | Monsters | Rig |
|---|---|---|
| Humanoid | skeleton (KayKit, done), zombie, goblin, hobgoblin, ghoul, ogre | KayKit's |
| Four-legged | giant rat, wolf, owlbear | new, owlbear first |
| Winged | giant bat | new |
| Blob | gray ooze | new |
| Crawler | giant spider | new |

The ogre is larger than KayKit's medium rig; check whether it scales or needs its own.

**Credits.** Estimated 100–150 Tripo credits a monster (versions, texture, low-poly), so all twelve
fit in one month of Professional's 3,000. Generate them as one batch in one paid month.

**Order.** Owlbear end to end (proves the four-legged rig and the scripts), then the ghoul (M5's
first new monster; proves the KayKit-rig fit), then the batch.

## Live setup (Mac)

1. Open Claude Code in the `emberdelve` folder and check out `claude/project-thread-week88`.
2. Install the Blender MCP add-on in Blender, start its server from Blender, and register the
   MCP server with Claude Code.
3. Optional: a Godot MCP, so Claude can open scenes and run the editor checks.
4. Read this file, then `tools/blender/README.md`.

## Open

- **Room Preview dock first, or denser rooms first?** The six crypt rooms read sparse at the game
  camera. Paused while the live setup happens.
- **Loose dressing in the client.** Scatter is new data that nothing addresses and the client does
  not draw today. Hampton decides whether it goes into the game, given the anti-goal on adding
  props.
- **Tiled floor heights.** `room.gd` sinks each floor tile by its own top, so the decorated and
  rocky tiles sit lower than plain ones on TILED and CRACKED_STONE floors (the chapel and gallery
  show it). Worth a bead.
- **Biome seams:** a shared neutral hex rim with border props, or transition tiles. Not decided.
  The fog fade softens the outer edge of the map, not the seams inside it.
- **Backdrop hint at rooms ahead.** Whether the rock hints at unexplored rooms (a crack or a line
  of roots toward an unopened door) or stays blank. Hampton wants to see both first: build it as
  a switch in the Room Preview dock and decide on screen.
- The village kit's Godot scene (`godot/dev/sketches/village/village_sketch.tscn`) has not been
  opened in Godot yet.
