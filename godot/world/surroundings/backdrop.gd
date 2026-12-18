extends Node3D

## Pure scenery. The only footprint is the set of RoomViews currently on the wire.
## Door alignment puts every floor on the same unit lattice, even with odd widths.
const EDGE := preload("res://world/kits/crypt/edge.glb")
const BASALT := preload("res://world/kits/crypt/basalt.glb")
const SCREE := preload("res://world/kits/crypt/scree.glb")
const ROCK := preload("res://world/surroundings/stone.gdshader")
const MIST := preload("res://world/surroundings/mist.gdshader")
const POOL := preload("res://world/surroundings/pool.gdshader")
const Scenery := preload("res://world/surroundings/scenery.gd")
const NORMALS := [Vector2.UP, Vector2.RIGHT, Vector2.DOWN, Vector2.LEFT]
const LOOKS := ["ABYSS", "BURIED_CRYPT", "SUNKEN_VAULT"]

var look := ""
var floors: Array[Rect2] = []
var edges: Dictionary[Vector3i, Node3D] = {}
var corners: Dictionary[Vector2, Node3D] = {}
var _materials: Array[ShaderMaterial] = []
var _masonry: ShaderMaterial
var _lighting := ""
var _active := -1
var _stone: ShaderMaterial
var _features: Dictionary[Vector3i, MeshInstance3D] = {}
var _patches: Dictionary[Vector2i, MeshInstance3D] = {}
var _cells: Dictionary = {}


func clear() -> void:
	for child in get_children():
		child.free()
	edges.clear()
	corners.clear()
	_features.clear()
	_patches.clear()
	_cells.clear()
	floors.clear()
	_materials.clear()
	look = ""
	_lighting = ""
	_active = -1


static func _rect(view: Dictionary) -> Rect2:
	var size := Vector2(view.get("width", 0), view.get("height", 0))
	var centre := Vector2(view.get("originX", 0), view.get("originZ", 0))
	return Rect2(centre - size * 0.5, size)


func sync(rooms: Array, backdrop: String) -> bool:
	var next: Array[Rect2] = []
	for view in rooms:
		var floor_rect := _rect(view)
		if floor_rect.has_area():
			next.append(floor_rect)
	next.sort_custom(func(a, b): return a.position < b.position)
	if next == floors and look == backdrop:
		return false
	if next.is_empty() or look != backdrop:
		clear()
	if next.is_empty():
		return true
	if look.is_empty():
		look = backdrop
		_masonry = _material(ROCK)
		_masonry.set_shader_parameter("kit", true)
		_stone = _material(ROCK)
		_plane(-9.0 if look == "ABYSS" else -2.8, MIST)
		if look == "SUNKEN_VAULT":
			_plane(Scenery.WATER, POOL)
	floors = next
	_update_fog()
	_update_edges()
	_update_features()
	_update_patches()
	return true


func set_lighting(view: Dictionary) -> void:
	var preset := String(view.get("lighting", "TORCHLIT"))
	var active := floors.find(_rect(view))
	if active == _active and preset == _lighting:
		return
	_active = active
	_lighting = preset
	var value := 0.24 if preset == "DARK" else (0.85 if preset == "DIM" else 1.0)
	for mat in _materials:
		mat.set_shader_parameter("brightness", value)
		mat.set_shader_parameter("active_floor", active)


func _material(shader: Shader) -> ShaderMaterial:
	var mat := ShaderMaterial.new()
	mat.shader = shader
	mat.set_shader_parameter("style", float(LOOKS.find(look) + 1))
	_materials.append(mat)
	return mat


func _plane(level: float, shader: Shader) -> void:
	var mesh := PlaneMesh.new()
	mesh.size = Vector2(320, 320)
	var plane := MeshInstance3D.new()
	plane.mesh = mesh
	plane.position.y = level
	add_child(plane)
	_darken(plane, _material(shader))


func _update_fog() -> void:
	var bounds := PackedVector4Array()
	for r in floors:
		bounds.append(Vector4(r.get_center().x, r.get_center().y, r.size.x * 0.5, r.size.y * 0.5))
	bounds.resize(5) # The five-room site, padded for the shader uniform.
	for mat in _materials:
		mat.set_shader_parameter("floors", bounds)
		mat.set_shader_parameter("count", floors.size())


func _inside(p: Vector2) -> bool:
	for r in floors:
		if r.has_point(p):
			return true
	return false


## Keys are edge midpoints in half units and the outward side. Test the next
## square, independent of which room owns the shared wall or has an exit.
func _update_edges() -> void:
	var exposed := {}
	var convex := {}
	for r in floors:
		for side in 4:
			var normal: Vector2 = NORMALS[side]
			var tangent := normal.orthogonal()
			var span := int(absf(tangent.dot(r.size)))
			var centre := r.get_center() + normal * r.size * 0.5
			var start := centre - tangent * (span * 0.5)
			if _outside_corner(start):
				convex[start] = true
				if not corners.has(start):
					corners[start] = _corner(start)
			for i in span:
				var mid := start + tangent * (i + 0.5)
				if _inside(mid + normal * 0.5):
					continue
				var key := Vector3i(roundi(mid.x * 2), roundi(mid.y * 2), side)
				exposed[key] = true
				if not edges.has(key):
					edges[key] = _edge(key)
	for key in edges.keys():
		if not exposed.has(key):
			edges[key].free()
			edges.erase(key)
	for point in corners.keys():
		if not convex.has(point):
			corners[point].free()
			corners.erase(point)


