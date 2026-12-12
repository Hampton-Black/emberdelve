"""Round 3: the village as a kit of pieces, placed by a layout.

Round 2 built the village as one sculpture. Here every thing in it is a separate piece,
built once at the origin and placed by a layout of (piece, x, y, z, turn) rows, which is
how a generator would use it. The same layout drives both outputs:

* a render, made by placing linked copies of each piece in Blender, so what you see is
  exactly what the kit can do (every cottage of a kind is the same mesh);
* a Godot scene, godot/dev/sketches/village/village_sketch.tscn, which instances the
  exported .glb pieces at the same transforms, so the village opens in the Godot editor
  with no server and no build.

    python village_kit.py --render out/ --godot ../../godot
    blender -b -P village_kit.py -- --godot ../../godot

Pieces are base-centre pivoted and sit on the square grid. Ground stacks: a column at tier t
is t `riser` blocks with one `ground_*` top on them, so any height is two pieces.
"""

import argparse
import math
import os
import random
import sys

import bpy
from mathutils import Euler, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import settings as S  # noqa: E402
import sketch  # noqa: E402
import tiles  # noqa: E402
from tiles import Builder, bevel, jitter  # noqa: E402

P = S.P
TIER, BASE = S.TIER, S.BASE
GODOT_DIR = "dev/sketches/village"  # under the Godot project


# --------------------------------------------------------------------------- pieces

def _top(color, name):
    def make(rng):
        b = Builder()
        b.box((0, 0, (BASE - 0.07) / 2), (1.0, 1.0, BASE - 0.07), jitter(P["stone"], rng, 0.04))
        b.box((0, 0, BASE - 0.035), (0.98, 0.98, 0.07), color)
        return [bevel(b.object(name), 0.035)]
    return make


def _riser(rng):
    b = Builder()
    b.box((0, 0, TIER / 2), (1.0, 1.0, TIER), P["stone2"])
    return [bevel(b.object("riser"), 0.035)]


def _deco(name, fill, width=0.015):
    def make(rng):
        b = Builder()
        fill(b, rng)
        return [bevel(b.object(name), width)]
    return make


def _fence(b, rng):
    S.fence(b, -0.5, 0, 0.5, 0, 0)


def _crate(b, rng):
    b.box((0, 0, 0.12), (0.24, 0.24, 0.24), P["wood"])
    b.box((0, 0, 0.245), (0.26, 0.26, 0.03), P["beam"])


PIECES = {
    "ground_grass": _top(P["grass"], "ground_grass"),
    "ground_grass_dark": _top(P["grass2"], "ground_grass_dark"),
    "ground_cobble": _top(P["cobble"], "ground_cobble"),
    "riser": _riser,
    "stairs": lambda r: [S.stairs(-0.5, -0.5, 0, r)],
    "cottage": lambda r: [S.cottage(0, 0, 0, r, w=1.6, d=1.3, roof="roof", name="cottage")],
    "cottage_tall": lambda r: [S.cottage(0, 0, 0, r, w=1.7, d=1.4, roof="roof2", floors=2, name="cottage_tall")],
    "cottage_small": lambda r: [S.cottage(0, 0, 0, r, w=1.3, d=1.2, roof="thatch", name="cottage_small")],
    "well": lambda r: [S.well(0, 0, 0, r)],
    "fence": _deco("fence", _fence),
    "lamp_post": _deco("lamp_post", lambda b, r: S.lamp_post(b, 0, 0, 0)),
    "tree_round": _deco("tree_round", lambda b, r: S.tree(b, 0, 0, 0, r, "round")),
    "tree_pine": _deco("tree_pine", lambda b, r: S.tree(b, 0, 0, 0, r, "pine")),
    "crate": _deco("crate", _crate),
}

LAMP_OFFSET = (0.2, 0.0, 0.66)  # where lamp_post's lantern hangs, for the light


# --------------------------------------------------------------------------- layout

W, H = 8, 7


