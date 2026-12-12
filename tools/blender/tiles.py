"""Procedural tile sketches for Emberdelve: three style directions, four subjects.

Everything here is built from primitives in code, with no reference images and no imported
assets, so a direction is a handful of numbers and functions that can be re-run, varied,
and exported. Sketch quality on purpose: the point is to react to a look, not to ship one.

Conventions (game units, Blender Z-up; the glTF exporter turns Z-up into Godot's Y-up):

* Crypt pieces sit on the square grid the game already uses: 1.0 per square, walls 1.0 wide,
  1.0 tall and 0.25 deep. That is KayKit Dungeon at the game's 1/4 scale (KAYKIT_MODULE in
  godot/world/room.gd). Pivot is base-centre, like KayKit's wall and pillar.
* Hex tiles are pointy-top with a circumradius of HEX_RADIUS, pivot at the centre of the
  base, top face at HEX_TOP. The repo has no hex kit yet, so these numbers are a placeholder
  to be matched against the KayKit hex pack when it lands. They are constants for that reason.
"""

import math
import random

import bmesh
import bpy
from mathutils import Matrix, Vector

HEX_RADIUS = 1.0
HEX_TOP = 0.3
SQUARE = 1.0
WALL_H = 1.0
WALL_D = 0.25

SQRT3 = math.sqrt(3.0)


# --------------------------------------------------------------------------- helpers

def srgb(hex_str):
    """'#rrggbb' to a linear RGBA tuple, so palettes can be written the way they are seen."""
    h = hex_str.lstrip("#")
    out = []
    for i in (0, 2, 4):
        c = int(h[i:i + 2], 16) / 255.0
        out.append(c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4)
    return (*out, 1.0)


def jitter(rgba, rng, amount):
    f = 1.0 + rng.uniform(-amount, amount)
    return (rgba[0] * f, rgba[1] * f, rgba[2] * f, 1.0)


_MATS = {}


def mat(name, color, rough=0.85, emit=0.0, metal=0.0, transmission=0.0):
    key = (name, tuple(round(c, 4) for c in color), rough, emit)
    if key in _MATS:
        return _MATS[key]
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Roughness"].default_value = rough
    bsdf.inputs["Metallic"].default_value = metal
    if transmission:
        bsdf.inputs["Transmission Weight"].default_value = transmission
    if emit:
        bsdf.inputs["Emission Color"].default_value = color
        bsdf.inputs["Emission Strength"].default_value = emit
    m.diffuse_color = color
    _MATS[key] = m
    return m


def reset_materials():
    _MATS.clear()


class Builder:
    """Collects faces into one bmesh with per-face material slots, then makes an object."""

    def __init__(self):
        self.bm = bmesh.new()
        self.mats = []

    def slot(self, m):
        if isinstance(m, tuple):
            m = mat("c", m)
        if m not in self.mats:
            self.mats.append(m)
        return self.mats.index(m)

    def box(self, center, size, m, rot_z=0.0, tilt=(0.0, 0.0)):
        cx, cy, cz = center
        sx, sy, sz = (s / 2.0 for s in size)
        rot = Matrix.Rotation(rot_z, 4, "Z") @ Matrix.Rotation(tilt[0], 4, "X") @ Matrix.Rotation(tilt[1], 4, "Y")
        corners = [Vector((x, y, z)) for z in (-sz, sz) for y in (-sy, sy) for x in (-sx, sx)]
        vs = [self.bm.verts.new((rot @ c) + Vector((cx, cy, cz))) for c in corners]
        idx = self.slot(m)
        for f in ((0, 2, 3, 1), (4, 5, 7, 6), (0, 1, 5, 4), (2, 6, 7, 3), (0, 4, 6, 2), (1, 3, 7, 5)):
            self.bm.faces.new([vs[i] for i in f]).material_index = idx

    def prism(self, center, radius_bot, radius_top, z0, z1, sides, m_top, m_side, rot=0.0, cap_bottom=True):
        """An n-sided prism or frustum; sides=6 with rot=30deg is a pointy-top hex."""
        cx, cy = center
        angs = [rot + 2 * math.pi * k / sides for k in range(sides)]
        bot = [self.bm.verts.new((cx + radius_bot * math.cos(a), cy + radius_bot * math.sin(a), z0)) for a in angs]
        top = [self.bm.verts.new((cx + radius_top * math.cos(a), cy + radius_top * math.sin(a), z1)) for a in angs]
        if radius_top > 1e-4:
            self.bm.faces.new(top).material_index = self.slot(m_top)
        else:
            apex = self.bm.verts.new((cx, cy, z1))
            top = [apex] * sides
        if cap_bottom:
            self.bm.faces.new(list(reversed(bot))).material_index = self.slot(m_side)
        si = self.slot(m_side)
        for i in range(sides):
            j = (i + 1) % sides
            if top[i] is top[j]:
                self.bm.faces.new((bot[i], bot[j], top[i])).material_index = si
            else:
                self.bm.faces.new((bot[i], bot[j], top[j], top[i])).material_index = si

    def blob(self, center, radius, m, subdiv=1, squash=1.0, rng=None, rough=0.0):
        """Icosphere with optional per-vertex jitter: rocks, canopies, snow drifts."""
        tmp = bmesh.new()
        bmesh.ops.create_icosphere(tmp, subdivisions=subdiv, radius=radius)
        idx = self.slot(m)
        remap = {}
        for v in tmp.verts:
            p = v.co.copy()
            if rng and rough:
                p *= 1.0 + rng.uniform(-rough, rough)
            p.z *= squash
            remap[v] = self.bm.verts.new(p + Vector(center))
        for f in tmp.faces:
            self.bm.faces.new([remap[v] for v in f.verts]).material_index = idx
        tmp.free()

    def object(self, name, location=(0, 0, 0), smooth=False):
        me = bpy.data.meshes.new(name)
        self.bm.normal_update()
        self.bm.to_mesh(me)
        self.bm.free()
        for m in self.mats:
            me.materials.append(m)
        me.polygons.foreach_set("use_smooth", [smooth] * len(me.polygons))
        ob = bpy.data.objects.new(name, me)
        ob.location = location
        bpy.context.scene.collection.objects.link(ob)
        return ob


