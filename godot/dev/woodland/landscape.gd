extends Node3D

## Geometry and picking only. Terrain, heights, fog and all legal routes come from Java.
const MIST := preload("res://dev/woodland/mist.gdshader")
const StoryLandmarks := preload("res://dev/woodland/story_landmarks.gd")
const RUINS := "res://world/kits/ruins/"
const FOREST := preload("res://world/clearing.gd").KIT
const SCENERY := {
	"Tree_1": "Tree_1_A", "Tree_2": "Tree_4_A", "Tree_3": "Tree_5_A",
	"Bush_1x1": "Bush_3_A", "Grass": "Grass_1_A", "stone": "Rock_3_A"
}
var _forest := false
const COLOURS := {
	"T": "668047", "r": "868155", "p": "cfaa70", "f": "8cb8a0",
	"g": "97ac54", "b": "889747", "w": "386b6e", "-": "3c514c",
	"s": "d4bc90", "t": "ac995a", "^": "867c68"
}
var width: int
var rows: int
var heights := PackedFloat32Array()
var mist: ShaderMaterial
var leaves: ShaderMaterial
var water: ShaderMaterial
var sight: ImageTexture
var _sight_image: Image
var shown := {}
var _river_yaw := 0.0
var _road_yaw := 0.0
var horizon := Node3D.new()
var _outline := StandardMaterial3D.new()
var _cutaway := false
var _models := {}
var _rng := RandomNumberGenerator.new()
const PATCH := 40
var _built := {}
var _distant_trees := {}
var _stones := {}
var _regional := false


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
	_forest = Table.expedition and ResourceLoader.exists(FOREST + "forest_texture.png")
	if _forest:
		leaves.set_shader_parameter("forest", load(FOREST + "forest_texture.png"))
	water = surface(false, true)
	if data.has("stretch"):
		_river_yaw = data.riverYaw
		_road_yaw = data.heading
		leaves.set_shader_parameter("fade_tree",true)
		_outline.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		_outline.cull_mode = BaseMaterial3D.CULL_FRONT
		_outline.albedo_color = Color("ffdb78")
		_outline.grow = true
		_outline.grow_amount = 0.045
	_regional = data.has("chart")
	if _regional:
		_hills(data.ground)
	else:
		_patch(data.ground,Rect2i(0,0,width,rows))
	add_child(horizon)
	if _regional:
		_skyline(float(data["size"]))
	elif data.get("stretch","")=="RIDGE":
		_valley(data)


func _skyline(n: float) -> void:
	# Two ridgelines beyond the playable boundary. Neither can catch a click.
	horizon.position = Vector3(width*0.5,0,rows*0.5)
	for row in 2:
		var peaks := SurfaceTool.new()
		peaks.begin(Mesh.PRIMITIVE_TRIANGLES)
		var last_top := Vector3.ZERO
		var last_foot := Vector3.ZERO
		var first_rise := _rng.randf_range(0.16,0.32)
		for j in 89:
			var outward := Vector3.FORWARD.rotated(Vector3.UP,j*TAU/88+0.023*row)
			var rise := first_rise if j==0 or j==88 else _rng.randf_range(0.08,0.38)
			var top := (outward*(3.95+row*0.43)+Vector3.UP*(rise+row*0.24))*n
			var foot := (outward*(3.65+row*0.38)-Vector3.UP*0.22)*n
			if j>0:
				for v in [last_foot,last_top,top,last_foot,top,foot]:
					peaks.add_vertex(v)
			last_top = top
			last_foot = foot
		peaks.generate_normals()
		var ridge := MeshInstance3D.new()
		ridge.mesh = peaks.commit()
		ridge.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		var rock := StandardMaterial3D.new()
		rock.cull_mode = BaseMaterial3D.CULL_DISABLED
		rock.albedo_color = Color("44696a") if row==0 else Color("79949b")
		ridge.material_override = rock
		horizon.add_child(ridge)


