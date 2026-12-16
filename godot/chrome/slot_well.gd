class_name SlotWell
extends Control

## An empty slot in the action bar's grid (spec §6.7): a dashed well, so the bar reads as twenty
## places, most of them waiting for something.

const DASH := 4.0
const GAP := 3.0


func _init(side: int) -> void:
	custom_minimum_size = Vector2(side, side)
	mouse_filter = MOUSE_FILTER_IGNORE


func _draw() -> void:
	var r := Rect2(Vector2(0.5, 0.5), size - Vector2.ONE)
	draw_rect(r, Palette.fade(Palette.GROUND, 0.6))
	var corners := [r.position, Vector2(r.end.x, r.position.y), r.end, Vector2(r.position.x, r.end.y)]
	for i in 4:
		var a: Vector2 = corners[i]
		var b: Vector2 = corners[(i + 1) % 4]
		var length := a.distance_to(b)
		var dir := (b - a) / length
		var t := 0.0
		while t < length:
			draw_line(a + dir * t, a + dir * minf(t + DASH, length), Palette.fade(Palette.DIM_GOLD, 0.6))
			t += DASH + GAP
