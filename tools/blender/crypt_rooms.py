"""Round 4: hand-made crypt rooms with spots where a detail can be swapped.

Each room is a template: a size, a floor, a wall and a lighting preset, the props that are
always there, a list of door sockets, and a few slots. A slot is a spot in the room with a
short list of options, each option a handful of props. A seed picks one option per slot and
which sockets become doors, and the result is an ordinary room in the shape the server already
loads (content/rooms/*.json): same prop types, same appearance ids, nothing new.

    python crypt_rooms.py --templates rooms/            # write the templates as JSON
    python crypt_rooms.py --resolve ossuary --seed 4    # print one resolved room JSON
    python crypt_rooms.py --render out/                 # three variations of every room

Rendering uses the game's own kit models (KayKit dungeon and halloween, the Quaternius packs)
from godot/world/kits, fitted exactly as the client fits them: floor tiles fill a square, wall
modules are scaled by 1/4, props are fitted to their catalog height and footprint. The
sarcophagus, brazier and alcove are the client's own box-and-cylinder props, rebuilt here.
"""

import argparse
import json
import math
import os
import random
import sys

import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sketch  # noqa: E402
import tiles  # noqa: E402
from tiles import Builder, mat, srgb  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", ".."))
KITS = os.path.join(REPO, "godot", "world", "kits")
CATALOG = os.path.join(REPO, "server", "src", "main", "resources", "content", "appearances.json")


# --------------------------------------------------------------------------- templates

def P(type_, appearance, x, y, rot=0, desc="", hidden=False, **extra):
    d = {"type": type_, "x": x, "y": y, "rotation": rot, "hidden": hidden, "description": desc}
    if appearance:
        d["appearance"] = appearance
    d.update(extra)
    return d


def opt(name, *props):
    return {"name": name, "props": list(props)}


def socket(id_, x, y, direction):
    return {"id": id_, "x": x, "y": y, "direction": direction}


