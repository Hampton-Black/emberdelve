# Dungeon camera

[ADR-0016](../adr/0016-bounded-orbit-keeps-a-tactical-view.md) records the playtest choice.
Chrome leaves the SubViewport at full resolution. It reports the space between the initiative
plate and the higher of the action bar and chin, inset by 14 WorldView pixels on every side.
Exploration gets the full view. CameraRig eases to the combat destination with the flip.

World passes figure positions, bar heights and corners of server-supplied move squares to
CameraRig. During combat travel it includes the remaining route so the moving figure stays
in view. For an area spell the union of its aims and footprints replaces the move squares.
The rig projects these bounds onto its right and down axes. It preserves the original room
framing where possible, increasing the span only when necessary and shifting enough to clear
the HUD. Hover does not change the set. All pointer coordinates stay local to WorldView.

## Exploration and combat

Right drag rotates around the party. Elevation ranges from 25° to 58°. The wheel, trackpad
scroll or pinch adjusts magnification from 1× to 1.85×. Start at 1.25× with a vertical
field of view of 25°. Q/E and the quiet bar turn to the next diagonal in that direction
and restore the isometric pitch. A crossing preserves the view. A fresh site resets it.

During an exploration walk, `World._follow_party` tracks the figure's rendered position
each frame. This keeps the camera with the party even when Table already holds the destination.

The 1.1 s combat transition fits inside the 1.2 s opening ceremony. When starting off a
diagonal, spend the first 0.32 s aligning the view. Narrow the field of view as the eye backs
away, maintaining the interpolated vertical span at the focus plane. Switch to parallel
rays when the tangent of half the field of view drops below 0.0005. Combat accepts quarter
turns. Leaving combat restores the exploration view unless the player chose a new diagonal.

Camera motion re-evaluates the last WorldView pointer as a hover. Leaving the view, losing
window focus or opening a modal cancels the drag. No camera gesture sends a command.

## The Vale

`chrome.tscn` keeps the dungeon in `WorldView` and the Vale in `RegionView`.
Each SubViewport has its own World3D, camera and lighting. Only the visible
world processes input. `Table.world_changed` starts a 0.16 s fade to black,
switches viewports, then fades back in over 0.24 s. `site_reset` clears the
previous board's room ids and framing when the next board arrives.

On foot, Survey or M switches the Vale camera between perspective and an orthographic
survey of the same landscape. `survey.gd` handles framing, pan and zoom.
The player can see how a surveyed route follows the road. Both world nodes
and the survey survive a crossing or a chrome redraw. The client tests in
`test_expedition.gd` check their identity. The quiet bar’s arrows and Q/E
both call `woodland.gd:turn` on foot. The survey faces north, so it hides
the arrows. The journal sits in the shared `Overlay`. The book or L opens
it in either world. Crossing closes the panel and keeps its transcript.

## Area spells

When Table has armed an area spell, `World.pick_at` uses the intersection with the current
room floor even when a figure overlaps the aim. `BoardOverlay.intent` still requires an aim
in the server response. Hover and click use the same square. Disarming restores figure-first
picking for attacks and targeted spells.