def layout(seed=3):
    """The round 2 hillside, as rows of (piece, x, y, z, turn in degrees)."""
    rng = random.Random(seed)
    tier = [[0 if y < 2 else (1 if y < 4 else 2) for y in range(H)] for x in range(W)]
    tier[0][4] = 1
    tier[7][1] = 1
    path = {(3, 0), (3, 2), (4, 2), (4, 3), (5, 4), (5, 5), (4, 5), (3, 5), (2, 1), (1, 1), (4, 1), (5, 1)}
    stairs = {(3, 1), (5, 3)}
    rows = []
    for x in range(W):
        for y in range(H):
            t = tier[x][y]
            for k in range(t):
                rows.append(("riser", x + 0.5, y + 0.5, k * TIER, 0))
            if (x, y) in stairs:
                rows.append(("stairs", x + 0.5, y + 0.5, t * TIER, 0))
            else:
                top = "ground_cobble" if (x, y) in path else ("ground_grass_dark" if rng.random() < 0.25 else "ground_grass")
                rows.append((top, x + 0.5, y + 0.5, t * TIER, 0))

    def on(x, y):
        return S.top_of(tier[int(x)][int(y)])

    rows += [
        ("cottage", 1.0, 2.95, on(1, 2.95), 0),
        ("cottage_tall", 6.0, 5.55, on(6, 5.55), 0),
        ("cottage_small", 2.2, 5.6, on(2.2, 5.6), 0),
        ("well", 6.5, 0.9, on(6.5, 0.9), 0),
    ]
    for (x, y, k) in ((0.5, 0.5, "round"), (7.4, 3.0, "pine"), (7.3, 6.4, "pine"), (0.4, 6.4, "round"),
                      (4.2, 6.5, "pine"), (3.6, 4.4, "round")):
        rows.append((f"tree_{k}", x, y, on(x, y), rng.choice((0, 90, 180, 270))))
    for (x, y, turn) in ((0.5, 2.06, 0), (1.5, 2.06, 0), (2.5, 2.06, 0), (6.5, 4.06, 0), (7.5, 4.06, 0), (0.06, 4.5, 90)):
        rows.append(("fence", x, y, on(x, y + 0.1 if turn == 0 else y), turn))
    for (x, y) in ((2.6, 2.3), (4.6, 4.3), (2.6, 0.3)):
        rows.append(("lamp_post", x, y, on(x, y), 0))
    for (x, y, turn) in ((4.6, 0.7, 20), (6.0, 2.4, 70)):
        rows.append(("crate", x, y, on(x, y), turn))
    return rows


# --------------------------------------------------------------------------- Blender

def build_kit(seed=1):
    """Each piece once, at the origin, in a hidden collection. Returns name -> objects."""
    kit = {}
    for name, make in PIECES.items():
        objs = make(random.Random(seed))
        for ob in objs:
            ob.hide_render = True
        kit[name] = objs
    return kit


def place(kit, rows):
    for (piece, x, y, z, turn) in rows:
        for src in kit[piece]:
            ob = src.copy()  # linked: shares the mesh, like a Godot instance
            ob.hide_render = False
            ob.location = (x, y, z)
            ob.rotation_euler = (0, 0, math.radians(turn))
            bpy.context.scene.collection.objects.link(ob)


SUN_ROT = (math.radians(62), 0, math.radians(-20))


def render(out, samples, width):
    sketch.fresh()
    kit = build_kit()
    rows = layout()
    place(kit, rows)
    tiles.pawn(4.5, 0.5, S.top_of(0))
    sketch.world(sketch.OVERWORLD_BG, S.srgb("#a9b6d6"), 0.5)
    sketch.sun(SUN_ROT, S.srgb("#ffc98f"), 3.0)
    for (piece, x, y, z, _) in rows:
        if piece == "lamp_post":
            sketch.point((x + LAMP_OFFSET[0], y + LAMP_OFFSET[1], z + LAMP_OFFSET[2]), S.srgb("#ffb15a"), 4.0)
    sketch.camera((W / 2, H / 2, 1.1), 12.2)
    sketch.render(os.path.join(out, "village_kit", "overview.png"), samples, width)
    sketch.camera((2.0, 3.6, 1.2), 5.0)
    sketch.render(os.path.join(out, "village_kit", "closeup.png"), samples, width)


def export_glbs(folder):
    os.makedirs(folder, exist_ok=True)
    for name, make in PIECES.items():
        sketch.fresh()
        for ob in make(random.Random(1)):
            ob.select_set(True)
        bpy.ops.export_scene.gltf(filepath=os.path.join(folder, f"{name}.glb"), export_format="GLB",
                                  use_selection=True, export_apply=True)


# --------------------------------------------------------------------------- Godot

def g(v):
    """Blender Z-up to Godot Y-up: (x, y, z) -> (x, z, -y)."""
    return Vector((v[0], v[2], -v[1]))


