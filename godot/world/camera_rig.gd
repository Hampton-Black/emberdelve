class_name CameraRig
extends Camera3D

## ADR-0016. The orbit, zoom and last exploration bearing are local view
## preferences. Combat always settles on an orthographic diagonal.
signal view_changed

const DISTANCE := 30.0
const ELEVATION := 0.6154797086703873 # atan(1 / sqrt(2))
const ROTATION_STEP := PI / 2.0
const ROTATION_SECONDS := 0.55
const ALIGN_SECONDS := 0.32
const MIN_PITCH := deg_to_rad(25.0)
const MAX_PITCH := deg_to_rad(58.0)
const LENS := tan(deg_to_rad(25.0) * 0.5)
const DEFAULT_ZOOM := 1.25
const EXPLORATION_HALF_HEIGHT := 5.4 / DEFAULT_ZOOM
const COMBAT_MAX_HALF_HEIGHT := 10.0
const FRAMING_SECONDS := 1.1
const FOLLOW_SECONDS := 0.34
const ROOM_MARGIN := 0.7

var usable_rect := Rect2()
var decision_points := PackedVector3Array()

var corner := 0
var half_height := EXPLORATION_HALF_HEIGHT
var _zoom := DEFAULT_ZOOM
var _wanted_zoom := DEFAULT_ZOOM
var _angles := Vector2(PI / 4.0, ELEVATION)
var _exploration := _angles
var _turn_from := _angles
var _turn_to := _angles
var _rotation_t := 1.0
var _turn_seconds := ROTATION_SECONDS
var _turn_delay := 0.0

var _framing := "EXPLORATION"
var _framing_t := 1.0
var _framing_from := EXPLORATION_HALF_HEIGHT
var _focus := Vector3.ZERO
var _focus_from := Vector3.ZERO
var _follow_point := Vector3.ZERO
var _lens := LENS
var _lens_from := LENS
var _align_first := false
var _last_viewport := Vector2.ZERO


func _ready() -> void:
	process_priority = -1 # Before World updates the walls and prop fades.
	keep_aspect = KEEP_HEIGHT
	current = true
	_apply_camera()


func reset_view() -> void:
	_zoom = DEFAULT_ZOOM
	_wanted_zoom = DEFAULT_ZOOM
	_exploration = Vector2(PI / 4.0, ELEVATION)
	_angles = _exploration
	_turn_to = _angles
	_rotation_t = 1.0
	corner = 0
	_framing = "EXPLORATION"


func orbit(motion: Vector2) -> void:
	if _framing == "COMBAT":
		return
	_rotation_t = 1.0
	_angles.x -= motion.x * 0.006
	_angles.y = clampf(_angles.y + motion.y * 0.004, MIN_PITCH, MAX_PITCH)
	_exploration = _angles
	_turn_to = _angles
	corner = posmod(roundi((_angles.x - PI / 4.0) / ROTATION_STEP), 4)


func zoom_by(steps: float) -> void:
	if _framing != "COMBAT":
		_wanted_zoom = clampf(_wanted_zoom * pow(1.085, clampf(steps, -3, 3)), 1.0, 1.85)


func _turn(destination: Vector2, seconds: float, delay := 0.0) -> void:
	_turn_from = _angles
	_turn_to = destination
	_rotation_t = 0.0
	_turn_seconds = seconds
	_turn_delay = delay
	corner = posmod(roundi((destination.x - PI / 4.0) / ROTATION_STEP), 4)


func rotate_by(steps: int) -> void:
	# Queue from the requested bearing. Between corners, go to the first
	# diagonal in the requested direction rather than skipping past it.
	var index := (_turn_to.x - PI / 4.0) / ROTATION_STEP
	var start := floori(index + 0.0001) if steps > 0 else ceili(index - 0.0001)
	_exploration = Vector2(PI / 4.0 + (start + steps) * ROTATION_STEP, ELEVATION)
	_turn(_exploration, ROTATION_SECONDS)


