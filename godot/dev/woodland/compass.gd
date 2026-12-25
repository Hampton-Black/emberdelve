extends Node2D

## Woodland study. C compares the same dial on cue and always on screen.
const INK := Color("102022")
const BRASS := Color("dfbd80")
const Waypoint := preload("res://dev/woodland/waypoint.gd")
var always := true
## The expedition's watch occupies the centre even when the dial is only on cue.
var corner_only := false
var north := Vector2.UP
var bearing := Vector2.ZERO
var _until := 0


func reveal() -> void:
	_until = Time.get_ticks_msec() + 3000


func frame(yaw: float, party: Vector3, target: Vector3, on_map: bool) -> void:
	if on_map:
		hide()
		return

	var width := get_viewport_rect().size.x
	position = Vector2(width - 88 if always or corner_only else width * 0.5, 88)
	# The top of the fixed overview is -Z. Rotate both bearings with the walking camera.
	north = Vector2.UP.rotated(yaw)
	bearing = Vector2.ZERO
	if target.is_finite():
		var offset := target - party
		bearing = Vector2(offset.x, offset.z).normalized().rotated(yaw)
	var held := Input.is_key_pressed(KEY_ALT)
	modulate.a = 1.0 if always or held else clampf((_until - Time.get_ticks_msec()) / 450.0, 0, 1)
	visible = modulate.a > 0
	if visible:
		queue_redraw()


func _draw() -> void:
	var hub := Vector2.ZERO
	draw_circle(hub, 54, Color("101919c9"), true, -1, true)
	draw_circle(hub, 49, Color("172629ee"), true, -1, true)
	draw_arc(hub, 50, 0, TAU, 96, BRASS, 2, true)
	for i in 24:
		var direction := north.rotated(i * TAU / 24)
		var major := i % 6 == 0
		draw_line(direction * (39 if major else 44), direction * 48, BRASS, 3 if major else 1, true)
	# Keep the needle above the longer line so due north still shows both colours.
	if bearing != Vector2.ZERO:
		draw_line(hub, bearing * 55, INK, 6, true)
		draw_line(hub, bearing * 55, Waypoint.MARK, 2.5, true)
		Waypoint.diamond(self, bearing * 54, 7)
	var side := north.orthogonal() * 7
	var tip := north * 37
	draw_colored_polygon([tip, side, -north * 10], Color("ff795c"))
	draw_colored_polygon([tip, -side, -north * 10], Color("ca4333"))
	draw_polyline([side, tip, -side], Color("ffe5bc"), 1.5, true)
	draw_circle(hub, 6, INK, true, -1, true)
	draw_circle(hub, 3.5, BRASS, true, -1, true)
