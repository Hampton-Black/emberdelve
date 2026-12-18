extends GutTest
const SceneFixtures := preload("res://test/scene_fixtures.gd")

## Tokens spawn from Table, slide rather than physics, and keep a body. Game facts stay in Table.

const FIGHTER := {
	"id": "fighter", "kind": "fighter", "name": "Roderick", "x": 2, "y": 2,
	"hp": 12, "maxHp": 12, "isPlayerControlled": true,
}
const SKELETON := {
	"id": "skeleton", "kind": "skeleton", "name": "Vessk", "x": 8, "y": 6,
	"hp": 7, "maxHp": 7, "isPlayerControlled": false,
}

const CRYPT := {
	"roomId": "crypt", "width": 12, "height": 12,
	"floorType": "STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
	"mode": "EXPLORATION", "combat": null,
	"props": [],
	"entities": [FIGHTER],
}

const CLIPS: Array[String] = ["idle", "walk", "run", "attack-melee-right", "die"]
const GREEN := Color(0x7f / 255.0, 0xae / 255.0, 0x56 / 255.0)
const RED := Color(0xb8 / 255.0, 0x3a / 255.0, 0x30 / 255.0)


func before_each() -> void:
	Table.reset()
	Table.set_scene(SceneFixtures.scene(CRYPT))


func _world_tree() -> Node3D:
	var packed: PackedScene = load("res://world/world.tscn")
	assert_not_null(packed, "world.tscn")
	if packed == null:
		return Node3D.new()
	var node: Node3D = packed.instantiate()
	add_child_autofree(node)
	return node


func _tokens(world: Node) -> Node3D:
	return world.get_node_or_null("Tokens") as Node3D


func _token(world: Node, id: String) -> Node3D:
	var holder := _tokens(world)
	if holder == null:
		return null
	return holder.get_node_or_null(id) as Node3D


func _fill(token: Node) -> MeshInstance3D:
	if token == null:
		return null
	return token.get_node_or_null("Bar/Fill") as MeshInstance3D


func _player(token: Node) -> AnimationPlayer:
	if token == null:
		return null
	return token.find_child("AnimationPlayer", true, false) as AnimationPlayer


func test_kaykit_character_kits_are_cherry_picked_per_atlas() -> void:
	assert_true(ResourceLoader.exists("res://world/kits/characters/kaykit_adventurers/Knight.glb"),
		"Knight.glb")
	assert_true(ResourceLoader.exists(
		"res://world/kits/characters/kaykit_adventurers/knight_texture.png"), "knight atlas")
	assert_true(ResourceLoader.exists(
		"res://world/kits/characters/kaykit_skeletons/Skeleton_Warrior.glb"), "Skeleton_Warrior.glb")
	assert_true(ResourceLoader.exists(
		"res://world/kits/characters/kaykit_skeletons/skeleton_texture.png"), "skeleton atlas")
	assert_true(ResourceLoader.exists(
		"res://world/kits/characters/kaykit_animations/Rig_Medium_General.glb"), "General")
	assert_true(ResourceLoader.exists(
		"res://world/kits/characters/kaykit_animations/Rig_Medium_MovementBasic.glb"),
		"MovementBasic")
	assert_true(ResourceLoader.exists(
		"res://world/kits/characters/kaykit_animations/Rig_Medium_CombatMelee.glb"), "CombatMelee")
	assert_false(DirAccess.dir_exists_absolute("res://world/kits/characters/graveyard"),
		"do not copy Kenney graveyard")
	assert_false(DirAccess.dir_exists_absolute("res://world/kits/characters/mini"),
		"do not copy Kenney mini")


func test_the_world_spawns_every_entity_from_the_scene() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting["entities"] = [FIGHTER.duplicate(), SKELETON.duplicate()]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var holder := _tokens(world)
	assert_not_null(holder, "World/Tokens")
	if holder == null:
		return
	assert_eq(holder.get_child_count(), 2, "fighter and skeleton from scene.entities")
	var fighter := _token(world, "fighter")
	var skeleton := _token(world, "skeleton")
	assert_not_null(fighter, "addressed by entity.id, not a singleton")
	assert_not_null(skeleton, "skeleton")
	if fighter == null or skeleton == null:
		return
	assert_eq(fighter.position, world.grid_to_world("crypt", 2, 2))
	assert_eq(skeleton.position, world.grid_to_world("crypt", 8, 6))