TEMPLATES = [
    {
        "templateId": "ossuary", "scatter": {"looks": ["bone_a", "bone_b", "bone_c", "skull", "kaykit_halloween/skull", "ruins/Brick"], "count": 24, "near": "walls"}, "name": "The Ossuary", "width": 10, "height": 8,
        "floorType": "CRACKED_STONE", "wallType": "CARVED", "lighting": "DIM",
        "props": [
            P("REMAINS", "bone_a", 2, 7, 180, "Long bones stacked against the north wall like cordwood."),
            P("REMAINS", "bone_b", 7, 7, 180, "More bones, sorted by someone patient: thighs with thighs."),
            P("REMAINS", "skull", 8, 7, 180, "A row of skulls on the stack, every jaw missing."),
            P("SCENERY", "cobweb", 9, 1, 270, "A cobweb thick enough to hold dust in drifts."),
        ],
        "doorSockets": [socket("south", 5, 0, "SOUTH"), socket("east", 9, 4, "EAST"),
                        socket("west", 0, 4, "WEST"), socket("north", 4, 7, "NORTH")],
        "slots": [
            {"id": "niche", "about": "the north wall between the bone stacks", "options": [
                opt("candle shrine", P("FURNITURE", "shrine_candles", 5, 7, 180, "A shrine of guttered candles set into the bones."),
                    P("SCENERY", "candles2", 6, 7, 180, "Candle stubs pressed into a skull's eye.")),
                opt("plaque", P("SCENERY", "plaque_candles", 5, 7, 180, "A bronze plaque, its names worn smooth by fingers."),
                    P("REMAINS", "bone_c", 6, 7, 180, "A spill of small bones from the stack.")),
                opt("hidden alcove", P("ALCOVE", "", 5, 7, 180, "A gap behind a skull, holding a votive lamp still faintly warm.", hidden=True,
                                       revealHint="A skull in the north stack sits proud of the others."),
                    P("REMAINS", "skull", 6, 7, 180, "A skull set apart from the rest, facing outward.")),
            ]},
            {"id": "floor", "about": "the middle of the room", "options": [
                opt("bone heap", P("REMAINS", "ribcage", 5, 4, 30, "A ribcage on the floor, half sorted."),
                    P("REMAINS", "bone_a", 4, 3, 70, "Bones waiting to be stacked."), P("REMAINS", "skull", 6, 3, 200, "A skull, face down.")),
                opt("two coffins", P("CONTAINER", "coffin", 4, 4, 0, "A plain coffin, lid shifted."),
                    P("CONTAINER", "coffin_decorated", 6, 4, 0, "A carved coffin, lid nailed fast.")),
                opt("sorting table", P("FURNITURE", "table_big", 5, 4, 90, "A trestle table scattered with finger bones."),
                    P("CONTAINER", "bucket", 6, 3, 0, "A bucket of teeth."), P("FURNITURE", "chair", 4, 4, 270, "A stool pulled up to the table.")),
            ]},
            {"id": "corner", "about": "the south-west corner", "options": [
                opt("stores", P("CONTAINER", "barrel", 1, 1, 0, "A barrel of lime."), P("CONTAINER", "barrel2", 2, 1, 0, "Another, its lid split.")),
                opt("collapse", P("RUBBLE", "rubble_large", 1, 1, 20, "The corner of the ceiling, now on the floor."),
                    P("RUBBLE", "rubble_half", 2, 1, 80, "Loose stone from the fall.")),
                opt("cobwebs", P("SCENERY", "cobweb2", 0, 1, 90, "Webs strung corner to corner."), P("REMAINS", "bone_b", 1, 1, 10, "Bones under the webs.")),
            ]},
        ],
    },
    {
        "templateId": "hall", "scatter": {"looks": ["ruins/Brick", "ruins/Bricks", "dungeon_props/Cobweb", "ruins/Candles_1", "kaykit_dungeon/rubble_half"], "count": 15, "near": "walls"}, "name": "The Pillared Hall", "width": 12, "height": 9,
        "floorType": "STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
        "props": [
            P("PILLAR", "pillar", 3, 2, 0, "A plain pillar."), P("PILLAR", "pillar_decorated", 3, 6, 0, "A carved pillar."),
            P("PILLAR", "pillar_decorated", 8, 2, 0, "A carved pillar."), P("PILLAR", "pillar", 8, 6, 0, "A plain pillar."),
            P("SCENERY", "banner", 3, 8, 180, "A faded banner, the device worn to a stain."),
            P("SCENERY", "banner", 8, 8, 180, "Its twin, torn at the hem."),
        ],
        "doorSockets": [socket("south", 6, 0, "SOUTH"), socket("north", 6, 8, "NORTH"),
                        socket("west", 0, 4, "WEST"), socket("east", 11, 4, "EAST")],
        "slots": [
            {"id": "aisle", "about": "the aisle between the pillars", "options": [
                opt("horse statue", P("STATUE", "horse", 6, 4, 0, "A horse statue, its rider long since knocked away.")),
                opt("feast table", P("FURNITURE", "table_big", 5, 4, 0, "A long table, set for nobody."),
                    P("FURNITURE", "table_big", 6, 4, 0, "The rest of the table."), P("FURNITURE", "chair", 5, 3, 0, "A chair."),
                    P("FURNITURE", "chair", 6, 5, 180, "A chair, facing its neighbour.")),
                opt("braziers", P("BRAZIER", "lit", 5, 4, 0, "An iron brazier burning green."),
                    P("BRAZIER", "lit", 6, 4, 0, "Its twin.")),
            ]},
            {"id": "east-bay", "about": "the east wall", "options": [
                opt("library", P("FURNITURE", "bookcase", 11, 2, 270, "A bookcase of rotted ledgers."),
                    P("FURNITURE", "bookcase", 11, 6, 270, "Another, one shelf collapsed.")),
                opt("lanterns", P("FURNITURE", "lantern_standing", 10, 2, 0, "A standing lantern, cold."),
                    P("FURNITURE", "lantern_standing", 10, 6, 0, "Another, its glass cracked.")),
                opt("fallen", P("RUBBLE", "rubble_large", 10, 6, 40, "A fall of stone from the east wall."),
                    P("REMAINS", "ribcage", 10, 5, 0, "Something caught under the fall.")),
            ]},
            {"id": "west-bay", "about": "the west wall", "options": [
                opt("coffins on end", P("CONTAINER", "coffin", 0, 2, 90, "A coffin stood on end."),
                    P("CONTAINER", "coffin", 0, 6, 90, "Another, lid still nailed.")),
                opt("stores", P("CONTAINER", "crate", 1, 2, 10, "A crate of candles gone to tallow."),
                    P("CONTAINER", "barrel", 1, 6, 0, "A barrel."), P("CONTAINER", "chest", 1, 7, 90, "A chest.")),
                opt("empty", ),
            ]},
        ],
    },
    {
        "templateId": "shrine", "scatter": {"looks": ["ruins/Candles_1", "ruins/Candles_2", "ruins/Pot1_Broken", "ruins/Pot2_Broken", "dungeon_props/Cobweb2", "kaykit_halloween/bone_A"], "count": 16, "near": "walls"}, "name": "The Shrine", "width": 9, "height": 9,
        "floorType": "STONE", "wallType": "CARVED", "lighting": "BRAZIERLIT",
        "props": [
            P("BRAZIER", "lit", 2, 6, 0, "A brazier burning green."), P("BRAZIER", "lit", 6, 6, 0, "Its twin."),
        ],
        "doorSockets": [socket("south", 4, 0, "SOUTH"), socket("west", 0, 2, "WEST"), socket("east", 8, 2, "EAST")],
        "slots": [
            {"id": "altar", "about": "the head of the room", "options": [
                opt("candle shrine", P("FURNITURE", "shrine_candles", 4, 8, 180, "A shrine, every candle in it lit."),
                    P("SCENERY", "candles", 3, 8, 180, "Candles."), P("SCENERY", "candles2", 5, 8, 180, "More candles.")),
                opt("sarcophagus", P("SARCOPHAGUS", "", 4, 6, 0, "A sarcophagus on a dais, the lid carved with a sleeping knight.", contains="")),
                opt("stag", P("STATUE", "stag", 4, 8, 180, "A stone stag with its head lowered."),
                    P("SCENERY", "plaque_candles", 3, 8, 180, "A plaque with candles."), P("SCENERY", "plaque_candles", 5, 8, 180, "Another.")),
            ]},
            {"id": "flanks", "about": "either side of the nave", "options": [
                opt("foxes", P("STATUE", "fox", 1, 4, 90, "A stone fox, watching the door."), P("STATUE", "fox", 7, 4, 270, "Its mate.")),
                opt("lanterns", P("FURNITURE", "lantern_standing", 1, 4, 0, "A standing lantern."), P("FURNITURE", "lantern_standing", 7, 4, 0, "Another.")),
                opt("columns", P("PILLAR", "column", 2, 4, 0, "A broken column."), P("PILLAR", "column", 6, 4, 0, "Another.")),
            ]},
            {"id": "approach", "about": "the way in", "options": [
                opt("empty", ),
                opt("pilgrim", P("REMAINS", "skull", 4, 3, 0, "A skull, facing the altar."), P("CONTAINER", "bag", 3, 2, 0, "A pilgrim's bag.")),
                opt("offerings", P("CONTAINER", "vase", 3, 3, 0, "An offering vase."), P("CONTAINER", "pot2", 5, 3, 0, "A sealed pot.")),
            ]},
        ],
    },
    {
        "templateId": "collapse", "scatter": {"looks": ["ruins/Brick", "ruins/Bricks", "kaykit_dungeon/rubble_half", "bone_c", "ruins/Pot2_Broken"], "count": 27, "near": "anywhere"}, "name": "The Fallen Tomb", "width": 10, "height": 10,
        "floorType": "CRACKED_STONE", "wallType": "STONE", "lighting": "DIM",
        "props": [
            P("RUBBLE", "rubble_large", 8, 8, 30, "The roof, come down in the north-east corner."),
            P("RUBBLE", "rubble_large", 7, 8, 110, "More of it."), P("RUBBLE", "rubble_half", 8, 7, 0, "Loose stone."),
        ],
        "doorSockets": [socket("south", 3, 0, "SOUTH"), socket("west", 0, 5, "WEST"), socket("north", 2, 9, "NORTH")],
        "slots": [
            {"id": "fall", "about": "the edge of the collapse", "options": [
                opt("buried", P("RUBBLE", "rubble_half", 6, 7, 60, "Stone spilling into the room."),
                    P("REMAINS", "skull", 7, 6, 0, "A skull in the dust at the edge of the fall.")),
                opt("dug out", P("CONTAINER", "bucket", 6, 7, 0, "A bucket of spoil."), P("CONTAINER", "crate", 7, 6, 20, "A crate of tools."),
                    P("FURNITURE", "lantern_standing", 6, 6, 0, "A lantern left by whoever was digging.")),
                opt("crushed coffin", P("CONTAINER", "coffin_decorated", 6, 7, 30, "A coffin, its end under the fall.")),
            ]},
            {"id": "centre", "about": "the middle of the room", "options": [
                opt("sarcophagus", P("SARCOPHAGUS", "", 4, 4, 90, "A sarcophagus with a crack across the lid.", contains="")),
                opt("broken pillar", P("PILLAR", "column", 4, 4, 0, "The stump of a pillar."),
                    P("RUBBLE", "rubble_half", 5, 4, 40, "The rest of it.")),
                opt("standing pillar", P("PILLAR", "pillar", 4, 4, 0, "The one pillar still holding.")),
            ]},
            {"id": "south-west", "about": "the south-west corner", "options": [
                opt("pots", P("CONTAINER", "pot1", 1, 1, 0, "A clay pot."), P("CONTAINER", "pot2", 2, 1, 0, "Another."),
                    P("CONTAINER", "pot3", 1, 2, 0, "A tall pot.")),
                opt("bones", P("REMAINS", "bone_c", 1, 1, 30, "Scattered bones."), P("REMAINS", "ribcage", 1, 2, 90, "A ribcage.")),
                opt("chest", P("CONTAINER", "chest_gold", 1, 1, 90, "A chest half under the dust, its lock rusted through.", hidden=True,
                               revealHint="Something boxy under the dust in the south-west corner.")),
            ]},
        ],
    },
    {
        "templateId": "embalmer", "scatter": {"looks": ["ruins/Pot1_Broken", "ruins/Candles_2", "dungeon_props/Bucket", "bone_b", "dungeon_props/Bag_Coins", "dungeon_props/Cobweb2"], "count": 18, "near": "walls"}, "name": "The Embalmer's Room", "width": 9, "height": 8,
        "floorType": "STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
        "props": [
            P("FURNITURE", "table_big", 4, 4, 0, "A stone table with channels cut in it."),
            P("FURNITURE", "bookcase", 2, 7, 180, "Shelves of jars, most of them empty."),
        ],
        "doorSockets": [socket("south", 4, 0, "SOUTH"), socket("west", 0, 3, "WEST"), socket("east", 8, 5, "EAST")],
        "slots": [
            {"id": "table", "about": "around the table", "options": [
                opt("at work", P("REMAINS", "ribcage", 5, 4, 0, "A ribcage beside the table."),
                    P("CONTAINER", "bucket", 3, 4, 0, "A bucket under the drain channel.")),
                opt("jars", P("CONTAINER", "vase", 5, 4, 0, "A tall jar."), P("CONTAINER", "pot1", 3, 4, 0, "A canopic pot."),
                    P("CONTAINER", "pot3", 4, 3, 0, "Another.")),
                opt("cleared", P("FURNITURE", "chair", 4, 3, 0, "A chair pushed back from the table.")),
            ]},
            {"id": "north-wall", "about": "the rest of the north wall", "options": [
                opt("more shelves", P("FURNITURE", "bookcase", 6, 7, 180, "More shelves.")),
                opt("plaques", P("SCENERY", "plaque", 5, 7, 180, "A plaque of rules for the dead."),
                    P("SCENERY", "plaque_candles", 7, 7, 180, "A plaque with a candle.")),
                opt("banner", P("SCENERY", "banner", 6, 7, 180, "A banner of the embalmers' guild.")),
            ]},
            {"id": "stores", "about": "the east wall", "options": [
                opt("barrels", P("CONTAINER", "barrel", 8, 1, 0, "A barrel of salt."), P("CONTAINER", "barrel2", 8, 2, 0, "Another.")),
                opt("crates", P("CONTAINER", "crate", 8, 1, 15, "A crate of linen."), P("CONTAINER", "bag", 7, 1, 0, "A sack of natron.")),
                opt("chest", P("CONTAINER", "chest", 8, 1, 270, "A locked chest."),
                    P("CONTAINER", "coffin", 8, 3, 0, "A coffin waiting for its occupant.")),
            ]},
        ],
    },
    {
        "templateId": "tomb", "scatter": {"looks": ["ruins/Candles_1", "kaykit_halloween/bone_A", "dungeon_props/Cobweb2", "ruins/Brick", "ruins/Pot2_Broken"], "count": 18, "near": "walls"}, "name": "The Founder's Tomb", "width": 9, "height": 10,
        "floorType": "STONE", "wallType": "CARVED", "lighting": "BRAZIERLIT",
        "props": [
            P("SARCOPHAGUS", "", 4, 6, 0, "A great sarcophagus on a dais.", contains=""),
            P("BRAZIER", "lit", 2, 6, 0, "A brazier burning green."), P("BRAZIER", "lit", 6, 6, 0, "Its twin."),
            P("SCENERY", "banner", 2, 9, 180, "A banner with the founder's arms."), P("SCENERY", "banner", 6, 9, 180, "Its twin, torn."),
        ],
        "doorSockets": [socket("south", 4, 0, "SOUTH"), socket("east", 8, 4, "EAST"), socket("west", 0, 4, "WEST")],
        "slots": [
            {"id": "head", "about": "behind the sarcophagus", "options": [
                opt("horse", P("STATUE", "horse", 4, 8, 180, "The founder's horse in stone.")),
                opt("shrine", P("FURNITURE", "shrine_candles", 4, 9, 180, "A shrine, still tended by someone."),
                    P("SCENERY", "candles", 3, 9, 180, "Candles."), P("SCENERY", "candles", 5, 9, 180, "Candles.")),
                opt("hidden alcove", P("ALCOVE", "", 4, 9, 180, "An alcove behind the founder's name, holding a lamp and a ring.", hidden=True,
                                       revealHint="The founder's name on the north wall is cut on a separate stone."),
                    P("SCENERY", "plaque", 3, 9, 180, "A plaque with the founder's name.")),
            ]},
            {"id": "rows", "about": "both side walls", "options": [
                opt("coffins", *[P("CONTAINER", "coffin" if k % 2 else "coffin_decorated", x, y, 90 if x == 0 else 270, "A coffin in the row.")
                                 for k, (x, y) in enumerate(((0, 2), (0, 7), (8, 2), (8, 7)))]),
                opt("pillars", *[P("PILLAR", "pillar_decorated", x, y, 0, "A carved pillar.") for (x, y) in ((2, 3), (2, 8), (6, 3), (6, 8))]),
                opt("statues", P("STATUE", "fox", 1, 8, 90, "A fox."), P("STATUE", "fox", 7, 8, 270, "Its mate."),
                    P("STATUE", "stag", 1, 3, 90, "A stag."), P("STATUE", "stag", 7, 3, 270, "Its mate.")),
            ]},
            {"id": "foot", "about": "the way in", "options": [
                opt("lanterns", P("FURNITURE", "lantern_standing", 3, 3, 0, "A lantern."), P("FURNITURE", "lantern_standing", 5, 3, 0, "Another.")),
                opt("grave goods", P("CONTAINER", "chest", 4, 3, 0, "A chest of grave goods."), P("CONTAINER", "vase", 3, 3, 0, "A vase."),
                    P("CONTAINER", "pot1", 5, 3, 0, "A pot.")),
                opt("empty", ),
            ]},
        ],
    },
]


