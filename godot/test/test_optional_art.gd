extends GutTest

const LINEUP := preload("res://dev/hero_lineup.gd")
const EXPECTED := ["fighter", "rogue", "wizard", "cleric", "hobgoblin", "ogre"]


func test_optional_figures_use_the_available_kit() -> void:
	var full := DirAccess.dir_exists_absolute("res://premium/runtime")
	if OS.get_environment("EMBERDELVE_REQUIRE_PREMIUM") == "1":
		assert_true(full, "The full build requires the private submodule")
	for kind in EXPECTED:
		var spec := Token.model_spec(kind)
		var fallback := "skeleton" if kind in ["hobgoblin", "ogre"] else "fighter"
		var expected: String = Token.OPTIONAL_MODELS[kind].path if full else Token.MODELS[fallback].path
		assert_eq(spec.path, expected, kind)
		assert_true(ResourceLoader.exists(spec.path), kind)
		if full:
			assert_false(spec.has("tint"), kind)
	assert_eq(Token.has_large_clips(), full)
	assert_eq(ResourceLoader.exists(LINEUP.HOODED), full)
	for kind in Token.WEAPONS:
		assert_eq(ResourceLoader.exists(Token.WEAPONS[kind]), full, kind)


func test_fighter_equips_slim_champion_or_falls_back_to_knight() -> void:
	var token := preload("res://world/tokens/token.tscn").instantiate() as Token
	add_child_autofree(token)
	token.configure({"id": "fighter", "kind": "fighter", "isPlayerControlled": true, "hp": 28, "maxHp": 28})
	var model := token.get_node("Pivot/Figure").get_child(0)
	if not ResourceLoader.exists(Token.CHAMPION):
		assert_eq(model.scene_file_path, Token.MODELS.fighter.path)
		return
	assert_true(model.scene_file_path.ends_with("/champion_fighter_v2/Champion_grip.glb"))
	var gloves := model.find_child("Champion", true, false) as MeshInstance3D
	assert_not_null(gloves)
	if gloves == null:
		return
	assert_not_null(model.find_child("Weapon", true, false))
	assert_not_null(model.find_child("CarriedTorch", true, false))
	for clip in ["idle", "attack-melee-right", "die", "idle"]:
		token._play(clip)
		for grip in ["GripRight", "GripLeft"]:
			assert_eq(gloves.get_blend_shape_value(gloves.find_blend_shape_by_name(grip)), float(clip != "die"))


func test_equipped_attacks_clear_the_floor_and_return_to_idle() -> void:
	if not DirAccess.dir_exists_absolute("res://premium/runtime"):
		pass_test("Weapons are only present in the full build")
		return
	for kind in Token.WEAPONS:
		var token := preload("res://world/tokens/token.tscn").instantiate() as Token
		add_child_autofree(token)
		token.configure({"id": kind, "kind": kind, "hp": 12, "maxHp": 12,
			"isPlayerControlled": kind in ["fighter", "rogue", "cleric", "wizard"]})
		var weapon := token.find_child("Weapon", true, false)
		assert_not_null(weapon, kind)
		if weapon == null:
			continue
		var player := token._player
		player.callback_mode_process = AnimationMixer.ANIMATION_CALLBACK_MODE_PROCESS_MANUAL
		player.advance(0.3)
		token.swing()
		assert_eq(token._current, Token.RIGHT_ATTACK, kind)
		# Rotated bounding boxes include empty corners beyond the blade.
		var lowest := INF
		var meshes := MeshProp.meshes(weapon)
		for frame in ceili(player.current_animation_length * 30.0) + 1:
			player.advance(0.0 if frame == 0 else 1.0 / 30.0)
			await get_tree().process_frame
			for part in meshes:
				var pose := part.global_transform
				for surface in part.mesh.get_surface_count():
					for vertex in part.mesh.surface_get_arrays(surface)[Mesh.ARRAY_VERTEX]:
						lowest = minf(lowest, (pose * vertex).y)
		assert_between(lowest, 0.0, token._height, kind)
		player.advance(0.05)
		assert_eq(token._current, "idle", kind)


func test_every_lineup_slot_has_a_body_and_motion() -> void:
	for kind in LINEUP.CAST:
		var path := LINEUP.model_path(kind)
		assert_true(ResourceLoader.exists(path), path)
		if not ResourceLoader.exists(path):
			continue
		var body := (load(path) as PackedScene).instantiate() as Node3D
		var token := Token.new()
		var player := token._bind_clips(body, kind)
		for clip in ["idle", "walk", "attack-melee-right", "die"]:
			assert_true(player.has_animation(clip), kind + " " + clip)
		var equipped := Token.mount_weapon(body, kind)
		var available := Token.WEAPONS.has(kind) and ResourceLoader.exists(Token.WEAPONS[kind])
		assert_eq(equipped != null, available, kind)
		body.free()
		token.free()