func test_entity_added_instances_a_token() -> void:
	var world := _world_tree()
	assert_null(_token(world, "skeleton"), "skeleton is not in the opening scene")
	Table.entity_added.emit(SKELETON.duplicate())
	var skeleton := _token(world, "skeleton")
	assert_not_null(skeleton, "entity_added spawns the skeleton")
	if skeleton == null:
		return
	assert_eq(skeleton.position, world.grid_to_world("crypt", 8, 6))


func test_a_move_slides_over_sfx_move_seconds() -> void:
	var world := _world_tree()
	var fighter := _token(world, "fighter")
	assert_not_null(fighter, "fighter")
	if fighter == null:
		return
	assert_true(fighter.has_method("slide_to"), "slide_to(square)")
	if not fighter.has_method("slide_to"):
		return
	var from: Vector3 = fighter.position
	var dest: Vector3 = world.grid_to_world("crypt", 4, 2)
	assert_true(FileAccess.get_file_as_string("res://world/tokens/token.gd").contains("Sfx.move_seconds"),
		"duration is Sfx.move_seconds, not a second copy of the formula")
	assert_false(FileAccess.get_file_as_string("res://world/tokens/token.gd").contains("0.18 +"),
		"do not duplicate the 0.18 + squares * 0.07 formula")
	Table.entity_moved.emit("fighter", Vector2i(2, 2), Vector2i(4, 2))
	await wait_process_frames(2)
	assert_ne(fighter.position, dest, "a slide, not a teleport")
	assert_ne(fighter.position, from, "the token has left the origin square")
	var over: float = Sfx.move_seconds(2)
	await wait_seconds(over + 0.05)
	assert_eq(fighter.position, dest)
	assert_eq(fighter.get_class(), "Node3D", "no CharacterBody3D — the server already approved the move")


func test_a_dead_body_stays_on_the_board() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting["entities"] = [FIGHTER.duplicate(), SKELETON.duplicate()]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var skeleton := _token(world, "skeleton")
	assert_not_null(skeleton, "skeleton")
	if skeleton == null:
		return
	var kept: int = skeleton.get_instance_id()
	Table.entity_died.emit("skeleton")
	var after := _token(world, "skeleton")
	assert_not_null(after, "death leaves a body")
	if after == null:
		return
	assert_eq(after.get_instance_id(), kept, "the same node stays; hide-or-free would mint a gap")
	assert_true(after.visible, "the body is not hidden")


func test_health_bar_colour_is_allegiance_and_length_is_hp() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting["entities"] = [FIGHTER.duplicate(), SKELETON.duplicate()]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var fighter := _token(world, "fighter")
	var skeleton := _token(world, "skeleton")
	assert_not_null(fighter, "fighter")
	assert_not_null(skeleton, "skeleton")
	if fighter == null or skeleton == null:
		return
	var ally := _fill(fighter)
	var foe := _fill(skeleton)
	assert_not_null(ally, "fighter Bar/Fill")
	assert_not_null(foe, "skeleton Bar/Fill")
	if ally == null or foe == null:
		return
	var ally_mat := ally.get_active_material(0) as BaseMaterial3D
	var foe_mat := foe.get_active_material(0) as BaseMaterial3D
	assert_not_null(ally_mat, "fighter fill material")
	assert_not_null(foe_mat, "skeleton fill material")
	if ally_mat == null or foe_mat == null:
		return
	assert_almost_eq(ally_mat.albedo_color.r, GREEN.r, 0.02, "player-controlled is green")
	assert_almost_eq(ally_mat.albedo_color.g, GREEN.g, 0.02)
	assert_almost_eq(foe_mat.albedo_color.r, RED.r, 0.02, "hostile is red")
	assert_almost_eq(foe_mat.albedo_color.g, RED.g, 0.02)
	assert_true(fighter.has_method("set_hp"), "set_hp")
	if not fighter.has_method("set_hp"):
		return
	# Drain waits IMPACT_SECONDS then takes DRAIN_SECONDS — length is health, not a snap.
	fighter.call("set_hp", 6, 12)
	assert_almost_eq(ally.scale.x, 1.0, 0.001, "the bar has not started emptying before the blow")
	await wait_seconds(0.22 + 0.34 + 0.05)
	assert_almost_eq(ally.scale.x, 0.5, 0.02, "length is hp/max")
	assert_almost_eq(foe.scale.x, 1.0, 0.001)


