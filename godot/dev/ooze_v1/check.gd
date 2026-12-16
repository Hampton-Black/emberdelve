extends SceneTree
## Godot --headless --path godot --script res://dev/ooze_v1/check.gd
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
	study = load("res://dev/ooze_v1/preview.tscn").instantiate()
	root.add_child(study)
	var model := study.get_node("Ooze")
	var skeleton := model.find_child("Skeleton3D", true, false) as Skeleton3D
	var player: AnimationPlayer = study.player
	_expect(skeleton.get_bone_count() == 17, "Unexpected skeleton")
	var tip := skeleton.find_bone("Tip")
	var durations := [2.4, 1.0, 0.8, 1.2]
	var crown := skeleton.find_bone("Crown")
	for i in study.CLIPS.size():
		_key(KEY_1 + i)
		var key: String = study.CLIPS[i]
		_expect(player.current_animation == key, "Could not play " + key)
		var anim := player.get_animation(key)
		_expect(is_equal_approx(anim.length, durations[i]), "Clip length " + key)
		for j in anim.get_track_count():
			var path := anim.track_get_path(j)
			var target := model.get_node_or_null(NodePath(String(path.get_concatenated_names())))
			_expect(target == skeleton and skeleton.find_bone(path.get_subname(0)) >= 0, str(path))
		var loop := key in ["idle", "walk"]
		_expect((anim.loop_mode == Animation.LOOP_LINEAR) == loop, "Loop mode " + key)
		player.seek(0.0, true)
		var start: Array[Transform3D] = []
		for j in skeleton.get_bone_count():
			start.append(skeleton.get_bone_global_pose(j))
		if loop:
			player.seek(anim.length * 0.2, true)
			var jaw := skeleton.find_bone("Jaw")
			var drift := skeleton.get_bone_global_pose(jaw).origin.distance_to(start[jaw].origin)
			_expect(drift > 0.02, "Jaw drift " + key)
			var height := skeleton.get_bone_global_pose(crown).origin.y
			_expect(absf(height - start[crown].origin.y) > 0.02, "Pulse " + key)
			if key == "walk":
				var lip := skeleton.find_bone("Lip")
				player.seek(anim.length * 0.5, true)
				_expect(skeleton.get_bone_global_pose(lip).origin.z - start[lip].origin.z > 0.12, "Creep reach")
		elif key == "attack-melee-right":
			player.seek(load("res://world/tokens/token.gd").IMPACT_SECONDS, true)
			_expect(skeleton.get_bone_global_pose(tip).origin.z - start[tip].origin.z > 0.68, "Strike reach")
		else:
			player.seek(anim.length, true)
			_expect(start[crown].origin.y - skeleton.get_bone_global_pose(crown).origin.y > 0.55, "Drop")
		if loop or key == "attack-melee-right":
			player.seek(anim.length, true)
			for j in skeleton.get_bone_count():
				_expect(start[j].is_equal_approx(skeleton.get_bone_global_pose(j)), "Seam " + key + " " + skeleton.get_bone_name(j))
		player.advance(anim.length + 0.05)
		_expect(player.is_playing() == loop, "Playback " + key)
		print(key, " tracks ", anim.get_track_count(), " duration ", anim.length)
	_key(KEY_M)
	_expect(study.frozen and not model.visible and study.get_node("Original").visible, "Compare")
	_key(KEY_M)
	_expect(not study.frozen and model.visible and not study.get_node("Original").visible, "Resume study")
	_key(KEY_A)
	_key(KEY_SPACE)
	_expect(player.speed_scale == 0.0, "Pause")
	_key(KEY_M)
	_key(KEY_M)
	_expect(study.frozen, "Compare preserves pause")
	_key(KEY_SPACE)
	_expect(player.speed_scale == 1.0, "Resume")
	var before: Transform3D = model.transform
	_key(KEY_Q)
	_expect(not model.transform.is_equal_approx(before), "Quarter turn")
	_key(KEY_E)
	_expect(model.transform.is_equal_approx(before), "Reverse turn")
	_key(KEY_V)
	_expect(study.close and not study.get_node("Knight").visible, "Close up")
	_key(KEY_V)
	_expect(study.get_node("Knight").visible, "Board view")
	for i in study.CLIPS.size():
		study._process(5.0)
	_expect(study.cycle and study.clip == 0, "Cycle wrap")
	study.queue_free()
	await process_frame
	await process_frame
	print("Ooze preview failures ", failures)
	quit(1 if failures else 0)