func _valley(data: Dictionary) -> void:
	# Outside the playable shore only. This scenery has no picking surface or interactions.
	horizon.position = point(int(data.origin))
	horizon.position.y = 0.0
	horizon.rotation.y = data.lakeYaw
	var n := float(data["size"])
	var forward := -horizon.basis.z
	water.set_shader_parameter("lake",Vector4(forward.x,forward.z,horizon.position.dot(forward),n))
	var lake := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(n*4,n*1.95)
	lake.mesh = plane
	lake.material_override = water
	lake.position = Vector3(0,-0.035,-n*1.14)
	horizon.add_child(lake)
	for row in 2:
		for j in range(-10,11):
			var peak := MeshInstance3D.new()
			var shape := CylinderMesh.new()
			shape.radial_segments = 7
			shape.top_radius = n*_rng.randf_range(0.018,0.065)
			shape.bottom_radius = n*_rng.randf_range(0.19,0.36)
			var rise := n*_rng.randf_range(0.085,0.30)*(1.0-0.48*row)
			shape.height = rise+3.0
			var rock := StandardMaterial3D.new()
			rock.albedo_color = Color("6e959a") if row==0 else Color("44696a")
			rock.roughness = 1.0
			shape.material = rock
			peak.mesh = shape
			peak.rotation.y = _rng.randf_range(-PI,PI)
			peak.position = Vector3(j*0.18*n,0.5*rise-1.5,-n*(_rng.randf_range(1.43,1.60)-row*0.32))
			horizon.add_child(peak)
	# The distant skyline varies with the region's opening. The milestone road is on the near shore.
	if data.horizon!="MILESTONES":
		var bell: bool = data.horizon=="BELL_TOWER"
		var distant := Node3D.new()
		horizon.add_child(distant)
		distant.position = Vector3(-0.19*n,0,-0.87*n)
		_box(distant,Vector3(0,1.6,0),Vector3(12 if bell else 29,4.4,4),"686c67")
		if bell:
			_box(distant,Vector3(2,5,0),Vector3(4,12,4),"948977")
			for x in [-1,1]:
				_box(distant,Vector3(2+x*1.5,12,0),Vector3(0.9,3.5,3.8),"847c70")
			_box(distant,Vector3(2,14,0),Vector3(4.8,0.9,4.8),"564a49")
		else:
			for x in range(-3,4):
				_box(distant,Vector3(x*4,3,1.6),Vector3(1.6,7,2.5),"737675")
				_box(distant,Vector3(x*4,6.6,1.6),Vector3(2.2,0.55,2.7),"999184")


func highlight(place: String, active: bool) -> void:
	if shown.has(place):
		for mesh in shown[place].find_children("*","MeshInstance3D",true,false):
			mesh.material_overlay = _outline if active else null


func frame_tower(eye: Vector3, party: Vector3, overview: bool) -> void:
	if not shown.has("TOWER"):
		return
	var tower: Node3D = shown.TOWER
	var inside := not overview and party.distance_to(tower.position)<3.1
	if not inside and not _cutaway:
		return
	_cutaway = inside
	var towards := (eye-tower.position).slide(Vector3.UP).normalized()
	for stone: Node3D in tower.get_children():
		stone.visible = not inside or (stone.position.y<3.0 and stone.position.dot(towards)<-0.3)


func _patch(cells: String, area: Rect2i) -> void:
	var indices := PackedInt32Array()
	for z in range(area.position.y,area.end.y):
		for x in range(area.position.x,area.end.x):
			var i := width*z+x
			if cells[i]!="-":
				indices.append(i)
	if not indices.is_empty():
		_ground(cells,indices)
		_scatter(cells,indices)


func _nearby(at: int) -> void:
	var data: Dictionary = Table.woodland.land
	@warning_ignore("integer_division") # Whole patches on a square lattice.
	var centre := Vector2i(at%width,floori(float(at)/width))/PATCH
	for z in range(centre.y-2,centre.y+3):
		for x in range(centre.x-2,centre.x+3):
			var key := Vector2i(x,z)
			if _built.has(key):
				continue
			_built[key] = true
			if _distant_trees.has(key):
				_distant_trees[key].queue_free()
				_distant_trees.erase(key)
			_rng.seed = int(data.seed)+x*113+z*637
			_patch(data.ground,Rect2i(key*PATCH,Vector2i(PATCH,PATCH)).intersection(Rect2i(0,0,width,rows)))