func test_the_clips_exist_under_the_names_the_token_plays() -> void:
	var world := _world_tree()
	var fighter := _token(world, "fighter")
	assert_not_null(fighter, "fighter")
	if fighter == null:
		return
	var player := _player(fighter)
	assert_not_null(player, "AnimationPlayer on the token")
	if player == null:
		return
	var names := player.get_animation_list()
	for clip in CLIPS:
		var found := false
		for listed in names:
			if String(listed) == clip or String(listed).ends_with("/" + clip):
				found = true
				break
		assert_true(found, "clip '%s' is on the player as %s" % [clip, names])
	# Spawned idle, not mid-swing. A skeleton that chops the moment it appears is a bug.
	var current := String(player.current_animation)
	assert_true(current.ends_with("idle") or current == "idle",
		"spawn is idle, not a swing: %s" % current)


func test_a_strike_swings_and_impact_delays_the_drop() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting["entities"] = [FIGHTER.duplicate(), SKELETON.duplicate()]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var fighter := _token(world, "fighter")
	var skeleton := _token(world, "skeleton")
	assert_not_null(fighter, "fighter")
	assert_not_null(skeleton, "skeleton")
	if fighter == null or skeleton == null:
		return
	assert_true(fighter.has_method("swing"), "swing()")
	assert_true(skeleton.has_method("die"), "die()")
	if not fighter.has_method("swing") or not skeleton.has_method("die"):
		return
	Table.strike.emit("fighter", "skeleton", true, Time.get_ticks_msec())
	await wait_process_frames(2)
	var actor_player := _player(fighter)
	assert_not_null(actor_player, "fighter AnimationPlayer")
	if actor_player:
		var current := String(actor_player.current_animation)
		assert_true(current.ends_with("attack-melee-right") or current.contains("attack"),
			"strike plays the chop, not spawn: %s" % current)
	skeleton.call("set_hp", 0, 7)
	var dying_player := _player(skeleton)
	assert_not_null(dying_player, "skeleton AnimationPlayer")
	if dying_player == null:
		return
	var before := String(dying_player.current_animation)
	assert_false(before.ends_with("die") or before.contains("/die"),
		"the drop waits for IMPACT_SECONDS; got %s" % before)
	await wait_seconds(0.22 + 0.05)
	var after := String(dying_player.current_animation)
	assert_true(after.ends_with("die") or after.contains("/die"),
		"the body drops after the blow: %s" % after)


func test_claws_sweep_across_the_target_at_impact_and_return_to_idle() -> void:
	var armed := Token._clip_library(false, "fighter").get_animation("attack-melee-right")
	for kind in ["ghoul", "zombie"]:
		var model_path := String(Token.MODELS[kind].path)
		var model := (load(model_path) as PackedScene).instantiate() as Node3D
		var token := Token.new()
		add_child_autofree(token)
		token.add_child(model)
		var player := token._bind_clips(model, kind)
		token._player = player
		var skel := model.find_child("Skeleton3D", true, false) as Skeleton3D
		var seen: Array[String] = []
		for i in 2:
			player.play("idle")
			player.advance(0)
			var guard := {
				Token.LEFT_ATTACK: skel.get_bone_global_pose(skel.find_bone("hand.l")).origin,
				Token.RIGHT_ATTACK: skel.get_bone_global_pose(skel.find_bone("hand.r")).origin,
			}
			token.swing()
			var key := String(player.current_animation)
			assert_true(key in [Token.RIGHT_ATTACK, Token.LEFT_ATTACK])
			assert_false(key in seen, "Both hands should play in each pair")
			seen.append(key)
			var right := key == Token.RIGHT_ATTACK
			var hand := skel.find_bone("hand.r" if right else "hand.l")
			var direction := 1.0 if right else -1.0
			var swipe := player.get_animation(key)
			assert_ne(swipe, armed, kind)
			assert_eq(swipe.loop_mode, Animation.LOOP_NONE)
			player.advance(Token.IMPACT_SECONDS - 0.06)
			var raised := skel.get_bone_global_pose(hand).origin
			player.advance(0.06)
			var contact := skel.get_bone_global_pose(hand).origin
			player.advance(0.06)
			var across := skel.get_bone_global_pose(hand).origin
			assert_lt(raised.x * direction, -0.5, "Windup")
			assert_lt(absf(contact.x), 0.1, "Hand crosses the center at impact")
			assert_gt(contact.z, 0.85, "Reach forward")
			assert_gt(across.x * direction, 0.3, "Follow through to the opposite side")
			assert_gt(raised.y, across.y + (0.4 if right else 0.2), "Downward swipe")
			player.advance(swipe.length - player.current_animation_position + 0.001)
			var returned := skel.get_bone_global_pose(hand).origin
			assert_lt(returned.distance_to(guard[key]), 0.001)
			assert_eq(String(player.current_animation), "idle")
	assert_false(Token._clip_library(false, "fighter").has_animation(Token.LEFT_ATTACK))
	assert_same(armed, Token._clip_library(false, "goblin").get_animation("attack-melee-right"))


