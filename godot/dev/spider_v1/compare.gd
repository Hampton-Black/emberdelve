extends Control
## Developer study. Load the four static source GLBs straight from the art checkout.
const SOURCE := "res://premium/art/source/spider/v1/"
const STAGE := preload("res://dev/spider_v1/stage.tscn")
const FILES := ["Widow", "Hunter"]
const NAMES := ["Red-Kneed Widow", "Cave Hunter"]
const VIEWS := ["Tabletop", "Detail", "Overhead", "Profile"]
var stages: Array[Node3D] = []
var models: Array[Node3D] = []
var labels: Array[Label] = []
var heading: Label
var species := 0
var angle := 0.0
var view := 0


func _ready() -> void:
	get_node("/root/Net").set_process(false)
	if not FileAccess.file_exists(SOURCE + "widow/Widow.glb"):
		_label(0.5, 0.5, 24, Color.WHITE).text = "Source comparison requires private assets. Open preview.tscn for both animated spiders."
		return
	for side in 2:
		var panel := SubViewportContainer.new()
		add_child(panel)
		panel.anchor_bottom = 1.0
		panel.anchor_left = side * 0.5
		panel.anchor_right = (side + 1) * 0.5
		panel.offset_left = side
		panel.offset_right = side - 1
		panel.stretch = true
		var viewport := SubViewport.new()
		viewport.own_world_3d = true
		viewport.msaa_3d = Viewport.MSAA_4X
		viewport.mesh_lod_threshold = 0.0
		panel.add_child(viewport)
		var stage := STAGE.instantiate() as Node3D
		viewport.add_child(stage)
		stages.append(stage)
		var slate := StandardMaterial3D.new()
		slate.albedo_color = Color("35313e")
		slate.roughness = 0.94
		for mesh in stage.get_node("Floor").find_children("*", "MeshInstance3D", true, false):
			mesh.material_override = slate
		# Extend the floor past the shallow profile camera.
		var floor_tile := stage.get_node("Floor") as Node3D
		for x in range(-1, 2):
			for z in range(-1, 2):
				if x != 0 or z != 0:
					var tile := floor_tile.duplicate() as Node3D
					tile.position += Vector3(x * 5, 0, z * 5)
					stage.add_child(tile)
		for id in FILES:
			var file: String = id + ("" if side == 0 else "Low") + ".glb"
			var path := SOURCE + "%s/%s" % [id.to_lower(), file]
			var gltf := GLTFDocument.new()
			var state := GLTFState.new()
			var err := gltf.append_from_file(ProjectSettings.globalize_path(path), state)
			assert(err == OK, "Cannot read " + path)
			var model := gltf.generate_scene(state) as Node3D
			stage.add_child(model)
			models.append(model)
			var mesh := model.find_children("*", "MeshInstance3D", true, false)[0] as MeshInstance3D
			model.scale = Vector3.ONE * (1.24 / mesh.get_aabb().size.x)
			model.position.y = 0.001
	for side in 2:
		labels.append(_label(0.25 + side * 0.5, 0.127, 32, Color("fff1dc")))
	heading = _label(0.5, 0.056, 27, Color("ffca80"))
	var controls := _label(0.5, 0.95, 24, Color("eee6f7"))
	controls.text = "1  Widow       2  Hunter           Q / E  Turn           V  View           R  Reset"
	_refresh()


func _label(x: float, y: float, pixels: int, ink: Color) -> Label:
	var label := Label.new()
	add_child(label)
	label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	label.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	label.add_theme_font_size_override("font_size", pixels)
	label.add_theme_color_override("font_color", ink)
	label.add_theme_color_override("font_shadow_color", Color.BLACK)
	label.add_theme_constant_override("shadow_offset_y", 2)
	label.add_theme_constant_override("outline_size", 7)
	label.add_theme_color_override("font_outline_color", Color("1c1524da"))
	label.anchor_left = x
	label.anchor_right = x
	label.anchor_top = y
	label.anchor_bottom = y
	label.offset_left = -650
	label.offset_right = 650
	label.offset_top = -30
	label.offset_bottom = 30
	return label


func _notification(what: int) -> void:
	if what == NOTIFICATION_RESIZED and is_node_ready():
		_refresh()


func _refresh() -> void:
	if heading == null:
		return
	heading.text = NAMES[species].to_upper() + "     /     " + VIEWS[view].to_upper()
	for i in models.size():
		models[i].visible = i % 2 == species
	for side in 2:
		var model := models[2 * side + species]
		var mesh := model.find_children("*", "MeshInstance3D", true, false)[0] as MeshInstance3D
		var count := mesh.mesh.get_faces().size() / 3
		labels[side].text = "%s     ·     %d,%03d triangles" % [
			"Original" if side == 0 else "Reduced", count / 1000, count % 1000]
		var camera := stages[side].get_node("Camera3D") as Camera3D
		var yaw: float = [25.0, 35.0, 45.0, 135.0][view] + angle
		model.rotation_degrees.y = yaw
		var target := Vector3.UP * (0.22 if species == 0 else 0.14)
		var elevation: float = [6.0, 3.2, 400.0, 1.35][view]
		var height: float = [1.73, 0.83, 2.10, 1.78][view]
		camera.size = height * maxf(1.0, 1.78 * size.y / size.x)
		if view == 1:
			var face := Vector3(0, 0.31 if species == 0 else 0.255, 0.32 if species == 0 else 0.4)
			target = model.position + face.rotated(Vector3.UP, model.rotation.y)
		camera.position = target + Vector3(6, elevation, 6).normalized() * 8.0
		camera.look_at(target)


func _unhandled_key_input(event: InputEvent) -> void:
	if not event is InputEventKey or not event.pressed:
		return
	match event.keycode:
		KEY_1: species = 0
		KEY_2: species = 1
		KEY_Q: angle -= 15.0
		KEY_E: angle += 15.0
		KEY_V: view = (view + 1) % VIEWS.size()
		KEY_R:
			view = 0
			angle = 0
		_: return
	_refresh()
