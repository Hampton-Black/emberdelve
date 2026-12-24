extends Node3D

## The one-room outdoor board. Keep the low rock bank in view even when the
## camera cuts the trees. The server owns the playable rectangle.
const KIT := "res://premium/runtime/environment/forest/"
const GROUND := preload("res://world/clearing.gdshader")
const TREES := ["Tree_4_A", "Tree_5_A", "Tree_1_A"]
const ROCKS := ["Rock_3_A", "Rock_3_C", "Rock_1_A"]

var _meshes: Dictionary[String, Mesh] = {}
var _materials: Dictionary[String, Material] = {}
var _random := RandomNumberGenerator.new()


func build(size: Vector2i, night: bool) -> void:
	name = "Clearing"
	var light := DirectionalLight3D.new()
	light.name = "Moon" if night else "Sun"
	light.rotation_degrees = Vector3(-52, -33, 0)
	light.light_color = Color("96c5ff") if night else Color("ffe2ae")
	light.light_energy = 0.83 if night else 1.55
	light.shadow_enabled = true
	light.directional_shadow_max_distance = 90.0
	add_child(light)
	_random.seed = 917 * size.x + size.y
	var ground := _piece(self, "Hill_8x8x2", Vector3.DOWN * 2.0, Vector3.ONE, 0.0)
	# The plateau is eight units across. Extend it under the bank on all four sides.
	ground.scale = Vector3((size.x + 2.0) / 8.0, 1.0, (size.y + 2.0) / 8.0)
	var surface := ShaderMaterial.new()
	surface.shader = GROUND
	surface.set_shader_parameter("extent", Vector2(size) * 0.5)
	ground.material_override = surface
	var bank := Node3D.new()
	bank.name = "Bank"
	add_child(bank)
	for side in [Vector3.FORWARD, Vector3.BACK, Vector3.LEFT, Vector3.RIGHT]:
		var across: bool = side.z != 0.0
		var length := size.x if across else size.y
		var distance := float(size.y if across else size.x) * 0.5
		var along := Vector3.RIGHT if across else Vector3.BACK
		for i in length:
			var base: Vector3 = side * distance + along * (i - length * 0.5 + 0.5)
			var span := Node3D.new()
			bank.add_child(span)
			span.position = base
			span.set_meta("across", across)
			var shrubs := Node3D.new()
			shrubs.name = "Shrubs"
			span.add_child(shrubs)
			# Two overlapping courses of irregular stones and a bank of brush.
			# Extend the outer course around the corners, with no breaks for gates.
			for j in 2:
				var rock: String = ROCKS[_random.randi_range(0, 2)]
				var at: Vector3 = side * _random.randf_range(0.34, 0.48) + along * (j * 0.5 - 0.25)
				_piece(span, rock, at + Vector3.UP * 0.04,
						Vector3(1.08, _random.randf_range(0.55, 1.0), 1.08), _angle())
				_piece(shrubs, "Bush_3_A", at + side * 0.46,
						Vector3.ONE * _random.randf_range(0.88, 1.32), _angle())
				_piece(span, "Grass_1_A", at - side * 0.32,
						Vector3.ONE * _random.randf_range(0.24, 0.47), _angle())
			_piece(shrubs, "Bush_2_A", side * 0.68 + along * 0.39, Vector3.ONE, _angle())
			if i == 0 or i == length - 1:
				_piece(span, "Rock_3_A", side * 0.28 + along * (-0.76 if i == 0 else 0.76),
						Vector3(1.2, 0.9, 1.2), _angle())
			if i % 2 == 0:
				_piece(shrubs, TREES[_random.randi_range(0, 2)], side * 1.32,
						Vector3.ONE * _random.randf_range(0.58, 0.86), _angle())


func set_view(rect: Rect2, eye: Vector3, perspective: bool) -> void:
	for span: Node3D in $Bank.get_children():
		var ray := eye - span.position if perspective else eye
		var cut := WallBay.cut(span.position, span.get_meta("across"), 1.0, rect, ray)
		# The low course always marks the boundary. Duck the near canopy below the figures.
		span.scale.y = lerpf(1.0, 0.54, cut)
		span.get_node("Shrubs").scale = Vector3.ONE * lerpf(1.0, 0.001, cut)


func _angle() -> float:
	return _random.randf_range(0.0, TAU)


func _piece(parent: Node3D, key: String, at: Vector3, fit: Vector3, yaw: float) -> MeshInstance3D:
	if not _meshes.has(key):
		var path := KIT + key + "_Color1.gltf"
		if ResourceLoader.exists(path):
			var source := (load(path) as PackedScene).instantiate()
			var mesh := source as MeshInstance3D
			if not mesh:
				var parts := source.find_children("*", "MeshInstance3D", true, false)
				if not parts.is_empty():
					mesh = parts.front() as MeshInstance3D
			if mesh:
				_meshes[key] = mesh.mesh
				# Match the Vale's darker pines without changing the shared kit atlas.
				var source_mat := mesh.get_active_material(0) as StandardMaterial3D
				if source_mat:
					var mat := source_mat.duplicate() as StandardMaterial3D
					if key.begins_with("Tree"):
						mat.albedo_color = Color("7489a8")
					elif key.begins_with("Rock"):
						mat.albedo_color = Color("afbbba")
					else:
						mat.albedo_color = Color("728990")
					_materials[key] = mat
			source.free()
		if not _meshes.has(key):
			_meshes[key] = _public_mesh(key)
	var node := MeshInstance3D.new()
	node.name = key
	node.mesh = _meshes[key]
	node.material_override = _materials.get(key)
	parent.add_child(node)
	node.position = at
	if node.mesh is CylinderMesh:
		node.position.y += node.mesh.height * fit.y * 0.5
	node.rotation.y = yaw
	node.scale = fit
	return node


## A plain checkout has no private pack. Use the same footprints and cutaway.
static func _public_mesh(key: String) -> Mesh:
	if key.begins_with("Hill"):
		var plane := PlaneMesh.new()
		plane.size = Vector2(8, 8)
		plane.center_offset = Vector3.UP * 2.0
		return plane
	var mesh := CylinderMesh.new()
	mesh.radial_segments = 7
	mesh.rings = 0
	var mat := StandardMaterial3D.new()
	if key.begins_with("Rock"):
		mesh.height = 0.8
		mesh.bottom_radius = 0.54
		mesh.top_radius = 0.36
		mat.albedo_color = Color("626965")
	elif key.begins_with("Tree"):
		mesh.height = 5.6
		mesh.bottom_radius = 1.8
		mesh.top_radius = 0.0
		mat.albedo_color = Color("25554b")
	else:
		mesh.height = 0.9
		mesh.bottom_radius = 0.68
		mesh.top_radius = 0.26
		mat.albedo_color = Color("528039")
	mesh.material = mat
	return mesh