def bevel(ob, width, segments=1, angle=40):
    mod = ob.modifiers.new("Bevel", "BEVEL")
    mod.width = width
    mod.segments = segments
    mod.limit_method = "ANGLE"
    mod.angle_limit = math.radians(angle)
    mod.harden_normals = False
    return ob


def soften(ob, levels=2, displace=0.0, scale=0.35, seed=0):
    sub = ob.modifiers.new("Subsurf", "SUBSURF")
    sub.levels = levels
    sub.render_levels = levels
    if displace:
        tex = bpy.data.textures.new(f"lumps{seed}", "CLOUDS")
        tex.noise_scale = scale
        tex.noise_depth = 1
        d = ob.modifiers.new("Lumps", "DISPLACE")
        d.texture = tex
        d.strength = displace
        d.mid_level = 0.5
        d.texture_coords = "GLOBAL"
    return ob


def axial(q, r):
    """Pointy-top axial hex coordinates to world x, y."""
    return (HEX_RADIUS * SQRT3 * (q + r / 2.0), HEX_RADIUS * 1.5 * r)


CLUSTER = [(0, 0), (1, 0), (0, 1), (-1, 1), (-1, 0), (0, -1), (1, -1)]


# --------------------------------------------------------------------------- directions
#
# A direction is a palette plus the functions that turn a role (a hex, a tree, a wall)
# into geometry. Each one answers the same five questions differently: how thick is a tile,
# how are edges treated, what is a tree, what is a rock, and how is stone joined.


class Direction:
    key = ""
    title = ""
    pitch = ""
    smooth = False

    def __init__(self):
        self.p = {k: srgb(v) for k, v in self.palette.items()}
        self.p["water"] = mat("water", self.p["water"], rough=0.1)
        self.p["ice"] = mat("ice", self.p["ice"], rough=0.25)
        self.p["iron"] = mat("iron", self.p["iron"], rough=0.45, metal=0.7)

    # ---- overworld
    def hex_tile(self, x, y, biome, rng): ...
    def tree(self, b, x, y, z, rng, snowy=False): ...
    def rock(self, b, x, y, z, rng, snowy=False): ...
    def tuft(self, b, x, y, z, rng): ...

    # ---- crypt
    def floor_tile(self, x, y, rng): ...
    def wall(self, x, y, rot, rng, door=False): ...
    def pillar(self, x, y, rng): ...

    def finish(self, ob):
        return ob


# ............................................................ A: chunky bevel

