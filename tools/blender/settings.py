"""Round 2: settings the repo's kits do not cover, in the chosen style.

The style is "chunky stepped": the flat shading and fat chamfers of the chunky direction,
the stacked tiers of the terraced one, kept simple enough to sit beside KayKit. Ground is
the game's square grid, built in tiers of half a wall (TIER) so a site can climb.

    python settings.py --scene all --render out/ --export out/glb
    blender -b -P settings.py -- --scene village --render out/

--scene  village | mine | all
"""

import argparse
import math
import os
import random
import sys

import bpy

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sketch  # noqa: E402
import tiles  # noqa: E402
from tiles import Builder, bevel, mat, srgb, jitter  # noqa: E402

TIER = 0.5  # one step of height: half a wall
BASE = 0.2  # top of the lowest tier, so even tier 0 shows an edge

P = {k: srgb(v) for k, v in {
    # KayKit-adjacent: clean, light, slightly pastel, one tone per material
    "grass": "#8cc45a", "grass2": "#7db552", "path": "#c9b08a", "cobble": "#a9a7a3",
    "stone": "#a3a6ae", "stone2": "#8d919b", "plaster": "#efe2c7", "beam": "#7a4e31",
    "wood": "#a8703f", "roof": "#c9583e", "roof2": "#4f7fb0", "thatch": "#d8b25a",
    "leaf": "#5fa64a", "pine": "#3f8a55", "trunk": "#7a5034", "water": "#4a9ad0",
    "door": "#8a5a34", "window": "#ffcf7a", "iron": "#4b4b55",
    # mine
    "rock": "#958a9c", "rock2": "#7e748a", "rock3": "#a8977f", "dirt": "#7a634e",
    "crystal": "#4fe3d8", "gold": "#f2c14e", "rail": "#c3c8d0", "sleeper": "#6b4a30",
}.items()}


def top_of(tier):
    return BASE + tier * TIER


# --------------------------------------------------------------------------- pieces

def ground(heights, tops, rng, side="stone", name="ground", rough=False):
    """One beveled block per square. heights[x][y] is the tier, tops[x][y] the surface colour,
    or None where something else (stairs) fills the square."""
    b = Builder()
    for x, col in enumerate(heights):
        for y, t in enumerate(col):
            if tops[x][y] is None:
                continue
            z = top_of(t)
            sc = jitter(P[side] if rng.random() < 0.6 else P[side + "2"], rng, 0.06)
            b.box((x + 0.5, y + 0.5, (z - 0.07) / 2), (1.0, 1.0, z - 0.07), sc)
            if rough:  # cave floor: each slab sits a little proud or sunk, and tipped
                for (ox, oy, sz) in ((-0.25, -0.25, 0.5), (0.25, -0.25, 0.5), (-0.25, 0.25, 0.5), (0.25, 0.25, 0.5)):
                    if rng.random() < 0.35:
                        continue
                    b.box((x + 0.5 + ox, y + 0.5 + oy, z - 0.02 + rng.uniform(-0.02, 0.03)), (sz - 0.03, sz - 0.03, 0.08),
                          jitter(tops[x][y], rng, 0.1), rot_z=rng.uniform(-0.15, 0.15), tilt=(rng.uniform(-0.06, 0.06), rng.uniform(-0.06, 0.06)))
                b.box((x + 0.5, y + 0.5, z - 0.05), (0.99, 0.99, 0.06), P["dirt"])
            else:
                b.box((x + 0.5, y + 0.5, z - 0.035), (0.98, 0.98, 0.07), jitter(tops[x][y], rng, 0.05))
    ob = b.object(name)
    return bevel(ob, 0.035)


def stairs(x, y, tier, rng, side="stone", top=None, facing=0.0):
    """A square that climbs one tier toward +y (rotated by facing)."""
    b = Builder()
    z0 = top_of(tier)
    for k in range(3):
        zt = z0 + (k + 1) * TIER / 3
        y0 = -0.5 + k / 3
        b.box((0, (y0 + 0.5) / 2, zt / 2), (0.9, 0.5 - y0, zt), jitter(top or P["cobble"], rng, 0.05))
    for sx in (-0.48, 0.48):
        b.box((sx, 0, (z0 + TIER) / 2), (0.06, 1.0, z0 + TIER), P[side + "2"])
    ob = b.object("stairs", (x + 0.5, y + 0.5, 0))
    ob.rotation_euler.z = facing
    return bevel(ob, 0.02)