def resolve(t, seed, picks=None, doors=None):
    """One room from a template: an option per slot, a set of sockets as doors."""
    rng = random.Random(f"{t['templateId']}:{seed}")
    props, chosen = [], {}
    for k, p in enumerate(t["props"]):
        props.append(dict(p, id=f"{p['type'].lower()}-{k}"))
    for i, slot in enumerate(t["slots"]):
        n = picks[i] if picks is not None else rng.randrange(len(slot["options"]))
        o = slot["options"][n % len(slot["options"])]
        chosen[slot["id"]] = o["name"]
        for k, p in enumerate(o["props"]):
            props.append(dict(p, id=f"{slot['id']}-{k}"))
    socks = t["doorSockets"]
    if doors is None:
        others = socks[1:]
        doors = [socks[0]["id"]] + [s["id"] for s in rng.sample(others, rng.randint(1, min(2, len(others))))]
    exits = []
    for s in socks:
        if s["id"] in doors:
            did = f"door-{s['id']}"
            rot = {"NORTH": 180, "SOUTH": 0, "EAST": 270, "WEST": 90}[s["direction"]]
            props.append(P("DOOR", "", s["x"], s["y"], rot, "A doorway.", id=did))
            exits.append({"id": did, "x": s["x"], "y": s["y"], "direction": s["direction"], "toRoomId": ""})
    room = {k: t[k] for k in ("name", "width", "height", "floorType", "wallType", "lighting")}
    room["dressing"] = scatter(t, props, rng)
    room = {"roomId": f"{t['templateId']}-{seed}", **room, "props": props, "exits": exits,
            "startPositions": {"party": [{"x": exits[0]["x"], "y": min(exits[0]["y"] + 1, t["height"] - 1)}]},
            "template": {"id": t["templateId"], "seed": seed, "slots": chosen}}
    return room