class Chunky(Direction):
    key = "chunky"
    title = "Chunky bevel"
    pitch = "Thick faceted slabs, flat shading and fat chamfers, saturated colour. Reads like a painted board-game piece."
    palette = {
        "grass": "#5f9e3a", "grass2": "#76b443", "dirt": "#7a5232", "dirt2": "#5d3d25",
        "pine": "#2f6b3c", "leaf": "#4c8f3a", "trunk": "#6b4428", "rock": "#8a8c94",
        "snow": "#eef3fb", "snow_side": "#b9c6d8", "ice": "#9cd2f0", "water": "#3f86c4",
        "sand": "#c9b27a", "flower": "#f0c94a", "flower2": "#e0607e",
        "stone": "#8a8478", "stone2": "#77716a", "mortar": "#3c3934", "wood": "#6e4a2c",
        "iron": "#3a3a40", "dark": "#141216",
    }

    def hex_tile(self, x, y, biome, rng):
        b = Builder()
        top = HEX_TOP + rng.uniform(-0.03, 0.05)
        if biome == "snow":
            b.prism((0, 0), HEX_RADIUS, HEX_RADIUS, 0, top - 0.08, 6, self.p["snow_side"], self.p["dirt2"], math.radians(30))
            b.prism((0, 0), HEX_RADIUS * 0.995, HEX_RADIUS * 0.96, top - 0.08, top, 6, jitter(self.p["snow"], rng, 0.03), self.p["snow_side"], math.radians(30), cap_bottom=False)
        elif biome == "water":
            top = HEX_TOP - 0.14
            b.prism((0, 0), HEX_RADIUS, HEX_RADIUS, 0, top, 6, self.p["sand"], self.p["dirt"], math.radians(30))
            b.prism((0, 0), HEX_RADIUS * 0.8, HEX_RADIUS * 0.8, top, top + 0.07, 6, self.p["water"], self.p["water"], math.radians(30), cap_bottom=False)
        else:
            g = self.p["grass2"] if rng.random() < 0.35 else self.p["grass"]
            b.prism((0, 0), HEX_RADIUS, HEX_RADIUS, 0, top - 0.07, 6, self.p["dirt"], self.p["dirt"], math.radians(30))
            b.prism((0, 0), HEX_RADIUS * 0.995, HEX_RADIUS * 0.97, top - 0.07, top, 6, jitter(g, rng, 0.06), jitter(g, rng, 0.06), math.radians(30), cap_bottom=False)
        ob = b.object(f"hex_{biome}", (x, y, 0))
        bevel(ob, 0.045, 1)
        return ob, top

    def tree(self, b, x, y, z, rng, snowy=False):
        h = rng.uniform(0.75, 1.05)
        b.prism((x, y), 0.07, 0.06, z, z + 0.22, 6, self.p["trunk"], self.p["trunk"])
        green = jitter(self.p["pine"], rng, 0.1)
        rot = rng.uniform(0, 1)
        for i, (r, z0, z1) in enumerate(((0.36, 0.18, 0.55), (0.28, 0.42, 0.78), (0.19, 0.64, 1.0))):
            cap = self.p["snow"] if snowy and i == 2 else green
            b.prism((x, y), r, 0.0, z + z0 * h, z + z1 * h, 6, cap, cap, rot + i * 0.4)
            if snowy and i < 2:
                b.prism((x, y), r * 0.55, 0.0, z + (z0 + (z1 - z0) * 0.45) * h, z + z1 * h, 6, self.p["snow"], self.p["snow"], rot + i * 0.4)

    def rock(self, b, x, y, z, rng, snowy=False):
        s = rng.uniform(0.12, 0.22)
        b.blob((x, y, z + s * 0.35), s, jitter(self.p["rock"], rng, 0.1), subdiv=0, squash=0.7, rng=rng, rough=0.15)
        if snowy:
            b.blob((x, y, z + s * 0.75), s * 0.6, self.p["snow"], subdiv=0, squash=0.45)

    def tuft(self, b, x, y, z, rng):
        if rng.random() < 0.3:
            b.prism((x, y), 0.035, 0.035, z, z + 0.05, 5, self.p["flower2" if rng.random() < 0.5 else "flower"], self.p["grass2"])
        else:
            b.prism((x, y), 0.06, 0.0, z, z + rng.uniform(0.08, 0.14), 4, self.p["grass2"], self.p["grass2"], rng.uniform(0, 1))

    def ice(self, b, x, y, z, rng):
        for _ in range(3):
            dx, dy = rng.uniform(-0.12, 0.12), rng.uniform(-0.12, 0.12)
            b.prism((x + dx, y + dy), rng.uniform(0.05, 0.09), 0.0, z, z + rng.uniform(0.18, 0.4), 5, self.p["ice"], self.p["ice"], rng.uniform(0, 1))

    def floor_tile(self, x, y, rng):
        b = Builder()
        h = 0.08 + rng.uniform(0, 0.025)
        b.box((0, 0, -0.08 + h / 2), (0.96, 0.96, h), jitter(self.p["stone"] if rng.random() < 0.6 else self.p["stone2"], rng, 0.08),
              tilt=(rng.uniform(-0.02, 0.02), rng.uniform(-0.02, 0.02)))
        ob = b.object("floor", (x, y, 0))
        return bevel(ob, 0.035)

    def wall(self, x, y, rot, rng, door=False):
        b = Builder()
        rows = 4
        rh = WALL_H / rows
        for r in range(rows):
            offs = 0.25 if r % 2 else 0.0
            xs = [-0.5 + offs + 0.5 * k for k in range(-1, 3)]
            for x0 in xs:
                a, c = max(-0.5, x0), min(0.5, x0 + 0.5)
                if c - a < 0.05:
                    continue
                if door and r < 3 and a < 0.25 and c > -0.25:
                    for (u, v) in ((a, -0.25), (0.25, c)):
                        if v - u > 0.04:
                            b.box(((u + v) / 2, 0, r * rh + rh / 2), (v - u - 0.012, WALL_D + rng.uniform(-0.02, 0.02), rh - 0.012), jitter(self.p["stone"], rng, 0.1))
                    continue
                b.box(((a + c) / 2, 0, r * rh + rh / 2), (c - a - 0.012, WALL_D + rng.uniform(-0.02, 0.03), rh - 0.012), jitter(self.p["stone"], rng, 0.1))
        if door:
            b.box((0, 0, 0.75 - 0.03), (0.62, WALL_D + 0.06, 0.08), self.p["stone2"])
            for k in range(3):
                b.box((-0.16 + k * 0.16, -0.02, 0.35), (0.15, 0.06, 0.7), jitter(self.p["wood"], rng, 0.1))
            for zz in (0.2, 0.52):
                b.box((0, -0.06, zz), (0.5, 0.02, 0.05), self.p["iron"], )
        ob = b.object("wall_door" if door else "wall", (x, y, 0))
        ob.rotation_euler.z = rot
        return bevel(ob, 0.02)

    def pillar(self, x, y, rng):
        b = Builder()
        b.box((0, 0, 0.06), (0.42, 0.42, 0.12), self.p["stone2"])
        b.prism((0, 0), 0.15, 0.15, 0.12, 0.86, 8, self.p["stone"], self.p["stone"], math.pi / 8)
        b.box((0, 0, 0.93), (0.42, 0.42, 0.14), self.p["stone2"])
        ob = b.object("pillar", (x, y, 0))
        return bevel(ob, 0.03)


