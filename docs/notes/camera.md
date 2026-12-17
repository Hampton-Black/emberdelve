# Dungeon camera

[ADR-0016](../adr/0016-bounded-orbit-keeps-a-tactical-view.md) records the playtest choice.
Chrome leaves the SubViewport at full resolution. It reports the space between the initiative
plate and the higher of the action bar and chin, inset by 14 WorldView pixels on every side.
Exploration gets the full view. CameraRig eases to the combat destination with the flip.

World passes figure positions, bar heights and corners of server-supplied move squares to
CameraRig. For an area spell the union of its aims and footprints replaces the move squares.
The rig projects these bounds onto its right and down axes. It preserves the original room
framing where possible, increasing the span only when necessary and shifting enough to clear
the HUD. Hover does not change the set. All pointer coordinates stay local to WorldView.