func test_idle_and_chop_drive_the_skeleton_not_just_the_player() -> void:
	# Clips that sit on the AnimationPlayer but never bind produce a T-pose that
	# the name-list test cannot see. Advance the mixer and require a bone to move.
	var world := _world_tree()
	var fighter := _token(world, "fighter")
	assert_not_null(fighter, "fighter")
	if fighter == null:
		return
	var player := _player(fighter)
	var skel := fighter.find_child("Skeleton3D", true, false) as Skeleton3D
	assert_not_null(player, "AnimationPlayer")
	assert_not_null(skel, "Skeleton3D")
	if player == null or skel == null:
		return
	var hips := skel.find_bone("hips")
	assert_gt(hips, -1, "hips bone")
	player.play("idle")
	var idle_before := skel.get_bone_pose(hips)
	player.advance(0.2)
	assert_false(skel.get_bone_pose(hips).is_equal_approx(idle_before),
		"Idle_A must pose the Knight rig")
	var arm := skel.find_bone("upperarm.r")
	assert_gt(arm, -1, "upperarm.r")
	player.play("attack-melee-right")
	var chop_before := skel.get_bone_pose(arm)
	player.advance(0.12)
	assert_false(skel.get_bone_pose(arm).is_equal_approx(chop_before),
		"Melee_1H_Attack_Chop must pose the Knight rig")
	# Same library on the skeleton — the warrior is the same Rig_Medium.
	Table.entity_added.emit(SKELETON.duplicate())
	var skeleton := _token(world, "skeleton")
	assert_not_null(skeleton, "skeleton")
	if skeleton == null:
		return
	var gplayer := _player(skeleton)
	var gskel := skeleton.find_child("Skeleton3D", true, false) as Skeleton3D
	assert_not_null(gplayer, "skeleton AnimationPlayer")
	assert_not_null(gskel, "skeleton Skeleton3D")
	if gplayer == null or gskel == null:
		return
	var ghips := gskel.find_bone("hips")
	gplayer.play("idle")
	var ghost_before := gskel.get_bone_pose(ghips)
	gplayer.advance(0.2)
	assert_false(gskel.get_bone_pose(ghips).is_equal_approx(ghost_before),
		"Idle_A must pose the Skeleton_Warrior rig")


func test_a_creature_revives_when_hit_points_return() -> void:
	var fighting := CRYPT.duplicate(true)
	var corpse := SKELETON.duplicate()
	corpse["hp"] = 0
	fighting["entities"] = [FIGHTER.duplicate(), corpse]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var skeleton := _token(world, "skeleton")
	assert_not_null(skeleton, "born-dead skeleton still has a token")
	if skeleton == null:
		return
	assert_true(skeleton.has_method("set_hp"), "set_hp")
	if not skeleton.has_method("set_hp"):
		return
	skeleton.call("set_hp", 7, 7)
	await wait_process_frames(2)
	var player := _player(skeleton)
	assert_not_null(player, "AnimationPlayer")
	if player == null:
		return
	var current := String(player.current_animation)
	assert_true(current.ends_with("idle") or current == "idle",
		"hp > 0 stands the body back up: %s" % current)


