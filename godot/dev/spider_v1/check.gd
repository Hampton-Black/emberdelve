extends SceneTree
## Godot --headless --path godot --script res://dev/spider_v1/check.gd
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


func _check_model(side: int) -> void:
	var model: Node3D = study.models[side]
	var rig := model.find_child("Skeleton3D", true, false) as Skeleton3D
	var player: AnimationPlayer = study.players[side]
	var durations := [2.6 if side == 0 else 2.0, (42 if side == 0 else 26) / 60.0, 0.8, 1.0, 1.2]
	var jaw := rig.find_bone("Fang.L")
	var body := rig.find_bone("Thorax")
	var socket := rig.find_bone("Spinneret")
	_expect(rig.get_bone_count() == 30 and mini(jaw, mini(body, socket)) >= 0, "Rig layout")
	for i in study.CLIPS.size():
		_key(KEY_1 + i)
		var key: String = study.CLIPS[i]
		_expect(player.current_animation == key, "Playback " + key)
		var anim := player.get_animation(key)
		_expect(is_equal_approx(anim.length, durations[i]), "Duration " + key)
		for j in anim.get_track_count():
			var path := anim.track_get_path(j)
			var node := model.get_node_or_null(NodePath(String(path.get_concatenated_names())))
			_expect(node == rig and rig.find_bone(path.get_subname(0)) >= 0, str(path))
		var loop := key in ["idle", "walk"]
		_expect((anim.loop_mode == Animation.LOOP_LINEAR) == loop, "Loop " + key)
		player.seek(0.0, true)
		var start: Array[Transform3D] = []
		for j in rig.get_bone_count():
			start.append(rig.get_bone_global_pose(j))
		match key:
			"walk":
				player.seek(anim.length / 2, true)
				for leg in range(1, 5):
					for suffix in [".L", ".R"]:
						var tip := rig.find_bone("Tarsus" + str(leg) + suffix)
						_expect(rig.get_bone_global_pose(tip).origin.distance_to(start[tip].origin) > 0.02, "Step " + str(tip))
			"attack-melee-right":
				player.seek(load("res://world/tokens/token.gd").IMPACT_SECONDS, true)
				_expect(rig.get_bone_global_pose(jaw).origin.z - start[jaw].origin.z > 0.17, "Bite reach")
			"web":
				player.seek(study.SILK.RELEASE, true)
				_expect(rig.get_bone_global_pose(socket).origin.y - start[socket].origin.y > 0.13, "Web lift")
				player.seek(0.61, true)
				study._process(0.0)
				_expect(study.webs[side].mesh.get_surface_count() == 1, "Silk launched")
				player.seek(0.99, true)
				study._process(0.0)
				_expect(study.webs[side].mesh.get_surface_count() == 0, "Silk cleared")
		player.seek(anim.length, true)
		if key == "die":
			_expect(start[body].basis.z.dot(rig.get_bone_global_pose(body).basis.z) < -0.9, "Rest on back")
		else:
			for j in rig.get_bone_count():
				_expect(start[j].is_equal_approx(rig.get_bone_global_pose(j)), key + " seam " + rig.get_bone_name(j))
		player.advance(0.05)
		_expect(player.is_playing() == loop, "End state " + key)
		print(model.name, " ", key, " tracks ", anim.get_track_count(), " duration ", anim.length)


func _check() -> void:
	study = load("res://dev/spider_v1/preview.tscn").instantiate()
	root.add_child(study)
	for i in 2:
		_check_model(i)
	_key(KEY_A)
	_key(KEY_SPACE)
	study._process(8.0)
	_expect(study.players[0].speed_scale == 0 and study.elapsed == 0, "Pause")
	_key(KEY_SPACE)
	_expect(study.players[1].speed_scale == 1, "Resume")
	var before: Transform3D = study.models[0].transform
	_key(KEY_Q)
	_expect(not before.is_equal_approx(study.models[0].transform), "Rotate")
	_key(KEY_E)
	_expect(before.is_equal_approx(study.models[0].transform), "Reverse")
	_key(KEY_V)
	_expect(study.get_node("Knight").visible, "Scale reference")
	for i in study.CLIPS.size():
		study._process(6.0)
	_expect(study.cycle and study.clip == 0, "Cycle wrap")
	study.queue_free()
	await process_frame
	await process_frame
	print("Spider preview failures ", failures)
	quit(1 if failures else 0)