# ............................................................ B: terraced

class Terraced(Direction):
    key = "terraced"
    title = "Stepped and terraced"
    pitch = "Everything is built from stacked tiers: land in strata, trees as stepped blocks, stone in crisp courses. Muted, earthy, architectural."
    palette = {
        "grass": "#6f8a45", "grass2": "#859c52", "dirt": "#7d6449", "dirt2": "#5f4a36", "dirt3": "#937658",
        "pine": "#3e5f3e", "leaf": "#56763f", "trunk": "#5a4231", "rock": "#7f7b72",
        "snow": "#e4e8ea", "snow_side": "#a9b3b8", "ice": "#a8c9d6", "water": "#4d7f96",
        "sand": "#b8a27a", "flower": "#d9b65a", "flower2": "#b86a5a",
        "stone": "#7b766d", "stone2": "#68635b", "mortar": "#2e2c29", "wood": "#7a5a3c",
        "iron": "#2f2f33", "dark": "#121114",
    }

    def hex_tile(self, x, y, biome, rng):
        b = Builder()
        r30 = math.radians(30)
        tiers = [(0.0, 0.12, self.p["dirt2"]), (0.12, 0.22, self.p["dirt3"]), (0.22, HEX_TOP, None)]
        top = HEX_TOP
        for i, (z0, z1, c) in enumerate(tiers):
            if c is None:
                c = {"snow": self.p["snow"], "water": self.p["sand"]}.get(biome, self.p["grass"])
            side = self.p["snow_side"] if biome == "snow" and i == 2 else (c if i < 2 else self.p["dirt"])
            b.prism((0, 0), HEX_RADIUS, HEX_RADIUS, z0, z1, 6, c, side, r30, cap_bottom=(i == 0))
        if biome == "water":
            b.prism((0, 0), HEX_RADIUS * 0.72, HEX_RADIUS * 0.72, top, top + 0.02, 6, self.p["water"], self.p["water"], r30, cap_bottom=False)
        elif rng.random() < 0.6:
            # a raised terrace step on part of the tile
            c = self.p["snow"] if biome == "snow" else self.p["grass2"]
            r = HEX_RADIUS * rng.uniform(0.42, 0.6)
            ox, oy = rng.uniform(-0.25, 0.25), rng.uniform(-0.25, 0.25)
            b.prism((ox, oy), r, r, top, top + 0.09, 6, c, self.p["snow_side"] if biome == "snow" else self.p["dirt3"], r30, cap_bottom=False)
            if rng.random() < 0.5:
                b.prism((ox, oy), r * 0.5, r * 0.5, top + 0.09, top + 0.18, 6, c, self.p["snow_side"] if biome == "snow" else self.p["dirt3"], r30, cap_bottom=False)
        ob = b.object(f"hex_{biome}", (x, y, 0))
        return ob, top

    def tree(self, b, x, y, z, rng, snowy=False):
        rot = rng.choice((0.0, math.pi / 4))
        b.box((x, y, z + 0.12), (0.09, 0.09, 0.24), self.p["trunk"], rot)
        green = jitter(self.p["pine"], rng, 0.08)
        h = rng.uniform(0.85, 1.1)
        for i, (s, zz) in enumerate(((0.46, 0.24), (0.34, 0.42), (0.22, 0.6), (0.1, 0.76))):
            c = self.p["snow"] if snowy and i >= 2 else green
            b.box((x, y, z + (zz + 0.09) * h), (s, s, 0.18 * h), c, rot)
            if snowy and i < 2:
                b.box((x, y, z + (zz + 0.18) * h + 0.005), (s * 0.7, s * 0.7, 0.012), self.p["snow"], rot)

    def rock(self, b, x, y, z, rng, snowy=False):
        rot = rng.uniform(0, math.pi)
        b.box((x, y, z + 0.06), (0.3, 0.22, 0.12), jitter(self.p["rock"], rng, 0.08), rot)
        b.box((x + 0.03, y, z + 0.16), (0.18, 0.14, 0.08), self.p["snow"] if snowy else jitter(self.p["rock"], rng, 0.08), rot)

    def tuft(self, b, x, y, z, rng):
        c = self.p["flower"] if rng.random() < 0.15 else self.p["grass2"]
        b.box((x, y, z + 0.02), (0.08, 0.08, 0.04), c, rng.uniform(0, 1))

    def ice(self, b, x, y, z, rng):
        for i in range(3):
            b.box((x, y, z + 0.05 + i * 0.1), (0.22 - i * 0.06, 0.22 - i * 0.06, 0.1), self.p["ice"], math.pi / 4)

    def floor_tile(self, x, y, rng):
        b = Builder()
        if rng.random() < 0.08:
            b.box((0, 0, -0.06), (1.0, 1.0, 0.04), self.p["dirt2"])
        else:
            for (ox, oy) in ((-0.25, -0.25), (0.25, -0.25), (-0.25, 0.25), (0.25, 0.25)):
                b.box((ox, oy, -0.04), (0.46, 0.46, 0.08), jitter(self.p["stone"], rng, 0.06))
            b.box((0, 0, -0.07), (1.0, 1.0, 0.02), self.p["mortar"])
        return b.object("floor", (x, y, 0))

    def wall(self, x, y, rot, rng, door=False):
        b = Builder()
        s, s2 = self.p["stone"], self.p["stone2"]
        def span(z0, z1, depth, c, gap=None):
            if gap is None:
                b.box((0, 0, (z0 + z1) / 2), (1.0, depth, z1 - z0), c)
            else:
                for (u, v) in ((-0.5, gap[0]), (gap[1], 0.5)):
                    b.box(((u + v) / 2, 0, (z0 + z1) / 2), (v - u, depth, z1 - z0), c)
        g = (-0.24, 0.24) if door else None
        span(0.0, 0.1, WALL_D + 0.1, s2, g)
        span(0.1, 0.16, WALL_D + 0.05, s, g)
        for k in range(4):
            z0 = 0.16 + k * 0.17
            span(z0, z0 + 0.165, WALL_D, jitter(s if k % 2 else s2, rng, 0.04), g if z0 < 0.66 else None)
        span(0.84, 0.92, WALL_D + 0.05, s)
        span(0.92, 1.0, WALL_D + 0.1, s2)
        if door:
            for i, w in enumerate((0.62, 0.56)):
                b.box((0, -WALL_D / 2 - 0.02 - i * 0.02, 0.7 + i * 0.05), (w, 0.04, 0.05), s2)
            b.box((0, 0.0, 0.33), (0.46, 0.08, 0.66), self.p["wood"])
            for zz in (0.14, 0.33, 0.52):
                b.box((0, -0.045, zz), (0.46, 0.01, 0.03), self.p["iron"])
        ob = b.object("wall_door" if door else "wall", (x, y, 0))
        ob.rotation_euler.z = rot
        return ob

    def pillar(self, x, y, rng):
        b = Builder()
        for i, (w, z0, z1) in enumerate(((0.46, 0, 0.06), (0.38, 0.06, 0.12), (0.3, 0.12, 0.16))):
            b.box((0, 0, (z0 + z1) / 2), (w, w, z1 - z0), self.p["stone2"] if i % 2 == 0 else self.p["stone"])
        b.box((0, 0, 0.5), (0.24, 0.24, 0.68), self.p["stone"])
        for i, (w, z0, z1) in enumerate(((0.3, 0.84, 0.88), (0.38, 0.88, 0.94), (0.46, 0.94, 1.0))):
            b.box((0, 0, (z0 + z1) / 2), (w, w, z1 - z0), self.p["stone2"] if i % 2 == 0 else self.p["stone"])
        return b.object("pillar", (x, y, 0))


