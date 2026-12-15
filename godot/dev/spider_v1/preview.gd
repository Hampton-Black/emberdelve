extends Node3D
## Side-by-side playback with independent walk periods. Art review only.
const SILK := preload("res://dev/spider_v1/silk.gd")
const CLIPS := ["idle", "walk", "attack-melee-right", "web", "die"]
const NAMES := ["Idle", "Walk", "Bite", "Web", "Death"]
const DURATIONS := [5.2, 3.5, 1.25, 1.5, 2.3]
@onready var models: Array[Node3D] = [$Widow, $Hunter]
@onready var camera: Camera3D = $Stage/Camera3D
var players: Array[AnimationPlayer] = []
var webs: Array[SILK] = []
var knight := AnimationPlayer.new()
var status: Label
var clip := 0
var elapsed := 0.0
var cycle := true
var frozen := false
var close := true
var turn := 0.0


func _ready() -> void:
	get_viewport().msaa_3d = Viewport.MSAA_4X
	get_viewport().mesh_lod_threshold = 0.0
	get_node("/root/Net").set_process(false)
	var slate := StandardMaterial3D.new()
	slate.albedo_color = Color("35313e")
	slate.roughness = 0.94
	for mesh in $Stage/Floor.find_children("*", "MeshInstance3D", true, false):
		mesh.material_override = slate
	for x in range(-1, 2):
		for z in range(-1, 2):
			if x != 0 or z != 0:
				var tile := $Stage/Floor.duplicate() as Node3D
				tile.position += Vector3(x * 5, 0, z * 5)
				$Stage.add_child(tile)
	var box := MeshProp.aabb_of($Knight)
	$Knight.scale = Vector3.ONE * (0.8 / box.size.y)
	$Knight.position.y = -box.position.y * $Knight.scale.y
	$Knight.add_child(knight)
	knight.add_animation_library("", Token._clip_library())
	knight.play("idle")
	for model in models:
		var player := model.find_child("AnimationPlayer", true, false) as AnimationPlayer
		players.append(player)
		for key in CLIPS:
			player.get_animation(key).loop_mode = (
					Animation.LOOP_LINEAR if key in Token.OWN_LOOPING else Animation.LOOP_NONE)
		var silk := SILK.new()
		model.add_child(silk)
		webs.append(silk)
	_label("RED-KNEED WIDOW", 0.25, 0.075, 26, Color("ff9387"))
	_label("CAVE HUNTER", 0.75, 0.075, 26, Color("ffca80"))
	status = _label("", 0.5, 0.075, 38)
	_label("1  Idle       2  Walk       3  Bite       4  Web       5  Death          A  Cycle       Space  Pause       Q / E  Turn       V  View", 0.5, 0.944, 23)
	_play(0)


func _frame() -> void:
	$Knight.visible = not close
	for i in 2:
		var offset := (1 if i else -1) * (0.532 if close else 0.78)
		models[i].position = Vector3(offset, 0.001, -offset)
		models[i].rotation_degrees.y = (55 if i == 0 else 35) + turn
		if clip == 3:
			models[i].rotation_degrees.y = 10 + turn
	var target := Vector3.UP * (0.32 if clip != 4 else 0.38)
	if clip == 3:
		target += models[0].basis.z.normalized() * 0.285
	camera.size = (1.92 if close else 2.34) + (0.63 if clip == 3 else 0.0)
	camera.position = target + Vector3(6, 4.5 if close else 6.0, 6)
	camera.look_at(target)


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
	elapsed = 0.0
	_frame()
	_pause(false)
	for i in 2:
		players[i].stop()
		players[i].play(CLIPS[clip])
		players[i].advance(0.0)
		webs[i].sample(0.0)


func _pause(value: bool) -> void:
	frozen = value
	knight.speed_scale = 0.0 if frozen else 1.0
	for player in players:
		player.speed_scale = knight.speed_scale
	status.text = NAMES[clip] + ("  ·  paused" if frozen else "")


func _process(delta: float) -> void:
	if frozen:
		return
	if clip == 3:
		for i in 2:
			webs[i].sample(players[i].current_animation_position if players[i].is_playing() else 0.0)
	if cycle:
		elapsed += delta
		if elapsed >= DURATIONS[clip]:
			_play((clip + 1) % CLIPS.size())


func _unhandled_key_input(event: InputEvent) -> void:
	if not event is InputEventKey or not event.pressed or event.echo:
		return
	match event.keycode:
		KEY_1, KEY_2, KEY_3, KEY_4, KEY_5:
			cycle = false
			_play(event.keycode - KEY_1)
		KEY_V:
			close = not close
			_frame()
		KEY_A:
			cycle = true
			_play(0)
		KEY_SPACE:
			_pause(not frozen)
		KEY_Q, KEY_E:
			turn += 90 if event.keycode == KEY_Q else -90
			_frame()
