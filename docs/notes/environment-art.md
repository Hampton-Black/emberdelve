# Environment art

[Reimport evidence](../evidence/m55-crypt-kit.md) · [Existing wall family](room-interiors.md#taller-walls-and-doorways) · [Asset handling](../../art/ASSET_PIPELINE.md)

## The clearing

The [road fight](../evidence/m6/phase-3.md) uses the existing dungeon world.
`Room.build` sends a `GRASS` floor to `world/clearing.gd`. The KayKit
`Hill_8x8x2` plateau meets the walking plane at zero. `clearing.gdshader`
marks the grid from the room's width and height. `THICKET` describes the
solid edge. Two overlapping stones per edge square and extra corner pieces
sit outside the floor. `WallBay.cut` lowers the near course of stones and
shrinks the near canopy as the camera turns. There are no pickable thresholds.

Use the Color1 assets from KayKit Forest Nature Pack 1.0 in
`premium/runtime/environment/forest/`. The trial uses the hill, trees 1A,
4A and 5A, rocks 1A, 3A and 3C, bushes 2A and 3A and grass 1A with their
shared atlas. Keep the models and imports in the private checkout. A plain
checkout uses a plane and low-poly silhouettes with the same edge treatment.

`DAYLIGHT` and `MOONLIT` select the ambient light for travel and camp.
The directional light belongs to the clearing so leaving it removes the
light. `World` suppresses the site backdrop and carried light. `Table`
clears the old board on a fresh scene after combat even when the next
fight has the same room id.

## The landscape on foot

The [Vale survey](../evidence/m6/expedition-survey.png) shows the actual
terrain with the survey lines over it. On foot, `dev/woodland/landscape.gd`
uses trees 1A, 4A and 5A, bush 3A, grass 1A and rock 3A from the clearing's
Forest kit. `mist.gdshader` reads the Color1 atlas for those instances.
The public checkout and the earlier standalone walks retain the Ruins
meshes and procedural scenery. The server supplies the same ground, sight
and legal routes in either checkout.

## One backdrop per site

`Rooms` derives `Backdrop` from the seed in `SiteLaidOut`. Zero, including
the authored site, uses `ABYSS`. Other seeds use an independent `GenRandom`
stream with three equally weighted entries. The same seed keeps the same
choice through room changes and retries. Choices may repeat across delves.
`SceneState.backdrop` sends only the enum. No extra event or seed field is
needed. `--dump 1`, `--dump 3` and `--dump 4` show `BURIED_CRYPT`,
`SUNKEN_VAULT` and `ABYSS` respectively.

Counting `SiteGenerator.generate(seed).toRooms().backdrop()` for seeds
0 through 999 gave 370 Abyss, 336 Buried Crypt and 294 Sunken Vault.
`SiteContentsTest` exercises all nine pairs of occupant theme and backdrop.
The game and the standalone comparison use the same renderer.
See the [matched in-game views](../evidence/m55-live-backdrops.md).

## Surroundings in World

`World/Backdrop` owns scenery below and beyond the drawn floors. It takes the
rectangles of **all** supplied rooms, including black neighbours, sorted by
world position. It never uses exits, occupants or covered walls. A span is
exposed if the next square out lies outside the union. Exactly one occupied
quadrant at a corner gets a cap. The shared wall and its door stay with
`Room`. Dressing has no light, shadow caster, navigation or pick target.

`world/surroundings/backdrop.gd` keys a socket by twice its world midpoint
and its side. `edge.glb` sits just below the floor, with a basalt or scree
shoulder whose variation comes from the socket, crypt kit and site look.
Chains, roots and standing ruins need an entire clear strip beyond the
socket. Revealing a floor can remove a distant anchor while keeping the
stone lip. `scenery.gd` batches outlying fragments in four-square patches.
Only changed patches are replaced. A site reset drops the previous layer's
contents even when the first room has the same name and dimensions.

`World._update_wall_view` passes the actual camera projection to the ring.
The same `WallBay.cut` sweep lowers tall ruins with their feet fixed.
Unshaded stone, mist and water fade to one colour at eight squares. They
also dim near other rooms and follow the current lighting preset. Water
samples depth and colour already rendered in this viewport. Reflections
end at the screen edge. The water and the rocks are visual only.

## Standalone controls

After importing the Godot project, run `python3 art/tools/preview_backdrops.py`
from the repository root or open `art/tools/m55-backdrops.command` on macOS.
The launcher uses JDK 25 and starts a local server with the DM and speech
disabled. Set `JAVA_25_HOME` and `GODOT` if needed. Use `[` and `]` to cycle
the looks, **Wide** to pull back, and **New delve** to reset the override
and see the next site's choice. Add `--generate 3` to pin the Sunken Vault
or `--verify` to check four site starts and exit.

## Sockets

One Blender unit becomes one Godot square. Work at unit scale in Blender with
Z up, X along the wall and +Y outside. Export with +Y up. In Godot the north
wall runs along X, its inside faces +Z and the walking plane is Y = 0.
Rotate around Y using `Room.WALL_ANGLES`. All sizes below are X × Y × Z
after import. Use the one-unit fighter as the reference.

| Part | Socket and size | Surface |
| --- | --- | --- |
| `ashlar.glb` | Bottom centre on the wall plane. 2 × 2 × 0.5. The core reaches both ends at X = ±1. | Mortar behind five staggered courses of cool, pale and weathered slate. Both sides have relief. |
| `edge.glb` | Top centre on the same plane. One unit along X, down 0.72, from Z = −0.36 to +0.25. The continuous core ends at X = ±0.5. | Mortar, slate, limestone cap and umber. Longer lip outside. |
| `basalt.glb` | Top centre. 1 × 3.8 × 1 below the socket. | Dark shaft, lighter fracture planes. |
| `scree.glb` | Top centre. 1 × 1.65 × 1 below the socket. | Shorter fractured column with the same shoulder width. |

The rock tops sit 0.42–0.58 below the edge socket and 0.18 outward in the
sample. Embed the top in the edge. The rocks have no mating faces. The four
original Emberdelve modules use flat normals, opaque single-sided materials,
roughness 0.94, zero metallic and no image files. See [provenance](../../godot/world/kits/LICENSES.md).

The controls come from the public KayKit Dungeon Pack 1.1 (Kay Lousberg,
CC0). `Room` keeps the existing one-square flag, two-unit wall and window
bays, short returns, 0.62 corner posts, caps, doorway and brass sill.
`wall_doorway` at 0.5 scale supplies a two-unit frame and a 1 × 1.375
leaf centred on the exit. `PropPlace.into` resolves the existing `pillar`
appearance through `appearances.json` with a 1.6 height and 0.9 footprint
limit. The fitted pillar measures 0.6 × 1.6 × 0.6, with a ground-centred
pivot and the room's yaw. The fighter uses the same height in both
checkouts, with the public Knight standing in for the Champion.

## Repeat the inspection

Run from the repository root with Godot 4.7.2 and, for rebuilding only,
Blender 5.2.2 LTS. The examples use the macOS app paths. A fresh Godot
checkout needs two import passes before the first test run.

```sh
GODOT=/Applications/Godot.app/Contents/MacOS/Godot
"$GODOT" --headless --path godot --import
"$GODOT" --headless --path godot --import
"$GODOT" --headless --path godot -s addons/gut/gut_cmdln.gd -gtest=res://test/test_crypt_kit.gd -gexit
"$GODOT" --path godot --windowed --resolution 1440x900 --fixed-fps 30 --audio-driver Dummy --script res://dev/crypt_kit/preview_gut_cmdln.gd
```

The last command renders eight PNGs to `server/build/reports/crypt-kit/`
and quits. The script suffix activates `Net.started_for_tests()` so the
inspectors never join a running game. The harness reads the authored
crypt and the entrance in `tiled-entrance.jsonl` from disk. It builds one
room at a time with `Room.build`, shows the north run at full height and
exchanges only the two nearest full stone spans beside the door. A low
stand holds the references outside. This inspection leaves the playable
rooms, the camera cutaway and the surrounding site untouched.

## Replace one part

Edit the corresponding builder in `art/tools/crypt_kit.py`. For example,
change the slate tones or stagger of the ashlar courses, keeping the core
and face limits above. Then run the following command and repeat the Godot
import, tests and inspection. Omit `-- --only ashlar` to rebuild all four.

```sh
/Applications/Blender.app/Contents/MacOS/Blender --background --factory-startup --python-exit-code 1 --python art/tools/crypt_kit.py -- --only ashlar
```

The exporter starts empty in a background process, builds at the origin,
triangulates and checks closed, consistently wound surfaces. It exports one
selected object per GLB with applied transforms, normals and embedded
materials. Leave cameras, lights and animations out. Keep Godot root scale
at 1 and retain the import sidecar so the resource UID survives replacement.
The same socket also accepts a manually modelled GLB with that basename.
Keep working files private. Review the runtime diff and update
`art/public-assets.txt` per the asset pipeline before committing a replacement.