def gable(b, cx, cy, z0, w, d, h, roof, end, over=0.12, t=0.07):
    """A pitched roof, ridge along x."""
    # gable ends as a triangular prism
    vs = []
    for x in (cx - w / 2, cx + w / 2):
        vs.append([b.bm.verts.new(p) for p in ((x, cy - d / 2, z0), (x, cy + d / 2, z0), (x, cy, z0 + h))])
    ei = b.slot(end)
    b.bm.faces.new(list(reversed(vs[0]))).material_index = ei
    b.bm.faces.new(vs[1]).material_index = ei
    for i in range(3):
        j = (i + 1) % 3
        b.bm.faces.new((vs[0][i], vs[0][j], vs[1][j], vs[1][i])).material_index = ei
    a = math.atan2(h, d / 2)
    L = math.hypot(d / 2, h) + over
    for s in (-1, 1):
        cyy = cy + s * (d / 4 - over / 2 * math.cos(a)) + s * t / 2 * math.sin(a)
        czz = z0 + h / 2 - over / 2 * math.sin(a) + t / 2 * math.cos(a)
        b.box((cx, cyy, czz), (w + 2 * over, L, t), roof, tilt=(-s * a, 0))


def cottage(cx, cy, z, rng, w=1.6, d=1.4, roof="roof", floors=1, name="cottage"):
    """Stone footing, plaster walls with timber framing, a steep gable roof, a chimney.
    Door and windows face -y and +x, the sides this camera sees."""
    b = Builder()
    wall_h = 0.62 * floors
    b.box((cx, cy, z + 0.09), (w + 0.08, d + 0.08, 0.18), jitter(P["stone"], rng, 0.05))
    b.box((cx, cy, z + 0.18 + wall_h / 2), (w, d, wall_h), P["plaster"])
    # timber: corner posts, a sill beam per floor
    for sx in (-1, 1):
        for sy in (-1, 1):
            b.box((cx + sx * w / 2, cy + sy * d / 2, z + 0.18 + wall_h / 2), (0.08, 0.08, wall_h), P["beam"])
    for f in range(floors + 1):
        zz = z + 0.18 + f * 0.62 - (0.02 if f == floors else 0)
        b.box((cx, cy - d / 2, zz), (w + 0.04, 0.07, 0.06), P["beam"])
        b.box((cx + w / 2, cy, zz), (0.07, d + 0.04, 0.06), P["beam"])
    # door on the front
    b.box((cx - w * 0.2, cy - d / 2 - 0.02, z + 0.18 + 0.24), (0.26, 0.05, 0.48), P["door"])
    b.box((cx - w * 0.2, cy - d / 2 - 0.03, z + 0.18 + 0.5), (0.34, 0.05, 0.06), P["beam"])
    lit = mat("window", P["window"], emit=3.0)
    for f in range(floors):
        zz = z + 0.18 + f * 0.62 + 0.36
        for (px, py, sx, sy) in ((cx + w * 0.22, cy - d / 2 - 0.02, 0.2, 0.04), (cx + w / 2 + 0.02, cy, 0.04, 0.2)):
            b.box((px, py, zz), (sx, sy, 0.2), lit)
            b.box((px, py, zz - 0.13), (sx + 0.08 if sx > sy else sx + 0.01, sy + 0.01 if sx > sy else sy + 0.08, 0.04), P["beam"])
    ztop = z + 0.18 + wall_h
    gable(b, cx, cy, ztop, w, d, d * 0.62, jitter(P[roof], rng, 0.05), P["plaster"])
    b.box((cx + w * 0.3, cy + d * 0.18, ztop + d * 0.5), (0.2, 0.2, d * 0.6), P["stone2"])
    ob = b.object(name)
    return bevel(ob, 0.02)


def tree(b, x, y, z, rng, kind=None):
    kind = kind or rng.choice(("round", "pine"))
    s = rng.uniform(0.85, 1.15)
    b.prism((x, y), 0.07 * s, 0.06 * s, z, z + 0.3 * s, 6, P["trunk"], P["trunk"])
    if kind == "pine":
        for i, (r, z0, z1) in enumerate(((0.34, 0.22, 0.6), (0.26, 0.48, 0.84), (0.17, 0.72, 1.06))):
            b.prism((x, y), r * s, 0.0, z + z0 * s, z + z1 * s, 6, P["pine"], jitter(P["pine"], rng, 0.08), rng.uniform(0, 1))
    else:
        b.blob((x, y, z + 0.55 * s), 0.3 * s, jitter(P["leaf"], rng, 0.08), subdiv=1, rng=rng, rough=0.08)
        b.blob((x + 0.12 * s, y - 0.08 * s, z + 0.42 * s), 0.2 * s, jitter(P["leaf"], rng, 0.1), subdiv=1, rng=rng, rough=0.08)


