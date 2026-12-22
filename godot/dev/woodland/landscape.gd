extends Node3D

## Geometry and picking only. Terrain, heights, fog and all legal routes come from Java.
const MIST := preload("res://dev/woodland/mist.gdshader")
const RUINS := "res://world/kits/ruins/"
const COLOURS := {
	"T": "668047", "r": "868155", "p": "cfaa70", "f": "8cb8a0",
	"g": "97ac54", "b": "889747", "w": "386b6e", "-": "3c514c"
}
var width: int
var rows: int
var heights := PackedFloat32Array()
var mist: ShaderMaterial
var leaves: ShaderMaterial
var water: ShaderMaterial
var sight: ImageTexture
var shown := {}
var _models := {}
var _rng := RandomNumberGenerator.new()


func point(i: int) -> Vector3:
	return Vector3(i % width, heights[i], floori(float(i) / width))


func surface(foliage: bool, river: bool) -> ShaderMaterial:
	var material := ShaderMaterial.new()
	material.shader = MIST
	material.set_shader_parameter("sight", sight)
	material.set_shader_parameter("extent", Vector2(width, rows))
	material.set_shader_parameter("foliage", foliage)
	material.set_shader_parameter("river", river)
	return material


func build(data: Dictionary) -> void:
	width = data.width
	rows = data.rows
	_rng.seed = int(data.seed)
	heights = PackedFloat32Array(data.heights)
	for i in heights.size():
		heights[i] *= 0.01
	var image := Image.create(width, rows, true, Image.FORMAT_R8)
	sight = ImageTexture.create_from_image(image)
	mist = surface(false, false)
	leaves = surface(true, false)
	water = surface(false, true)
	_ground(data.ground)
	_scatter(data.ground)


func update_sight(view: Dictionary) -> void:
	var pixels := PackedByteArray()
	pixels.resize(width * rows)
	for i in view.known:
		pixels[int(i)] = 135
	for i in view.visible:
		pixels[int(i)] = 255
	var image := Image.create_from_data(width, rows, false, Image.FORMAT_R8, pixels)
	image.generate_mipmaps()
	sight.update(image)
	for place in view.markers:
		if not shown.has(place):
			var root := Node3D.new()
			add_child(root)
			root.position = point(int(view.markers[place]))
			_landmark(root, place)
			if place == "FORD":
				for id in view.stones:
					var i := int(id)
					heights[i] = 0.06
					_rock(root,point(i)-root.position-Vector3.UP*0.12,Vector3(0.48,0.14,0.42),"b4ac96")
			shown[place] = root


func _ground(cells: String) -> void:
	var floor_mesh := SurfaceTool.new()
	var stream := SurfaceTool.new()
	floor_mesh.begin(Mesh.PRIMITIVE_TRIANGLES)
	stream.begin(Mesh.PRIMITIVE_TRIANGLES)
	for i in cells.length():
		if i % width == width - 1 or i + width + 1 >= cells.length():
			continue
		var corners := [i, i+1, i+width, i+width+1]
		var wet := false
		var outside := false
		for c in corners:
			if cells[c] == "-":
				outside = true
			if cells[c] == "w":
				wet = true
		if outside:
			continue
		for triangle in [[i, i+1, i+width], [i+1, i+width+1, i+width]]:
			var a := point(triangle[0])
			var normal := (point(triangle[2])-a).cross(point(triangle[1])-a).normalized()
			var tint := _rng.randf_range(0.89, 1.05)
			for c in triangle:
				var colour := Color(COLOURS[cells[c]]).srgb_to_linear() * tint
				colour.a = normal.y
				floor_mesh.set_color(colour)
				floor_mesh.set_normal(normal)
				floor_mesh.add_vertex(point(c))
				if wet:
					var p := point(c)
					stream.set_normal(Vector3.UP)
					stream.add_vertex(Vector3(p.x, 0.0, p.z))
	var land := MeshInstance3D.new()
	land.mesh = floor_mesh.commit()
	land.material_override = mist
	add_child(land)
	land.create_trimesh_collision()
	var river := MeshInstance3D.new()
	river.mesh = stream.commit()
	river.material_override = water
	add_child(river)


