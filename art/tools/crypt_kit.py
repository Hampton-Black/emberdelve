"""Build Emberdelve's original crypt modules in a disposable Blender process."""
import argparse
from pathlib import Path
import sys

import bpy
import bmesh

OUT = Path(__file__).resolve().parents[2] / "godot/world/kits/crypt"


def material(name, rgb):
    mat = bpy.data.materials.new(name)
    mat.use_backface_culling = True
    shader = mat.node_tree.nodes.get("Principled BSDF")
    shader.inputs["Base Color"].default_value = (*rgb, 1)
    shader.inputs["Roughness"].default_value = .94
    return mat


def block(mesh, centre, size, bevel, stone):
    """Axis-aligned in Blender. +Y points out of the room, Z is height."""
    cube = bmesh.ops.create_cube(mesh, size=1)
    for v in cube["verts"]:
        v.co = tuple(c + a * b for c, a, b in zip(centre, v.co, size))
    edges = list(dict.fromkeys(e for v in cube["verts"] for e in v.link_edges))
    for edge in edges:
        for face in edge.link_faces:
            face.material_index = stone
    if bevel:
        bmesh.ops.bevel(mesh, geom=edges, offset=bevel, segments=1, affect='EDGES',
                        material=stone)


def wall(mesh):
    # Unbroken core behind the mortar joints. Equal relief on both faces.
    block(mesh, (0, 0, 1), (2, .38, 2), 0, 0)
    for row in range(5):
        joints = [-1, 0, 1] if row % 2 == 0 else [-1, -.5, .5, 1]
        for i, (left, right) in enumerate(zip(joints, joints[1:])):
            block(mesh, ((left + right) / 2, 0, .2 + row * .4),
                  (right - left - .012, .50, .39), .025, 1 + (row + 2 * i) % 3)


def edge(mesh):
    # Top at the walking plane. The lip faces away from the board.
    block(mesh, (0, 0, -.36), (1, .48, .72), 0, 0)
    block(mesh, (0, .055, -.115), (.99, .61, .21), .022, 2)
    block(mesh, (0, .03, -.255), (.99, .56, .064), .012, 1)
    for x in [-.25, .25]:
        block(mesh, (x, .025, -.50), (.49, .54, .42), .025, 3 if x > 0 else 1)


def basalt(mesh, short):
    # Uneven rings with a common shoulder so adjacent columns can overlap below the lip.
    outline = [(-.5, -.22), (-.27, -.5), (.28, -.5), (.5, -.15),
               (.42, .29), (.08, .5), (-.41, .36)]
    levels = [(0, .72), (-.18, 1), (-.68, .94), (-1.65, .65)] if short else [
        (0, .79), (-.23, 1), (-1.3, .90), (-3.8, .62)]
    rings = []
    for row, (z, scale) in enumerate(levels):
        ring = []
        for i, (x, y) in enumerate(outline):
            chip = .06 * ((i * 5 + row) % 3) if row in (1, 2) else 0
            ring.append(mesh.verts.new((x * scale, y * scale, z - chip)))
        rings.append(ring)
    mesh.faces.new(rings[0]).material_index = 5
    mesh.faces.new(rings[-1][::-1]).material_index = 4
    for row, (top, bottom) in enumerate(zip(rings, rings[1:])):
        for i in range(len(top)):
            face = mesh.faces.new((top[i-1], bottom[i-1], bottom[i], top[i]))
            face.material_index = 5 if row == 0 else 4 + int((i + short) % 3 == 0)


def export(name, build, folder):
    mesh = bmesh.new()
    build(mesh)
    bmesh.ops.triangulate(mesh, faces=list(mesh.faces))
    mesh.normal_update()
    if not all(e.is_contiguous for e in mesh.edges) or mesh.calc_volume(signed=True) <= 0:
        raise ValueError(f"{name}: open or reversed surface")
    data = bpy.data.meshes.new(name)
    mesh.to_mesh(data)
    mesh.free()
    for mat in (ashlar if name == "ashlar" else palette):
        data.materials.append(mat)
    obj = bpy.data.objects.new(name, data)
    bpy.context.scene.collection.objects.link(obj)
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    result = bpy.ops.export_scene.gltf(
        filepath=str(folder / (name + ".glb")), use_selection=True, export_format='GLB',
        export_yup=True, export_apply=True, export_texcoords=False, export_normals=True,
        export_animations=False, export_cameras=False, export_lights=False)
    if 'FINISHED' not in result:
        raise RuntimeError(name)
    print(f"{name}: {len(data.polygons)} triangles")
    bpy.data.objects.remove(obj, do_unlink=True)


if __name__ == "__main__":
    if not bpy.app.background:
        raise RuntimeError("Run in background Blender with --factory-startup")
    parts = {"ashlar": wall, "edge": edge, "basalt": lambda m: basalt(m, False),
             "scree": lambda m: basalt(m, True)}
    parser = argparse.ArgumentParser()
    parser.add_argument("--only", choices=parts)
    parser.add_argument("--out", type=Path, default=OUT)
    args = parser.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else [])
    args.out.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    palette = [material("Mortar", (.065, .053, .053)), material("Slate", (.18, .145, .134)),
               material("Limestone", (.24, .198, .166)), material("Umber", (.207, .163, .144)),
               material("Basalt", (.039, .035, .067)), material("Fracture", (.09, .084, .136))]
    ashlar = [palette[0], material("Cool slate", (.159, .163, .187)),
              material("Pale slate", (.201, .21, .234)), material("Weathered slate", (.18, .18, .214))]
    for name, build in parts.items():
        if not args.only or args.only == name:
            export(name, build, args.out)