def well(cx, cy, z, rng):
    b = Builder()
    b.prism((cx, cy), 0.3, 0.3, z, z + 0.3, 8, P["stone2"], P["stone"], math.pi / 8)
    b.prism((cx, cy), 0.22, 0.22, z + 0.3, z + 0.301, 8, mat("water", P["water"], rough=0.1), P["stone"], math.pi / 8, cap_bottom=False)
    for sx in (-0.27, 0.27):
        b.box((cx + sx, cy, z + 0.5), (0.06, 0.06, 0.6), P["beam"])
    b.box((cx, cy, z + 0.62), (0.5, 0.04, 0.04), P["iron"])
    gable(b, cx, cy, z + 0.78, 0.5, 0.56, 0.22, P["roof"], P["wood"], over=0.06, t=0.05)
    b.box((cx + 0.05, cy, z + 0.48), (0.1, 0.1, 0.1), P["wood"])
    return bevel(b.object("well"), 0.015)


def fence(b, x0, y0, x1, y1, z):
    n = max(1, round(math.hypot(x1 - x0, y1 - y0) / 0.5))
    for k in range(n + 1):
        t = k / n
        b.box((x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z + 0.14), (0.06, 0.06, 0.28), P["wood"])
    for zz in (0.1, 0.22):
        mx, my = (x0 + x1) / 2, (y0 + y1) / 2
        L = math.hypot(x1 - x0, y1 - y0)
        b.box((mx, my, z + zz), (L, 0.035, 0.035), P["wood"], rot_z=math.atan2(y1 - y0, x1 - x0))


def lamp_post(b, x, y, z):
    b.box((x, y, z + 0.4), (0.06, 0.06, 0.8), P["beam"])
    b.box((x + 0.1, y, z + 0.78), (0.24, 0.04, 0.04), P["beam"])
    b.box((x + 0.2, y, z + 0.68), (0.1, 0.1, 0.13), mat("lamp", P["window"], emit=6.0))
    return (x + 0.2, y, z + 0.66)


# --------------------------------------------------------------------------- village

VW, VH = 8, 7


def village(rng):
    """A hillside hamlet climbing away from the camera in three tiers."""
    tier = [[0] * VH for _ in range(VW)]
    for x in range(VW):
        for y in range(VH):
            tier[x][y] = 0 if y < 2 else (1 if y < 4 else 2)
    tier[0][4] = 1
    tier[7][1] = 1  # a raised corner so the low tier is not one flat strip
    tops = [[P["grass"] if rng.random() < 0.75 else P["grass2"] for _ in range(VH)] for _ in range(VW)]
    path = [(3, 0), (3, 1), (3, 2), (4, 2), (4, 3), (5, 3), (5, 4), (5, 5), (4, 5), (3, 5), (2, 1), (1, 1), (4, 1), (5, 1)]
    for (x, y) in path:
        tops[x][y] = P["cobble"]
    stair_sq = [(3, 1, 0), (5, 3, 1)]
    for (x, y, _) in stair_sq:
        tops[x][y] = None
    objs = [ground(tier, tops, rng)]
    objs += [stairs(x, y, t, rng) for (x, y, t) in stair_sq]

    objs.append(cottage(1.0, 2.95, top_of(1), rng, w=1.6, d=1.3, roof="roof"))
    objs.append(cottage(6.0, 5.55, top_of(2), rng, w=1.7, d=1.4, roof="roof2", floors=2, name="cottage_tall"))
    objs.append(cottage(2.2, 5.6, top_of(2), rng, w=1.3, d=1.2, roof="thatch", name="cottage_small"))
    objs.append(well(6.5, 0.9, top_of(0), rng))

    d = Builder()
    for (x, y, k) in ((0.5, 0.5, "round"), (7.4, 3.0, "pine"), (7.3, 6.4, "pine"), (0.4, 6.4, "round"), (4.2, 6.5, "pine"), (3.6, 4.4, "round")):
        tree(d, x, y, top_of(tier[int(x)][int(y)]), rng, k)
    fence(d, 0.05, 2.02, 2.95, 2.02, top_of(1))
    fence(d, 6.05, 4.02, 7.95, 4.02, top_of(2))
    fence(d, 0.05, 4.05, 0.05, 4.95, top_of(2))
    lamps = [lamp_post(d, 2.6, 2.3, top_of(1)), lamp_post(d, 4.6, 4.3, top_of(2)), lamp_post(d, 2.6, 0.3, top_of(0))]
    for (x, y) in ((1.6, 0.4), (5.3, 0.3), (0.6, 1.5), (4.7, 2.5), (6.8, 2.6)):
        tiles.Chunky.tuft.__get__(Fake())(d, x, y, top_of(tier[int(x)][int(y)]), rng)
    for (x, y) in ((4.6, 0.7), (6.0, 2.4)):
        d.box((x, y, top_of(tier[int(x)][int(y)]) + 0.12), (0.22, 0.22, 0.24), jitter(P["wood"], rng, 0.1), rot_z=rng.uniform(0, 1))
    deco = bevel(d.object("village_deco"), 0.012)
    objs.append(deco)
    return objs, lamps


