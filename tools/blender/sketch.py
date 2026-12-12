"""Build, render and export Emberdelve tile sketches, headless.

    python sketch.py --direction chunky --render out/            # with the bpy wheel
    blender -b -P sketch.py -- --direction all --render out/ --export out/glb

--direction  chunky | terraced | soft | all
--render     write overworld.png, crypt.png and closeup.png per direction into DIR/<direction>/
--export     write one .glb per piece (hex_grass, hex_forest, hex_snow, floor, wall,
             wall_door, pillar) into DIR/<direction>/, each built at the origin with its pivot
--samples    Cycles samples (default 48; 16 is fine for a quick look)
--size       render width in pixels (height is 9/16 of it)
"""

import argparse
import math
import os
import random
import sys

import bpy
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tiles  # noqa: E402

# atan(1 / sqrt(2)): the game's true isometric elevation (godot/world/camera_rig.gd).
ELEVATION = math.atan(1.0 / math.sqrt(2.0))
AZIMUTH = math.radians(-45.0)  # camera sits at +x, -y, looking back at the far walls

# godot/world/world.tscn, EnvTorchlit / room.gd EMBER: dark violet ambient, ember torches.
CRYPT_BG = tiles.srgb("#0b0a10")
CRYPT_AMBIENT = tiles.srgb("#3c3a52")
EMBER = tiles.srgb("#ff9a3d")
OVERWORLD_BG = tiles.srgb("#1c1e24")


def args():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    p = argparse.ArgumentParser()
    p.add_argument("--direction", default="all")
    p.add_argument("--render")
    p.add_argument("--export")
    p.add_argument("--samples", type=int, default=48)
    p.add_argument("--size", type=int, default=1280)
    return p.parse_args(argv)


def fresh():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    tiles.reset_materials()


def world(camera_color, light_color, strength):
    """Background seen by the camera is one colour; light from the world is another.
    This stands in for Godot's ambient_light_color without lighting the room with the void."""
    w = bpy.data.worlds.new("world")
    bpy.context.scene.world = w
    try:
        w.use_nodes = True
    except AttributeError:
        pass
    nt = w.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    path = nt.nodes.new("ShaderNodeLightPath")
    bg_cam = nt.nodes.new("ShaderNodeBackground")
    bg_cam.inputs["Color"].default_value = camera_color
    bg_light = nt.nodes.new("ShaderNodeBackground")
    bg_light.inputs["Color"].default_value = light_color
    bg_light.inputs["Strength"].default_value = strength
    mix = nt.nodes.new("ShaderNodeMixShader")
    nt.links.new(path.outputs["Is Camera Ray"], mix.inputs["Fac"])
    nt.links.new(bg_light.outputs["Background"], mix.inputs[1])
    nt.links.new(bg_cam.outputs["Background"], mix.inputs[2])
    nt.links.new(mix.outputs["Shader"], out.inputs["Surface"])


def camera(target, ortho_scale, distance=30.0):
    cam = bpy.data.cameras.new("cam")
    cam.type = "ORTHO"
    cam.ortho_scale = ortho_scale
    cam.clip_end = 200
    ob = bpy.data.objects.new("cam", cam)
    bpy.context.scene.collection.objects.link(ob)
    t = Vector(target)
    d = Vector((math.cos(ELEVATION) * math.cos(AZIMUTH), math.cos(ELEVATION) * math.sin(AZIMUTH), math.sin(ELEVATION)))
    ob.location = t + d * distance
    ob.rotation_euler = (-d).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.camera = ob
    return ob


def point(loc, color, energy, radius=0.05):
    l = bpy.data.lights.new("torch", "POINT")
    l.color = color[:3]
    l.energy = energy
    l.shadow_soft_size = radius
    ob = bpy.data.objects.new("torch", l)
    ob.location = loc
    bpy.context.scene.collection.objects.link(ob)


def sun(rot, color, energy):
    l = bpy.data.lights.new("sun", "SUN")
    l.color = color[:3]
    l.energy = energy
    l.angle = math.radians(8)
    ob = bpy.data.objects.new("sun", l)
    ob.rotation_euler = rot
    bpy.context.scene.collection.objects.link(ob)


