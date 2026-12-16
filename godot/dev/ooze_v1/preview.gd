extends Node3D
## Only the shell samples the screen. The rigid pieces render first.
const CLIPS := ["idle", "walk", "attack-melee-right", "die"]
const NAMES := ["Idle", "Creep", "Strike", "Death"]
const DURATIONS := [4.8, 3.0, 0.8, 2.0]
@onready var player := $Ooze.find_child("AnimationPlayer", true, false) as AnimationPlayer
var knight := AnimationPlayer.new()
var status: Label
var close := false
var clip := 0
var elapsed := 0.0
var cycle := true
var frozen := false
var paused_before_compare := false


func _ready() -> void:
	get_viewport().msaa_3d = Viewport.MSAA_4X
	get_node("/root/Net").set_process(false)
	assert(absf(MeshProp.aabb_of($Floor).end.y) < 0.0001, "The ooze rests at y = 0")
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
	var box := MeshProp.aabb_of($Knight)
	$Knight.scale = Vector3.ONE * (0.8 / box.size.y)
	$Knight.position.y = -box.position.y * $Knight.scale.y
	$Knight.add_child(knight)
	knight.add_animation_library("", Token._clip_library())
	knight.play("idle")
	var mesh := $Ooze.find_children("*", "MeshInstance3D", true, false)[0] as MeshInstance3D
	var gel := ShaderMaterial.new()
	gel.shader = preload("res://dev/ooze_v1/gel.gdshader")
	var shell := (mesh.mesh as ArrayMesh).surface_find_by_name("Gel")
	assert(shell >= 0, "Missing gel surface")
	mesh.set_surface_override_material(shell, gel)
	# The screen-reading pass skips shadows. Cast the shell silhouette with its own skin.
	var shadow := MeshInstance3D.new()
	shadow.mesh = mesh.mesh
	shadow.skin = mesh.skin
	shadow.skeleton = mesh.skeleton
	shadow.material_override = StandardMaterial3D.new()
	shadow.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_SHADOWS_ONLY
	mesh.get_parent().add_child(shadow)
	mesh.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	for key in CLIPS:
		player.get_animation(key).loop_mode = (
				Animation.LOOP_LINEAR if key in Token.OWN_LOOPING else Animation.LOOP_NONE)
	_label("EMBERDELVE     /     GRAY OOZE", 0.5, 0.06, 22, Color("ffce87"))
	status = _label("", 0.5, 0.122, 39)
	_label("1  Idle      2  Creep      3  Strike      4  Death         A  Cycle       Space  Pause       Q / E  Turn       V  View       M  Compare", 0.5, 0.93, 22)
	_set_view(false)
	_play(0)


func _set_view(detail: bool) -> void:
	close = detail
	$Knight.visible = not close
	var target := Vector3.UP * (0.33 if close else 0.32)
	if close:
		target += $Ooze.position
	$Camera3D.size = 1.34 if close else 1.69
	$Camera3D.position = target + Vector3(6, 2.5 if close else 6.0, 6)
	$Camera3D.look_at(target)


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
	$Ooze.show()
	$Original.hide()
	elapsed = 0
	_pause(false)
	player.stop()
	player.play(CLIPS[index])
	player.advance(0)


func _pause(value: bool) -> void:
	frozen = value
	player.speed_scale = 0 if frozen else 1
	knight.speed_scale = player.speed_scale
	status.text = NAMES[clip] + ("  ·  paused" if frozen else "")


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
		KEY_M:
			if not $Original.visible:
				paused_before_compare = frozen
			$Original.visible = not $Original.visible
			$Ooze.visible = not $Original.visible
			_pause($Original.visible or paused_before_compare)
			if $Original.visible:
				status.text = "Tripo  ·  original"
		KEY_V:
			_set_view(not close)
		KEY_A:
			cycle = true
			_play(0)
		KEY_SPACE:
			if $Original.visible:
				return
			_pause(not frozen)
		KEY_Q, KEY_E:
			$Ooze.rotate_y(PI / 2 if event.keycode == KEY_Q else -PI / 2)
			$Original.rotation = $Ooze.rotation