SCATTER_SIZE = 0.22  # dressing is small: it decorates a square, it does not fill it


def scatter(t, props, rng):
    """Dressing: small things the client draws and nothing addresses. Not props, so the DM never
    hears of them and they block nothing. The seed decides where they fall: squares by a wall
    (or anywhere), never one a prop or a door stands on."""
    spec = t.get("scatter")
    if not spec:
        return []
    W, H = t["width"], t["height"]
    taken = {(p["x"], p["y"]) for p in props} | {(s["x"], s["y"]) for s in t["doorSockets"]}
    free = [(x, y) for x in range(W) for y in range(H) if (x, y) not in taken and
            (spec["near"] == "anywhere" or x in (0, W - 1) or y in (0, H - 1))]
    out = []
    for _ in range(min(spec["count"], len(free))):
        x, y = free.pop(rng.randrange(len(free)))
        out.append({"look": rng.choice(spec["looks"]), "x": round(x + rng.uniform(0.2, 0.8), 2),
                    "y": round(y + rng.uniform(0.2, 0.8), 2), "rotation": rng.randrange(360)})
    return out


# --------------------------------------------------------------------------- kit models

_LIB = {}
CATALOG_DATA = json.load(open(CATALOG))


def kit_path(kit, file):
    ext = ".gltf" if kit.startswith("kaykit_") else ".glb"
    return os.path.join(KITS, kit, file + ext)