def basis_rows(z_axis):
    """Rows of a basis whose -Z looks along -z_axis, with +Y kept up."""
    z = z_axis.normalized()
    x = Vector((0, 1, 0)).cross(z).normalized()
    y = z.cross(x)
    return (x.x, y.x, z.x, x.y, y.y, z.y, x.z, y.z, z.z)


def fmt(*v):
    return ", ".join(f"{a:.6g}" for a in v)


def write_tscn(path, rows):
    pieces = sorted({r[0] for r in rows})
    ids = {p: f"{i + 1}_{p}" for i, p in enumerate(pieces)}
    out = [f"[gd_scene load_steps={len(pieces) + 2} format=3]", ""]
    for p in pieces:
        out.append(f'[ext_resource type="PackedScene" path="res://{GODOT_DIR}/{p}.glb" id="{ids[p]}"]')
    sky, amb = S.srgb("#1c1e24"), (0.66, 0.71, 0.84)
    out += ["", '[sub_resource type="Environment" id="Env"]', "background_mode = 1",
            f"background_color = Color({fmt(0.11, 0.118, 0.141)}, 1)", "ambient_light_source = 2",
            f"ambient_light_color = Color({fmt(*amb)}, 1)", "ambient_light_energy = 0.55", "tonemap_mode = 3", ""]
    out += ['[node name="VillageSketch" type="Node3D"]', "",
            '[node name="WorldEnvironment" type="WorldEnvironment" parent="."]', 'environment = SubResource("Env")', ""]

    sun_dir = Euler(SUN_ROT).to_matrix() @ Vector((0, 0, -1))  # Blender sun shines along its -Z
    out += ['[node name="Sun" type="DirectionalLight3D" parent="."]',
            f"transform = Transform3D({fmt(*basis_rows(-g(sun_dir)))}, 0, 10, 0)",
            "light_color = Color(1, 0.79, 0.56, 1)", "light_energy = 1.4", "shadow_enabled = true", ""]

    target = Vector((W / 2, H / 2, 1.1))
    d = Vector((math.cos(sketch.ELEVATION) * math.cos(sketch.AZIMUTH), math.cos(sketch.ELEVATION) * math.sin(sketch.AZIMUTH),
                math.sin(sketch.ELEVATION)))
    cam = g(target + d * 30)
    out += ['[node name="Camera3D" type="Camera3D" parent="."]',
            f"transform = Transform3D({fmt(*basis_rows(g(d)))}, {fmt(*cam)})",
            "projection = 1", "size = 6.9", "far = 200.0", "current = true", ""]

    out += ['[node name="Pieces" type="Node3D" parent="."]', ""]
    count = {}
    for (p, x, y, z, turn) in rows:
        count[p] = count.get(p, 0) + 1
        a = math.radians(turn)
        c, s = math.cos(a), math.sin(a)
        o = g((x, y, z))
        out += [f'[node name="{p}_{count[p]}" parent="Pieces" instance=ExtResource("{ids[p]}")]',
                f"transform = Transform3D({fmt(c, 0, s, 0, 1, 0, -s, 0, c)}, {fmt(*o)})", ""]
        if p == "lamp_post":
            lo = g((x + LAMP_OFFSET[0], y + LAMP_OFFSET[1], z + LAMP_OFFSET[2]))
            out += [f'[node name="lamp_light_{count[p]}" type="OmniLight3D" parent="Pieces"]',
                    f"transform = Transform3D(1, 0, 0, 0, 1, 0, 0, 0, 1, {fmt(*lo)})",
                    "light_color = Color(1, 0.69, 0.35, 1)", "light_energy = 0.8", "omni_range = 2.5", ""]
    with open(path, "w") as f:
        f.write("\n".join(out))


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    a = argparse.ArgumentParser()
    a.add_argument("--render")
    a.add_argument("--godot", help="the Godot project folder; pieces and the scene go under " + GODOT_DIR)
    a.add_argument("--samples", type=int, default=48)
    a.add_argument("--size", type=int, default=1280)
    a = a.parse_args(argv)
    if a.render:
        render(a.render, a.samples, a.size)
    if a.godot:
        folder = os.path.join(a.godot, GODOT_DIR)
        export_glbs(folder)
        write_tscn(os.path.join(folder, "village_sketch.tscn"), layout())
        print("wrote", folder)


if __name__ == "__main__":
    main()
