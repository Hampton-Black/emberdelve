"""Inspect a creature GLB without loading the engine or third-party modules."""
import argparse
import json
from pathlib import Path
import struct
import sys


def inspect(path, rig):
    raw = path.read_bytes()
    magic, version, length, size, kind = struct.unpack_from("<4sIII4s", raw)
    if (magic, version, length, kind) != (b"glTF", 2, len(raw), b"JSON"):
        raise ValueError("Expected a complete glTF 2 GLB")
    doc = json.loads(raw[20:20 + size])
    scenes, nodes = doc["scenes"], doc["nodes"]
    if len(scenes) != 1:
        raise ValueError(f"Expected one scene, found {len(scenes)}. Check active scene export.")
    seen = set()
    pending = scenes[0]["nodes"].copy()
    while pending:
        i = pending.pop()
        if i in seen:
            raise ValueError("Cycle or duplicate child in node hierarchy")
        seen.add(i)
        pending.extend(nodes[i].get("children", []))
    if len(seen) != len(nodes):
        raise ValueError("Unreachable nodes in export")
    mesh_nodes = [nodes[i] for i in seen if "mesh" in nodes[i]]
    if not mesh_nodes:
        raise ValueError("No mesh in active scene")
    triangles = vertices = 0
    skins = doc.get("skins", [])
    for n in mesh_nodes:
        if rig != "static" and "skin" not in n:
            raise ValueError(f"Unskinned mesh {n.get('name')}")
        for p in doc["meshes"][n["mesh"]]["primitives"]:
            a = p["attributes"]
            count = doc["accessors"][a["POSITION"]]["count"]
            indices = doc["accessors"][p["indices"]]["count"] if "indices" in p else count
            if p.get("mode", 4) != 4 or indices % 3:
                raise ValueError("Expected triangular primitives")
            if rig != "static" and not {"JOINTS_0", "WEIGHTS_0"} <= a.keys():
                raise ValueError("Missing joint or weight data")
            triangles += indices // 3
            vertices += count
    if rig != "static":
        if len(skins) != 1 or not skins[0]["joints"]:
            raise ValueError("Expected one populated skeleton")
        if any(n["skin"] != 0 for n in mesh_nodes):
            raise ValueError("Mesh points outside the single skin")
    if rig in ("Rig_Medium", "Rig_Large"):
        roots = [nodes[i].get("name") for i in scenes[0]["nodes"]]
        if rig not in roots:
            raise ValueError(f"Missing {rig} root. Check Blender name suffixes and Godot paths.")
    clips = [a.get("name", "") for a in doc.get("animations", [])]
    if len(set(clips)) != len(clips):
        raise ValueError("Duplicate animation names")
    if rig == "embedded":
        missing = {"idle", "walk", "attack-melee-right", "die"} - set(clips)
        if missing:
            raise ValueError(f"Missing embedded clips {sorted(missing)}")
    return dict(file=path.name, bytes=len(raw), triangles=triangles, vertices=vertices,
                meshes=len(mesh_nodes), joints=[len(s["joints"]) for s in skins],
                clips=clips, images=len(doc.get("images", [])),
                external=[a["uri"] for a in doc.get("images", []) if "uri" in a and
                          not a["uri"].startswith("data:")])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("file", type=Path)
    parser.add_argument("--rig", choices=["static", "Rig_Medium", "Rig_Large", "embedded"], required=True)
    args = parser.parse_args()
    try:
        print(json.dumps(inspect(args.file, args.rig), indent=2))
    except (ValueError, KeyError, IndexError, OSError, struct.error) as error:
        sys.exit(f"GLB check failed: {error}")