func test_brute_uses_the_skeleton_warrior_mesh() -> void:
	var spec: Variant = Token.MODELS.get("brute")
	assert_eq(typeof(spec), TYPE_DICTIONARY, "brute is a kind the token table knows")
	if typeof(spec) != TYPE_DICTIONARY:
		return
	assert_eq(spec["path"], Token.MODELS["skeleton"]["path"],
		"same Skeleton_Warrior mesh — content and turn order, not art")
	var fighting := CRYPT.duplicate(true)
	fighting["entities"] = [FIGHTER.duplicate(), {
		"id": "brute", "kind": "brute", "name": "Brakk", "x": 5, "y": 5,
		"hp": 16, "maxHp": 16, "isPlayerControlled": false,
	}]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var brute := _token(world, "brute")
	assert_not_null(brute, "brute token")
	if brute == null:
		return
	var figure := brute.get_node_or_null("Pivot/Figure") as Node3D
	assert_not_null(figure, "Pivot/Figure")
	if figure == null:
		return
	assert_gt(figure.get_child_count(), 0, "a mesh mounted, not an empty figure")
	var capsules := 0
	for mesh in figure.find_children("*", "MeshInstance3D", true, false):
		var inst := mesh as MeshInstance3D
		if inst != null and inst.mesh is CapsuleMesh:
			capsules += 1
	assert_eq(capsules, 0, "placeholder capsule means MODELS missed the brute")


func test_what_alert_brings_carries_a_torch_light() -> void:
	var world := _world_tree()
	var patrol := SKELETON.duplicate()
	patrol["carriesLight"] = true
	Table.entity_added.emit(patrol)
	var skeleton := _token(world, "skeleton")
	assert_not_null(skeleton, "skeleton")
	if skeleton == null:
		return
	var light := skeleton.get_node_or_null("CarriedLight") as OmniLight3D
	assert_not_null(light, "a patrol carries its own light (emberdelve-ujz)")
	if light == null:
		return
	assert_true(light.visible)
	assert_lt(light.omni_range, 4.0, "a handheld pool, not a floodlight")
	assert_not_null(skeleton.find_child("CarriedTorch", true, false), "the torch is in its hand")
	Table.entity_died.emit("skeleton")
	await wait_seconds(0.4)
	assert_false(light.visible, "the torch goes out with the one carrying it")


func test_a_skeleton_without_a_torch_throws_no_light() -> void:
	var world := _world_tree()
	Table.entity_added.emit(SKELETON.duplicate())
	var skeleton := _token(world, "skeleton")
	assert_not_null(skeleton, "skeleton")
	if skeleton == null:
		return
	assert_null(skeleton.get_node_or_null("CarriedLight"))
	assert_null(skeleton.find_child("CarriedTorch", true, false))


# --- M5 phase 2: conditions are the server's, shown (m5c.14).

func test_conditions_by_holder_reads_effects_and_skips_what_a_creature_did() -> void:
	var combat := {"effects": [
		{"holderId": "fighter", "kind": "PARALYZED"},
		{"holderId": "fighter", "kind": "DODGING"},
		{"holderId": "skeleton", "kind": "GRAPPLED"},
		{"holderId": "skeleton", "kind": "PRONE"},
		{"holderId": "skeleton", "kind": "PRONE"},
	]}
	var held := Token.conditions_by_holder(combat)
	assert_eq(held["fighter"], ["PARALYZED"])
	assert_eq(held["skeleton"], ["GRAPPLED", "PRONE"])
	assert_eq(Token.conditions_by_holder(null), {})
	assert_eq(Token.condition_caption(["PARALYZED", "PRONE"]), "paralyzed · prone")


func test_a_condition_captions_the_token_and_a_held_one_freezes_it() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting["entities"] = [FIGHTER.duplicate(), SKELETON.duplicate()]
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree()
	var token := _token(world, "skeleton") as Token
	assert_not_null(token)
	if token == null:
		return
	token.set_conditions(["PARALYZED"])
	var label := token.get_node_or_null("Conditions") as Label3D
	assert_not_null(label, "a caption over the bar")
	if label != null:
		assert_eq(label.text, "paralyzed")
		assert_true(label.visible)
	var player := _player(token)
	if player != null:
		assert_eq(player.speed_scale, 0.0, "held still")
	token.set_conditions([])
	if label != null:
		assert_false(label.visible)
	if player != null:
		assert_eq(player.speed_scale, 1.0)


