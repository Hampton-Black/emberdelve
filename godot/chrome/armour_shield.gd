class_name ArmourShield
extends Control

## The armour class's small shield (spec §6.7): a heater outline in gold over leather. The number
## is a Label child, set by whoever holds the fact.


func _init(side := Vector2.ZERO) -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	if side != Vector2.ZERO:
		custom_minimum_size = side


func outline() -> PackedVector2Array:
	var w := size.x
	var h := size.y
	var pts := PackedVector2Array([Vector2(1, 1), Vector2(w - 1, 1), Vector2(w - 1, h * 0.5)])
	# The lower half curves to a point.
	for i in range(1, 8):
		var t := float(i) / 8.0
		pts.append(Vector2(lerpf(w - 1, w * 0.5, t), lerpf(h * 0.5, h - 1, t * t)))
	pts.append(Vector2(w * 0.5, h - 1))
	for i in range(1, 8):
		var t := 1.0 - float(i) / 8.0
		pts.append(Vector2(lerpf(1, w * 0.5, t), lerpf(h * 0.5, h - 1, t * t)))
	pts.append(Vector2(1, h * 0.5))
	return pts


func _draw() -> void:
	var pts := outline()
	draw_colored_polygon(pts, Palette.LEATHER)
	var closed := pts.duplicate()
	closed.append(pts[0])
	draw_polyline(closed, Palette.GOLD, 1.0, true)