class Fake:
    """Borrow the chunky direction's grass tufts with this palette."""
    p = {"flower": P["window"], "flower2": srgb("#e0607e"), "grass2": P["grass2"]}


# --------------------------------------------------------------------------- mine

MW, MH = 7, 7
LEDGE = 4  # rows from here back are one tier up


def rock_wall(b, x0, y0, x1, y1, z, rng, height=1.7):
    """A run of rock along one edge: strata of chunky blocks, each layer stepping back."""
    L = math.hypot(x1 - x0, y1 - y0)
    ux, uy = (x1 - x0) / L, (y1 - y0) / L
    nx, ny = uy, -ux  # into the room for the back and left walls drawn this way
    rot = math.atan2(uy, ux)
    layers = 4
    lh = height / layers
    cols = (P["rock"], P["rock2"], P["rock3"], P["rock2"])
    for k in range(layers):
        step = 0.08 * k
        t = 0.0
        while t < L - 1e-3:
            seg = min(rng.uniform(0.35, 0.75), L - t)
            if L - t - seg < 0.2:
                seg = L - t
            m = t + seg / 2
            depth = 0.42 - step + rng.uniform(-0.05, 0.05)
            off = depth / 2 - 0.2 - step  # inner face steps back as the wall climbs
            cx = x0 + ux * m - nx * off
            cy = y0 + uy * m - ny * off
            b.box((cx, cy, z + k * lh + lh / 2 + rng.uniform(-0.03, 0.03)), (seg - 0.02, depth, lh + rng.uniform(0.0, 0.1)),
                  jitter(cols[k], rng, 0.1), rot_z=rot + rng.uniform(-0.08, 0.08), tilt=(rng.uniform(-0.08, 0.08), rng.uniform(-0.06, 0.06)))
            t += seg


def crystal(b, x, y, z, rng, n=4, s=1.0):
    m = mat("crystal", P["crystal"], rough=0.2, emit=4.0)
    for _ in range(n):
        dx, dy = rng.uniform(-0.12, 0.12) * s, rng.uniform(-0.12, 0.12) * s
        r = rng.uniform(0.04, 0.08) * s
        h = rng.uniform(0.18, 0.42) * s
        b.prism((x + dx, y + dy), r, r * 0.7, z, z + h * 0.75, 6, m, m, rng.uniform(0, 1))
        b.prism((x + dx, y + dy), r * 0.7, 0.0, z + h * 0.75, z + h, 6, m, m, 0)


def support(b, x0, y0, x1, y1, z, h=1.25):
    """Timber shoring: two posts and a beam."""
    for (x, y) in ((x0, y0), (x1, y1)):
        b.box((x, y, z + h / 2), (0.1, 0.1, h), P["beam"])
    L = math.hypot(x1 - x0, y1 - y0)
    b.box(((x0 + x1) / 2, (y0 + y1) / 2, z + h + 0.06), (L + 0.2, 0.12, 0.12), P["beam"], rot_z=math.atan2(y1 - y0, x1 - x0))


def rails(b, x, y0, y1, z):
    n = int((y1 - y0) / 0.25)
    for k in range(n + 1):
        b.box((x, y0 + k * 0.25, z + 0.02), (0.5, 0.08, 0.04), P["sleeper"])
    for sx in (-0.17, 0.17):
        b.box((x + sx, (y0 + y1) / 2, z + 0.06), (0.04, y1 - y0, 0.04), mat("rail", P["rail"], rough=0.4, metal=0.8))
    b.box((x, y0 + 0.05, z + 0.1), (0.5, 0.1, 0.12), P["beam"])  # the bumper at the ledge edge


