"""Check the public Git index without loading or authenticating to the private repo."""
import argparse
from pathlib import Path, PurePosixPath
import subprocess
import sys

MANIFEST = "art/public-assets.txt"
SUBMODULE = "godot/premium"
MODELS = {".glb", ".gltf", ".bin", ".obj", ".mtl", ".fbx", ".dae", ".usd", ".usdz"}
TEXTURES = {".png", ".jpg", ".jpeg", ".webp", ".ktx", ".ktx2", ".tga", ".dds", ".exr"}


def git(*args):
    return subprocess.check_output(["git", *args]).decode("utf-8")


def snapshot():
    result = []
    pinned = False
    for item in git("ls-files", "--stage", "-z").split("\0"):
        if not item:
            continue
        meta, name = item.split("\t", 1)
        mode, digest, stage = meta.split()
        if stage != "0":
            sys.exit("Resolve unmerged entries first.")
        if name == SUBMODULE and mode == "160000":
            pinned = True
            continue
        lower = name.lower()
        path = PurePosixPath(lower)
        if (lower.startswith(("art/source/", SUBMODULE + "/"))
                or ".blend" in path.suffix or path.suffix in {".zip", ".7z", ".rar"}
                or path.name in {"raw.glb", "generation.json"}
                or any(part.startswith(("the complete kaykit", "kaykit ")) for part in path.parts)):
            sys.exit(f"Keep working files and source packs out of public Git: {name}")
        if path.suffix in MODELS or (path.suffix in TEXTURES and
                (lower.startswith(("godot/world/kits/", "godot/dev/")) or "kaykit" in lower)):
            result.append(f"{digest}  {name}\n")
    if not pinned:
        sys.exit(f"{SUBMODULE} must be a Git submodule.")
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--update", action="store_true", help="write an inventory of the reviewed index")
    args = parser.parse_args()
    actual = snapshot()
    if args.update:
        Path(MANIFEST).write_text("".join(actual), encoding="utf-8")
    else:
        approved = git("show", ":" + MANIFEST).splitlines(keepends=True)
        if actual != approved:
            for line in sorted(set(actual) - set(approved)):
                print("Unreviewed public asset:", line.strip(), file=sys.stderr)
            sys.exit("Public asset inventory changed. Review art/ASSET_PIPELINE.md before publishing.")
        print(f"Private submodule pinned. {len(actual)} public model and texture files match the inventory.")