func _kit(key: String) -> Mesh:
	if not _models.has(key):
		var scene := load(RUINS + key + ".glb") as PackedScene
		var model := scene.instantiate()
		var part := model as MeshInstance3D
		if part == null:
			part = model.find_children("*", "MeshInstance3D")[0]
		_models[key] = part.mesh
		model.free()
	return _models[key]


func _scatter(cells: String) -> void:
	# One multimesh per silhouette and surface. Keep individual objects for landmarks.
	var groups := {}
	for i in cells.length():
		var key := ""
		var size := 1.0
		match cells[i]:
			"T":
				key = "Tree_" + str(_rng.randi_range(1, 3))
				size = _rng.randf_range(0.85, 1.36)
				if _rng.randf()<0.33:
					# Share one needle mesh between the three tiers of each pine.
					var trunk := Transform3D(Basis(Vector3.UP,_rng.randf()*TAU).scaled(Vector3.ONE*size),point(i))
					if not groups.has("pine"):
						groups.pine = []
						groups.trunk = []
					groups.trunk.append(trunk.translated_local(Vector3.UP*0.69))
					for tier in 3:
						var crown := trunk.translated_local(Vector3.UP*(1.85+0.72*tier))
						groups.pine.append(crown.scaled_local(Vector3.ONE*(1.0-0.16*tier)))
					continue
			"r":
				key = "stone"
				size = _rng.randf_range(0.75, 1.12)
			"b":
				key = "Bush_1x1"
				size = _rng.randf_range(0.32, 0.77)
			"g":
				if _rng.randf() > 0.45:
					continue
				key = "Grass"
				size = _rng.randf_range(0.18, 0.41)
			_:
				continue
		var basis := Basis(Vector3.UP, _rng.randf()*TAU).scaled(Vector3.ONE*size)
		if not groups.has(key):
			groups[key] = []
		groups[key].append(Transform3D(basis, point(i) - Vector3.UP*0.055))
	for key in groups:
		var mesh: Mesh
		if key in ["pine","trunk"]:
			var cone := CylinderMesh.new()
			cone.radial_segments = 7
			cone.height = 2.15 if key=="pine" else 1.8
			cone.top_radius = 0.02 if key=="pine" else 0.14
			cone.bottom_radius = 1.22 if key=="pine" else 0.21
			mesh = cone
		elif key == "stone":
			var stone := SphereMesh.new()
			stone.radial_segments = 6
			stone.rings = 3
			stone.height = 1.24
			mesh = stone
		else:
			mesh = _kit(key)
		for part in mesh.get_surface_count():
			var piece := ArrayMesh.new()
			piece.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, mesh.surface_get_arrays(part))
			var bark: bool = key=="trunk" or (key.begins_with("Tree") and part == 0)
			var colour := Color("68513c" if bark else "477541")
			if key == "stone":
				colour = Color("847e70")
			elif key == "pine":
				colour = Color("215d54")
			elif key == "Grass" or key == "Bush_1x1":
				colour = Color("7f993e")
			var batch := MultiMesh.new()
			batch.transform_format = MultiMesh.TRANSFORM_3D
			batch.use_colors = true
			batch.mesh = piece
			batch.instance_count = groups[key].size()
			for j in batch.instance_count:
				batch.set_instance_transform(j, groups[key][j])
				var tone := colour.lerp(Color("afbf44"), 0.0 if bark or key=="stone" else _rng.randf_range(0, 0.45))
				batch.set_instance_color(j, tone.srgb_to_linear()*_rng.randf_range(0.76, 1.13))
			var grove := MultiMeshInstance3D.new()
			grove.multimesh = batch
			grove.material_override = leaves
			add_child(grove)