def cart(b, x, y, z, rng):
    iron = mat("iron", P["iron"], rough=0.45, metal=0.6)
    for sx in (-0.17, 0.17):
        for sy in (-0.15, 0.15):
            b.prism((x + sx, y + sy), 0.07, 0.07, z + 0.02, z + 0.04, 8, iron, iron)
    b.box((x, y, z + 0.22), (0.42, 0.5, 0.28), P["wood"])
    b.box((x, y, z + 0.37), (0.46, 0.54, 0.04), iron)
    for _ in range(5):
        b.blob((x + rng.uniform(-0.12, 0.12), y + rng.uniform(-0.15, 0.15), z + 0.38), rng.uniform(0.06, 0.09),
               mat("gold", P["gold"], rough=0.35, metal=0.6), subdiv=0, rng=rng, rough=0.2)


def lantern(b, x, y, z):
    b.box((x, y, z + 0.08), (0.02, 0.02, 0.16), P["iron"])
    b.box((x, y, z - 0.04), (0.1, 0.1, 0.13), mat("lamp", P["window"], emit=6.0))
    return (x, y, z - 0.08)


def mine(rng):
    """A worked cave: a lower floor, a ledge one tier up with a tunnel mouth and a cart track
    that ends at the drop, timber shoring, and crystal seams that light the place."""
    tier = [[0 if y < LEDGE else 2 for y in range(MH)] for _ in range(MW)]
    tier[5][LEDGE - 1] = 1
    tops = [[jitter(P["dirt"] if rng.random() < 0.7 else P["rock3"], rng, 0.08) for _ in range(MH)] for _ in range(MW)]
    tops[5][LEDGE - 2] = None
    tops[5][LEDGE - 1] = None
    objs = [ground(tier, tops, rng, side="rock", name="cave_floor", rough=True)]
    objs.append(stairs(5, LEDGE - 2, 0, rng, side="rock", top=P["sleeper"]))
    objs.append(stairs(5, LEDGE - 1, 1, rng, side="rock", top=P["sleeper"]))

    w = Builder()
    z1 = top_of(2)
    # back wall with the tunnel mouth at x in [2.5, 3.5]
    rock_wall(w, 0.0, MH, 2.5, MH, z1, rng, 1.9)
    rock_wall(w, 3.5, MH, MW, MH, z1, rng, 1.9)
    w.box((3.0, MH + 0.25, z1 + 0.95), (1.0, 0.4, 1.9), P["rock2"])  # the dark beyond
    w.box((3.0, MH - 0.05, z1 + 1.45), (1.0, 0.45, 0.45), P["rock"])  # rock over the timber
    # left wall: ledge part higher, lower part from the floor
    rock_wall(w, 0.0, 0.0, 0.0, LEDGE, top_of(0), rng, 2.4)
    rock_wall(w, 0.0, LEDGE, 0.0, MH, z1, rng, 1.9)
    objs.append(bevel(w.object("cave_walls"), 0.03))

    # the tunnel itself: a black void the frame opens onto
    v = Builder()
    v.box((3.0, MH + 0.1, z1 + 0.6), (0.92, 0.3, 1.2), mat("void", srgb("#050406"), rough=1.0))
    objs.append(v.object("void"))

    d = Builder()
    support(d, 2.5, MH - 0.08, 3.5, MH - 0.08, z1)
    support(d, 0.12, 1.0, 0.12, 2.9, top_of(0), 1.5)
    rails(d, 3.0, LEDGE + 0.05, MH, z1)
    cart(d, 3.0, LEDGE + 0.75, z1 + 0.06, rng)
    lights = [lantern(d, 0.4, 2.0, top_of(0) + 1.4), lantern(d, 3.0, MH - 0.35, z1 + 1.15)]
    glows = []
    for (x, y, z, n, s) in ((6.2, 1.4, top_of(0), 7, 1.6), (0.35, 3.3, top_of(0) + 0.8, 5, 1.1), (5.8, 6.4, z1, 6, 1.4), (1.2, 0.5, top_of(0), 4, 1.1)):
        crystal(d, x, y, z, rng, n, s)
        glows.append((x, y, z + 0.3))
    for _ in range(9):
        x, y = rng.uniform(3.6, 6.6), rng.uniform(0.3, 2.6)
        d.blob((x, y, top_of(0) + 0.04), rng.uniform(0.07, 0.14), jitter(P["rock"], rng, 0.1), subdiv=0, squash=0.7, rng=rng, rough=0.2)
    for _ in range(3):
        d.box((rng.uniform(1.3, 2.4), rng.uniform(0.4, 1.6), top_of(0) + 0.1), (0.2, 0.2, 0.2), jitter(P["wood"], rng, 0.1), rot_z=rng.uniform(0, 1))
    objs.append(bevel(d.object("mine_deco"), 0.012))
    return objs, lights, glows


