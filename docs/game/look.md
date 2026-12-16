# Look

How the game should look and feel, on one page. The decisions behind it are in the chrome spec
(`docs/specs/2026-12-13-chrome-ember-and-filigree-design.md`) and the creature art direction
(`art/ART_DIRECTION.md`). Where this page and those differ, they win; fix this page.

## Feel

Miniatures on a board, lit by one torch, in a dark room. Warm light, dark leather, old gold. The
screen stays quiet while you explore and dresses up when the stakes arrive: a veil of subtitles
out of combat, filigree panels in it.

## The view

- Stylized isometric 3D at native resolution. KayKit-class meshes, linear filtering, real lights.
  Not pixel art, not 2D sprites.
- Four fixed isometric corners, a 90° snap on Q and E. Never a free orbit.
- The 3D world is one scene, built once; the chrome is laid over it.
- Light carries the game: wall torches belong to the room (`LightingPreset`), the carried torch to
  the party (`PartyLight`). A room only ever gets darker.

## Figures

A small tabletop figure seen from above. Broad matte planes, a few crisp breaks, no fine hair or
loose bits. Two or three features that must survive at board scale. Reviewed beside the Knight
(0.8 units) under warm light, from the 35.26° board camera. Full rules: `art/ART_DIRECTION.md`.

## Colour

| Name | Hex | Use |
|---|---|---|
| Ground | `#0d0a08` | Behind everything |
| Leather | `#281d14` → `#13100a` | Panel fill |
| Gold | `#c9a46a` | Keylines, tabs, legal-move tint |
| Ink / light ink | `#d8cbb2` / `#f3e8d3` | Body text / emphasis, numbers |
| Yours | `#7fae56` | The party |
| Theirs | `#b83a30` | The enemy |
| Active / crit | `#f0d67a` | Whose turn, a crit |
| DM ember | `#e8833a` | The DM is present. Nothing else |
| Light meter | `#f0b45a` | The party's light |

Smallest text: `#9c8a6c` on leather is the contrast floor under 18 px. The full palette, voice
colours included, is chrome spec §5.1.

## Type

| Face | Use |
|---|---|
| Cinzel 700 | Names, labels, numbers |
| Alegreya italic 500 | Narration |
| Alegreya 400 | What the player types or says |
| Alegreya Sans | Everything else |

All OFL, in `godot/chrome/fonts/`. Icons are Lucide, or ours drawn in its style.

## Motion

- A subtitle fades 0.9 s after the voice finishes it. Never fade a line that is still being said.
- Each die tumbles and settles on its own face, then the modifier, the total and the outcome
  follow (invariant 5).
- Combat opens as a sequence: a sting, the panels slide in, the turn-order cards drop into place
  one at a time, then the action bar rises.
- Nothing moves that the server did not say moved.

## Not this look

Pixel art, hand-drawn sprites, a free camera, glossy plastic, neon, bloom-heavy post-processing.
Timebox lighting and post-processing to one evening at a time (AGENTS.md anti-goals).
