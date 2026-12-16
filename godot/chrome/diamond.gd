class_name ChromeDiamond
extends Control

## The ember diamond: the DM's mark on the lintel, on "THE DM", in the breathing "considers…"
## line, and the bonus pip. Drawn, not typed, because no face we ship is sure to hold the glyph.

@export var color := Palette.EMBER:
	set(value):
		color = value
		queue_redraw()
## Outlined rather than filled: a spent pip.
@export var hollow := false:
	set(value):
		hollow = value
		queue_redraw()


func _init(side := 10, tint := Palette.EMBER) -> void:
	color = tint
	custom_minimum_size = Vector2(side, side)
	mouse_filter = MOUSE_FILTER_IGNORE
	size_flags_vertical = SIZE_SHRINK_CENTER


func _draw() -> void:
	var c := size * 0.5
	var r := minf(size.x, size.y) * 0.5
	var pts := PackedVector2Array([c + Vector2(0, -r), c + Vector2(r, 0), c + Vector2(0, r),
		c + Vector2(-r, 0)])
	if hollow:
		pts.append(pts[0])
		draw_polyline(pts, color, 1.0, true)
	else:
		draw_colored_polygon(pts, color)
