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


func test_custom_heroes_grip_their_gear_or_fall_back_to_the_knight() -> void:
	_check_grips("fighter", "/champion_fighter_v2/Champion_grip.glb", "Champion")
	_check_grips("wizard", "/wizard_evoker_v1/Corwin.glb", "Corwin")
	_check_grips("cleric", "/cleric_life_v1/Isolde.glb", "Isolde")


func _check_grips(kind: String, file: String, body: String) -> void:
	var token := preload("res://world/tokens/token.tscn").instantiate() as Token
	add_child_autofree(token)
	token.configure({"id": kind, "kind": kind, "isPlayerControlled": true, "hp": 28, "maxHp": 28})
	var model := token.get_node("Pivot/Figure").get_child(0)
	if not ResourceLoader.exists(Token.OPTIONAL_MODELS[kind].path):
		assert_eq(model.scene_file_path, Token.MODELS[kind].path)
		return
	assert_true(model.scene_file_path.ends_with(file), kind)
	var hands := model.find_child(body, true, false) as MeshInstance3D
	assert_not_null(hands)
	if hands == null:
		return
	assert_not_null(model.find_child("Weapon", true, false))
	assert_not_null(model.find_child("CarriedTorch", true, false))
	# Each hand closes around the palm its props are fitted to.
	var skel := hands.get_parent() as Skeleton3D
	for side in [["r", "Weapon/Mesh", 0], ["l", "CarriedTorch/Mesh", 1]]:
		var slot := skel.get_bone_global_rest(skel.find_bone("handslot." + side[0]))
		var held := slot * (skel.get_node(side[1]) as Node3D).position
		var palm: Vector3 = Token.GRIP_HEROES[model.scene_file_path].palms[side[2]]
		assert_lt(held.distance_to(palm), 0.001, kind + " " + side[1])
	for clip in ["idle", "attack-melee-right", "die", "idle"]:
		token._play(clip)
		for grip in ["GripRight", "GripLeft"]:
			assert_eq(hands.get_blend_shape_value(hands.find_blend_shape_by_name(grip)), float(clip != "die"))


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


func test_equipped_strikes_reach_on_the_damage_beat_and_clear_the_wall_and_floor() -> void:
	if not DirAccess.dir_exists_absolute("res://premium/runtime"):
		pass_test("Weapons are only present in the full build")
		return
	# Seed 158 hoard, down the west wall with the axe on the wall side.
	Table.reset()
	var view := {"roomId": "hoard", "width": 15, "height": 13, "mode": "EXPLORATION",
		"floorType": "STONE", "wallType": "CARVED", "lighting": "DIM", "props": [],
		"entities": [{"id": "target", "kind": "fighter", "x": 0, "y": 5,
			"hp": 28, "maxHp": 28, "isPlayerControlled": true}]}
	Table.set_scene(preload("res://test/scene_fixtures.gd").scene(view))
	var world := preload("res://world/world.tscn").instantiate() as World
	add_child_autofree(world)
	var target := world.get_node("Tokens/target") as Token
	var wall := world.current_floor_rect().position.x + WallBay.DEPTH * 0.5
	for kind in Token.WEAPONS:
		world._instance_token({"id": kind, "kind": kind, "x": 0, "y": 6,
			"hp": 12, "maxHp": 12, "isPlayerControlled": kind in ["fighter", "rogue", "cleric", "wizard"]})
		var actor := world.get_node("Tokens/" + kind) as Token
		var weapon := actor.find_child("Weapon", true, false)
		assert_not_null(weapon, kind)
		if weapon == null:
			continue
		var player := actor._player
		player.callback_mode_process = AnimationMixer.ANIMATION_CALLBACK_MODE_PROCESS_MANUAL
		player.advance(0.3)
		var origin := actor.global_position
		world._on_strike(kind, "target", true, 0)
		assert_eq(actor._current, Token.RIGHT_ATTACK, kind)
		# Rotated bounds include empty corners beyond the blade.
		var meshes := MeshProp.meshes(weapon)
		var gap := INF
		var lowest := INF
		var contact := INF
		var impact_frame := roundi(Token.IMPACT_SECONDS * 60.0)
		for frame in ceili(player.current_animation_length * 60.0):
			var at := Token.IMPACT_SECONDS if frame == impact_frame else frame / 60.0
			player.advance(at - player.current_animation_position)
			await get_tree().process_frame
			for part in meshes:
				var pose := part.global_transform
				for surface in part.mesh.get_surface_count():
					for v in part.mesh.surface_get_arrays(surface)[Mesh.ARRAY_VERTEX]:
						var point: Vector3 = pose * v
						gap = minf(gap, point.x - wall)
						lowest = minf(lowest, point.y)
						if frame == impact_frame:
							var offset := point - target.global_position
							contact = minf(contact, Vector2(offset.x, offset.z).length())
		assert_lt(contact, 0.20, kind + " reaches the target square centre at impact")
		assert_gt(gap, 0.0, kind + " clears the inside face of the wall")
		assert_between(lowest, 0.0, actor._height, kind)
		assert_eq(actor.global_position, origin)
		player.advance(0.1)
		player.advance(0.3)
		assert_eq(actor._current, "idle", kind)
		assert_almost_eq(actor.get_node("Pivot/Figure").rotation.y, 0.0, 0.001)
		actor.free()
	Table.reset()
