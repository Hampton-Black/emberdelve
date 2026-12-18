extends SceneTree
## The gut_cmdln.gd suffix keeps Net offline. See docs/notes/environment-art.md.
const OUT := "res://../server/build/reports/crypt-kit"


func _initialize() -> void:
	_run.call_deferred()


func _run() -> void:
	var sample_script = load("res://dev/crypt_kit/sample.gd")
	var out := ProjectSettings.globalize_path(OUT).simplify_path()
	DirAccess.make_dir_recursive_absolute(out)
	var sky := WorldEnvironment.new()
	sky.environment = Environment.new()
	sky.environment.background_mode = Environment.BG_COLOR
	sky.environment.background_color = Color("14141c")
	sky.environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	sky.environment.ambient_light_color = Color("c2ceff")
	sky.environment.ambient_light_energy = 0.55
	root.add_child(sky)
	var light := DirectionalLight3D.new()
	light.light_color = Color("ffdbac")
	light.light_energy = 1.9
	light.shadow_enabled = true
	root.add_child(light)
	var camera := Camera3D.new()
	root.add_child(camera)
	camera.fov = 29
	for generated in [false, true]:
		var view: Dictionary = sample_script.fixture(generated)
		var sample = sample_script.new()
		root.add_child(sample)
		sample.build(view)
		var fighter = load("res://world/tokens/token.tscn").instantiate()
		sample.add_child(fighter)
		fighter.configure({"kind": "fighter", "id": "fighter", "isPlayerControlled": true,
			"hp": 28, "maxHp": 28})
		fighter.set_bar_visible(false)
		fighter._player.advance(0.32)
		fighter._player.speed_scale = 0
		print(view.roomId, "  leaf ", sample.door.position, "  pillar ",
			MeshProp.aabb_of(sample.pillar), "  replacements ", sample.replacements.size())
		for face in [1, -1]:
			var inside: bool = face > 0
			var side := "inside" if inside else "outside"
			# Stage both references on the inspected face. Never write to the fixture.
			var centre: Vector3 = sample.door.position
			var refs := centre if inside else centre + Vector3.RIGHT * 2
			fighter.position = refs + Vector3(-1, 0, face * 1.5)
			fighter.face_towards(0.45, face)
			sample.pillar.position = refs + Vector3(2, 0, face * 1.5)
			var plinth := MeshInstance3D.new()
			var block := BoxMesh.new()
			block.size = Vector3(5, 0.22, 1.25)
			plinth.mesh = block
			plinth.position = refs + Vector3(0.5, -0.11, -1.5)
			plinth.visible = not inside
			var stone := StandardMaterial3D.new()
			stone.albedo_color = Color("494557")
			plinth.material_override = stone
			sample.add_child(plinth)
			light.look_at(Vector3(-1, -0.84, -0.55 * face))
			for pitch in [25, 58]:
				var tilt := deg_to_rad(pitch)
				var aim := centre + Vector3(0, 0.92 if inside else -0.40, face * 0.4)
				var axis := Vector3(0.14, 0, face).normalized()
				camera.position = aim + (axis * cos(tilt) + Vector3.UP * sin(tilt)) * (sample.span + 4)
				camera.look_at(aim)
				for frame in 4:
					await RenderingServer.frame_post_draw
				var path := out.path_join("%s-%s-%d.png" % [view.roomId, side, pitch])
				if root.get_texture().get_image().save_png(path) != OK:
					quit(1)
					return
			plinth.free()
		sample.free()
	quit()