def library(kit, file):
    """Import a kit model once into a hidden collection. Returns (collection, lo, hi)."""
    key = (kit, file)
    if key in _LIB:
        return _LIB[key]
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=kit_path(kit, file))
    new = [o for o in bpy.data.objects if o not in before]
    col = bpy.data.collections.new(f"lib_{kit}_{file}")
    for o in new:
        for c in list(o.users_collection):
            c.objects.unlink(o)
        col.objects.link(o)
    pts = [o.matrix_world @ Vector(c) for o in new if o.type == "MESH" for c in o.bound_box]
    lo = Vector([min(p[i] for p in pts) for i in range(3)])
    hi = Vector([max(p[i] for p in pts) for i in range(3)])
    _LIB[key] = (col, lo, hi)
    return _LIB[key]


def place(kit, file, at, rot_deg, scale, offset):
    """An instance of a library model: rotate about Z by rot, scale, shift by offset (model frame)."""
    col, _, _ = library(kit, file)
    e = bpy.data.objects.new(f"{file}", None)
    e.instance_type = "COLLECTION"
    e.instance_collection = col
    r = Matrix.Rotation(math.radians(rot_deg), 4, "Z")
    e.matrix_world = Matrix.Translation(Vector(at)) @ r @ Matrix.Translation(Vector(offset) * scale) @ Matrix.Scale(scale, 4)
    bpy.context.scene.collection.objects.link(e)
    return e