func test_every_m5_creature_stands_on_its_own_figure() -> void:
	var skeleton: String = Token.MODELS["skeleton"]["path"]
	for kind in ["ghoul", "zombie", "goblin", "rat", "wolf", "bat", "ooze", "spider", "owlbear"]:
		var spec: Dictionary = Token.model_spec(kind)
		assert_ne(spec.get("path"), skeleton, kind)
		assert_false(spec.has("tint"), "%s is no longer a stand-in" % kind)
		assert_true(ResourceLoader.exists(String(spec.get("path"))), kind)


func test_the_ooze_shell_is_drawn_as_gel() -> void:
	var token := Token.new()
	add_child_autofree(token)
	var model := (load(String(Token.MODELS["ooze"].path)) as PackedScene).instantiate() as Node3D
	token.add_child(model)
	token._gel(model)
	var gels := 0
	for mesh in model.find_children("*", "MeshInstance3D", true, false):
		var mi := mesh as MeshInstance3D
		for i in mi.get_surface_override_material_count():
			if mi.get_surface_override_material(i) is ShaderMaterial:
				gels += 1
	assert_eq(gels, 1, "one Gel surface reads the screen")


func test_the_party_is_one_unit_tall_and_the_golem_towers_over_it() -> void:
	for kind in ["fighter", "rogue", "wizard", "cleric"]:
		assert_eq(Token.model_spec(kind).height, 1.0, kind)
	assert_eq(Token.model_spec("skeleton").height, 0.85)
	assert_eq(Token.model_spec("goblin").height, 0.65)
	assert_eq(Token.model_spec("wolf").height, 0.625)
	var golem := Token.model_spec("brute")
	assert_eq(golem.height, 1.35)
	assert_lt(golem.height, WallBay.LEAF_HEIGHT)


func test_the_golem_and_fighter_keep_their_feet_and_bars_on_their_own_square() -> void:
	var view := CRYPT.duplicate(true)
	view.entities.append({"id": "brute", "kind": "brute", "x": 3, "y": 2,
		"hp": 16, "maxHp": 16, "isPlayerControlled": false})
	Table.set_scene(SceneFixtures.scene(view))
	var world := _world_tree() as World
	for id in ["fighter", "brute"]:
		var token := _token(world, id) as Token
		var height := 1.0 if id == "fighter" else 1.35
		assert_almost_eq(token.get_node("Bar").position.y, height + 0.3, 0.001)
		assert_almost_eq(token.body_point().y, 0.25, 0.001)
		assert_eq(token.position, world.grid_to_world("crypt", 2 if id == "fighter" else 3, 2))
		for corner in 4:
			var pixel := world.rig.unproject_position(token.body_point())
			assert_eq(world.pick_at(pixel).entity_id, id)
			world.rig.rotate_by(1)
			world.rig._process(1.0)


func test_bat_bar_clears_both_wing_tips_through_flight_and_attack() -> void:
	var view := CRYPT.duplicate(true)
	view.entities.append({"id": "bat", "kind": "bat", "x": 5, "y": 4,
		"hp": 4, "maxHp": 4, "isPlayerControlled": false})
	Table.set_scene(SceneFixtures.scene(view))
	var world := _world_tree() as World
	var bat := _token(world, "bat") as Token
	bat.face_towards(-1, 0)
	bat.set_conditions(["PRONE"])
	var bar := bat.get_node("Bar") as Node3D
	var backing := bar.get_node("Backing") as MeshInstance3D
	var skel := bat.find_child("Skeleton3D", true, false) as Skeleton3D
	var player := bat._player
	assert_almost_eq(bat.get_node("Conditions").position.y, bar.position.y + 0.2, 0.001)
	for corner in 4:
		var up := world.rig.global_basis.y
		var bottom := up.dot(bar.global_position) - backing.get_aabb().size.y / 2.0
		for clip in ["idle", "walk", Token.RIGHT_ATTACK]:
			player.play(clip, 0.0)
			var gap := INF
			for frame in ceili(player.current_animation_length * 30):
				player.seek(frame / 30.0, true)
				for wing in ["Tip.L", "Tip.R"]:
					var tip := skel.get_bone_global_pose(skel.find_bone(wing)).origin
					gap = minf(gap, bottom - up.dot(skel.global_transform * tip))
			assert_gt(gap, 0.08, "%s at corner %d" % [clip, corner])
		world.rig.rotate_by(1)
		world.rig._process(1.0)