# ............................................................ C: soft sculpted

class Soft(Direction):
    key = "soft"
    title = "Soft hand-sculpted"
    pitch = "Rounded, lumpy, worn edges and smooth shading, as if pressed out of clay. Warmer and friendlier; stone looks old rather than cut."
    smooth = True
    palette = {
        "grass": "#86ad58", "grass2": "#9cc067", "dirt": "#94704f", "dirt2": "#7a5a40",
        "pine": "#4f7f4a", "leaf": "#6a9b4d", "trunk": "#7d5a3e", "rock": "#9a958c",
        "snow": "#f3f1ee", "snow_side": "#c8ccd4", "ice": "#bfe0ea", "water": "#5b9cc0",
        "sand": "#d8c394", "flower": "#f2d36b", "flower2": "#e58b8b",
        "stone": "#9c9384", "stone2": "#857d71", "mortar": "#3f3a34", "wood": "#7a5638",
        "iron": "#45434a", "dark": "#161417",
    }

    def hex_tile(self, x, y, biome, rng):
        b = Builder()
        r30 = math.radians(30)
        top = HEX_TOP + rng.uniform(-0.02, 0.03)
        c_top = {"snow": self.p["snow"], "water": self.p["sand"]}.get(biome, self.p["grass2"] if rng.random() < 0.3 else self.p["grass"])
        b.prism((0, 0), HEX_RADIUS * 0.97, HEX_RADIUS * 0.95, 0, top, 6, c_top, self.p["snow_side"] if biome == "snow" else self.p["dirt"], r30)
        ob = b.object(f"hex_{biome}", (x, y, 0), smooth=True)
        bevel(ob, 0.12, 2, angle=30)
        ob.modifiers.new("Tri", "TRIANGULATE")
        soften(ob, 1, displace=0.05, scale=0.4, seed=int(x * 7 + y * 13))
        extra = None
        if biome == "water":
            w = Builder()
            w.prism((0, 0), HEX_RADIUS * 0.62, HEX_RADIUS * 0.62, top - 0.02, top + 0.035, 12, self.p["water"], self.p["water"])
            extra = w.object("water", (x, y, 0), smooth=True)
            soften(extra, 2)
            return [ob, extra], top + 0.01
        return ob, top + 0.01

    def tree(self, b, x, y, z, rng, snowy=False):
        b.prism((x, y), 0.07, 0.045, z - 0.03, z + 0.34, 8, self.p["trunk"], self.p["trunk"])
        green = jitter(self.p["leaf"], rng, 0.1)
        for i in range(3):
            a = rng.uniform(0, 2 * math.pi)
            r = rng.uniform(0.17, 0.24)
            ox, oy = (0.0, 0.0) if i == 0 else (math.cos(a) * 0.11, math.sin(a) * 0.11)
            zz = z + (0.58 if i == 0 else rng.uniform(0.42, 0.5))
            b.blob((x + ox, y + oy, zz), r, green, subdiv=2, squash=0.9, rng=rng, rough=0.06)
            if snowy:
                b.blob((x + ox, y + oy, zz + r * 0.45), r * 0.78, self.p["snow"], subdiv=2, squash=0.5)

    def rock(self, b, x, y, z, rng, snowy=False):
        s = rng.uniform(0.13, 0.22)
        b.blob((x, y, z + s * 0.25), s, jitter(self.p["rock"], rng, 0.08), subdiv=2, squash=0.65, rng=rng, rough=0.12)
        if snowy:
            b.blob((x, y, z + s * 0.6), s * 0.75, self.p["snow"], subdiv=2, squash=0.4)

    def tuft(self, b, x, y, z, rng):
        c = self.p["flower2"] if rng.random() < 0.2 else (self.p["flower"] if rng.random() < 0.2 else self.p["grass2"])
        b.blob((x, y, z), rng.uniform(0.05, 0.08), c, subdiv=1, squash=0.6)

    def ice(self, b, x, y, z, rng):
        b.blob((x, y, z + 0.02), 0.22, self.p["snow"], subdiv=2, squash=0.35, rng=rng, rough=0.05)

    def floor_tile(self, x, y, rng):
        b = Builder()
        b.box((0, 0, -0.05), (0.92, 0.92, 0.1), jitter(self.p["stone"] if rng.random() < 0.6 else self.p["stone2"], rng, 0.08),
              tilt=(rng.uniform(-0.03, 0.03), rng.uniform(-0.03, 0.03)))
        ob = b.object("floor", (x, y, 0), smooth=True)
        bevel(ob, 0.08, 2)
        soften(ob, 1, displace=0.025, scale=0.25, seed=int(x * 5 + y * 11))
        return ob

    def wall(self, x, y, rot, rng, door=False):
        b = Builder()
        c = jitter(self.p["stone"], rng, 0.05)
        b.box((0, 0.03, 0.5), (1.0, WALL_D * 0.6, 1.0), self.p["mortar"])
        # three courses of irregular rounded blocks, pressed together like clay
        for row, (z0, z1) in enumerate(((0.0, 0.36), (0.36, 0.7), (0.7, 1.0))):
            x0 = -0.5
            while x0 < 0.5 - 1e-3:
                wdt = min(rng.uniform(0.28, 0.5), 0.5 - x0)
                if 0.5 - x0 - wdt < 0.12:
                    wdt = 0.5 - x0
                a, e = x0, x0 + wdt
                x0 = e
                if door and a < 0.25 and e > -0.25:
                    for (u, v) in ((a, -0.25), (0.25, e)):
                        if v - u > 0.04:
                            b.box(((u + v) / 2, 0, (z0 + z1) / 2), (v - u - 0.02, WALL_D, z1 - z0 - 0.02), jitter(self.p["stone"], rng, 0.08))
                    continue
                b.box(((a + e) / 2, rng.uniform(-0.015, 0.015), (z0 + z1) / 2), (e - a - 0.02, WALL_D, z1 - z0 - 0.02), jitter(self.p["stone"], rng, 0.08))
        if door:
            b.box((0, 0, 0.93), (0.48, WALL_D, 0.14), c)
            # round arch from wedges
            n = 7
            for k in range(n):
                a0 = math.pi * k / n
                a1 = math.pi * (k + 1) / n
                am = (a0 + a1) / 2
                b.box((math.cos(am) * 0.3, 0, 0.55 + math.sin(am) * 0.3), (0.12, WALL_D + 0.02, 0.14), self.p["stone2"], tilt=(0, -am + math.pi / 2))
            for (dw, z0, z1) in ((0.46, 0.0, 0.62), (0.4, 0.62, 0.72), (0.28, 0.72, 0.8)):
                b.box((0, 0.0, (z0 + z1) / 2), (dw, 0.07, z1 - z0), self.p["wood"])
            b.blob((0.14, -0.05, 0.36), 0.03, self.p["iron"], subdiv=1)
        ob = b.object("wall_door" if door else "wall", (x, y, 0), smooth=True)
        bevel(ob, 0.05, 2)
        soften(ob, 1, displace=0.03, scale=0.2, seed=int(x * 3 + y * 17))
        ob.rotation_euler.z = rot
        return ob

    def pillar(self, x, y, rng):
        b = Builder()
        b.prism((0, 0), 0.22, 0.18, 0, 0.12, 12, self.p["stone2"], self.p["stone2"])
        b.prism((0, 0), 0.15, 0.13, 0.12, 0.86, 12, self.p["stone"], self.p["stone"])
        b.prism((0, 0), 0.17, 0.22, 0.86, 1.0, 12, self.p["stone2"], self.p["stone2"])
        ob = b.object("pillar", (x, y, 0), smooth=True)
        bevel(ob, 0.04, 2)
        soften(ob, 1, displace=0.025, scale=0.15, seed=int(x + y * 3))
        return ob


