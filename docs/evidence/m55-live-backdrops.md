# Surroundings on the live room footprint

2026-12-17 · `emberdelve-chr.18` and `emberdelve-m55.5`

![Matched views with the ring hidden and visible](m55-live-backdrops.jpg)

The authored crypt uses the Abyss. The generated entrances show the
Buried Crypt and Sunken Vault. The last pair shows the same Sunken Vault
site after crossing into combat. Only `World/Backdrop.visible` changes
between the columns. The camera, lighting and room geometry stay fixed.

## Coverage

Godot 4.7.2 rendered `world.tscn` without the HUD at 1280 × 800. A local
Java fixture started `GameEngine` with the fighter and recorded its
`SceneState` at the start and after each crossing. It walked exits in
definition order and backtracked, skipping the way out. It suppressed
occupants with `crossExit(id, false)` and stopped when ALERT started a
fight. The seven inputs were the authored crypt and generated seeds
1, 3, 4, 118, 158 and 318242053.

The 49 states each got two matched pairs, 196 frames in all. Exploration
used 1× at 25° and 1.85× at 58°, advancing one diagonal per crossing.
Combat kept its orthographic fit at both zoom settings. The repeated
combat frames check that the stored exploration zoom leaves the grid alone.

- `World.pick_at` agreed with the ring hidden and shown at all 6,174
  samples on a 9 × 7 grid across the logical viewport.
- At 17,375 on-screen projections of visited square centres, no pair
  differed by more than 0.04 in Godot image luminance on a 0–1 scale.
  Projected coordinates were scaled from the 1920 × 1200 logical viewport.
- For previously visited rooms, sample centres and points 1.5 squares
  outside each side, 0.8 below the floor. Exclude exterior probes within
  one square of another floor or where the void image already showed
  geometry. The median exterior was darker in all 16 distinct views with
  at least 13 interior and five exterior samples. This samples visible
  neighbours and does not certify every highlight.

## Repeat

Run `godot/test.sh -gselect=test_backdrop.gd` to check the sockets, shared
and concave edges, displaced pieces, cutaway, lighting and resets.
Run `python3 art/tools/preview_backdrops.py --verify` after importing the
project for four live server starts with speech and DM disabled. Repeat
with `--generate 3` to pin the site. The launcher uses the same scene
and shaders as the game. See [controls](../notes/environment-art.md#standalone-controls).

The capture run and launcher checks leave the two unfamiliar-site
playtest in `emberdelve-m55.6` open.