func frame(mode: String) -> void:
	if _framing == mode:
		return
	_framing = mode
	_framing_from = half_height
	_focus_from = _focus
	_lens_from = _lens
	_framing_t = 0.0
	_align_first = false
	if mode == "COMBAT":
		var nearest := roundi((_angles.x - PI / 4.0) / ROTATION_STEP)
		var diagonal := Vector2(PI / 4.0 + nearest * ROTATION_STEP, ELEVATION)
		_align_first = not _angles.is_equal_approx(diagonal)
		_turn(diagonal, ALIGN_SECONDS)
	else:
		_turn(_exploration, ALIGN_SECONDS, FRAMING_SECONDS - ALIGN_SECONDS)


func follow(point: Vector3) -> void:
	_follow_point = Vector3(point.x, 0.0, point.z)


## First mount, crossing or combat reconnect. Retain the exploration
## preferences across rooms, including when a crossing opens a fight.
func settle(mode: String) -> void:
	frame(mode)
	_framing_t = 1.0
	_angles = _turn_to
	_rotation_t = 1.0
	_lens = 0.0 if mode == "COMBAT" else LENS
	global_basis = _basis_for_view()
	var target := _framing_target()
	half_height = target["half_height"]
	_focus = target["focus"]
	_apply_camera()


func _unhandled_input(event: InputEvent) -> void:
	# Keys arrive on the window viewport. Inside a SubViewport this node never sees them;
	# Chrome forwards Q/E in that case. Isolation tests parent us to the root, and those do.
	if get_viewport() is SubViewport:
		return
	_handle_rotate_keys(event)


func handle_rotate_keys(event: InputEvent) -> void:
	_handle_rotate_keys(event)