func _walk_delta(to: Vector2i, seconds: float, via: Array = []) -> void:
	var actor := Table.entity("fighter")
	Table._apply_now([{"kind": "EntityMoved", "entityId": "fighter",
		"fromX": actor.x, "fromY": actor.y, "x": to.x, "y": to.y,
		"walk": {"secondsPerUnit": seconds, "via": via}}])


func test_exploration_run_keeps_pace_and_camera_through_a_redraw() -> void:
	var world := _world_tree() as World
	var fighter := _token(world, "fighter") as Token
	var start := fighter.position
	var goal := world.grid_to_world("crypt", 5, 6)
	_walk_delta(Vector2i(5, 6), 1.0)
	assert_eq(Table.entity("fighter").x, 5)
	assert_eq(fighter.position, start)
	assert_eq(_player(fighter).current_animation, "run")
	assert_almost_eq(_player(fighter).get_playing_speed(), 1.8, 0.001)
	assert_eq(world.rig._follow_point, start)
	fighter._advance_walk(0.5)
	assert_almost_eq(fighter.position.distance_to(start), 1.125, 0.0001)
	Table.scene_changed.emit()
	assert_eq(world.rig._follow_point, fighter.position)
	fighter._advance_walk(1.0)
	assert_almost_eq(fighter.position.distance_to(goal), 1.625, 0.0001)
	assert_true(fighter.walking())
	fighter._advance_walk(0.73)
	assert_eq(fighter.position, goal)
	assert_false(fighter.walking())
	assert_eq(_player(fighter).current_animation, "idle")
	assert_almost_eq(_player(fighter).get_playing_speed(), 1.0, 0.001)


func test_walk_turns_at_server_bends_and_retargets_from_the_rendered_point() -> void:
	var world := _world_tree() as World
	var fighter := _token(world, "fighter") as Token
	var start := fighter.position
	_walk_delta(Vector2i(7, 4), 0.5, [{"x": 2, "y": 4}])
	fighter._advance_walk(2.5 / 4.5)
	var turn := world.grid_to_world("crypt", 2, 4)
	assert_eq(fighter.position, turn + Vector3.RIGHT * 0.5)
	var here := fighter.position
	_walk_delta(Vector2i(2, 2), 0.5)
	assert_eq(fighter.position, here)
	assert_eq(_player(fighter).current_animation, "walk")
	fighter._advance_walk(0.25)
	assert_almost_eq(fighter.position.distance_to(here), 0.5, 0.0001)
	fighter._advance_walk(1.0)
	assert_eq(fighter.position, start)
	assert_false(fighter.walking())


func test_walk_one_square_then_restart_drops_the_old_walker() -> void:
	var world := _world_tree() as World
	var fighter := _token(world, "fighter") as Token
	_walk_delta(Vector2i(3, 2), 1.0)
	assert_eq(_player(fighter).current_animation, "walk")
	fighter._advance_walk(0.5)
	assert_true(fighter.walking())
	fighter._advance_walk(0.5)
	assert_false(fighter.walking())
	assert_eq(fighter.position, world.grid_to_world("crypt", 3, 2))
	_walk_delta(Vector2i(10, 2), 1.0)
	fighter._advance_walk(0.2)
	Table.expect_restart()
	Table.set_scene(SceneFixtures.scene(CRYPT))
	assert_false(is_instance_valid(fighter))
	var fresh := _token(world, "fighter") as Token
	assert_false(fresh.walking())
	assert_eq(fresh.position, world.grid_to_world("crypt", 2, 2))


func test_two_diagonal_steps_walk_and_three_run() -> void:
	var world := _world_tree() as World
	var fighter := _token(world, "fighter") as Token
	_walk_delta(Vector2i(4, 4), 1.0)
	assert_eq(fighter._player.current_animation, "walk")
	_walk_delta(Vector2i(5, 5), 1.0)
	assert_eq(fighter._player.current_animation, "run")
	fighter._player.advance(0.25)
	var phase := fighter._player.current_animation_position
	_walk_delta(Vector2i(6, 5), 1.0)
	assert_almost_eq(fighter._player.current_animation_position, phase, 0.001)