func _outside_corner(p: Vector2) -> bool:
	var occupied := 0
	for x in [-0.5, 0.5]:
		for z in [-0.5, 0.5]:
			if _inside(p + Vector2(x, z)):
				occupied += 1
	return occupied == 1


func _corner(p: Vector2) -> Node3D:
	var cap := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = Vector3(0.69, 0.7, 0.69)
	cap.mesh = box
	cap.position = Vector3(p.x, -0.38, p.y)
	add_child(cap)
	_darken(cap, _masonry)
	return cap


func _edge(key: Vector3i) -> Node3D:
	var socket := Node3D.new()
	socket.position = Vector3(key.x * 0.5, -0.025, key.y * 0.5)
	socket.rotation.y = -key.z * PI / 2
	add_child(socket)
	_piece(EDGE, socket)
	var variant := hash([look, key, "crypt"])
	var rock := _piece(SCREE if variant % 3 == 0 else BASALT, socket)
	rock.position = Vector3(0, -0.42 - 0.08 * (variant % 3), -0.18)
	rock.rotation.y = (variant % 4) * PI / 2
	# Vary the fracture depth below the continuous mating surface.
	var shoulder := 1.0 + (variant >> 4) % 6 * 0.075
	var height := 1.45 + (variant >> 8) % 7 * 0.15 if look == "ABYSS" else 1.0
	rock.scale = Vector3(shoulder, height, shoulder)
	return socket


func _piece(scene: PackedScene, socket: Node3D) -> Node3D:
	var piece := scene.instantiate() as Node3D
	socket.add_child(piece)
	for mesh in MeshProp.meshes(piece):
		_darken(mesh, _masonry)
	return piece


func _darken(mesh: MeshInstance3D, mat: ShaderMaterial) -> void:
	mesh.material_override = mat
	mesh.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	mesh.gi_mode = GeometryInstance3D.GI_MODE_DISABLED


func _surface(builder: Scenery) -> MeshInstance3D:
	var mesh := builder.finish()
	if mesh == null:
		return null
	var node := MeshInstance3D.new()
	node.mesh = mesh
	add_child(node)
	_darken(node, _stone)
	return node


## Reserve a whole strip outside the span. A pillar at the far end must
## disappear even when its anchor remains exposed across a narrow channel.
func _update_features() -> void:
	for key in _features.keys():
		if not edges.has(key) or not _clear_strip(key):
			_features[key].free()
			_features.erase(key)
	for key in edges:
		if _features.has(key):
			continue
		# One slot every six squares along this world line, regardless of
		# where a run starts, splits or rejoins.
		var along := key.x if key.z % 2 == 0 else key.y
		var line := key.y if key.z % 2 == 0 else key.x
		if posmod(floori(along * 0.5) + hash([look, line, key.z]), 6) != 0:
			continue
		if _clear_strip(key):
			var builder := Scenery.new()
			builder.feature(key, look, -edges[key].basis.z)
			_features[key] = _surface(builder)


func _clear_strip(key: Vector3i) -> bool:
	var normal: Vector2 = NORMALS[key.z]
	var half := normal.abs() * 2.9 + normal.orthogonal().abs() * (2.5 if look == "BURIED_CRYPT" else 1.3)
	var centre := Vector2(key.x, key.y) * 0.5 + normal * 2.9
	var strip := Rect2(centre - half, half * 2).grow(-0.001)
	for r in floors:
		if strip.intersects(r):
			return false
	return true


## Only standing ruins reach above the floor. Compress their exposed parts
## along Y with the same sweep used for walls. The foot stays underwater.
func set_view(floor_rect: Rect2, eye: Vector3, perspective: bool) -> void:
	if look == "ABYSS":
		return
	for node: MeshInstance3D in _features.values():
		var bounds := node.get_aabb()
		# The nearest point covers both dimensions of a broad or angled ruin.
		var centre := floor_rect.get_center()
		var at := Vector3(centre.x, 0, centre.y).clamp(bounds.position, bounds.end)
		at.y = 0
		var ray := eye - at if perspective else eye
		var amount := WallBay.cut(at, true, 0.0, floor_rect, ray)
		var cut := maxf(0, bounds.end.y - 0.10) / bounds.size.y
		node.scale.y = 1.0 - amount * cut
		node.position.y = bounds.position.y * (1.0 - node.scale.y)


## Batch distant fragments by four-square patches. World cells are
## independent, with no draw-order RNG. Only changed patches are rebuilt.
func _update_patches() -> void:
	var next := {}
	var limits := floors[0]
	for r in floors:
		limits = limits.merge(r)
	for x in range(floori(limits.position.x) - 9, ceili(limits.end.x) + 10):
		for z in range(floori(limits.position.y) - 9, ceili(limits.end.y) + 10):
			var point := Vector2(x, z)
			var distance := INF
			for r in floors:
				distance = minf(distance, point.distance_to(point.clamp(r.position, r.end)))
			if distance < 1.5 or distance > 9.5:
				continue
			var patch := Vector2i(x >> 2, z >> 2)
			if not next.has(patch):
				next[patch] = []
			next[patch].append(Vector2i(x, z))
	for patch in _patches.keys():
		if next.get(patch) != _cells[patch]:
			_patches[patch].free()
			_patches.erase(patch)
	for patch in next:
		if next[patch] == _cells.get(patch):
			continue
		var builder := Scenery.new()
		for cell in next[patch]:
			builder.scatter(cell, look)
		var node := _surface(builder)
		if node:
			_patches[patch] = node
	_cells = next