func _rock(parent: Node3D, pos: Vector3, radii: Vector3, tint: String) -> void:
	var stone := MeshInstance3D.new()
	var shape := SphereMesh.new()
	shape.radial_segments = 7
	shape.rings = 3
	shape.radius = 1
	shape.height = 2
	stone.mesh = shape
	var material := StandardMaterial3D.new()
	material.albedo_color = Color(tint)
	stone.material_override = material
	parent.add_child(stone)
	stone.position = pos
	stone.scale = radii
	stone.rotation.y = sin(pos.x*2.2+pos.z)


func _box(parent: Node3D, pos: Vector3, size: Vector3, tint: String, turn := 0.0) -> MeshInstance3D:
	var node := MeshInstance3D.new()
	var shape := BoxMesh.new()
	shape.size = size
	var material := StandardMaterial3D.new()
	material.albedo_color = Color(tint)
	material.roughness = 0.94
	node.mesh = shape
	node.material_override = material
	parent.add_child(node)
	node.position = pos
	node.rotation.y = turn
	return node


func _prop(parent: Node3D, key: String, at: Vector3, scale_factor: float) -> void:
	var prop := MeshInstance3D.new()
	prop.mesh = _kit(key)
	parent.add_child(prop)
	prop.position = at
	prop.scale = Vector3.ONE * scale_factor


func _landmark(root: Node3D, key: String) -> void:
	match key:
		"POST", "LAMP":
			_box(root,Vector3(0,0.9,0),Vector3(0.13,2.1,0.13),"65442b")
			_box(root,Vector3(0.26,1.8,0),Vector3(0.76,0.12,0.15),"754c2c")
			_box(root,Vector3(0.52,1.62,0),Vector3(0.05,0.29,0.05),"403534")
			_box(root,Vector3(0,1.21,0),Vector3(0.17,0.16,0.17),"258cc0")
			if key == "LAMP":
				var glass := _box(root,Vector3(0.52,1.42,0),Vector3(0.25,0.35,0.25),"73faff")
				glass.material_override.emission_enabled = true
				glass.material_override.emission = Color("44dfff")
				glass.material_override.emission_energy_multiplier = 4
				var glow := OmniLight3D.new()
				root.add_child(glow)
				glow.position = glass.position
				glow.light_color = Color("4ae7ff")
				glow.light_energy = 6
				glow.omni_range = 4.8
		"CAMP":
			_prop(root,"Cart",Vector3(-1,0,0),0.77)
			_prop(root,"Barrel",Vector3(0.8,0,-0.5),0.78)
			_prop(root,"Crate",Vector3(0.55,0,0.36),0.74)
			for side in [-1,1]:
				var tent := _box(root,Vector3(0,0.56,-1.7+0.43*side),Vector3(2.4,0.1,1.65),"cf8751")
				tent.rotation.x = side * 0.96
		"TOWER":
			for layer in 9:
				for j in 12:
					if layer>6 and (j+layer)%3==0 or layer<4 and j in [0,1,11]:
						continue
					var a := (j+0.5*(layer%2))*TAU/12
					_box(root,Vector3(sin(a)*1.65,layer*0.69+0.29,cos(a)*1.65),
						Vector3(0.86,0.68,0.5),["8e8172","9f9482","afa086"][(j+layer)%3],a)
			_prop(root,"Arch_Gothic",Vector3(0,0,1.52),0.84)
		"CAVE":
			_rock(root,Vector3(0,0.7,-0.53),Vector3(1.64,2.12,0.45),"726d60")
			for side in [-1,1]:
				_rock(root,Vector3(side*1.15,0.14,-0.17),Vector3(0.69,1.3,0.54),"807969")
			_prop(root,"Arch_Round",Vector3.ZERO,0.76)
			_box(root,Vector3(0,0.89,-0.14),Vector3(1.26,1.88,0.14),"16181b")
		"BRIDGE":
			for side in [-1,1]:
				for j in 5:
					var p := Vector3(0,0.14,side*(2.8-j*0.4)-3)
					_box(root,p,Vector3(2.35,0.16,0.37),"945e32",0.09 if j==4 else 0.0)
				for x in [-1,1]:
					_box(root,Vector3(x,0.27,side*2-3),Vector3(0.19,1.4,0.19),"614126")
