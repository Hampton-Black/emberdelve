extends Node3D
## Compare the two embedded rat rigs. V switches between board and profile views.
const CLIPS := ["idle", "walk", "attack-melee-right", "die", "run"]
const NAMES := ["Idle", "Walk", "Bite", "Death", "Walk and run"]
const DURATIONS := [3.0, 3.0, 1.4, 2.4, 3.0]
const ORIGINAL_LABEL := "Smart Mesh   ·   6,114 tris"
const REVISED_LABEL := "HD 3.1   ·   6,114 tris"
var players: Array[AnimationPlayer]
var status: Label
var profile := false
var captions: Array[Label]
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
		# Measure the full length before the turn foreshortens it.
		var facing: Vector3 = model.rotation
		model.rotation = Vector3.ZERO
		var box := MeshProp.aabb_of(model)
		model.rotation = facing
		var factor := 0.8 / box.size.y if model == $Knight else 0.94 / box.size.z
		model.scale = Vector3.ONE * factor
		model.position.y = -box.position.y * model.scale.y
		if model != $Knight:
			players.append(model.find_child("AnimationPlayer", true, false))
	var knight := AnimationPlayer.new()
	$Knight.add_child(knight)
	knight.add_animation_library("", Token._clip_library())
	knight.play("idle")
	_label("EMBERDELVE    /    GIANT RAT", 0.5, 0.065, 22, Color("ffce87"))
	status = _label("", 0.5, 0.125, 38)
	captions.append(_label(ORIGINAL_LABEL, 0.19, 0.83, 23))
	captions.append(_label("Knight   ·   0.8 units", 0.5, 0.83, 23))
	captions.append(_label(REVISED_LABEL, 0.81, 0.83, 23, Color("ffce87")))
	_label("1  Idle      2  Walk      3  Bite      4  Death      5  Run         A  Cycle       Space  Pause       Q / E  Turn       V  View", 0.5, 0.93, 21)
	_play(0)


func _toggle_view() -> void:
	profile = not profile
	$Knight.visible = not profile
	captions[1].visible = not profile
	var target := Vector3.UP * (0.20 if profile else 0.35)
	$Camera3D.size = 1.28 if profile else 1.84
	$Camera3D.position = target + Vector3(6, 1.35 if profile else 6.0, 6)
	$Camera3D.look_at(target)
	for i in 2:
		var rat: Node3D = [$Original, $Revised][i]
		var side := 2 * i - 1
		var x := side * (0.396 if profile else 0.717)
		rat.position = Vector3(x, rat.position.y, -x)
		rat.rotation_degrees.y += -25.0 if profile else 25.0
		var label := captions[2 * i]
		label.anchor_left = 0.5 + side * (0.24 if profile else 0.31)
		label.anchor_right = label.anchor_left
	_place_walker()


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


func _place_walker() -> void:
	$Walker.transform = $Revised.transform
	$Walker.position.x = $Original.position.x
	$Walker.position.z = $Original.position.z


func _play(index: int) -> void:
	clip = index
	elapsed = 0
	frozen = false
	status.text = NAMES[index]
	# Only the HD rat has a run. Show its walk alongside it for this clip.
	var running: bool = CLIPS[index] == "run"
	players[0].stop()
	$Original.visible = not running
	$Walker.visible = running
	_place_walker()
	players[0] = ($Walker if running else $Original).find_child("AnimationPlayer", true, false)
	captions[0].text = "HD 3.1   ·   Walk" if running else ORIGINAL_LABEL
	captions[2].text = "HD 3.1   ·   Run" if running else REVISED_LABEL
	for player in players:
		var key: String = "walk" if running and player == players[0] else CLIPS[index]
		var looping := key in ["idle", "walk", "run"]
		player.get_animation(key).loop_mode = Animation.LOOP_LINEAR if looping else Animation.LOOP_NONE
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
		KEY_1, KEY_2, KEY_3, KEY_4, KEY_5:
			cycle = false
			_play(event.keycode - KEY_1)
		KEY_V:
			_toggle_view()
		KEY_A:
			cycle = true
			_play(0)
		KEY_SPACE:
			frozen = not frozen
			for p in players:
				p.speed_scale = 0 if frozen else 1
			status.text = NAMES[clip] + ("  ·  paused" if frozen else "")
		KEY_Q, KEY_E:
			for model in [$Original, $Knight, $Revised, $Walker]:
				model.rotate_y(PI / 2 if event.keycode == KEY_Q else -PI / 2)