func _hills(cells: String) -> void:
	# The panorama can also mark the distant relief. Ordinary clicks use the detailed ground.
	var mesh := SurfaceTool.new()
	mesh.begin(Mesh.PRIMITIVE_TRIANGLES)
	var lake := SurfaceTool.new()
	lake.begin(Mesh.PRIMITIVE_TRIANGLES)
	var step := 4
	for z in range(0,rows-step,step):
		for x in range(0,width-step,step):
			var a := z*width+x
			if cells[a]=="-":
				continue
			var b := a+step
			var c := a+step*width
			var wet := cells[a]=="w" and cells[b]=="w" and cells[c]=="w" and cells[c+step]=="w"
			for i in [a,b,c,b,c+step,c]:
				var tint := Color("347e84" if cells[i]=="w" else "78875b")
				mesh.set_color(tint.srgb_to_linear())
				mesh.set_normal(Vector3.UP)
				mesh.add_vertex(point(i)-Vector3.UP*1.85)
				if wet:
					lake.set_normal(Vector3.UP)
					lake.add_vertex(Vector3(i%width,-0.04,floori(float(i)/width)))
	var reservoir := MeshInstance3D.new()
	reservoir.mesh = lake.commit()
	reservoir.material_override = water
	reservoir.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(reservoir)
	var distant := MeshInstance3D.new()
	distant.mesh = mesh.commit()
	distant.material_override = mist
	distant.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(distant)
	distant.create_trimesh_collision()
	var far_bank := distant.get_child(0) as StaticBody3D
	far_bank.collision_layer = 2
	_canopy(cells)


func _canopy(cells: String) -> void:
	# Sample actual tree positions beyond the detailed patches. Replace each group once.
	var groups := {}
	for z in range(0,rows,2):
		for x in range(0,width,2):
			var cell := z*width+x
			if cells[cell]!="T":
				continue
			@warning_ignore("integer_division")
			var key := Vector2i(x,z)/PATCH
			if not groups.has(key):
				groups[key] = []
			groups[key].append(point(cell))
	var pine := CylinderMesh.new()
	pine.radial_segments = 5
	pine.top_radius = 0.05
	pine.bottom_radius = 1.85
	pine.height = 6
	var shade := StandardMaterial3D.new()
	shade.albedo_color = Color("4a7470")
	pine.material = shade
	for key in groups:
		var batch := MultiMesh.new()
		batch.transform_format = MultiMesh.TRANSFORM_3D
		batch.mesh = pine
		batch.instance_count = groups[key].size()
		for j in batch.instance_count:
			var scale_y := _rng.randf_range(0.82,1.15)
			batch.set_instance_transform(j,Transform3D(Basis.from_scale(Vector3(1,scale_y,1)),groups[key][j]+Vector3.UP))
		var grove := MultiMeshInstance3D.new()
		grove.multimesh = batch
		grove.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		_distant_trees[key] = grove
		add_child(grove)


func show_survey(active: bool) -> void:
	for material in [mist,leaves,water]:
		material.set_shader_parameter("survey",active)


func observed(cell: int) -> bool:
	return _sight_image.get_pixel(cell%width,floori(float(cell)/width)).r>0.0


func update_sight(view: Dictionary) -> void:
	if _regional:
		_nearby(int(view.at))
		for cell in view.passage:
			var index := int(cell)
			if _stones.has(index):
				var stone: Array = _stones[index]
				stone[0].set_instance_transform(stone[1],Transform3D(Basis.IDENTITY,Vector3(0,-100,0)))
				_stones.erase(index)
	var pixels := PackedByteArray()
	pixels.resize(width * rows)
	for j in range(0,view.explored.size(),2):
		for i in range(int(view.explored[j]),int(view.explored[j+1])):
			pixels[i] = 135
	for i in view.known:
		pixels[int(i)] = 135
	for i in view.visible:
		pixels[int(i)] = 255
	_sight_image = Image.create_from_data(width, rows, false, Image.FORMAT_R8, pixels)
	_sight_image.generate_mipmaps()
	sight.update(_sight_image)
	for place in view.markers:
		if not shown.has(place):
			var root := Node3D.new()
			add_child(root)
			root.position = point(int(view.markers[place]))
			if place in ["BRIDGE","SPAN"]:
				root.rotation.y = _river_yaw
			elif not _regional and place in ["MINE","ABBEY","DAM"]:
				root.rotation.y = _road_yaw
				root.translate_object_local(Vector3(3.6,0,1.65))
			elif place in ["FORK","CREST"]:
				root.rotation.y = _road_yaw
				# Keep the sign and cairn on the verge instead of in the walking lane.
				root.translate_object_local(Vector3(1.6,-0.07,0))
			elif view.headings.has(place):
				root.rotation.y = view.headings[place]
			elif place in ["SHORE","CHART","NOTE","BELLS"]:
				root.rotation.y = _road_yaw
			if _regional:
				StoryLandmarks.build(self,root,place,view)
			else:
				_landmark(root,place)
			if place == "SPAN":
				for id in view.planks:
					heights[int(id)] = 0.19
			if place == "FORD":
				for id in view.stones:
					var i := int(id)
					heights[i] = 0.06
					_rock(root,point(i)-root.position-Vector3.UP*0.12,Vector3(0.48,0.14,0.42),"b4ac96")
			shown[place] = root
	if shown.has("BUNDLE"):
		shown.BUNDLE.get_node("Oilcloth").visible = view.get("supplies")==null
	if shown.has("IVY") and "IVY" in view.read:
		shown.IVY.scale.y = 0.22


