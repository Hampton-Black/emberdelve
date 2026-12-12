# Blender tile sketches

Procedural sketches for finding Emberdelve's own look. Every piece is built from primitives
in Python, with no reference images and no imported assets, in three style directions:

| Direction | What defines it |
|---|---|
| `chunky` | Thick faceted slabs, flat shading, fat chamfers, saturated colour |
| `terraced` | Everything is stacked tiers: land in strata, stepped block trees, stone in crisp courses |
| `soft` | Rounded, lumpy, smooth-shaded, worn edges, as if pressed from clay |

Each direction builds the same four subjects: grass hexes (with a pond), forest hexes, snow
hexes, and a corner of a crypt (floor, walls, a door, pillars, wall torches). A plain pawn at
the game's ~0.8 figure height stands in each scene for scale.

These are sketches. They exist to be reacted to and then thrown away or refined, not shipped.

### Round 2: settings the kits don't cover

`settings.py` builds a hillside village and a worked mine in the chosen style: chunky
bevel's flat shading and chamfers, with terraced height, kept close to KayKit. Ground is the
square grid in tiers of half a wall (`TIER`).

```bash
python settings.py --scene all --render out/ --export out/glb
```

`--scene` is `village`, `mine` or `all`. `--export` writes `cottage`, `cottage_tall`,
`well`, `stairs`, `mine_support`, `mine_rails`, `mine_cart`, `crystal` and `rock_wall`.

## Run it headless

Either a Blender install:

```bash
blender -b -P tools/blender/sketch.py -- --direction all --render out/ --export out/glb
```

or the `bpy` wheel from PyPI, which is Blender as a Python module (it needs the matching
Python, 3.13 for bpy 5.3):

```bash
python3.13 -m venv .venv-bpy && .venv-bpy/bin/pip install bpy
.venv-bpy/bin/python tools/blender/sketch.py --direction soft --render out/ --samples 16
```

| Flag | |
|---|---|
| `--direction` | `chunky`, `terraced`, `soft` or `all` |
| `--render DIR` | `overworld.png`, `closeup.png` and `crypt.png` into `DIR/<direction>/` |
| `--export DIR` | one `.glb` per piece into `DIR/<direction>/`: `hex_grass`, `hex_forest`, `hex_snow`, `floor`, `wall`, `wall_door`, `pillar` |
| `--samples` | Cycles samples, default 48. 8 is enough to check framing |
| `--size` | render width in pixels, 16:9 |

All three directions at 1280px and 40 samples take a few minutes on four CPU cores. Nothing
here needs a GPU: it renders with Cycles on the CPU.

## How the renders match the game

- **Camera:** orthographic, true isometric elevation `atan(1/sqrt(2))`, 45 degrees round, the
  same as `godot/world/camera_rig.gd`.
- **Crypt light:** the near-black violet background and ambient of `EnvTorchlit` in
  `world.tscn`, and point lights in `room.gd`'s ember colour. The ambient is lifted a little
  over the game's so the stone can be judged; it is not a lighting proposal.
- **Overworld light:** a warm sun and a pale blue sky. The game has no overworld yet, so this is
  invented.

## Conventions the exported pieces keep

Blender is Z-up; the glTF exporter writes Y-up for Godot. Units are game units.

- **Crypt pieces** sit on the game's square grid: 1.0 per square, walls 1.0 wide, 1.0 tall,
  0.25 deep, pivot at base centre. That is KayKit Dungeon at the 1/4 scale `room.gd` applies
  (`KAYKIT_MODULE`), so a piece could stand in for a KayKit one without the room code changing.
- **Hex tiles** are pointy-top, circumradius 1.0, pivot at base centre, top face at 0.3. The
  repo has no hex kit yet, so these are placeholders: `HEX_RADIUS`, `HEX_TOP` and the
  orientation are constants at the top of `tiles.py`, to be set from the KayKit hex pack once
  the overworld picks one.

## Where to change things

`tiles.py` holds the directions. Each is a class with a palette (hex colours, written as seen)
and one method per role: `hex_tile`, `tree`, `rock`, `tuft`, `ice`, `floor_tile`, `wall`,
`pillar`. A new direction is a new class added to `DIRECTIONS`. `sketch.py` holds the scenes,
camera, lights and export.

## Round 3: a village kit, and a mine with its own floor

`village_kit.py` splits the round 2 village into fourteen pieces (cottage, cottage_tall,
cottage_small, well, stairs, riser, ground_grass, ground_grass_dark, ground_cobble, fence,
lamp_post, tree_round, tree_pine, crate). Each is built once at the origin with a base-centre
pivot, and a layout of `(piece, x, y, z, turn)` rows places them. A raised square is `riser`
blocks (one per tier) with a `ground_*` top. The same layout drives both outputs:

```bash
python village_kit.py --render out/           # renders, from linked copies of each piece
python village_kit.py --godot ../../godot     # glbs + village_sketch.tscn under dev/sketches/village/
```

`godot/dev/sketches/village/village_sketch.tscn` instances the pieces with the game's iso
camera, a sun, the lamp lights and an ambient, so the village opens in the editor with no
server. Coordinates go Blender (x, y, z) to Godot (x, z, -y). It was written without a Godot to
run it in; the lighting is a rough match for the Blender render, not tuned.

`settings.py --scene mine` now gives the cave a floor of its own: one faceted surface per tier
with no squares in it, its height and colour drifting by value noise, and a rough rock face on
every drop the camera can see (`cave_floor`, `cliff`). The ledge is three tiers up, reached by a
three-flight stair cut into the face, with taller walls and stalagmites.

## Round 4: crypt room templates

`crypt_rooms.py` holds six hand-laid crypt rooms as **templates**: the game's room JSON
(size, floorType, wallType, lighting, props in the server's prop format) plus

- `slots`: three spots per room, each with two or three options; an option is a small group of
  props, using only types and appearances in `content/appearances.json`;
- `doorSockets`: places a door may be cut; a seed opens `south` and one other;
- `scatter`: looks, a count and `walls`/`anywhere`, for small dressing that nothing addresses.

`resolve(template, seed)` turns one into a room: an option per slot, door props and exits at the
chosen sockets, and a `dressing` list. Hidden options (ossuary and tomb alcove, collapse chest)
carry a `revealHint`, so a generated room has something to find. `dressing` is new data the
client does not draw today.

```bash
python crypt_rooms.py --templates rooms/                     # write each template as JSON
python crypt_rooms.py --resolve tomb --seed 3                # print one resolved room
python crypt_rooms.py --render out/ --samples 40 --size 1280 # three seeds per room + summary.json
```

The renderer builds the room the way the client does (`room.gd`, `MeshProp.fit`): floor tiles
fitted to a square and sunk by their top, KayKit walls at 1/4, torches by lighting preset.
That sinking is why the decorated and rocky floor tiles sit lower than the plain ones beside
them on TILED and CRACKED_STONE floors, in the game as well as here.
