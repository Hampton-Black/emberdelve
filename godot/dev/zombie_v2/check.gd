extends SceneTree
## Run with Godot --headless --path godot --script res://dev/zombie_v2/check.gd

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


# Inspect the exported skin, including every UV split. Only sample well
# past each joint transition for the rigid hand, boot and head checks.
func _check_skin(model: Node, skeleton: Skeleton3D) -> void:
	var meshes := model.find_children("*", "MeshInstance3D", true, false)
	_expect(meshes.size() == 1, "Expected one skinned mesh")
	if meshes.size() != 1:
		return
	var body := meshes[0] as MeshInstance3D
	var counts := [0, 0, 0, 0, 0]
	var invalid := 0
	var triangles := 0
	for surface in body.mesh.get_surface_count():
		var arrays := body.mesh.surface_get_arrays(surface)
		var positions: PackedVector3Array = arrays[Mesh.ARRAY_VERTEX]
		var binds: PackedInt32Array = arrays[Mesh.ARRAY_BONES]
		var weights: PackedFloat32Array = arrays[Mesh.ARRAY_WEIGHTS]
		triangles += int(arrays[Mesh.ARRAY_INDEX].size() / 3.0)
		for i in positions.size():
			var p := positions[i]
			var side := int(p.x > 0)
			var limb := absf(p.x) > 0.34 and p.y > 0.85 and p.y < 1.3
			var leg := p.y < 0.34
			var head := p.y > 1.34
			if limb and absf(p.x) > 0.79:
				counts[side] += 1
			if leg and p.y < 0.10:
				counts[side + 2] += 1
			if head:
				counts[4] += 1
			var total := 0.0
			for k in range(i * 4, i * 4 + 4):
				total += weights[k]
				if weights[k] <= 0.0001:
					continue
				var joint := body.skin.get_bind_name(binds[k])
				if joint.is_empty():
					joint = skeleton.get_bone_name(body.skin.get_bind_bone(binds[k]))
				var bone := String(joint).get_slice(".", 0)
				if head and bone != "head":
					invalid += 1
				if (limb or leg) and not String(joint).ends_with(".l" if side else ".r"):
					invalid += 1
				if limb and absf(p.x) > 0.79 and bone not in ["wrist", "hand"]:
					invalid += 1
				if leg and p.y < 0.10 and bone not in ["foot", "toes"]:
					invalid += 1
			if absf(total - 1.0) > 0.001:
				invalid += 1
	_expect(triangles == 6000, "Unexpected v2 triangle count")
	_expect(counts.min() > 0, "Missing skin samples")
	_expect(invalid == 0, "Invalid weights %d" % invalid)
	print("Hands, boots, head ", counts, " invalid ", invalid, " triangles ", triangles)


func _check() -> void:
	study = load("res://dev/zombie_v2/preview.tscn").instantiate()
	root.add_child(study)
	var player: AnimationPlayer = study.players[1]
	var model := study.get_node("Revised")
	var skeleton := model.find_child("Skeleton3D", true, false) as Skeleton3D
	_expect(skeleton.get_bone_count() == 23, "Unexpected skeleton")
	_check_skin(model, skeleton)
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
	print("Zombie preview failures ", failures)
	quit(1 if failures else 0)
