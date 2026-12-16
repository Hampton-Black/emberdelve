extends Node3D
## Both ghouls swipe on 3. The Knight keeps the shared weapon attack for comparison.
const HEIGHT := 0.8
const CLIPS := ["idle", "walk", "attack-melee-right", "die"]
const NAMES := ["Idle", "Walk", "Claw swipe", "Death"]
const DURATIONS := [3.0, 3.0, 1.4, 2.4]
var players: Array[AnimationPlayer]
var status: Label
var swipes := Token.SwipeOrder.new()
var clip := 0
var elapsed := 0.0
var cycle := true
var frozen := false


func _ready() -> void:
	# Stop network polling and use multisampling for the close comparison.
	get_viewport().msaa_3d = Viewport.MSAA_4X
	get_node("/root/Net").set_process(false)
	var slate := StandardMaterial3D.new()
	slate.albedo_color = Color("35313e")
	slate.roughness = 0.94
	for mesh in $Floor.find_children("*", "MeshInstance3D", true, false):
		mesh.material_override = slate
	for x in range(-2, 3):
		for z in range(-2, 3):
			if x != 0 or z != 0:
				var tile := $Floor.duplicate() as Node3D
				tile.position += Vector3(x * 2.6, 0, z * 2.6)
				add_child(tile)
	for model in [$Original, $Revised, $Knight]:
		var player := AnimationPlayer.new()
		model.add_child(player)
		player.root_node = NodePath("..")
		var kind := "fighter" if model == $Knight else "ghoul"
		player.add_animation_library("", Token._clip_library(false, kind))
		players.append(player)
		var box := MeshProp.aabb_of(model)
		model.scale = Vector3.ONE * HEIGHT / box.size.y
		model.position.y = -box.position.y * model.scale.y
	_label("EMBERDELVE    /    GHOUL", 0.5, 0.065, 22, Color("ffce87"))
	status = _label("", 0.5, 0.125, 38)
	_label("Smart Mesh   ·   7,868 tris", 0.19, 0.803, 23)
	_label("Knight   ·   0.8 units", 0.5, 0.803, 23)
	_label("HD 3.1   ·   6,000 tris", 0.81, 0.803, 23, Color("ffce87"))
	_label("1  Idle      2  Walk      3  Swipe      4  Death          A  Cycle       Space  Pause       Q / E  Turn", 0.5, 0.93, 21)
	_play(0)


func _label(caption: String, x: float, y: float, size_px: int, color := Color("ffeedb")) -> Label:
	var label := Label.new()
	label.text = caption
	label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	label.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	label.add_theme_font_size_override("font_size", size_px)
	label.add_theme_color_override("font_color", color)
	label.add_theme_color_override("font_shadow_color", Color.BLACK)
	label.add_theme_constant_override("shadow_offset_y", 2)
	label.add_theme_constant_override("outline_size", 6)
	label.add_theme_color_override("font_outline_color", Color(0.04, 0.03, 0.06, 0.65))
	$HUD.add_child(label)
	label.anchor_left = x
	label.anchor_right = x
	label.anchor_top = y
	label.anchor_bottom = y
	label.offset_left = -800
	label.offset_right = 800
	label.offset_top = -30
	label.offset_bottom = 30
	return label


func _play(index: int) -> void:
	clip = index
	elapsed = 0
	frozen = false
	status.text = NAMES[index]
	var attack := swipes.next() if index == 2 else ""
	for player in players:
		var key: String = attack if index == 2 and player.has_animation(attack) else CLIPS[index]
		player.speed_scale = 1
		player.stop()
		player.play(key)
		player.advance(0)


func _process(delta: float) -> void:
	if frozen or not cycle:
		return
	elapsed += delta
	if elapsed >= DURATIONS[clip]:
		_play((clip + 1) % CLIPS.size())


func _unhandled_key_input(event: InputEvent) -> void:
	if not event is InputEventKey or not event.pressed or event.echo:
		return
	match event.keycode:
		KEY_1, KEY_2, KEY_3, KEY_4:
			cycle = false
			_play(event.keycode - KEY_1)
		KEY_A:
			cycle = true
			_play(0)
		KEY_SPACE:
			frozen = not frozen
			for p in players:
				p.speed_scale = 0 if frozen else 1
			status.text = NAMES[clip] + ("  ·  paused" if frozen else "")
		KEY_Q, KEY_E:
			for model in [$Original, $Knight, $Revised]:
				model.rotate_y(PI / 2 if event.keycode == KEY_Q else -PI / 2)