def render(path, samples, width):
    s = bpy.context.scene
    s.render.engine = "CYCLES"
    s.cycles.device = "CPU"
    s.cycles.samples = samples
    s.cycles.use_adaptive_sampling = True
    s.cycles.use_denoising = True
    s.render.resolution_x = width
    s.render.resolution_y = int(width * 9 / 16)
    s.render.film_transparent = False
    s.view_settings.view_transform = "AgX"
    s.view_settings.look = "AgX - Medium High Contrast"
    s.render.image_settings.file_format = "PNG"
    s.render.filepath = path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    bpy.ops.render.render(write_still=True)
    print("wrote", path)


# ---------------------------------------------------------------------------- scenes

# Clusters sit two in front and one behind, in screen terms, so the frame is filled.
RIGHT = Vector((0.7071, 0.7071, 0.0))  # screen right for this camera
BACK = Vector((-0.7071, 0.7071, 0.0))  # away from the camera
CLUSTERS = {"grass": -2.85 * RIGHT, "forest": 2.85 * RIGHT, "snow": 4.7 * BACK}


def overworld(d):
    objs = []
    for i, (biome, c) in enumerate(CLUSTERS.items()):
        objs += tiles.hex_cluster(d, c.x, c.y, biome, seed=11 + i)
    px, py = tiles.axial(0, 1)  # the clearing in the forest cluster
    objs.append(tiles.pawn(CLUSTERS["forest"].x + px, CLUSTERS["forest"].y + py, tiles.HEX_TOP))
    world(OVERWORLD_BG, tiles.srgb("#9fb8d8"), 0.55)
    sun((math.radians(50), 0, math.radians(30)), tiles.srgb("#ffe9c9"), 3.2)
    return objs


def crypt(d):
    objs, torch_points = tiles.crypt_room(d, seed=5)
    objs.append(tiles.pawn(2.5, 1.5, 0.0))
    world(CRYPT_BG, CRYPT_AMBIENT, 0.9)
    for p in torch_points:
        point(p, EMBER, 30.0)
    point((2.5, 2.0, 1.6), tiles.srgb('#ffc58a'), 25.0, radius=0.3)  # the party's own light
    return objs


def build_and_render(key, out, samples, width):
    fresh()
    d = tiles.DIRECTIONS[key]()
    overworld(d)
    camera(tuple(1.5 * BACK + Vector((0, 0, 0.3))), 12.8)
    render(os.path.join(out, key, "overworld.png"), samples, width)
    camera(tuple(CLUSTERS["forest"] + Vector((0, 0, 0.55))), 4.4)
    render(os.path.join(out, key, "closeup.png"), samples, width)

    fresh()
    d = tiles.DIRECTIONS[key]()
    crypt(d)
    camera((2.4, 2.6, 0.35), 7.2)
    render(os.path.join(out, key, "crypt.png"), samples, width)


def export(key, out):
    os.makedirs(os.path.join(out, key), exist_ok=True)
    pieces = {
        "hex_grass": lambda d, r: tiles.hex_with_dressing(d, 0, 0, "grass", r),
        "hex_forest": lambda d, r: tiles.hex_with_dressing(d, 0, 0, "forest", r),
        "hex_snow": lambda d, r: tiles.hex_with_dressing(d, 0, 0, "snow", r),
        "floor": lambda d, r: [d.floor_tile(0, 0, r)],
        "wall": lambda d, r: [d.wall(0, 0, 0, r)],
        "wall_door": lambda d, r: [d.wall(0, 0, 0, r, door=True)],
        "pillar": lambda d, r: [d.pillar(0, 0, r)],
    }
    for name, make in pieces.items():
        fresh()
        d = tiles.DIRECTIONS[key]()
        objs = make(d, random.Random(1))
        for ob in objs:
            ob.select_set(True)
        path = os.path.join(out, key, f"{name}.glb")
        bpy.ops.export_scene.gltf(filepath=path, export_format="GLB", use_selection=True, export_apply=True)
        print("wrote", path)


def main():
    a = args()
    keys = list(tiles.DIRECTIONS) if a.direction == "all" else [a.direction]
    for k in keys:
        if a.render:
            build_and_render(k, a.render, a.samples, a.size)
        if a.export:
            export(k, a.export)


if __name__ == "__main__":
    main()