DIRECTIONS = {d.key: d for d in (Chunky, Terraced, Soft)}


# --------------------------------------------------------------------------- subjects

def hex_with_dressing(d, x, y, biome, rng):
    """One hex and what stands on it. Returns the objects."""
    tile, top = d.hex_tile(x, y, biome, rng)
    deco = Builder()
    any_deco = False
    def spot(rmax=0.6):
        a, r = rng.uniform(0, 2 * math.pi), HEX_RADIUS * math.sqrt(rng.random()) * rmax
        return x + math.cos(a) * r, y + math.sin(a) * r
    if biome == "forest":
        for _ in range(rng.randint(3, 5)):
            d.tree(deco, *spot(0.62), top, rng)
        any_deco = True
    elif biome == "grass":
        for _ in range(rng.randint(5, 9)):
            d.tuft(deco, *spot(0.75), top, rng)
        if rng.random() < 0.4:
            d.rock(deco, *spot(0.5), top, rng)
        if rng.random() < 0.25:
            d.tree(deco, *spot(0.4), top, rng)
        any_deco = True
    elif biome == "snow":
        r = rng.random()
        if r < 0.55:
            for _ in range(rng.randint(2, 4)):
                d.tree(deco, *spot(0.55), top, rng, snowy=True)
        elif r < 0.75:
            d.ice(deco, *spot(0.4), top, rng)
            d.rock(deco, *spot(0.5), top, rng, snowy=True)
        else:
            d.rock(deco, *spot(0.5), top, rng, snowy=True)
        any_deco = True
    objs = list(tile) if isinstance(tile, list) else [tile]
    if any_deco and deco.bm.verts:
        ob = deco.object(f"deco_{biome}", (0, 0, 0), smooth=d.smooth)
        if d.key == "chunky":
            bevel(ob, 0.012)
        objs.append(ob)
    else:
        deco.bm.free()
    return objs