func _handle_rotate_keys(event: InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo:
		if event.keycode == KEY_Q:
			rotate_by(-1)
			get_viewport().set_input_as_handled()
		elif event.keycode == KEY_E:
			rotate_by(1)
			get_viewport().set_input_as_handled()


func _process(delta: float) -> void:
	_advance_rotation(delta)
	_advance_camera(delta)


func _advance_rotation(delta: float) -> void:
	if _rotation_t >= 1.0:
		return
	var elapsed := delta - _turn_delay
	_turn_delay = maxf(0.0, -elapsed)
	if elapsed > 0.0:
		_rotation_t = minf(_rotation_t + elapsed / _turn_seconds, 1.0)
		_angles = _turn_from.lerp(_turn_to, smoothstep(0.0, 1.0, _rotation_t))


func _basis_for_view() -> Basis:
	return Basis(Vector3.UP, _angles.x) * Basis(Vector3.RIGHT, -_angles.y)


func _advance_camera(delta: float) -> void:
	var previous := global_transform
	var old_height := half_height
	var old_lens := _lens
	global_basis = _basis_for_view()
	_zoom = lerpf(_zoom, _wanted_zoom, 1.0 - exp(-delta * 14.0))
	var target := _framing_target()
	var fighting := _framing == "COMBAT"
	if _framing_t < 1.0:
		_framing_t = minf(_framing_t + delta / FRAMING_SECONDS, 1.0)
		var start := ALIGN_SECONDS / FRAMING_SECONDS if _align_first else 0.0
		var eased := smoothstep(start, 1.0, _framing_t)
		half_height = lerpf(_framing_from, target.half_height, eased)
		_focus = _focus_from.lerp(target.focus, eased)
		_lens = lerpf(_lens_from, 0.0 if fighting else LENS, eased)
	else:
		half_height = target.half_height
		_focus = target.focus if fighting else _focus.lerp(target.focus, 1.0 - exp(-delta / FOLLOW_SECONDS))
	_apply_camera()
	var vp := _vp_size()
	if previous != global_transform or old_height != half_height \
			or old_lens != _lens or vp != _last_viewport:
		_last_viewport = vp
		view_changed.emit()


func _framing_target() -> Dictionary:
	if _framing != "COMBAT":
		return {"half_height": EXPLORATION_HALF_HEIGHT * DEFAULT_ZOOM / _zoom,
			"focus": _follow_point + Vector3.UP * 0.5}
	var hh := _combat_half_height()
	if usable_rect.has_area() and not decision_points.is_empty():
		return _fit_decision(_room_origin(), hh)
	return {"half_height": hh, "focus": _room_origin()}


## In orthographic projection, camera-plane distances are proportional to pixels.
## Keep the room framing where possible. Only move the centre far enough to
## clear the panels, expanding the span if the decision itself does not fit.
func _fit_decision(centre: Vector3, hh: float) -> Dictionary:
	var vp := _vp_size()
	var right := global_basis.x
	var down := -global_basis.y
	var bounds := Rect2()
	for point in decision_points:
		var rel := point - centre
		bounds = bounds.expand(Vector2(right.dot(rel), down.dot(rel)))
	var units_per_pixel := maxf(2.0 * hh / vp.y, maxf(bounds.size.x / usable_rect.size.x,
			bounds.size.y / usable_rect.size.y))
	var lo := bounds.end - (usable_rect.end - vp * 0.5) * units_per_pixel
	var hi := bounds.position - (usable_rect.position - vp * 0.5) * units_per_pixel
	var shift := Vector2.ZERO.clamp(lo, hi)
	return {"half_height": units_per_pixel * vp.y * 0.5,
		"focus": centre + right * shift.x + down * shift.y}


## Measure about the room centre so crossing never changes magnification
## just because the new room is farther from the entrance.
func _combat_half_height() -> float:
	var vp := _vp_size()
	var right := global_transform.basis.x
	var up := global_transform.basis.y
	var extent := _room_extent()
	var x := extent.x
	var z := extent.y
	var half_span_right := 0.0
	var half_span_up := 0.0
	for cx in [-x, x]:
		for cz in [-z, z]:
			for cy in [0.0, WallBay.HEIGHT]:
				var c := Vector3(cx, cy, cz)
				half_span_right = maxf(half_span_right, absf(c.dot(right)))
				half_span_up = maxf(half_span_up, absf(c.dot(up)))
	var fitted := maxf(half_span_up, (half_span_right * vp.y) / maxf(vp.x, 1.0)) + ROOM_MARGIN
	return minf(fitted, COMBAT_MAX_HALF_HEIGHT)


func _apply_camera() -> void:
	var distance := DISTANCE
	if _lens > 0.0005:
		# Keep the vertical span at the focus plane while perspective flattens.
		# The small correction matches the scale of one unit centred on focus.
		var span := half_height * 2.0
		var correction := sin(_angles.y) * _lens
		distance = (span + sqrt(span * span + 4.0 * correction * correction)) / (4.0 * _lens)
		set_perspective(rad_to_deg(2.0 * atan(_lens)), maxf(0.1, distance - 60.0), distance + 80.0)
	else:
		set_orthogonal(half_height * 2.0, 0.1, 200.0)
	var basis_for_view := _basis_for_view()
	global_transform = Transform3D(basis_for_view, _focus + basis_for_view.z * distance)


func _room_extent() -> Vector2:
	# Live from Table — width/height are scene facts, not view state.
	var here := Table.room()
	return Vector2(
		float(int(here.get("width", 12))) / 2.0,
		float(int(here.get("height", 12))) / 2.0,
	)


## Where the current room stands in the world frame. Read from Table for the same reason its
## size is: the server owns the frame, and only the entrance is ever at (0, 0).
func _room_origin() -> Vector3:
	var here := Table.room()
	return Vector3(float(here.get("originX", 0.0)), 0.0, float(here.get("originZ", 0.0)))


func _vp_size() -> Vector2:
	var vp := get_viewport()
	if vp == null:
		return Vector2(1920.0, 1080.0)
	var s := Vector2(vp.size)
	if s.x < 1.0 or s.y < 1.0:
		return Vector2(1920.0, 1080.0)
	return s