def fitted(kit, file, at, rot, height, footprint):
    """The client's MeshProp.fit: scale to the smaller of height and footprint, centred, on the floor."""
    _, lo, hi = library(kit, file)
    size = hi - lo
    s = min(height / max(size.z, 1e-6), footprint / max(size.x, size.y, 1e-6))
    off = (-(lo.x + size.x / 2), -(lo.y + size.y / 2), -lo.z)
    return place(kit, file, at, rot, s, off)


# --------------------------------------------------------------------------- room build

FLOORS = {
    "STONE": [("floor_tile_small", 8), ("floor_tile_small_broken_A", 2), ("floor_tile_small_broken_B", 1)],
    "CRACKED_STONE": [("floor_tile_small_broken_A", 3), ("floor_tile_small_broken_B", 2), ("floor_dirt_small_A", 2),
                      ("floor_dirt_small_B", 1), ("floor_dirt_small_C", 1), ("floor_dirt_small_D", 1), ("floor_tile_large_rocks", 2)],
    "TILED": [("floor_tile_small_decorated", 12), ("floor_tile_large", 2), ("floor_tile_small_broken_A", 1)],
}
WALLS = {
    "STONE": [("wall", 24), ("wall_broken", 3), ("wall_cracked", 3)],
    "CARVED": [("wall", 10), ("wall_cracked", 8), ("wall_broken", 5), ("wall_window_open", 5)],
}
TORCH_SPACING = {"TORCHLIT": 3, "BRAZIERLIT": 0, "DIM": 5, "DARK": 0}
BRAZIER_GREEN = (0.42, 0.86, 0.44, 1.0)


def weighted(rng, items):
    total = sum(w for _, w in items)
    k = rng.uniform(0, total)
    for name, w in items:
        k -= w
        if k <= 0:
            return name
    return items[-1][0]


