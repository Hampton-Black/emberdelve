class_name WallBay
extends Node3D

## A wall span, positioned on its plane. The frame and the leaf can belong
## to different rooms, so the cut depends only on world coordinates.
const HEIGHT := 2.0
const DEPTH := 0.5
const BASE := 0.28
const LEAF_HEIGHT := 1.375
const SILL_HEIGHT := 0.28
const SILL_DEPTH := 0.4
const LEAF := AABB(Vector3(-0.5, 0.0, -0.08), Vector3(1.0, LEAF_HEIGHT, 0.16))
const SILL := AABB(Vector3(-0.5, 0.0, -SILL_DEPTH / 2), Vector3(1.0, SILL_HEIGHT + 0.04, SILL_DEPTH))

var width: float
var threshold: Node3D
var corner := false


## Look along the camera ray from the edge of the active floor. A wall on that
## edge or just beyond it can cover the floor even if another room owns it.
## Lower the next face before the camera passes edge-on, then recover behind it.
static func cut(at: Vector3, along_x: bool, span: float, floor_rect: Rect2, eye: Vector3) -> float:
	var centre := floor_rect.get_center()
	var offset := Vector2(at.x, at.z) - centre
	var half := floor_rect.size * 0.5
	var radius := Vector2(span * 0.5, 0.0) if along_x else Vector2(0.0, span * 0.5)
	var reach := Vector2(eye.x, eye.z) * (HEIGHT / eye.y)
	# The span can run perpendicular to a shared edge, with one end touching
	# the active floor. Check both axes against the rectangle swept towards us.
	var amount := 1.0
	for axis in 2:
		var gap := absf(offset[axis]) - half[axis] - radius[axis]
		if gap >= -0.001:
			var forward := reach[axis] * signf(offset[axis])
			amount = minf(amount, smoothstep(-DEPTH, 0.0, forward - gap))
	return amount


func set_view(floor_rect: Rect2, eye: Vector3) -> void:
	var amount := cut(position, absf(basis.x.x) > 0.5, width, floor_rect, eye)
	if corner:
		amount = maxf(cut(position, true, DEPTH, floor_rect, eye),
			cut(position, false, DEPTH, floor_rect, eye))
	scale.y = lerpf(1.0, BASE / HEIGHT, amount)
	if threshold != null:
		# Slide the low cue to the outer lip. Even looking straight down the
		# doorway, the centre of its floor square stays clear.
		threshold.position.z = -SILL_DEPTH * 0.5 * amount
		# At low pitch the brass cap can hide the centre of the first tile.
		# Limit its projected reach into the room to less than half a square.
		var toward := maxf(0.0, -basis.z.dot(eye))
		var cap := minf(1.0, 0.44 * eye.y / (maxf(toward, 0.001) * SILL.size.y))
		threshold.scale.y = lerpf(0.28, cap, amount) / scale.y


## The brass-capped threshold remains visible from either side. The lintel and
## surround never take clicks from the squares beside the door.
func hang_door(id: String) -> void:
	set_meta("exit_id", id)
	threshold = Node3D.new()
	threshold.name = "Threshold"
	add_child(threshold)
	_block(threshold, Vector3(1.0, SILL_HEIGHT, SILL_DEPTH), Vector3.ZERO, Color("834925"))
	for z in [-0.165, 0.165]:
		_block(threshold, Vector3(0.98, 0.035, 0.06), Vector3(0, SILL_HEIGHT, z), Color("ffbd59"), 1.1)
	for side in [-1, 1]:
		var mark := _block(threshold, Vector3(0.3, 0.04, 0.075),
			Vector3(side * 0.11, SILL_HEIGHT, 0), Color("ffe195"), 1.6)
		mark.rotation.y = -side * 0.58


## Close the open top of the kit mesh and leave readable joints along the cut.
func cap() -> void:
	var depth := 0.62 if corner else 0.54
	var top := 2.05 if corner else 1.95
	_block(self, Vector3(width - 0.018, 0.09, depth),
		Vector3.UP * top, Color("625859"), 0.09)


func _block(parent: Node3D, size: Vector3, base: Vector3, color: Color, glow := 0.0) -> MeshInstance3D:
	var block := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = size
	var mat := StandardMaterial3D.new()
	mat.albedo_color = color
	mat.emission_enabled = glow > 0.0
	mat.emission = color
	mat.emission_energy_multiplier = glow
	box.material = mat
	block.mesh = box
	block.position = base + Vector3.UP * size.y * 0.5
	parent.add_child(block)
	return block


func leaf_bounds() -> AABB:
	return global_transform * LEAF


func threshold_bounds() -> AABB:
	return threshold.global_transform * SILL
