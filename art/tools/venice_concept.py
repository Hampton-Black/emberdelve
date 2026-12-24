"""Generate one concept image for the creature pipeline through Venice.

Without --yes it only quotes: it reads the model's price from GET /models and
spends nothing. With --yes it makes exactly one POST /image/generate call,
writes the image and a manifest beside it, and never overwrites either.

    python3 art/tools/venice_concept.py OUT_DIR --model gpt-image-2-6-flare \
        --prompt-file prompt.txt [--resolution 1K] [--aspect 1:1] [--yes]

Reads VENICE_API_KEY and VENICE_BASE_URL from the environment or the repo's
.env. The key is never printed or written to the manifest.
"""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import sys
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[2]


def env(name, default=None):
    if name in os.environ:
        return os.environ[name]
    dotenv = ROOT / ".env"
    if dotenv.exists():
        for line in dotenv.read_text().splitlines():
            key, sep, value = line.partition("=")
            if sep and key.strip() == name:
                return value.strip().strip('"').strip("'")
    return default


def call(base, key, path, body=None):
    req = urllib.request.Request(
        base.rstrip("/") + path,
        data=None if body is None else json.dumps(body).encode(),
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="GET" if body is None else "POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=300) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        sys.exit(f"Venice {path} returned {e.code}: {e.read().decode(errors='replace')[:500]}")


def quote(spec, resolution, quality):
    """The listed USD price for one image, or None when the listing has no simple figure."""
    pricing = spec.get("pricing", {})
    if quality and resolution in pricing.get("quality", {}):
        return pricing["quality"][resolution].get(quality, {}).get("usd")
    if resolution in pricing.get("resolutions", {}):
        return pricing["resolutions"][resolution]["usd"]
    return pricing.get("generation", {}).get("usd")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("out_dir", type=Path, help="version folder; writes concept.png and concept.json")
    p.add_argument("--model", required=True)
    g = p.add_mutually_exclusive_group(required=True)
    g.add_argument("--prompt")
    g.add_argument("--prompt-file", type=Path)
    p.add_argument("--negative", help="negative prompt, for models that accept one")
    p.add_argument("--resolution", default="1K", help="1K, 2K or 4K on resolution-tier models")
    p.add_argument("--aspect", default="1:1")
    p.add_argument("--quality", help="low, medium or high on models that price by quality")
    p.add_argument("--name", default="concept", help="file stem; default concept")
    p.add_argument("--yes", action="store_true", help="actually generate (spends credits)")
    a = p.parse_args()

    key = env("VENICE_API_KEY")
    if not key:
        sys.exit("VENICE_API_KEY is not set in the environment or .env")
    base = env("VENICE_BASE_URL", "https://api.venice.ai/api/v1")
    prompt = a.prompt if a.prompt is not None else a.prompt_file.read_text().strip()

    models = {m["id"]: m for m in call(base, key, "/models?type=image")["data"]}
    if a.model not in models:
        sys.exit(f"Unknown image model {a.model!r}. Available: {', '.join(sorted(models))}")
    spec = models[a.model].get("model_spec", {})
    tiered = "resolutions" in spec.get("pricing", {})
    usd = quote(spec, a.resolution if tiered else None, a.quality)
    price = f"${usd:.2f}" if usd is not None else "unknown (check docs.venice.ai/pricing)"

    image_path = a.out_dir / f"{a.name}.png"
    manifest_path = a.out_dir / f"{a.name}.json"
    for path in (image_path, manifest_path):
        if path.exists():
            sys.exit(f"{path} exists; choose another --name or version folder")

    print(f"Model {a.model}, {a.resolution if tiered else 'fixed size'}, aspect {a.aspect}: listed price {price} per image")
    if not a.yes:
        print("Quote only. Rerun with --yes to generate one image.")
        return

    body = {"model": a.model, "prompt": prompt, "aspect_ratio": a.aspect, "format": "png"}
    if tiered:
        body["resolution"] = a.resolution
    if a.quality:
        body["quality"] = a.quality
    if a.negative:
        body["negative_prompt"] = a.negative
    result = call(base, key, "/image/generate", body)

    raw = base64.b64decode(result["images"][0])
    a.out_dir.mkdir(parents=True, exist_ok=True)
    image_path.write_bytes(raw)
    manifest = {
        "service": "venice",
        "endpoint": "/image/generate",
        "request": {k: v for k, v in body.items()},
        "listed_price_usd": usd,
        "response_id": result.get("id"),
        "timing_ms": result.get("timing", {}).get("total"),
        "image": image_path.name,
        "sha256": hashlib.sha256(raw).hexdigest(),
        "bytes": len(raw),
    }
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"Wrote {image_path} and {manifest_path}")


if __name__ == "__main__":
    main()
