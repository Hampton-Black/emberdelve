extends Node3D

var players: Array[AnimationPlayer]
var state: Label
var elapsed := 0.0
var speed := 1.0
var paused := false
var orders: Array[Token.SwipeOrder]
var names: Array[Label]
const PERIOD := 1.35


func _ready() -> void:
	get_node("/root/Net").set_process(false)
	get_viewport().msaa_3d = Viewport.MSAA_4X
	var slate := StandardMaterial3D.new()
	slate.albedo_color = Color("383442")
	slate.roughness = 0.95
	for mesh in $Floor.find_children("*", "MeshInstance3D", true, false):
		mesh.material_override = slate
	for x in range(-1, 2):
		for z in range(-1, 2):
			if x != 0 or z != 0:
				var tile := $Floor.duplicate() as Node3D
				tile.position += Vector3(x * 2.6, 0, z * 2.6)
				add_child(tile)
	for model in [$Ghoul, $Zombie]:
		var kind := String(model.name).to_lower()
		var box := MeshProp.aabb_of(model)
		model.scale = Vector3.ONE * (0.8 if model == $Ghoul else 0.68) / box.size.y
		model.position.y = -box.position.y * model.scale.y
		var player := AnimationPlayer.new()
		model.add_child(player)
		player.add_animation_library("", Token._clip_library(false, kind))
		orders.append(Token.SwipeOrder.new())
		player.speed_scale = 0.0
		players.append(player)
	_title("E M B E R D E L V E     /     C L A W   S W I P E", 0.5, 0.065, 22, Color("ffce87"))
	state = _title("", 0.5, 0.129, 32)
	names.append(_title("", 0.275, 0.862, 29))
	names.append(_title("", 0.725, 0.862, 29))
	_title("1   Real time      2   Slow motion      3   Impact      L / R   Choose hand      Space   Pause      Q / E   Turn", 0.5, 0.939, 22)
	_start_swipes()
	_pose()


func _start_swipes(forced := "") -> void:
	for i in players.size():
		var attack := forced if not forced.is_empty() else orders[i].next()
		players[i].play(attack)
		var side := "Left" if attack == Token.LEFT_ATTACK else "Right"
		names[i].text = "%s   ·   %s" % [players[i].get_parent().name, side]


func _title(caption: String, x: float, y: float, size_px: int, color := Color("ffeedb")) -> Label:
	var label := Label.new()
	label.text = caption
	label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	label.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	label.add_theme_font_size_override("font_size", size_px)
	label.add_theme_color_override("font_color", color)
	label.add_theme_constant_override("outline_size", 6)
	label.add_theme_color_override("font_outline_color", Color(0.04, 0.03, 0.06, 0.65))
	$HUD.add_child(label)
	label.anchor_left = x
	label.anchor_right = x
	label.anchor_top = y
	label.anchor_bottom = y
	label.offset_left = -700
	label.offset_right = 700
	label.offset_top = -30
	label.offset_bottom = 30
	return label


func _pose() -> void:
	for player in players:
		player.seek(minf(elapsed, player.current_animation_length), true)
	if paused:
		state.text = "Paused   ·   %.2f s" % minf(elapsed, players[0].current_animation_length)
	else:
		state.text = "Real time" if speed == 1.0 else "Slow motion   ·   ¼×"


func _process(delta: float) -> void:
	if not paused:
		elapsed += delta * speed
		if elapsed >= PERIOD:
			elapsed = fmod(elapsed, PERIOD)
			_start_swipes()
		_pose()


func _unhandled_key_input(event: InputEvent) -> void:
	if not event is InputEventKey or not event.pressed or event.echo:
		return
	match event.keycode:
		KEY_1, KEY_2:
			speed = 1.0 if event.keycode == KEY_1 else 0.25
			elapsed = 0.0
			paused = false
		KEY_L, KEY_R:
			_start_swipes(Token.LEFT_ATTACK if event.keycode == KEY_L else Token.RIGHT_ATTACK)
			elapsed = 0.0
			paused = false
		KEY_3:
			paused = true
			elapsed = Token.IMPACT_SECONDS
		KEY_SPACE:
			paused = not paused
		KEY_Q, KEY_E:
			for model in [$Ghoul, $Zombie]:
				model.rotate_y(PI / 2 if event.keycode == KEY_Q else -PI / 2)
	_pose()
