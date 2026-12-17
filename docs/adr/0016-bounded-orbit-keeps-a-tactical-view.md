# ADR-0016: A bounded orbit keeps a tactical view within reach

**Status:** Accepted for integrated playtesting 2026-12-17. Supersedes the camera and
isometric-only look in [ADR-0006](0006-godot-replaces-the-web-client.md).

## Context

Hampton tried the [matched cameras](../evidence/m55-camera.md). In small rooms the
orthographic orbit sometimes looked odd. He preferred a regular grid during combat and
found the transition from perspective comfortable enough to try in the game.

## Decision

Use option 4. Explore in perspective with continuous yaw, bounded pitch and wheel zoom.
Q/E and the camera buttons return to a diagonal. Align to the nearest diagonal before
pulling back into four-corner orthographic combat. Restore the exploration view afterward,
respecting deliberate turns in combat. Chrome supplies the usable screen area.

## Consequences

Camera motion stays local. World must pick and fade through the rendered camera, including
during a mode change. Keep [current-room addressing](0011-visible-is-not-addressable.md).
The [M5.5 played gate](../specs/2026-12-16-m55-world-presentation-design.md) still has to check
orientation, readability and reliable targeting across generated sites.
