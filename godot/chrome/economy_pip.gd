class_name EconomyPip
extends Control

## One economy pip in the action bar (spec §5.4): the action is a light-ink disc, the bonus action
## a gold diamond, the reaction a blue ring. Filled when it is there to spend, outlined in dim gold
## once spent. The reaction glows only while a window is open. Drawn, and told what to show.

enum Kind { ACTION, BONUS, REACTION }

var kind := Kind.ACTION:
	set(value):
		kind = value
		queue_redraw()
var spent := false:
	set(value):
		spent = value
		queue_redraw()
var glow := false:
	set(value):
		glow = value
		queue_redraw()


func _init(which := Kind.ACTION, side := 14) -> void:
	kind = which
	custom_minimum_size = Vector2(side, side)
	size_flags_vertical = SIZE_SHRINK_CENTER
	mouse_filter = MOUSE_FILTER_IGNORE


func tint() -> Color:
	match kind:
		Kind.BONUS:
			return Palette.ACTIVE
		Kind.REACTION:
			return Palette.REACTION
		_:
			return Palette.LIGHT_INK


func _draw() -> void:
	var c := size * 0.5
	var r := minf(size.x, size.y) * 0.5 - 1.0
	var line := Palette.DIM_GOLD if spent else tint()
	if glow and not spent:
		draw_circle(c, r + 3.0, Palette.fade(tint(), 0.25))
	match kind:
		Kind.BONUS:
			var pts := PackedVector2Array([c + Vector2(0, -r), c + Vector2(r, 0),
				c + Vector2(0, r), c + Vector2(-r, 0)])
			if spent:
				pts.append(pts[0])
				draw_polyline(pts, line, 1.0, true)
			else:
				draw_colored_polygon(pts, line)
		Kind.REACTION:
			# A ring either way: filled is a thicker ring, spent a thin dim one.
			draw_arc(c, r - 1.0, 0.0, TAU, 32, line, 1.0 if spent else 2.0, true)
		_:
			if spent:
				draw_arc(c, r, 0.0, TAU, 32, line, 1.0, true)
			else:
				draw_circle(c, r, line)