func _ground(cells: String,indices: PackedInt32Array) -> void:
	var floor_mesh := SurfaceTool.new()
	var stream := SurfaceTool.new()
	floor_mesh.begin(Mesh.PRIMITIVE_TRIANGLES)
	stream.begin(Mesh.PRIMITIVE_TRIANGLES)
	var dry := true
	var empty := true
	for i in indices:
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
		empty = false
		dry = dry and not wet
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
	if empty:
		return
	var land := MeshInstance3D.new()
	land.mesh = floor_mesh.commit()
	land.material_override = mist
	add_child(land)
	land.create_trimesh_collision()
	if dry:
		return
	var river := MeshInstance3D.new()
	river.mesh = stream.commit()
	river.material_override = water
	add_child(river)


func _kit(key: String, forest := false) -> Mesh:
	var path: String = FOREST + SCENERY[key] + "_Color1.gltf" if forest else RUINS + key + ".glb"
	if not _models.has(path):
		var scene := load(path) as PackedScene
		var model := scene.instantiate()
		var part := model as MeshInstance3D
		if part == null:
			part = model.find_children("*", "MeshInstance3D")[0]
		_models[path] = part.mesh
		model.free()
	return _models[path]


func _scatter(cells: String,indices: PackedInt32Array) -> void:
	# One multimesh per silhouette and surface. Keep individual objects for landmarks.
	var groups := {}
	for i in indices:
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
			"^":
				if _rng.randf() > 0.14:
					continue
				key = "stone"
				size = _rng.randf_range(2.2,4.3)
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
		var rotation_scale := Basis(Vector3.UP, _rng.randf()*TAU).scaled(Vector3.ONE*size)
		if not groups.has(key):
			groups[key] = []
		groups[key].append(Transform3D(rotation_scale, point(i) - Vector3.UP*0.055))
	for key in groups:
		var mesh: Mesh
		var in_kit := _forest and SCENERY.has(key) and ResourceLoader.exists(FOREST + SCENERY[key] + "_Color1.gltf")
		if in_kit:
			mesh = _kit(key, true)
		elif key in ["pine","trunk"]:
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
			batch.use_custom_data = true
			batch.mesh = piece
			batch.instance_count = groups[key].size()
			var detail := 1.0 if key in ["stone","Grass","Bush_1x1"] else 0.0
			for j in batch.instance_count:
				batch.set_instance_transform(j, groups[key][j])
				var base: Vector3 = groups[key][j].origin
				if _regional and key=="stone":
					_stones[roundi(base.z)*width+roundi(base.x)] = [batch,j]
				var ground := heights[roundi(base.z)*width+roundi(base.x)]
				batch.set_instance_custom_data(j,Color(ground,detail,1.0 if in_kit else 0.0,0))
				var tone := colour.lerp(Color("afbf44"), 0.0 if bark or key=="stone" else _rng.randf_range(0, 0.45))
				if in_kit:
					tone = Color("93a6af") if key.begins_with("Tree") else Color("b6c2b9")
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
		"ABBEY":
			_box(root,Vector3(0,2.85,0),Vector3(3.5,6.6,3.2),"a6967e")
			for side in [-1,1]:
				_box(root,Vector3(side*1.35,7.3,0),Vector3(0.8,2.8,3.1),"89785e")
				_box(root,Vector3(side*0.69,9.8,0),Vector3(3.2,0.32,4),"654d45").rotation.z = -side*1.06
			_box(root,Vector3(0,8.76,0),Vector3(4.1,0.5,3.7),"574b42")
			_rock(root,Vector3(0,7.3,0),Vector3(0.73,0.82,0.73),"bc904f")
			_prop(root,"Arch_Gothic",Vector3(0,0,1.68),1.0)
		"MINE":
			_prop(root,"Cart",Vector3(-1.9,0,1.3),0.96)
			_prop(root,"Barrel",Vector3(0.84,0,1.85),0.86)
			for side in [-1,1]:
				_box(root,Vector3(side*1.2,1.28,0),Vector3(0.28,3.6,0.32),"604327")
			_box(root,Vector3(0,2.85,0),Vector3(3.4,0.46,0.40),"805637")
			_box(root,Vector3(0,2.1,0),Vector3(1.5,0.81,0.28),"a6753f")
		"DAM":
			for j in range(-4,5):
				_box(root,Vector3(j*2.8,0.72,-3),Vector3(2.75,4.7,1.6),"8e8774")
				_box(root,Vector3(j*2.8,1.3,-2.3),Vector3(0.64,5.8,0.85),"746e61")
				_box(root,Vector3(j*2.8,3.2,-3),Vector3(2.8,0.31,1.9),"b9ac93")
		"CREST":
			for j in 4:
				var r := 0.58 - 0.095*j
				_rock(root,Vector3(0,j*0.27,0),Vector3(r,0.20,r*0.82),"b19e82")
			_box(root,Vector3(0,1.34,0),Vector3(0.08,1.65,0.08),"68472a")
			_box(root,Vector3(0.3,1.91,0),Vector3(0.62,0.35,0.045),"b75431")
		"FORK":
			_box(root,Vector3(0,1,0),Vector3(0.18,2.6,0.18),"60442f")
			for side in [-1,1]:
				var h: float = 1.71+side*0.26
				_box(root,Vector3(side*0.37,h,0.13),Vector3(1.45,0.32,0.11),"a76c35")
				_box(root,Vector3(side*1.08,h,0.13),Vector3(0.23,0.23,0.10),"d5aa66").rotation.z = PI/4
				_box(root,Vector3(side*0.54,h,0.21),Vector3(0.52,0.05,0.025),"eed7a0")
		"SHORE":
			_box(root,Vector3(0,0.56,0),Vector3(0.73,1.65,0.75),"ad9983")
			_box(root,Vector3(0,1.26,0),Vector3(0.83,0.16,0.85),"e8c791")
			_rock(root,Vector3(0.61,0.01,0.19),Vector3(0.64,0.36,0.44),"918375")
			for j in range(1,6):
				var pos := root.to_global(Vector3(-j*0.52,0,-j*3.2))
				var i := roundi(pos.z)*width+roundi(pos.x)
				pos.y = heights[i] if i>=0 and i<heights.size() else 0.0
				_box(root,root.to_local(pos),Vector3(0.67,2.6-j*0.23,0.61),"b6a380").rotation.z = 0.08*j
		"TRAIL":
			for side in [-1,1]:
				_box(root,Vector3(0,0.028,0.56*side),Vector3(1.76,0.052,0.1),"775439")
			_box(root,Vector3(0.6,0.38,0.49),Vector3(0.13,1,0.16),"67432b").rotation.z = -0.38
			_box(root,Vector3(0.74,0.67,0.49),Vector3(0.2,0.15,0.21),"2892c2")
		"SPAN":
			for j in 16:
				_box(root,Vector3(0,-0.06,-0.18-j*0.38),Vector3(2.95,0.13,0.36),"a57a4d")
			for side in [-1,1]:
				_box(root,Vector3(side*1.4,0.59,-3),Vector3(0.1,0.12,6),"866242")
				for j in 4:
					_box(root,Vector3(side*1.4,0.29,-j*2),Vector3(0.19,0.92,0.19),"6b503e")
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
