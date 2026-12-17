# Characters: tokens and kits

Moved out of `AGENTS.md` on 2026-12-14. Read before changing a figure, a kit or `godot/world/tokens/`.

Tokens are KayKit figures on a small base, in `godot/world/kits/characters/`.
Swapping a character is one entry in `MODELS` (`godot/world/tokens/token.gd`) and nothing else.

Three things that are not obvious and cost an hour each if forgotten:

- **Each kit needs its own folder.** Kit GLBs reference textures by relative path; mixing kits
  in one directory silently paints one of them with the other's atlas.
- **Figures sit under the wall** — KayKit knight ~0.8 world units on a 1.0 square. Oversizing to
  1.25 was for a 480px pixel buffer where a to-scale human was ~24 pixels and read as a smudge.
  That buffer is gone. Do not grow figures to "read at 480."
- **Party tokens carry a faint emissive of their own albedo.** Hostiles do not —
  they show where the party's light reaches them. The crypt is genuinely dark away
  from the two braziers, which is right for the room and wrong for the figures
  standing in it. This lifts party tokens off the floor without touching scene
  lighting — do not "fix" the dark crypt by raising the ambient.

Current cast: KayKit **Knight** as the fighter, **Skeleton_Warrior** as the skeleton.

KayKit adventurers are skinned; the skeleton kit is the same clip set on a different mesh.
Godot's glTF import gives every instance its own `AnimationPlayer`, so two tokens of one
model do not animate in lockstep.

Origins differ between kits, so `Token` measures the bounding box rather than keeping a table of offsets.
