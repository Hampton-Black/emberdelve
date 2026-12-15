extends SceneTree
## Run with Godot --headless --path godot --script res://dev/rat_v2/check.gd

var study: Node
var failures := 0


func _initialize() -> void:
	call_deferred("_check")


func _expect(ok: bool, message: String) -> void:
	if not ok:
		push_error(message)
		failures += 1


func _key(code: Key) -> void:
	var event := InputEventKey.new()
	event.keycode = code
	event.pressed = true
	study._unhandled_key_input(event)


func _check() -> void:
	study = load("res://dev/rat_v2/preview.tscn").instantiate()
	root.add_child(study)
	var player: AnimationPlayer = study.players[1]
	var model := study.get_node("Revised")
	var skeleton := model.find_child("Skeleton3D", true, false) as Skeleton3D
	_expect(skeleton.get_bone_count() == 27, "Unexpected skeleton")
	for i in 4:
		_key(KEY_1 + i)
		var key: String = study.CLIPS[i]
		_expect(player.current_animation == key, "Could not play " + key)
		_expect(study.players[0].current_animation == key, "Mismatch with Smart Mesh")
		_expect(absf(player.current_animation_length - study.players[0].current_animation_length) < 0.02, "Timing " + key)
		var anim := player.get_animation(key)
		for j in anim.get_track_count():
			var path := anim.track_get_path(j)
			var target := model.get_node_or_null(NodePath(String(path.get_concatenated_names())))
			_expect(target == skeleton and skeleton.find_bone(path.get_subname(0)) >= 0, str(path))
		player.seek(0.0, true)
		var start: Array[Transform3D] = []
		for j in skeleton.get_bone_count():
			start.append(skeleton.get_bone_global_pose(j))
		player.seek(anim.length * 0.4, true)
		var changed := 0
		var moving: Array[StringName] = []
		for j in skeleton.get_bone_count():
			if not start[j].is_equal_approx(skeleton.get_bone_global_pose(j)):
				changed += 1
				moving.append(skeleton.get_bone_name(j))
		if key == "walk":
			for paw in [&"Fore.L2", &"Fore.R2", &"Hind.L3", &"Hind.R3"]:
				_expect(paw in moving, "Static or missing paw " + str(paw))
		_expect(changed > 0, "Static clip " + key)
		_expect((anim.loop_mode == Animation.LOOP_LINEAR) == (i < 2), "Loop mode " + key)
		if i < 2:
			player.seek(anim.length, true)
			for j in skeleton.get_bone_count():
				_expect(start[j].is_equal_approx(skeleton.get_bone_global_pose(j)), "Loop seam " + key + " " + skeleton.get_bone_name(j))
		print(key, " tracks ", anim.get_track_count(), " moving bones ", changed)
	_key(KEY_SPACE)
	_expect(player.speed_scale == 0.0, "Pause")
	_key(KEY_SPACE)
	_expect(player.speed_scale == 1.0, "Resume")
	var before: Transform3D = model.transform
	_key(KEY_Q)
	_expect(not model.transform.is_equal_approx(before), "Quarter turn")
	_key(KEY_E)
	_expect(model.transform.is_equal_approx(before), "Reverse turn")
	_key(KEY_V)
	_expect(study.profile and not study.get_node("Knight").visible, "Profile")
	_key(KEY_V)
	_expect(model.transform.is_equal_approx(before), "Board view")
	_key(KEY_A)
	for i in 4:
		study._process(4.0)
	_expect(study.cycle and study.clip == 0, "Cycle wrap")
	print("Rat preview failures ", failures)
	quit(1 if failures else 0)