# --------------------------------------------------------------------------- run

def render_village(out, samples, width):
    sketch.fresh()
    rng = random.Random(3)
    _, lamps = village(rng)
    sketch.world(sketch.OVERWORLD_BG, srgb("#a9b6d6"), 0.5)
    sketch.sun((math.radians(62), 0, math.radians(-20)), srgb("#ffc98f"), 3.0)
    for p in lamps:
        sketch.point(p, srgb("#ffb15a"), 4.0)
    tiles.pawn(4.5, 0.5, top_of(0))
    sketch.camera((VW / 2, VH / 2, 1.1), 12.2)
    sketch.render(os.path.join(out, "village", "overview.png"), samples, width)
    sketch.camera((5.4, 4.5, 1.5), 5.0)
    sketch.render(os.path.join(out, "village", "closeup.png"), samples, width)


def render_mine(out, samples, width):
    sketch.fresh()
    rng = random.Random(7)
    _, lights, glows = mine(rng)
    sketch.world(sketch.CRYPT_BG, sketch.CRYPT_AMBIENT, 1.4)
    for p in lights:
        sketch.point(p, sketch.EMBER, 40.0)
    for p in glows:
        sketch.point(p, P["crystal"], 18.0, radius=0.2)
    sketch.point((3.5, 3.0, 2.4), srgb("#ffc58a"), 45.0, radius=0.4)  # the party's own light
    tiles.pawn(4.5, 1.5, top_of(0))
    sketch.camera((MW / 2, MH / 2, 1.4), 10.8)
    sketch.render(os.path.join(out, "mine", "overview.png"), samples, width)
    sketch.camera((3.2, 4.9, 1.6), 4.8)
    sketch.render(os.path.join(out, "mine", "closeup.png"), samples, width)


def export(out):
    os.makedirs(out, exist_ok=True)
    pieces = {
        "cottage": lambda r: [cottage(0, 0, 0, r)],
        "cottage_tall": lambda r: [cottage(0, 0, 0, r, w=1.7, d=1.4, roof="roof2", floors=2)],
        "well": lambda r: [well(0, 0, 0, r)],
        "stairs": lambda r: [stairs(-0.5, -0.5, 0, r)],
        "mine_support": lambda r: [_one(lambda b: support(b, -0.5, 0, 0.5, 0, 0))],
        "mine_rails": lambda r: [_one(lambda b: rails(b, 0, -0.5, 0.5, 0))],
        "mine_cart": lambda r: [_one(lambda b: cart(b, 0, 0, 0, r))],
        "crystal": lambda r: [_one(lambda b: crystal(b, 0, 0, 0, r))],
        "rock_wall": lambda r: [_one(lambda b: rock_wall(b, -0.5, 0, 0.5, 0, 0, r))],
    }
    for name, make in pieces.items():
        sketch.fresh()
        for ob in make(random.Random(1)):
            ob.select_set(True)
        path = os.path.join(out, f"{name}.glb")
        bpy.ops.export_scene.gltf(filepath=path, export_format="GLB", use_selection=True, export_apply=True)
        print("wrote", path)


def _one(fill):
    b = Builder()
    fill(b)
    return bevel(b.object("piece"), 0.015)


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    p = argparse.ArgumentParser()
    p.add_argument("--scene", default="all")
    p.add_argument("--render")
    p.add_argument("--export")
    p.add_argument("--samples", type=int, default=48)
    p.add_argument("--size", type=int, default=1280)
    a = p.parse_args(argv)
    if a.render:
        if a.scene in ("village", "all"):
            render_village(a.render, a.samples, a.size)
        if a.scene in ("mine", "all"):
            render_mine(a.render, a.samples, a.size)
    if a.export:
        export(a.export)


if __name__ == "__main__":
    main()
