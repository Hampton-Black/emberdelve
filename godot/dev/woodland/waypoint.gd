extends Node2D

## The server decides proximity and arrival. Only the short pulse outlives the pin.
const INK := Color("102022")
const MARK := Color("75ffed")
const PULSE_MS := 1000
var _arrival := Vector3.INF
var _started := 0
var _progress := 0.0
var _height := 0.0


static func diamond(canvas: CanvasItem, at: Vector2, radius: float) -> void:
	var points := PackedVector2Array()
	for v in [Vector2.UP, Vector2.RIGHT, Vector2.DOWN, Vector2.LEFT, Vector2.UP]:
		points.append(at + v * radius)
	canvas.draw_colored_polygon(points.slice(0, 4), INK)
	canvas.draw_polyline(points, INK, 7, true)
	canvas.draw_polyline(points, MARK, 3, true)
	canvas.draw_circle(at, radius * 0.32, MARK, true, -1, true)


func pulse(point: Vector3) -> void:
	_arrival = point
	_started = Time.get_ticks_msec()


func frame(camera: Camera3D, target: Vector3, nearby: bool, on_map: bool) -> void:
	var now := Time.get_ticks_msec()
	if target.is_finite() or now - _started >= PULSE_MS:
		_arrival = Vector3.INF
	var arriving := _arrival.is_finite()
	var point := _arrival if arriving else target
	visible = point.is_finite() and (on_map or nearby or arriving) and camera.is_position_in_frustum(point)
	if not visible:
		return
	position = camera.unproject_position(point)
	_progress = float(now - _started) / PULSE_MS if arriving else 0.0
	modulate.a = 1.0 - smoothstep(0.25, 1.0, _progress)
	_height = 0.0
	if not on_map:
		var above := camera.unproject_position(point + Vector3.UP * 1.75)
		_height = maxf(64, position.y - above.y) + 4 * sin(now * 0.003) + 20 * _progress
	queue_redraw()


func _draw() -> void:
	var origin := Vector2.ZERO
	if _height > 0:
		if not _arrival.is_finite():
			var tip := Vector2.UP * _height
			var base := Vector2.UP * 9
			draw_line(base, tip, Color("102022aa"), 5, true)
			draw_line(base, tip, MARK, 2, true)
		draw_set_transform(origin, 0, Vector2(1, 0.5))
		var radius := 15 + 36 * _progress
		draw_arc(origin, radius, 0, TAU, 48, INK, 6, true)
		draw_arc(origin, radius, 0, TAU, 48, MARK, 3, true)
		draw_set_transform(origin)
	diamond(self, Vector2.UP * _height, 14)