func test_combat_travel_holds_attacks_until_the_monster_arrives() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting.mode = "COMBAT"
	fighting.entities.append(SKELETON.duplicate())
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree() as World
	var monster := _token(world, "skeleton") as Token
	Table.apply_diffs([{"kind": "EntityMoved", "entityId": "skeleton",
		"fromX": 8, "fromY": 6, "x": 4, "y": 6,
		"walk": {"secondsPerUnit": 1.0, "via": [{"x": 7, "y": 6}, {"x": 6, "y": 6}, {"x": 5, "y": 6}]}}])
	Clock.mark(func() -> void: Table.strike.emit("skeleton", "fighter", true, 0))
	await wait_process_frames(2)
	assert_true(Table.actions_held())
	Table.scene_changed.emit()
	monster._advance_walk(0.9)
	await wait_process_frames(2)
	assert_eq(monster._player.current_animation, "run")
	monster._advance_walk(1.2)
	await wait_process_frames(2)
	assert_false(Table.actions_held())
	assert_eq(monster.position, world.grid_to_world("crypt", 4, 6))
	assert_eq(monster._player.current_animation, Token.RIGHT_ATTACK)


func test_party_and_monsters_use_their_own_combat_gaits() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting.mode = "COMBAT"
	for kind in ["wolf", "bat", "brute", "goblin", "rat", "owlbear", "spider"]:
		fighting.entities.append({"id": kind, "kind": kind, "x": 2, "y": fighting.entities.size() + 2,
			"hp": 8, "maxHp": 8, "isPlayerControlled": false})
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree() as World
	for actor in fighting.entities:
		var token := _token(world, actor.id) as Token
		token.walk_to(Vector2i(4, actor.y), {"secondsPerUnit": 1.0})
		assert_eq(token._player.current_animation, "walk", actor.id)
		token.walk_to(Vector2i(6, actor.y), {"secondsPerUnit": 1.0})
		var clip := "walk" if actor.id in ["bat", "spider"] else "run"
		assert_eq(token._player.current_animation, clip, actor.id)
		assert_eq(token._player.get_animation(clip).loop_mode, Animation.LOOP_LINEAR)
		token._advance_walk(1.0)
		var expected := world.grid_to_world("crypt", 4, actor.y) + Vector3.RIGHT * 0.25
		assert_almost_eq(token.position, expected, Vector3.ONE * 0.0001, actor.id)
		token._advance_walk(1.0)
		assert_eq(token._player.current_animation, "idle")


func test_a_restart_releases_the_combat_movement_hold() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting.mode = "COMBAT"
	fighting.combat = {"activeId": "fighter", "legalMoves": []}
	Table.set_scene(SceneFixtures.scene(fighting))
	var world := _world_tree() as World
	var start := _token(world, "fighter").position
	var bend := world.grid_to_world("crypt", 4, 3)
	Table.apply_diffs([{"kind": "EntityMoved", "entityId": "fighter",
		"fromX": 2, "fromY": 2, "x": 7, "y": 4,
		"walk": {"secondsPerUnit": 1.0, "via": [{"x": 4, "y": 3}]}}])
	await wait_process_frames(2)
	assert_true(Table.actions_held())
	assert_true(world.rig.decision_points.has(start))
	assert_true(world.rig.decision_points.has(bend))
	Table.expect_restart()
	Table.set_scene(SceneFixtures.scene(CRYPT))
	await wait_process_frames(2)
	assert_false(Table.actions_held())
	assert_eq(_token(world, "fighter").position, start)


func test_opening_combat_replaces_a_walk_with_the_short_combat_slide() -> void:
	var world := _world_tree() as World
	var fighter := _token(world, "fighter") as Token
	_walk_delta(Vector2i(10, 2), 1.0)
	fighter._advance_walk(0.5)
	var fighting := Table.scene.duplicate(true)
	fighting.mode = "COMBAT"
	Table.set_scene(fighting)
	assert_false(fighter.walking())
	assert_true(fighter._tween.is_running())
	fighter._tween.custom_step(0.8)
	assert_eq(fighter.position, world.grid_to_world("crypt", 10, 2))
	assert_eq(_player(fighter).current_animation, "idle")
