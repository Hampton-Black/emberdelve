extends MeshInstance3D
## Local preview of a cast. The spider owns the release point, the scene owns the silk.
const RELEASE := 20.0 / 60.0
const FLIGHT := 0.39
var strands := ImmediateMesh.new()
var rig: Skeleton3D
var socket: int


func _ready() -> void:
	rig = get_parent().find_child("Skeleton3D", true, false)
	socket = rig.find_bone("Spinneret")
	assert(socket >= 0)
	mesh = strands
	cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	var silk := StandardMaterial3D.new()
	silk.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	silk.cull_mode = BaseMaterial3D.CULL_DISABLED
	silk.albedo_color = Color("d6edf6")
	material_override = silk


func _thread(a: Vector3, b: Vector3, radius: float) -> void:
	var tangent := (b - a).normalized()
	var normal := tangent.cross(Vector3.UP)
	if normal.length_squared() < 0.001:
		normal = tangent.cross(Vector3.RIGHT)
	normal = normal.normalized() * radius
	for edge in [normal, normal.cross(tangent)]:
		for p in [a - edge, a + edge, b - edge, b - edge, a + edge, b + edge]:
			strands.surface_add_vertex(p)


func _radial(i: float, r: float) -> Vector3:
	var a := i * TAU / 8.0
	return Vector3(cos(a), 0, sin(a)) * r


func sample(seconds: float) -> void:
	strands.clear_surfaces()
	if seconds <= RELEASE or seconds >= 0.98:
		return
	var launch := global_transform.affine_inverse() * rig.global_transform * rig.get_bone_global_pose(socket).origin
	var u := clampf((seconds - RELEASE) / FLIGHT, 0, 1)
	var target := Vector3(0, 0.011, 0.87)
	var hub := launch.lerp(target, u)
	hub.y += 0.41 * sin(PI * u)
	var radius := 0.235 * smoothstep(0.0, 0.83, u)
	var width := 0.004 * (1.0 - smoothstep(0.83, 0.98, seconds))
	strands.surface_begin(Mesh.PRIMITIVE_TRIANGLES)
	# The silk unspools over the carapace and detaches as the net opens.
	if u < 0.83:
		var prev := launch
		for step in range(1, 13):
			var t := step / 12.0
			var point := launch.lerp(hub, t) + Vector3.UP * (0.19 * u * sin(PI * t))
			_thread(prev, point, width * (1.0 - smoothstep(0.60, 0.83, u)))
			prev = point
	for i in 8:
		_thread(hub, hub + _radial(i, radius), width)
		for ring in [0.42, 0.82]:
			var mid := hub + _radial(i + 0.5, radius * ring * 0.81)
			_thread(hub + _radial(i, radius * ring), mid, width * 0.8)
			_thread(mid, hub + _radial(i + 1, radius * ring), width * 0.8)
	strands.surface_end()