def build_room(room):
    W, H = room["width"], room["height"]
    rng = random.Random(room["roomId"])
    for gx in range(W):
        for gy in range(H):
            f = weighted(rng, FLOORS[room["floorType"]])
            _, lo, hi = library("kaykit_dungeon", f)
            span = max(hi.x - lo.x, hi.y - lo.y)
            s = 1.0 / span
            place("kaykit_dungeon", f, (gx + 0.5, gy + 0.5, 0), 90 * rng.randrange(4), s, (0, 0, -hi.z))
    exits = {(e["x"], e["y"], e["direction"]) for e in room["exits"]}
    segs = []
    for gx in range(W):
        segs.append((gx + 0.5, H, 0, (gx, H - 1, "NORTH")))
        segs.append((gx + 0.5, 0, 180, (gx, 0, "SOUTH")))
    for gy in range(H):
        segs.append((0, gy + 0.5, 90, (0, gy, "WEST")))
        segs.append((W, gy + 0.5, -90, (W - 1, gy, "EAST")))
    for (x, y, r, key) in segs:
        name = "wall_doorway" if key in exits else weighted(rng, WALLS[room["wallType"]])
        place("kaykit_dungeon", name, (x, y, 0), r, 0.25, (0, 0, 0))

    lights = []
    sp = TORCH_SPACING[room["lighting"]]
    if sp:
        inset = 0.125
        mounts = [(gx + 0.5, H - inset, 0) for gx in range(W) if gx % sp == 0] + \
                 [(gx + 0.5, inset, 180) for gx in range(W) if gx % sp == 0] + \
                 [(inset, gy + 0.5, 90) for gy in range(H) if gy % sp == 0] + \
                 [(W - inset, gy + 0.5, -90) for gy in range(H) if gy % sp == 0]
        _, lo, hi = library("kaykit_dungeon", "torch_mounted")
        size = hi - lo
        s = min(0.65 / size.z, 0.4 / max(size.x, size.y))
        for (x, y, r) in mounts:
            place("kaykit_dungeon", "torch_mounted", (x, y, 0.42), r, s, (-(lo.x + size.x / 2), -hi.y, -lo.z))
            d = Matrix.Rotation(math.radians(r), 4, "Z") @ Vector((0, -0.12, 0))
            lights.append(("torch", (x + d.x, y + d.y, 0.42 + 0.65)))

    for d in room.get("dressing", []):
        spec = CATALOG_DATA.get(d["look"])
        kit, file = (spec["kit"], spec["file"]) if spec else d["look"].split("/")
        h = min(spec["height"], 0.3) if spec else SCATTER_SIZE
        fitted(kit, file, (d["x"], d["y"], 0.0), d["rotation"], h, 0.45)

    for p in room["props"]:
        at = (p["x"] + 0.5, p["y"] + 0.5, 0.0)
        t = p["type"]
        if t == "DOOR":
            continue
        if t == "SARCOPHAGUS":
            sarcophagus(at, p["rotation"])
        elif t == "BRAZIER":
            brazier(at)
            lights.append(("brazier", (at[0], at[1], 0.95)))
        elif t == "ALCOVE":
            alcove(at, p["rotation"])
            d = Matrix.Rotation(math.radians(p["rotation"]), 4, "Z") @ Vector((0, -0.38, 0))
            lights.append(("alcove", (at[0] + d.x, at[1] + d.y, 0.45)))
        else:
            spec = CATALOG_DATA.get(p.get("appearance", ""))
            if not spec or not spec["kit"]:
                print("no look for", p)
                continue
            fitted(spec["kit"], spec["file"], at, p["rotation"], spec["height"], spec["footprint"])
            if p.get("appearance") in ("shrine_candles", "plaque_candles", "candles", "candles2"):
                lights.append(("candle", (at[0], at[1], 0.5)))
    return lights


def _xf(b, at, rot):
    ob = b.object("prop")
    ob.location = at
    ob.rotation_euler.z = math.radians(rot)
    return ob


def sarcophagus(at, rot):
    """The client's sarcophagus.tscn, in Blender's frame (long along y)."""
    b = Builder()
    dark, stone, lid = srgb("#4a453d"), srgb("#6b6459"), srgb("#7f776a")
    b.box((0, 0, 0.065), (1.28, 2.16, 0.13), dark)
    b.box((0, 0, 0.18), (1.1, 1.98, 0.1), stone)
    b.box((0, 0, 0.5), (0.96, 1.8, 0.54), stone)
    b.box((0, 0, 0.85), (1.06, 1.94, 0.16), lid)
    b.box((0, 0, 0.965), (0.46, 1.36, 0.07), lid)
    tiles.bevel(_xf(b, at, rot), 0.02)