def hex_cluster(d, cx, cy, biome, seed):
    rng = random.Random(seed)
    out = []
    for i, (q, r) in enumerate(CLUSTER):
        x, y = axial(q, r)
        b = biome
        if biome == "grass" and i == 4:
            b = "water"
        if biome == "forest" and i in (2, 5):
            b = "grass"
        out += hex_with_dressing(d, cx + x, cy + y, b, rng)
    return out


def crypt_room(d, seed, w=5, h=5):
    """A corner of a crypt: floor, the two far walls (one with the door), two pillars,
    and wall torches. The room spans x in [0, w], y in [0, h], squares centred on +0.5."""
    rng = random.Random(seed)
    objs = []
    for i in range(w):
        for j in range(h):
            objs.append(d.floor_tile(i + 0.5, j + 0.5, rng))
    # back wall along y = h (door in the middle), left wall along x = 0
    for i in range(w):
        objs.append(d.wall(i + 0.5, h + WALL_D / 2, 0.0, rng, door=(i == w // 2)))
    for j in range(h):
        objs.append(d.wall(-WALL_D / 2, j + 0.5, math.pi / 2, rng))
    objs.append(d.pillar(1.5, 1.5, rng))
    objs.append(d.pillar(3.5, 2.5, rng))
    torches = [(0.8, h - 0.02, 0.62), (w - 0.8, h - 0.02, 0.62), (0.02, 1.0, 0.62)]
    for (tx, ty, tz) in torches:
        b = Builder()
        b.box((tx, ty, tz - 0.06), (0.06, 0.08, 0.14), d.p["iron"])
        b.blob((tx, ty - 0.02 if ty > 1 else ty, tz + 0.06), 0.05, mat("flame", srgb("#ffb15a"), emit=25.0), subdiv=1)
        ob = b.object("torch", (0, 0, 0))
        objs.append(ob)
    return objs, [(tx + (0.25 if tx < 0.5 else 0), ty - (0.25 if ty > 1 else 0), tz + 0.1) for (tx, ty, tz) in torches]


def pawn(x, y, z):
    """A neutral stand-in for a token, at the game's ~0.8 figure height, for scale only."""
    b = Builder()
    m = mat("pawn", srgb("#c9c4bc"), rough=0.6)
    b.prism((0, 0), 0.2, 0.2, 0, 0.04, 16, m, m)
    b.prism((0, 0), 0.13, 0.1, 0.04, 0.55, 16, m, m)
    b.blob((0, 0, 0.66), 0.11, m, subdiv=2)
    ob = b.object("pawn", (x, y, z), smooth=True)
    return ob
