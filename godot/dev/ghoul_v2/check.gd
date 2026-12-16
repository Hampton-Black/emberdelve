extends SceneTree
## Run with Godot --headless --path godot --script res://dev/ghoul_v2/check.gd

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


# Check every finger past the wrist, including the low tips of the curled claws.
func _check_hands(model: Node, skeleton: Skeleton3D) -> void:
	var meshes := model.find_children("*", "MeshInstance3D", true, false)
	_expect(meshes.size() == 1, "Expected one skinned mesh")
	if meshes.size() != 1:
		return
	var body := meshes[0] as MeshInstance3D
	var arrays := body.mesh.surface_get_arrays(0)
	var positions: PackedVector3Array = arrays[Mesh.ARRAY_VERTEX]
	var binds: PackedInt32Array = arrays[Mesh.ARRAY_BONES]
	var weights: PackedFloat32Array = arrays[Mesh.ARRAY_WEIGHTS]
	var samples := [0, 0]
	var leaks := 0
	for i in positions.size():
		var pos := positions[i]
		if absf(pos.x) < 0.745:
			continue
		samples[int(pos.x > 0)] += 1
		for k in range(i * 4, i * 4 + 4):
			if weights[k] <= 0.0001:
				continue
			var joint := body.skin.get_bind_name(binds[k])
			if joint.is_empty():
				joint = skeleton.get_bone_name(body.skin.get_bind_bone(binds[k]))
			var side := "l" if pos.x > 0 else "r"
			if String(joint) not in ["wrist." + side, "hand." + side]:
				leaks += 1
	_expect(samples[0] > 0 and samples[1] > 0, "Missing hand samples")
	_expect(leaks == 0, "Unexpected hand influences %d" % leaks)
	print("Hand samples ", samples, " invalid influences ", leaks)


func _check() -> void:
	study = load("res://dev/ghoul_v2/preview.tscn").instantiate()
	root.add_child(study)
	var player: AnimationPlayer = study.players[1]
	var model := study.get_node("Revised")
	var skeleton := model.find_child("Skeleton3D", true, false) as Skeleton3D
	_expect(skeleton.get_bone_count() == 23, "Unexpected skeleton")
	_check_hands(model, skeleton)
	var first_swipe := ""
	for i in [0, 1, 2, 2, 3]:
		_key(KEY_1 + i)
		var key: String = study.CLIPS[i]
		if i == 2:
			key = player.current_animation
			_expect(key in ["attack-melee-right", "attack-melee-left"], "Expected a swipe")
			_expect(key != first_swipe, "Both hands should play in each pair")
			_expect(study.players[0].current_animation == key, "Mismatched monster poses")
			_expect(study.players[2].current_animation == "attack-melee-right", "Knight chop")
			first_swipe = key
		_expect(player.current_animation == key, "Could not play " + key)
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
		for j in skeleton.get_bone_count():
			if not start[j].is_equal_approx(skeleton.get_bone_global_pose(j)):
				changed += 1
		_expect(changed > 0, "Static clip " + key)
		_expect((anim.loop_mode == Animation.LOOP_LINEAR) == (i < 2), "Loop mode " + key)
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
	_key(KEY_A)
	for i in 4:
		study._process(4.0)
	_expect(study.cycle and study.clip == 0, "Cycle wrap")
	print("Ghoul preview failures ", failures)
	quit(1 if failures else 0)