def brazier(at):
    b = Builder()
    iron = mat("iron", srgb("#2e2b28"), rough=0.6, metal=0.5)
    coals = mat("coals", BRAZIER_GREEN, rough=1.0, emit=6.0)
    b.prism((0, 0), 0.16, 0.08, 0.0, 0.7, 8, iron, iron)
    b.prism((0, 0), 0.16, 0.3, 0.68, 0.93, 10, iron, iron)
    b.blob((0, 0, 0.9), 0.2, coals, subdiv=1, squash=0.45)
    _xf(b, at, 0)


def alcove(at, rot):
    """The client's alcove.tscn: a lit niche against the far edge of its square."""
    b = Builder()
    frame, void = srgb("#6b6459"), srgb("#0b0a09")
    lamp = mat("alcove_lamp", srgb("#d9b271"), emit=4.0)
    b.box((0, -0.57, 0.56), (0.6, 0.04, 0.64), void)
    for sx in (-0.35, 0.35):
        b.box((sx, -0.5, 0.56), (0.1, 0.17, 0.74), frame)
    b.box((0, -0.5, 0.93), (0.8, 0.19, 0.11), frame)
    b.box((0, -0.49, 0.2), (0.8, 0.22, 0.09), frame)
    b.prism((0, -0.48), 0.1, 0.075, 0.25, 0.37, 8, lamp, lamp)
    _xf(b, at, rot)


# --------------------------------------------------------------------------- render

def light_room(lights, room):
    for kind, pos in lights:
        if kind == "torch":
            sketch.point(pos, sketch.EMBER, 24.0, radius=0.08)
        elif kind == "brazier":
            sketch.point(pos, BRAZIER_GREEN, 75.0, radius=0.15)
        elif kind == "alcove":
            sketch.point(pos, srgb("#d9b271"), 6.0, radius=0.05)
        else:
            sketch.point(pos, srgb("#ffb15a"), 4.0, radius=0.05)
    # the party's carried light, at the first door
    e = room["exits"][0]
    sketch.point((e["x"] + 0.5, max(e["y"] + 1.5, 1.5), 1.6), srgb("#ffc58a"), 35.0, radius=0.3)


def render_room(t, seed, picks, doors, path, samples, width):
    sketch.fresh()
    _LIB.clear()
    room = resolve(t, seed, picks, doors)
    lights = build_room(room)
    e = room["exits"][0]
    tiles.pawn(e["x"] + 0.5, min(e["y"] + 1, room["height"] - 1) + 0.5, 0.0)
    ambient = {"DIM": 2.4, "TORCHLIT": 1.9, "BRAZIERLIT": 2.7, "DARK": 1.2}[room["lighting"]]
    sketch.world(sketch.CRYPT_BG, sketch.CRYPT_AMBIENT, ambient)
    light_room(lights, room)
    W, H = room["width"], room["height"]
    sketch.camera((W / 2, H / 2, 0.4), (W + H) * 0.74 + 1.0)
    sketch.render(path, samples, width)
    return room


# Three looks per room, chosen so every slot shows a different option in each.
LOOKS = [(0, 0, 0), (1, 1, 1), (2, 2, 2)]


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    a = argparse.ArgumentParser()
    a.add_argument("--templates")
    a.add_argument("--resolve")
    a.add_argument("--seed", type=int, default=1)
    a.add_argument("--render")
    a.add_argument("--only")
    a.add_argument("--samples", type=int, default=40)
    a.add_argument("--size", type=int, default=1280)
    a = a.parse_args(argv)
    if a.templates:
        os.makedirs(a.templates, exist_ok=True)
        for t in TEMPLATES:
            with open(os.path.join(a.templates, t["templateId"] + ".json"), "w") as f:
                json.dump(t, f, indent=2)
                f.write("\n")
    if a.resolve:
        t = next(t for t in TEMPLATES if t["templateId"] == a.resolve)
        print(json.dumps(resolve(t, a.seed), indent=2))
    if a.render:
        summary = {}
        for t in TEMPLATES:
            if a.only and t["templateId"] != a.only:
                continue
            socks = [s["id"] for s in t["doorSockets"]]
            for k, picks in enumerate(LOOKS):
                doors = [socks[0], socks[1 + k % (len(socks) - 1)]]
                size = a.size if k == 0 else a.size * 3 // 4
                room = render_room(t, k + 1, list(picks), doors,
                                   os.path.join(a.render, "rooms", f"{t['templateId']}-{k + 1}.png"), a.samples, size)
                summary[f"{t['templateId']}-{k + 1}"] = room["template"]["slots"] | {"doors": doors}
        with open(os.path.join(a.render, "rooms", "summary.json"), "w") as f:
            json.dump(summary, f, indent=2)


if __name__ == "__main__":
    main()
