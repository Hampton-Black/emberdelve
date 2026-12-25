extends GutTest
const SceneFixtures := preload("res://test/scene_fixtures.gd")

## Floor geometry, fixed wear, lighting groups, and the roomId rebuild guard.

const RoomScript := preload("res://world/room.gd")

const CRYPT := {
	"roomId": "crypt", "width": 12, "height": 12,
	"floorType": "STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
	"mode": "EXPLORATION", "combat": null,
	"props": [],
	"entities": [{"id": "fighter", "kind": "fighter", "name": "Roderick", "x": 2, "y": 2,
		"hp": 12, "maxHp": 12, "isPlayerControlled": true}],
}


func before_each() -> void:
	Table.reset()
	Table.set_scene(SceneFixtures.scene(CRYPT))


func _world_tree() -> Node3D:
	var packed: PackedScene = load("res://world/world.tscn")
	assert_not_null(packed, "world.tscn")
	if packed == null:
		return Node3D.new()
	var world: Node3D = packed.instantiate()
	add_child_autofree(world)
	return world


func _world_with_scene(scene_dict: Dictionary) -> Node3D:
	Table.set_scene(scene_dict)
	return _world_tree()


func _room() -> Node3D:
	return _world_tree().get_node("Room") as Node3D


func test_clearing_has_a_continuous_bank_and_its_own_sun() -> void:
	var view := CRYPT.duplicate(true)
	view.merge({"roomId": "clearing", "width": 9, "height": 8,
			"lighting": "DAYLIGHT", "floorType": "GRASS", "wallType": "THICKET"}, true)
	var world := _world_with_scene(SceneFixtures.scene(view)) as World
	var room := world.get_node("Room")
	var clearing := room.get_node("Floor/Clearing")
	var ground := clearing.get_node("Hill_8x8x2") as MeshInstance3D
	assert_almost_eq(ground.get_aabb().end.y * ground.scale.y + ground.position.y, 0.0, 0.01)
	if ResourceLoader.exists(clearing.KIT + "Hill_8x8x2_Color1.gltf"):
		assert_true(ground.mesh is ArrayMesh)
	assert_true(clearing.get_node("Sun") is DirectionalLight3D)
	assert_true(room.get_node("Lighting/DAYLIGHT").visible)
	for group in ["Walls", "Corners", "Torches", "Textiles"]:
		assert_eq(room.get_node(group).get_child_count(), 0, group)
	assert_true(world.backdrop.floors.is_empty())
	var bank := clearing.get_node("Bank")
	assert_eq(bank.get_child_count(), 2 * (9 + 8))
	for eye in [Vector3(1, 1, 1), Vector3(-1, 1, 1), Vector3(-1, 1, -1), Vector3(1, 1, -1)]:
		room.set_wall_view(world.current_floor_rect(), eye)
		var lowered := 0
		for span: Node3D in bank.get_children():
			if span.scale.y < 1.0:
				lowered += 1
			assert_gt(span.scale.y, 0.5, "The stones stay visible")
		assert_gt(lowered, 0)
		assert_lt(lowered, bank.get_child_count())
	Table.scene_changed.emit()
	assert_same(clearing, room.get_node("Floor/Clearing"), "Chrome refresh keeps the same clearing")
	view.width = 10
	view.lighting = "MOONLIT"
	Table.set_scene(SceneFixtures.scene(view))
	assert_eq(room.get_node("Floor/Clearing/Bank").get_child_count(), 2 * (10 + 8))
	assert_true(room.get_node("Floor/Clearing/Moon") is DirectionalLight3D)
	assert_true(room.get_node("Lighting/MOONLIT").visible)
	assert_false(room.get_node("Lighting/DAYLIGHT").visible)
	Table.set_scene(SceneFixtures.scene(CRYPT))
	assert_true(world.find_children("*", "DirectionalLight3D", true, false).is_empty())
	assert_gt(room.get_node("Walls").get_child_count(), 0)


func test_hash32_matches_three_js_fnv1a() -> void:
	# assets.ts:183 — unsigned FNV-1a, the seed every tile and wall segment is picked from.
	assert_eq(RoomScript.hash32("crypt:floor:0,0"), 173827589)
	assert_eq(RoomScript.hash32("crypt:wall:0"), 515785017)
	assert_eq(RoomScript.hash32("a"), 3826002220)
	assert_eq(RoomScript.hash32(""), 2166136261)
	assert_eq(RoomScript.hash32("room-7:floor:3,4"), 1475472425)


# The played entrance has one candle group. The old floor added another 191.
func _entrance() -> Dictionary:
	var path := ProjectSettings.globalize_path("res://../server/src/test/resources/sessions/tiled-entrance.jsonl")
	var log_file := FileAccess.open(path, FileAccess.READ)
	log_file.get_line() # SessionStarted
	var room: Dictionary = JSON.parse_string(log_file.get_line())["rooms"][0]
	room["props"] = room.props.filter(func(p): return not p.hidden)
	room["entities"] = CRYPT.entities.duplicate(true)
	room.entities[0].merge(room.startPositions.party[0], true)
	room["mode"] = "EXPLORATION"
	return room


func test_stone_meets_the_grid_at_every_quarter_turn() -> void:
	var view := _entrance()
	var room := Room.new()
	add_child_autofree(room)
	# Allow 0.1 mm per metre for imported vertices and quarter-turn roundoff.
	const EPS := 0.0001
	for family in ["TILED", "STONE", "CRACKED_STONE"]:
		view.floorType = family
		room.build(view, "entrance")
		var turns := {}
		var bad := {}
		var tiles := room.get_node("Floor").get_children()
		assert_eq(tiles.size(), 240)
		for i in tiles.size():
			var tile := tiles[i] as Node3D
			var path := String(tile.get_meta("floor_variant")).get_file()
			var box := MeshProp.aabb_of(tile)
			var centre := Grid.to_world(i % 15, floori(i / 15.0), Vector2i(15, 16))
			var surface := tile.transform * Vector3(0, 0.05, 0)
			if (path not in ["floor_tile_small", "floor_tile_small_broken_A", "floor_tile_small_broken_B"]
					or surface.distance_to(centre) > EPS or absf(box.end.y) > EPS
					or absf(box.size.x - 1) > EPS or absf(box.size.z - 1) > EPS):
				bad[path] = box
			turns[roundi(tile.rotation.y / (PI / 2.0)) % 4] = true
		assert_eq(bad, {}, family)
		assert_eq(turns.size(), 4, family)


func test_entrance_picks_and_candles_come_from_the_room() -> void:
	var view := _entrance()
	var world := _world_with_scene(SceneFixtures.scene(view)) as World
	await wait_process_frames(2)
	var candles := world.get_node("Props/entrance/scenery-0") as Node3D
	assert_eq(candles.get_meta("mesh_path"), "ruins/Candles_1")
	assert_almost_eq(MeshProp.aabb_of(candles).position.y, 0.0, 0.0001)
	assert_eq(world.get_node("Tokens/fighter").position, world.grid_to_world("entrance", 12, 1))
	var rig := world.rig
	for corner in 4:
		for dx in [0.49, 0.51]:
			var hit := world.grid_to_world("entrance", 6, 8) + Vector3.RIGHT * float(dx)
			var picked := world.pick_at(rig.unproject_position(hit))
			assert_eq(picked.square, Vector2i(6 if dx < 0.5 else 7, 8))
		for wall in world.get_node("Room/Walls").get_children():
			if wall.has_meta("exit_id"):
				var centre := MeshProp.aabb_of(wall).get_center()
				assert_eq(world.pick_at(rig.unproject_position(centre)).target_id, wall.get_meta("exit_id"))
		rig.rotate_by(1)
		rig._process(1.0)
	view.props = view.props.filter(func(p): return p.id != "scenery-0")
	var bare := _world_with_scene(SceneFixtures.scene(view))
	assert_false(bare.has_node("Props/entrance/scenery-0"))


func test_stone_sits_between_tiled_and_cracked() -> void:
	var room := Room.new()
	add_child_autofree(room)
	var previous := -1
	for family in ["TILED", "STONE", "CRACKED_STONE"]:
		var view := CRYPT.duplicate(true)
		view.floorType = family
		room.build(view, "crypt")
		var mix := _floor_mix(room)
		assert_eq(mix.total, 144)
		assert_gt(_worn_count(mix), previous, family)
		previous = _worn_count(mix)


func test_wear_groups_at_damaged_edges_and_survives_a_crossing() -> void:
	var view := _entrance()
	var size := Vector2i(15, 16)
	var room := Room.new()
	add_child_autofree(room)
	for family in ["TILED", "STONE", "CRACKED_STONE"]:
		view.floorType = family
		room.build(view, "entrance")
		var before := _paving(room)
		var worn := {}
		for at in before:
			if "broken" in before[at][0]:
				worn[at] = true
		assert_has(worn, Vector2i(14, 1), "damage at the rubble")
		for at: Vector2i in worn:
			assert_false(Rect2i(Vector2i.ZERO, size).grow(-2).has_point(at), "quiet centre")
			assert_true(at + Vector2i.LEFT in worn or at + Vector2i.RIGHT in worn
				or at + Vector2i.UP in worn or at + Vector2i.DOWN in worn, "no isolated chips")
			for door in view.exits:
				assert_gt(at.distance_squared_to(Vector2i(int(door.x), int(door.y))), 2)
		var visited := view.duplicate(true)
		visited.visited = true
		visited.coveredWalls = [{"x": 1, "y": 0, "direction": "SOUTH"}]
		visited.props.reverse()
		visited.props.append({"type": "ALCOVE", "x": 14, "y": 11})
		room.build(visited, "objective")
		assert_eq(_paving(room), before)
		room.build(visited, "entrance")
		assert_eq(_paving(room), before)


func test_tomb_border_follows_the_lid_and_leaves_shared_stone_alone() -> void:
	var room := Room.new()
	add_child_autofree(room)
	var view := CRYPT.duplicate(true)
	var tomb := {"type": "SARCOPHAGUS", "x": 6, "y": 6, "rotation": 0}
	view.props = [tomb, {"type": "CONTAINER", "x": 1, "y": 1, "actions": ["take"]}]
	var size := Vector2i(12, 12)
	var border := RoomScript._tomb_border(view, size)
	assert_eq(border.size(), 12)
	assert_has(border, Vector2i(6, 4))
	assert_false(border.has(Vector2i(4, 6)))
	assert_false(border.has(Vector2i(6, 6)))
	room.build(view, "crypt")
	for tile in room.get_node("Floor").get_children():
		var at := Grid.to_square(tile.position, size)
		var mesh := room._meshes(tile).front() as MeshInstance3D
		assert_eq(mesh.get_surface_override_material(0) != null, at in border, str(at))
	view.props.pop_back()
	assert_eq(RoomScript._tomb_border(view, size), border)
	tomb.rotation = 90
	border = RoomScript._tomb_border(view, size)
	assert_has(border, Vector2i(4, 6))
	assert_false(border.has(Vector2i(6, 4)))
	tomb.hidden = true
	assert_true(RoomScript._tomb_border(view, size).is_empty())
	tomb.hidden = false
	tomb.x = 1
	assert_true(RoomScript._tomb_border(view, size).is_empty())


func _paving(room: Room) -> Dictionary:
	var result := {}
	for tile in room.get_node("Floor").get_children():
		var at := Grid.to_square(tile.position, Vector2i(15, 16))
		result[at] = [tile.get_meta("floor_variant"), tile.transform]
	return result


func test_lighting_group_visibility_follows_the_preset() -> void:
	var room := _room()
	var lighting := room.get_node_or_null("Lighting")
	assert_not_null(lighting, "Room/Lighting")
	if lighting == null:
		return
	assert_true(lighting.get_node("TORCHLIT").visible, "crypt hello is TORCHLIT")
	assert_false(lighting.get_node("BRAZIERLIT").visible)
	assert_false(lighting.get_node("DIM").visible)
	assert_false(lighting.get_node("DARK").visible)

	var braziers := CRYPT.duplicate(true)
	braziers["lighting"] = "BRAZIERLIT"
	Table.set_scene(SceneFixtures.scene(braziers))
	assert_true(lighting.get_node("BRAZIERLIT").visible)
	assert_false(lighting.get_node("TORCHLIT").visible)
	assert_false(lighting.get_node("DIM").visible)
	assert_false(lighting.get_node("DARK").visible)

	var dim := CRYPT.duplicate(true)
	dim["lighting"] = "DIM"
	Table.set_scene(SceneFixtures.scene(dim))
	assert_true(lighting.get_node("DIM").visible)
	assert_false(lighting.get_node("TORCHLIT").visible)
	assert_false(lighting.get_node("BRAZIERLIT").visible)
	assert_false(lighting.get_node("DARK").visible)

	var dark := CRYPT.duplicate(true)
	dark["lighting"] = "DARK"
	Table.set_scene(SceneFixtures.scene(dark))
	assert_true(lighting.get_node("DARK").visible)
	assert_false(lighting.get_node("TORCHLIT").visible)
	assert_false(lighting.get_node("BRAZIERLIT").visible)
	assert_false(lighting.get_node("DIM").visible)


func test_rebuild_is_skipped_when_room_id_is_unchanged() -> void:
	var room := _room()
	var tiles := _floor_roots(room)
	assert_gt(tiles.size(), 0, "a built room has floor tiles")
	if tiles.is_empty():
		return
	var kept: int = tiles[0].get_instance_id()
	var moved := CRYPT.duplicate(true)
	moved["entities"][0]["x"] = 5
	Table.set_scene(SceneFixtures.scene(moved))
	var after := _floor_roots(room)
	assert_eq(after.size(), tiles.size(), "entity motion must not relayout the floor")
	assert_eq(after[0].get_instance_id(), kept,
		"the same MeshInstance3Ds stay; rebuild would mint new ids")


func test_floor_tiles_instance_the_kaykit() -> void:
	var room := _room()
	var tiles := _floor_roots(room)
	assert_gt(tiles.size(), 0)
	if tiles.is_empty():
		return
	var meshes := 0
	for tile in tiles:
		meshes += _mesh_count(tile)
		var variant := String(tile.get_meta("floor_variant"))
		assert_true("kaykit_dungeon" in variant, variant)
	assert_gt(meshes, 0, "KayKit floor glTFs must instance")


func test_a_generated_room_uses_its_own_floor_and_lights() -> void:
	# Live `./gradlew run --args='--generate 7'` dumped:
	# generated-7  13x15  STONE / STONE / DIM  — not the crypt's surfaces.
	var generated := CRYPT.duplicate(true)
	generated["roomId"] = "generated-7"
	generated["width"] = 13
	generated["height"] = 15
	generated["floorType"] = "STONE"
	generated["wallType"] = "STONE"
	generated["lighting"] = "DIM"
	Table.set_scene(SceneFixtures.scene(generated))
	var room := _room()
	var mix := _floor_mix(room)
	assert_eq(mix["total"], 195)
	assert_true(_is_kaykit_floor(mix), "generated rooms use the same KayKit floor")
	assert_gt(_worn_count(mix), 0)
	assert_gt(int(mix.get("floor_tile_small", 0)), _worn_count(mix))
	var lighting: Node = room.get_node("Lighting")
	assert_true(lighting.get_node("DIM").visible)
	assert_false(lighting.get_node("TORCHLIT").visible)
	assert_false(lighting.get_node("DARK").visible)


func test_dark_rooms_carry_no_wall_torch_lights() -> void:
	var dark := CRYPT.duplicate(true)
	dark["roomId"] = "dark-crypt"
	dark["lighting"] = "DARK"
	Table.set_scene(SceneFixtures.scene(dark))
	var room := _room()
	assert_eq(_omni_count(room), 0, "DARK is unlit walls, not dim torches")


## The crypt. Its fires are the braziers, which are props; the walls carry nothing, not even an
## unlit bracket. The air is TORCHLIT's — the same Environment, so the ambient judged on the
## crypt's contact sheets is one number and not two copies of it.
func test_brazierlit_rooms_have_no_wall_torches_and_torchlit_air() -> void:
	var braziers := CRYPT.duplicate(true)
	braziers["lighting"] = "BRAZIERLIT"
	Table.set_scene(SceneFixtures.scene(braziers))
	var room := _room()
	assert_eq(_omni_count(room), 0, "the fires stand on the floor, not on the walls")
	assert_eq(room.get_node("Torches").get_child_count(), 0, "no brackets either")
	var lighting: Node = room.get_node("Lighting")
	var own := (lighting.get_node("BRAZIERLIT/WorldEnvironment") as WorldEnvironment).environment
	var torchlit: Environment = lighting.get_node("TORCHLIT/WorldEnvironment").get_meta("authored")
	assert_not_null(own, "BRAZIERLIT's environment is the active one")
	assert_same(own, torchlit)


func test_torchlit_rooms_light_the_walls() -> void:
	var room := _room()
	var lights := _omni_count(room)
	assert_gt(lights, 0, "a generated TORCHLIT room is not an unlit void")
	assert_lte(lights, 10, "MAX_TORCH_LIGHTS")


func test_rebuild_fires_snaps_wall_torches_to_the_new_preset() -> void:
	var room := _room()
	await wait_frames(2)
	assert_gt(_omni_count(room), 0, "setup: TORCHLIT has wall fires")
	var view: Dictionary = Table.room().duplicate(true)
	view["lighting"] = "DARK"
	room.rebuild_fires(view, "crypt")
	assert_eq(_omni_count(room), 0, "DARK carries no wall-torch lights")
	assert_gt(room.get_node("Torches").get_child_count(), 0, "its brackets hang cold")


func test_carved_walls_differ_from_stone_in_geometry() -> void:
	# Task 17 left wallType unread because Three.js did. KayKit finally has the
	# pieces to honour it: cracked, broken, windows — not the same slab. Nothing with a
	# passage through it; those are exits, and exits are placed, not hashed.
	var stone := CRYPT.duplicate(true)
	stone["wallType"] = "STONE"
	Table.set_scene(SceneFixtures.scene(stone))
	var stone_mix := _wall_mix(_room())

	var carved := CRYPT.duplicate(true)
	carved["wallType"] = "CARVED"
	Table.set_scene(SceneFixtures.scene(carved))
	var carved_mix := _wall_mix(_room())

	assert_gt(stone_mix["total"], 0.0)
	assert_eq(stone_mix["total"], carved_mix["total"], "same perimeter, different faces")
	assert_ne(_mix_signature(stone_mix), _mix_signature(carved_mix),
		"CARVED is not STONE under another name")
	assert_gt(int(stone_mix.get("wall", 0)), int(carved_mix.get("wall", 0)),
		"STONE is mostly plain wall")
	var carved_worked := _worked(carved_mix)
	var stone_worked := _worked(stone_mix)
	assert_gt(carved_worked, stone_worked, "CARVED spends its weight on worked faces")


func test_the_room_has_no_sun() -> void:
	var room := _room()
	var stack: Array[Node] = [room]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		assert_false(node is DirectionalLight3D, "a sun in a crypt undoes M0")
		for child in node.get_children():
			stack.append(child)


func test_a_neighbour_is_built_as_geometry_with_no_lights_and_no_props() -> void:
	var world := _world_with_scene({
		"roomId": "crypt", "mode": "EXPLORATION", "entities": [], "combat": null,
		"rooms": [
			{"roomId": "crypt", "width": 12, "height": 12,
				"floorType": "CRACKED_STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "originX": 0.0, "originZ": 0.0, "visited": true,
				"exits": [{"id": "door-north", "x": 6, "y": 11,
					"direction": "NORTH", "toRoomId": "gallery"}]},
			{"roomId": "gallery", "width": 10, "height": 16,
				"floorType": "TILED", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "exits": [], "originX": 0.5, "originZ": -14.5, "visited": false},
		],
	})
	await wait_frames(2)

	var neighbour := world.get_node_or_null("Neighbours/gallery")
	assert_not_null(neighbour, "the room beyond the door should be built")
	if neighbour == null:
		return

	# Spec §8b: geometry only. A lit neighbour is a room the narrator has never been told about
	# and will describe wrongly; MAX_TORCH_LIGHTS is also a per-room budget.
	var lights := 0
	for node in neighbour.find_children("*", "Light3D", true, false):
		lights += 1
	assert_eq(lights, 0, "a neighbour carries no torches")


func test_the_neighbour_is_registered_where_the_server_put_it() -> void:
	var world := _world_with_scene({
		"roomId": "crypt", "mode": "EXPLORATION", "entities": [], "combat": null,
		"rooms": [
			{"roomId": "crypt", "width": 12, "height": 12,
				"floorType": "CRACKED_STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "exits": [], "originX": 0.0, "originZ": 0.0, "visited": true},
			{"roomId": "gallery", "width": 10, "height": 16,
				"floorType": "TILED", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "exits": [], "originX": 0.5, "originZ": -14.5, "visited": false},
		],
	})
	await wait_frames(2)

	assert_eq(world.room_origin("gallery"), Vector3(0.5, 0.0, -14.5))


func test_the_only_hole_in_the_wall_is_the_way_out() -> void:
	# Playtest 2026-09-06: the CARVED mix carried wall_gated and wall_doorway, so the crypt
	# grew openings that led nowhere and the real door was one of several.
	var crypt := CRYPT.duplicate(true)
	crypt["wallType"] = "CARVED"
	crypt["exits"] = [{"id": "door-north", "x": 6, "y": 11,
		"direction": "NORTH", "toRoomId": "gallery"}]
	Table.set_scene(SceneFixtures.scene(crypt))
	var mix := _wall_mix(_room())

	assert_eq(int(mix.get("wall_gated", 0)), 0, "a barred gate is a way out that is not one")
	assert_eq(int(mix.get("wall_doorway", 0)), 1, "one doorway, and it is the exit")
	assert_eq(mix["total"], 48.0, "cutting the doorway does not drop a segment")


func test_a_room_with_no_exits_has_no_doorway_at_all() -> void:
	var sealed := CRYPT.duplicate(true)
	sealed["roomId"] = "sealed"
	sealed["wallType"] = "CARVED"
	sealed["exits"] = []
	Table.set_scene(SceneFixtures.scene(sealed))
	assert_eq(int(_wall_mix(_room()).get("wall_doorway", 0)), 0)


func test_the_doorway_is_cut_in_the_wall_the_exit_faces() -> void:
	var crypt := CRYPT.duplicate(true)
	crypt["wallType"] = "CARVED"
	crypt["exits"] = [{"id": "door-north", "x": 6, "y": 11,
		"direction": "NORTH", "toRoomId": "gallery"}]
	Table.set_scene(SceneFixtures.scene(crypt))
	var room := _room()
	var doorway := _segment_named(room, "wall_doorway")
	assert_not_null(doorway, "the exit's segment")
	if doorway == null:
		return
	# North wall of a 12x12 at the origin is z = -6; the door is column 6, x = 0.5.
	assert_almost_eq(doorway.position.x, 0.5, 0.001)
	assert_almost_eq(doorway.position.z, -6.0, 0.001)


func test_a_neighbour_is_dark_stone_not_a_second_lit_room() -> void:
	# Playtest 2026-09-06: withholding the torches was not enough — the ambient still lifted
	# the kit textures far enough to read, so the gallery looked like somewhere already visited.
	var world := _world_with_scene({
		"roomId": "crypt", "mode": "EXPLORATION", "entities": [], "combat": null,
		"rooms": [
			{"roomId": "crypt", "width": 12, "height": 12,
				"floorType": "CRACKED_STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "originX": 0.0, "originZ": 0.0, "visited": true,
				"exits": [{"id": "door-north", "x": 6, "y": 11,
					"direction": "NORTH", "toRoomId": "gallery"}]},
			{"roomId": "gallery", "width": 10, "height": 16,
				"floorType": "TILED", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "originX": 0.0, "originZ": -14.0, "visited": false,
				"exits": [{"id": "door-south", "x": 5, "y": 0,
					"direction": "SOUTH", "toRoomId": "crypt"}]},
		],
	})
	await wait_frames(2)
	var neighbour := world.get_node_or_null("Neighbours/gallery")
	assert_not_null(neighbour, "Neighbours/gallery")
	if neighbour == null:
		return

	var painted := 0
	for mesh in neighbour.find_children("*", "MeshInstance3D", true, false):
		var mat := mesh.material_override as StandardMaterial3D
		assert_not_null(mat, "every surface is overridden, or the kit texture shows through")
		if mat == null:
			continue
		painted += 1
		assert_eq(mat.shading_mode, BaseMaterial3D.SHADING_MODE_UNSHADED,
			"shaded, the crypt's torches would light the far room as you walked up to it")
		assert_lt(mat.albedo_color.get_luminance(), 0.1, "a room you have not been in is dark")
		assert_gt(mat.albedo_color.get_luminance(), 0.0, "and stone, not a hole in the render")
	assert_gt(painted, 0, "the neighbour has surfaces to darken")

	# The live room is untouched by any of that.
	for mesh in (world.get_node("Room") as Node3D).find_children(
			"*", "MeshInstance3D", true, false):
		var mat := mesh.material_override as StandardMaterial3D
		if mat != null:
			assert_ne(mat.albedo_color, RoomScript.UNLIT_TINT,
				"the room the party is standing in keeps its own surfaces")


func test_a_neighbour_gives_up_the_segments_the_server_named_and_no_others() -> void:
	# The gallery's south wall is coplanar with the crypt's north one — the server lines the
	# doors up, which puts both perimeters on one plane. Two walls fighting for one depth showed
	# up in play as texture noise across the seam, and as a door with two ring handles. Here the
	# crypt is the entrance and owns the plane, so `coveredWalls` names the gallery's whole south
	# run; every other segment of its perimeter is its own to draw.
	var world := _world_with_scene(_two_rooms("crypt"))
	await wait_frames(2)
	var neighbour := world.get_node_or_null("Neighbours/gallery") as Node3D
	assert_not_null(neighbour, "Neighbours/gallery")
	if neighbour == null:
		return

	var mix := _wall_mix(neighbour)
	assert_eq(int(mix.get("wall_doorway", 0)), 0,
		"the room you are standing in hangs the door; the room beyond leaves it alone")
	assert_eq(mix["total"], 42.0,
		"ten segments given up — the run the crypt covers, its own doorway among them")

	# And nothing of the neighbour stands on the shared plane at all. The gallery is north of
	# the crypt, so its remaining walls are all further out than z = -6.
	assert_eq(_segments_on_plane(neighbour, Vector3.AXIS_Z, -6.0), [] as Array,
		"a segment on the crypt's north wall plane would fight it for depth")


func _worked(mix: Dictionary) -> int:
	return (int(mix.get("wall_cracked", 0))
		+ int(mix.get("wall_broken", 0))
		+ int(mix.get("wall_window_open", 0)))


func _segment_named(room: Node, variant: String) -> Node3D:
	var holder: Node = room.get_node_or_null("Walls")
	if holder == null:
		return null
	for child in holder.get_children():
		if child.has_meta("wall_variant") \
				and String(child.get_meta("wall_variant")).get_file().get_basename() == variant:
			return child as Node3D
	return null


func _omni_count(root: Node) -> int:
	var n := 0
	var stack: Array[Node] = [root]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		if node is OmniLight3D:
			n += 1
		for child in node.get_children():
			stack.append(child)
	return n


func _mesh_count(root: Node) -> int:
	var n := 0
	var stack: Array[Node] = [root]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		if node is MeshInstance3D:
			n += 1
		for child in node.get_children():
			stack.append(child)
	return n


func _floor_mix(room: Node) -> Dictionary:
	var counts := {"total": 0}
	for tile in _floor_roots(room):
		var variant := String(tile.get_meta("floor_variant"))
		var key := variant.get_file().get_basename()
		counts[key] = int(counts.get(key, 0)) + 1
		counts["total"] = int(counts["total"]) + 1
	return counts


func _wall_mix(room: Node) -> Dictionary:
	var counts := {"total": 0}
	var holder: Node = room.get_node_or_null("Walls")
	if holder == null:
		return counts
	for child in holder.get_children():
		var key := ""
		if child.has_meta("wall_variant"):
			key = String(child.get_meta("wall_variant")).get_file().get_basename()
		else:
			key = String(child.name)
		counts[key] = int(counts.get(key, 0)) + 1
		# Total is length in squares. The surround leaves a one-square opening.
		counts["total"] += child.width - (1.0 if key == "frame" else 0.0)
	return counts


func _is_kaykit_floor(mix: Dictionary) -> bool:
	for key in mix.keys():
		if key == "total":
			continue
		if not String(key).begins_with("floor_"):
			return false
	return int(mix.get("total", 0)) > 0


func _worn_count(mix: Dictionary) -> int:
	var n := 0
	for key in mix.keys():
		var piece := String(key)
		if "broken" in piece or "dirt" in piece or "rocks" in piece:
			n += int(mix[key])
	return n


func _mix_signature(mix: Dictionary) -> String:
	var keys: Array = mix.keys()
	keys.sort()
	var parts: PackedStringArray = []
	for key in keys:
		if key == "total":
			continue
		parts.append("%s=%d" % [key, mix[key]])
	return ",".join(parts)


func _floor_roots(room: Node) -> Array[Node]:
	var found: Array[Node] = []
	var stack: Array[Node] = [room]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		if node.has_meta("floor_variant"):
			found.append(node)
			continue
		for child in node.get_children():
			stack.append(child)
	return found


func test_the_render_level_is_lit_here_dim_where_you_have_been_black_where_you_have_not() -> void:
	# One policy function, so switching visited rooms from DIM to LIT is one line in one place.
	assert_eq(RoomScript.level_for({"roomId": "crypt", "visited": true}, "crypt"),
		RoomScript.Level.LIT, "the room the party is standing in")
	assert_eq(RoomScript.level_for({"roomId": "gallery", "visited": true}, "crypt"),
		RoomScript.Level.DIM, "somewhere they have been and left")
	assert_eq(RoomScript.level_for({"roomId": "vault", "visited": false}, "crypt"),
		RoomScript.Level.BLACK, "somewhere they have only seen through a door")


## The crypt and the gallery, with the party in whichever one is named. Both visited unless
## `unseen` says otherwise — the shape GameEngine.scene() ships once you have crossed once.
##
## `coveredWalls` is what `Rooms.coveredWalls()` answers for this pair: the crypt is the entrance
## and owns the plane the two share, so the gallery's whole south run is left to it. Both sides of
## the wire, so the fixture cannot quietly disagree with the server about who draws what.
func _two_rooms(current: String, unseen: Array = []) -> Dictionary:
	return {
		"roomId": current, "mode": "EXPLORATION", "entities": [], "combat": null,
		"rooms": [
			{"roomId": "crypt", "width": 12, "height": 12,
				"floorType": "CRACKED_STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "originX": 0.0, "originZ": 0.0,
				"visited": not ("crypt" in unseen), "coveredWalls": [],
				"exits": [{"id": "door-north", "x": 6, "y": 11,
					"direction": "NORTH", "toRoomId": "gallery"}]},
			{"roomId": "gallery", "width": 10, "height": 16,
				"floorType": "TILED", "wallType": "CARVED", "lighting": "TORCHLIT",
				"props": [], "originX": 0.0, "originZ": -14.0,
				"visited": not ("gallery" in unseen), "coveredWalls": SceneFixtures.south_run(10),
				"exits": [{"id": "door-south", "x": 5, "y": 0,
					"direction": "SOUTH", "toRoomId": "crypt"}]},
		],
	}


## Probe both halves of every square. Returns can end half a square from
## the seam. Each half must be covered exactly once, except at an open leaf.
func _segments_on_plane(room: Node, axis: Vector3.Axis, plane: float) -> Array:
	var found: Array = []
	for bay: WallBay in room.get_node("Walls").get_children():
		if not is_equal_approx(bay.position[axis], plane):
			continue
		var mid := bay.position.x if axis == Vector3.AXIS_Z else bay.position.z
		for half in int(bay.width * 2):
			var probe := mid - bay.width * 0.5 + 0.25 + half * 0.5
			if bay.get_meta("wall_variant") == "frame" and absf(probe - mid) < 0.5:
				continue
			found.append(probe)
	found.sort()
	return found


## A west-to-east chain of three 4x4 rooms, the party in the entrance. `Rooms.origins()` puts
## them at x = 0, 4 and 8; `Rooms.coveredWalls()` gives each of the two rooms beyond the entrance
## its whole west run, because the room nearer the entrance owns every plane.
func _three_rooms() -> Dictionary:
	var chain: Array = []
	var ids := ["a-entrance", "b-middle", "c-far"]
	for i in 3:
		var exits: Array = []
		if i > 0:
			exits.append({"id": "%s-back" % ids[i], "x": 0, "y": 1 + i,
				"direction": "WEST", "toRoomId": ids[i - 1]})
		if i < 2:
			exits.append({"id": "%s-on" % ids[i], "x": 3, "y": 1 + i,
				"direction": "EAST", "toRoomId": ids[i + 1]})
		var covered: Array = []
		if i > 0:
			for y in 4:
				covered.append({"x": 0, "y": y, "direction": "WEST"})
		chain.append({"roomId": ids[i], "width": 4, "height": 4,
			"floorType": "STONE", "wallType": "STONE", "lighting": "DARK",
			"props": [], "originX": float(i * 4), "originZ": 0.0, "visited": true,
			"coveredWalls": covered, "exits": exits})
	return {"roomId": "a-entrance", "mode": "EXPLORATION", "entities": [], "combat": null,
		"rooms": chain}


func test_the_wall_between_two_rooms_the_party_is_in_neither_of_is_still_there() -> void:
	# Found reviewing emberdelve-xgg.4 and latent while M3 ships two rooms. Omitting by direction
	# dropped a whole run for every room but the current one, so in a chain the middle and far
	# rooms each left their mutual wall to the other and it went missing entirely. Ownership by
	# distance from the entrance has exactly one room answering for each plane.
	var world := _world_with_scene(_three_rooms())
	await wait_frames(2)
	var middle := world.get_node_or_null("Neighbours/b-middle") as Node3D
	var far := world.get_node_or_null("Neighbours/c-far") as Node3D
	assert_not_null(middle, "Neighbours/b-middle")
	assert_not_null(far, "Neighbours/c-far")
	if middle == null or far == null:
		return

	# The plane the two share stands at x = 6, between rooms centred on 4 and 8.
	var seam: Array = _segments_on_plane(middle, Vector3.AXIS_X, 6.0) \
		+ _segments_on_plane(far, Vector3.AXIS_X, 6.0)
	seam.sort()
	assert_eq(seam, [-1.75, -1.25, 0.25, 0.75, 1.25, 1.75] as Array,
		"the middle room draws its east wall; only its own doorway's square is an opening")


func test_a_neighbour_keeps_the_perimeter_that_overhangs_the_shared_run() -> void:
	# emberdelve-5sc, seen from the gallery. The crypt is twelve wide and the gallery ten, so a
	# whole-run omission takes the two crypt segments that stick out past the gallery with it —
	# and a hole in a wall is a way out. The crypt is the entrance, owns the plane, and is told
	# it covers nothing, so it draws the run whether or not anyone is standing in it.
	var world := _world_with_scene(_two_rooms("gallery"))
	await wait_frames(2)
	var crypt := world.get_node_or_null("Neighbours/crypt") as Node3D
	assert_not_null(crypt, "Neighbours/crypt")
	if crypt == null:
		return

	var on_the_seam := _segments_on_plane(crypt, Vector3.AXIS_Z, -6.0)
	assert_true(-5.75 in on_the_seam, "no hole at the crypt's north-west corner")
	assert_true(5.75 in on_the_seam, "no hole at the crypt's north-east corner")
	assert_eq(on_the_seam.size(), 22,
		"the whole north run but the door's own square, which the gallery hangs")
	assert_eq(_wall_mix(crypt)["total"], 47.0,
		"nothing else of the crypt's perimeter is given up")


func test_white_stripes_stay_on_the_marked_side_and_do_not_name_the_unseen_room() -> void:
	var mine := _two_rooms("crypt", ["gallery"])
	mine.rooms[0].props = [{"id": "door-north", "type": "DOOR", "x": 6, "y": 11,
		"rotation": 180, "whiteMarks": true}]
	var world := _world_with_scene(mine) as World
	var marks := world.get_node("Room/Floor/WhiteMarks") as MeshInstance3D
	var square := world.grid_to_world("crypt", 6, 11)
	assert_eq(marks.position, square)
	assert_eq(marks.mesh.get_surface_count(), 2)
	assert_false(world.has_node("Neighbours/gallery/Floor/WhiteMarks"))
	var tag: GDScript = load("res://chrome/door_tag.gd")
	var text: Dictionary = tag.words(Table.exit_by_id("door-north"))
	assert_eq(text.title, "NORTH DOOR · WHITE STRIPES")
	assert_string_contains(text.caption, "somewhere unseen")

	var next := _two_rooms("gallery")
	next.rooms[0].props = mine.rooms[0].props
	Table.set_scene(next)
	assert_false(world.has_node("Room/Floor/WhiteMarks"))
	assert_true(world.has_node("Neighbours/crypt/Floor/WhiteMarks"))
	assert_eq(tag.words(Table.exit_by_id("door-south")).title, "SOUTH DOOR")


func test_the_shared_plane_carries_one_set_of_stone_and_one_door() -> void:
	# Two walls fighting for one depth showed in play as a door with two ring handles and then
	# as noise across the seam. From either side the plane is drawn exactly once: the crypt owns
	# the stone from either side, and the room the party is in hangs the door.
	for current in ["crypt", "gallery"]:
		var world := _world_with_scene(_two_rooms(current))
		await wait_frames(2)
		var here := world.get_node("Room") as Node3D
		var there := world.get_node_or_null(
			"Neighbours/%s" % ("gallery" if current == "crypt" else "crypt")) as Node3D
		assert_not_null(there, "the other room is on the board")
		if there == null:
			return

		var seam: Array = _segments_on_plane(here, Vector3.AXIS_Z, -6.0) \
			+ _segments_on_plane(there, Vector3.AXIS_Z, -6.0)
		var seen := {}
		for x in seam:
			assert_false(seen.has(x),
				"two segments at x=%s on the shared plane, standing in the %s" % [x, current])
			seen[x] = true
		assert_eq(seam.size(), 24, "the crypt's whole north run, once, standing in the " + current)
		assert_eq(int(_wall_mix(here).get("wall_doorway", 0))
			+ int(_wall_mix(there).get("wall_doorway", 0)), 1,
			"one door hangs in the opening, standing in the " + current)
		assert_eq(int(_wall_mix(here).get("wall_doorway", 0)), 1,
			"and it is hung by the room the party is in, which is the room that can open it")


func test_a_room_you_have_left_keeps_its_surfaces_and_gives_up_its_lights() -> void:
	var world := _world_with_scene(_two_rooms("gallery"))
	await wait_frames(2)
	var left := world.get_node_or_null("Neighbours/crypt") as Node3D
	assert_not_null(left, "the crypt is still on the board after you walk out of it")
	if left == null:
		return

	for mesh in left.find_children("*", "MeshInstance3D", true, false):
		var mat := mesh.material_override as StandardMaterial3D
		if mat != null:
			assert_ne(mat.albedo_color, RoomScript.UNLIT_TINT,
				"a room you have stood in is remembered, not blacked out")
	assert_gt(_torch_count(left), 0, "the brackets stay on its walls")
	assert_eq(_omni_count(left), 0, "but nothing in it burns")
	# The budget stays per-room however far the dungeon runs: only the room the party is in
	# ever adds a light. The party's OmniLight3D is a World sibling on purpose, and is not
	# a room fire.
	var party := world.get_node_or_null("PartyLight") as OmniLight3D
	var room_lights := _omni_count(world.get_node("Room") as Node3D)
	var world_room_lights := _omni_count(world) - (1 if party != null else 0)
	assert_eq(world_room_lights, room_lights,
		"every room OmniLight3D in the world belongs to the current room")
	assert_gt(room_lights, 0, "and the current room is lit")


func _torch_count(room: Node) -> int:
	var holder := room.get_node_or_null("Torches") as Node3D
	return 0 if holder == null else holder.get_child_count()


func test_crossing_a_threshold_moves_the_camera_and_not_the_dungeon() -> void:
	var world := _world_with_scene(_two_rooms("crypt"))
	await wait_frames(2)
	assert_eq(world.room_origin("crypt"), Vector3.ZERO, "the entrance anchors the world frame")
	assert_eq(world.room_origin("gallery"), Vector3(0.0, 0.0, -14.0))

	Table.set_scene(_two_rooms("gallery"))
	await wait_frames(2)
	assert_eq(world.room_origin("crypt"), Vector3.ZERO,
		"the room you walked out of stays where it was drawn")
	assert_eq(world.room_origin("gallery"), Vector3(0.0, 0.0, -14.0),
		"and the room you walked into is not re-centred on the world origin")
	assert_not_null(world.get_node_or_null("Neighbours/crypt"),
		"the crypt is still on the board from the gallery")


func test_the_room_the_party_is_in_is_built_where_the_server_put_it() -> void:
	var world := _world_with_scene(_two_rooms("gallery"))
	await wait_frames(2)
	var here := world.get_node("Room") as Node3D

	# The gallery is 10 x 16 at (0, -14), so its south wall sits at z = -14 + 8 = -6 and the
	# door in it — square (5, 0) — at x = 5 - 5 + 0.5. Nothing about it is centred on the world
	# origin any more.
	var doorway := _segment_named(here, "wall_doorway")
	assert_not_null(doorway, "the gallery's own door back to the crypt")
	if doorway == null:
		return
	assert_almost_eq(doorway.position.x, 0.5, 0.001)
	assert_almost_eq(doorway.position.z, -6.0, 0.001)

	# Its fires burn in it, not fourteen squares south in the room it came from.
	for light in here.find_children("*", "OmniLight3D", true, false):
		var at: Vector3 = (light as Node3D).global_position
		assert_between(at.z, -22.0, -6.0, "a torch outside the room it belongs to")
		assert_between(at.x, -5.0, 5.0, "a torch outside the room it belongs to")


func test_crossing_back_finds_the_room_you_left_where_you_left_it() -> void:
	var world := _world_with_scene(_two_rooms("crypt"))
	await wait_frames(2)
	Table.set_scene(_two_rooms("gallery"))
	await wait_frames(2)
	Table.set_scene(_two_rooms("crypt"))
	await wait_frames(2)

	var here := world.get_node("Room") as Node3D
	assert_eq(int(_floor_mix(here)["total"]), 144, "the party is back in the 12x12 crypt")
	assert_gt(_omni_count(here), 0, "and it is burning again")

	var gallery := world.get_node_or_null("Neighbours/gallery") as Node3D
	assert_not_null(gallery, "the gallery stays on the board behind them")
	if gallery == null:
		return
	assert_gt(_torch_count(gallery), 0, "with its brackets")
	assert_eq(_omni_count(gallery), 0, "and its fires out")
	assert_eq(world.room_origin("gallery"), Vector3(0.0, 0.0, -14.0),
		"two crossings and nothing has moved")


func test_store_floor_and_wall_details_stay_with_the_table_on_return() -> void:
	var view := CRYPT.duplicate(true)
	var table := {"id": "bench", "appearance": "table_small", "x": 5, "y": 10, "rotation": 180}
	view.props = [{"id": "shelf", "appearance": "bookcase", "x": 3, "y": 11, "rotation": 180},
		table, {"id": "rubble", "type": "RUBBLE", "x": 0, "y": 5},
		{"id": "secret", "type": "SARCOPHAGUS", "hidden": true, "x": 7, "y": 7}]
	var size := Vector2i(12, 12)
	var feature := RoomScript._feature(view)
	assert_eq(feature.at, Vector2i(5, 10))
	assert_eq(RoomScript._boards(feature, view, size), Rect2i(3, 9, 5, 3))
	var room := Room.new()
	add_child_autofree(room)
	room.build(view, "crypt")
	var full := DirAccess.dir_exists_absolute("res://premium/runtime/environment")
	var boards := 0
	var weeds := 0
	for tile in room.get_node("Floor").get_children():
		var path := String(tile.get_meta("floor_variant"))
		var at := Grid.to_square(tile.position, size)
		if "floor_wood_" in path:
			boards += 1
			assert_eq(tile.rotation.y, 0.0)
		if "_weeds_" in path:
			weeds += 1
			assert_false(Rect2i(1, 1, 10, 10).has_point(at))
		var box := MeshProp.aabb_of(tile)
		assert_almost_eq(box.size.x, 1.0, 0.0001)
		assert_almost_eq(box.size.z, 1.0, 0.0001)
		assert_lt(box.end.y, BoardOverlay.OVERLAY_Y)
		assert_almost_eq((tile.transform * Vector3(0, 0.05, 0)).y, 0.0, 0.0001)
	assert_eq(boards, 15 if full else 0)
	assert_eq(weeds > 0, full)
	var shelf := "wall_inset_shelves_decoratedA" if full else "wall_shelves"
	assert_gt(int(_wall_mix(room).get(shelf, 0)), 0)
	view.props.reverse()
	assert_eq(RoomScript._feature(view), feature)
	view.exits = [{"direction": "NORTH", "x": 5, "y": 11, "id": "door"}]
	assert_false(RoomScript._boards(feature, view, size).has_area())
	room.build(view, "crypt")
	assert_eq(int(_wall_mix(room).get("wall_doorway", 0)), 1)
	assert_eq(int(_wall_mix(room).get(shelf, 0)), 0)


func test_shrine_rug_clears_doors_and_sits_under_the_overlay() -> void:
	var view := CRYPT.duplicate(true)
	var room := Room.new()
	add_child_autofree(room)
	var full := DirAccess.dir_exists_absolute("res://premium/runtime/environment")
	for angle in [0, 90, 180, 270]:
		view.props = [{"appearance": "shrine", "x": 5, "y": 5, "rotation": angle}]
		room.build(view, "crypt")
		var textiles := room.get_node("Textiles")
		assert_eq(textiles.get_child_count(), 1 if full else 0)
		if full:
			var box := MeshProp.aabb_of(textiles)
			assert_gt(box.end.y, 0.0)
			assert_lt(box.end.y, BoardOverlay.OVERLAY_Y)
	view.props = [{"appearance": "shrine", "x": 4, "y": 0, "rotation": 0}]
	view.exits = [{"direction": "SOUTH", "x": 5, "y": 0, "id": "door"}]
	room.build(view, "crypt")
	assert_eq(room.get_node("Textiles").get_child_count(), 0)


# Seed 158, hoard. With the fighter at (6,3), corner four used to show only a pillar.
# The same sightline in reverse hides the skeleton on the other side of the aisle.
func test_only_the_foreground_prop_fades_and_picking_stays_on_the_figure() -> void:
	var view := CRYPT.duplicate(true)
	view.roomId = "hoard"
	view.width = 15
	view.height = 13
	view.originX = 20
	view.originZ = -12
	view.entities[0].merge({"x": 6, "y": 3}, true)
	view.entities.append({"id": "enemy", "kind": "skeleton", "x": 8, "y": 3,
		"hp": 13, "maxHp": 13, "isPlayerControlled": false})
	view.props = [
		{"id": "shaft", "type": "PILLAR", "appearance": "pillar_decorated", "x": 5, "y": 2},
		{"id": "stag", "type": "STATUE", "appearance": "stag", "x": 9, "y": 2},
		{"id": "other", "type": "PILLAR", "appearance": "pillar_decorated", "x": 5, "y": 10}]
	var world := _world_with_scene(SceneFixtures.scene(view)) as World
	var props := world.get_node("Props/hoard")
	var pillar := MeshProp.meshes(props.get_node("shaft")).front() as MeshInstance3D
	var statue := MeshProp.meshes(props.get_node("stag")).front() as MeshInstance3D
	var other := MeshProp.meshes(props.get_node("other")).front() as MeshInstance3D
	var rig := world.rig
	for mode in ["EXPLORATION", "COMBAT"]:
		rig.settle(mode)
		for corner in 4:
			world._process(0.5)
			assert_eq(_fade_amount(pillar) > 0.5, corner == 3, mode + " pillar " + str(corner))
			assert_eq(_fade_amount(statue) > 0.5, corner == 0, mode + " statue " + str(corner))
			assert_eq(_fade_amount(other), 0.0)
			for id in ["fighter", "enemy"]:
				var token := world.get_node("Tokens/" + id) as Token
				var pixel := rig.unproject_position(token.body_point())
				assert_eq(world.pick_at(pixel).entity_id, id)
			var floor_pixel := rig.unproject_position(world.grid_to_world("hoard", 7, 3))
			assert_eq(world.pick_at(floor_pixel).square, Vector2i(7, 3))
			rig.rotate_by(1)
			rig._process(1.0)


func _fade_amount(mesh: MeshInstance3D) -> float:
	var mat := mesh.get_surface_override_material(0) as ShaderMaterial
	return float(mat.get_shader_parameter("fade")) if mat != null else 0.0


func test_default_perspective_reaches_the_shorter_public_bookcase_even_with_premium_installed() -> void:
	var world := _world_with_scene(SceneFixtures.scene(CRYPT)) as World
	var spec := RoomScript.Appearances.spec_for("bookcase")
	var shelf := MeshProp.make("%s/%s" % [spec.kit, spec.file], spec.height, spec.footprint)
	add_child_autofree(shelf)
	shelf.position += world.grid_to_world("crypt", 3, 1)
	var body := (world.get_node("Tokens/fighter") as Token).body_point()
	var bounds := MeshProp.aabb_of(shelf)
	assert_not_null(bounds.intersects_ray(body, body.direction_to(world.rig.global_position)))


func test_foreground_follows_the_moving_figure_and_restores_the_bookcase() -> void:
	var view := CRYPT.duplicate(true)
	view.props = [{"id": "shelf", "type": "FURNITURE", "appearance": "bookcase", "x": 3, "y": 1}]
	var world := _world_with_scene(SceneFixtures.scene(view)) as World
	var shelf := MeshProp.meshes(world.get_node("Props/crypt/shelf")).front() as MeshInstance3D
	var fighter := world.get_node("Tokens/fighter") as Token
	assert_gt(_fade_amount(shelf), 0.5, "already clear on the first frame")
	var start := fighter.position
	fighter.position = world.grid_to_world("crypt", 2, 4)
	world._process(MeshProp.FADE_SECONDS * 0.5)
	assert_between(_fade_amount(shelf), 0.1, 0.6)
	world._process(0.5)
	assert_null(shelf.get_surface_override_material(0))
	fighter.position = start
	world._process(0.5)
	assert_gt(_fade_amount(shelf), 0.5)
	fighter.set_hp(0, 12)
	world._process(0.5)
	assert_null(shelf.get_surface_override_material(0))
	world._on_prop_removed("shelf")
	world._process(0.5)
	assert_false(world.has_node("Props/crypt/shelf"))


func test_prop_between_camera_corners_fades_only_during_the_turn() -> void:
	var view := CRYPT.duplicate(true)
	view.props = [{"id": "shaft", "type": "PILLAR", "x": 3, "y": 2}]
	var world := _world_with_scene(SceneFixtures.scene(view)) as World
	var pillar := MeshProp.meshes(world.get_node("Props/crypt/shaft")).front() as MeshInstance3D
	assert_eq(_fade_amount(pillar), 0.0)
	world.rig.rotate_by(1)
	world.rig._process(CameraRig.ROTATION_SECONDS * 0.5)
	world._process(MeshProp.FADE_SECONDS)
	assert_gt(_fade_amount(pillar), 0.5)
	world.rig._process(CameraRig.ROTATION_SECONDS * 0.5)
	world._process(MeshProp.FADE_SECONDS)
	assert_eq(_fade_amount(pillar), 0.0)


func test_odd_wall_with_close_doors_and_partial_cover_keeps_every_half_square() -> void:
	var view := CRYPT.duplicate(true)
	view.width = 11
	view.exits = [
		{"id": "one", "direction": "NORTH", "x": 2, "y": 11},
		{"id": "two", "direction": "NORTH", "x": 3, "y": 11},
		{"id": "three", "direction": "NORTH", "x": 9, "y": 11}]
	view.coveredWalls = [{"direction": "NORTH", "x": 5, "y": 11}]
	var world := _world_with_scene(SceneFixtures.scene(view)) as World
	var room := world.get_node("Room")
	var seam := _segments_on_plane(room, Vector3.AXIS_Z, -6.0)
	var expected := []
	for i in 22:
		if i not in [10, 11]:
			expected.append(-5.25 + i * 0.5)
	assert_eq(seam, expected)
	for exit in view.exits:
		var at := world.grid_to_world("crypt", exit.x, exit.y) + Vector3.FORWARD * 0.5
		var pick := world.pick_at(world.rig.unproject_position(at + Vector3.UP * 0.6))
		assert_eq(pick.target_id, exit.id)


func test_turn_and_crossing_keep_the_shared_leaf_and_floor_separate() -> void:
	var world := _world_with_scene(_two_rooms("crypt")) as World
	var rig := world.rig
	for current in ["crypt", "gallery", "crypt"]:
		Table.set_scene(_two_rooms(current))
		var door := _segment_named(world.get_node("Room"), "wall_doorway") as WallBay
		var north: bool = current == "crypt"
		var owner := world.get_node("Room" if north else "Neighbours/crypt")
		var frame := _segment_named(owner, "frame") as WallBay
		assert_eq(frame.width, 2.0)
		assert_eq(frame.position, door.position)
		var id := "door-north" if north else "door-south"
		var square := Vector2i(6, 11) if north else Vector2i(5, 0)
		for corner in 4:
			var near := (rig.global_basis.z.z < 0.0) == north
			assert_almost_eq(frame.scale.y * WallBay.HEIGHT,
				WallBay.BASE if near else WallBay.HEIGHT, 0.001)
			assert_almost_eq(door.scale.y, frame.scale.y, 0.001)
			var aim := door.position + Vector3.UP * (0.14 if near else 0.68)
			assert_eq(world.pick_at(rig.unproject_position(aim)).target_id, id)
			for dx in [-1, 0, 1]:
				var tile := square + Vector2i(dx, 0)
				var centre := world.grid_to_world(current, tile.x, tile.y)
				var pick := world.pick_at(rig.unproject_position(centre))
				assert_eq(pick.square, tile)
				assert_eq(pick.target_id, "", "%s corner %s tile %s" % [current, corner, tile])
			if not near:
				var lintel := door.position + Vector3.UP * 1.82
				assert_eq(world.pick_at(rig.unproject_position(lintel)).target_id, "")
			rig.rotate_by(1)
			for tick in 8:
				rig._process(CameraRig.ROTATION_SECONDS / 8.0)
				world._process(CameraRig.ROTATION_SECONDS / 8.0)
				assert_almost_eq(door.scale.y, frame.scale.y, 0.001)


func test_foreground_returns_and_brackets_follow_the_floor_through_a_turn() -> void:
	var scene := _two_rooms("crypt", ["gallery"])
	scene.entities = CRYPT.entities.duplicate(true)
	scene.entities[0].merge({"x": 1, "y": 11}, true)
	var world := _world_with_scene(scene) as World
	var fighter := world.get_node("Tokens/fighter") as Token
	var room := world.get_node("Room")
	var neighbour := world.get_node("Neighbours/gallery")
	var lights := _omni_count(room)
	var rig := world.rig
	for mode in ["EXPLORATION", "COMBAT"]:
		rig.settle(mode)
		for corner in 4:
			rig.rotate_by(1)
			for tick in 12:
				rig._process(CameraRig.ROTATION_SECONDS / 12.0)
				world._process(CameraRig.ROTATION_SECONDS / 12.0)
				var eye := rig.global_basis.z
				if mode == "EXPLORATION":
					eye = fighter.body_point().direction_to(rig.global_position)
				var pixel := rig.unproject_position(fighter.body_point())
				assert_eq(world.pick_at(pixel).entity_id, "fighter")
				for side in [room, neighbour]:
					for bay: WallBay in side.get_node("Walls").get_children():
						var bounds := world._visual_aabb(bay)
						assert_null(bounds.intersects_ray(fighter.body_point(), eye),
							"stone at %s hides the fighter" % bay.position)
			for torch: Node3D in room.get_node("Torches").get_children():
				var ray := rig.global_basis.z
				if mode == "EXPLORATION":
					var plane := torch.position - torch.basis.z * Room.TORCH_INSET
					ray = rig.global_position - plane
				var near := torch.basis.z.dot(ray) < 0.0
				assert_eq(torch.get_node("Fixture").visible, not near)
			assert_eq(_omni_count(room), lights)
			assert_eq(_omni_count(neighbour), 0)


## Geometry only. Sweep rays at the proposed pitch limits without changing
## CameraRig or assuming that the future HUD and perspective picks pass.
func test_a_neighbours_return_clears_the_figure_at_both_pitch_limits() -> void:
	var world := _world_with_scene(_two_rooms("crypt")) as World
	var rooms := [world.get_node("Room"), world.get_node("Neighbours/gallery")]
	var floor_rect := Rect2(-6, -6, 12, 12)
	var body := world.grid_to_world("crypt", 1, 11) + Vector3.UP * 0.28
	for degrees in [25, 58]:
		var pitch := deg_to_rad(degrees)
		for bearing in range(0, 360, 5):
			var eye := Vector3(0, sin(pitch), cos(pitch)).rotated(Vector3.UP, deg_to_rad(bearing))
			for room: Room in rooms:
				room.set_wall_view(floor_rect, eye)
				for bay: WallBay in room.get_node("Walls").get_children():
					if bay.position.distance_to(body) > 6.0:
						continue
					var bounds := world._visual_aabb(bay)
					assert_null(bounds.intersects_ray(body, eye),
						"pitch %s bearing %s wall %s" % [degrees, bearing, bay.position])


func test_side_wall_cut_uses_the_eye_position_as_the_party_walks_in_perspective() -> void:
	var world := _world_tree() as World
	var rig := world.rig
	var east: WallBay
	for bay: WallBay in world.get_node("Room/Walls").get_children():
		if bay.position.x > 5.9 and absf(bay.position.z) < 3:
			east = bay
	assert_not_null(east)
	if not east:
		return
	rig.orbit(Vector2(80, 0))
	rig.follow(Vector3(-5, 0, 0))
	rig.settle("EXPLORATION")
	world._update_wall_view()
	assert_almost_eq(east.scale.y, 1.0, 0.001, "eye inside the east wall")
	rig.follow(Vector3(5, 0, 0))
	rig.settle("EXPLORATION")
	world._update_wall_view()
	assert_almost_eq(east.scale.y, WallBay.BASE / WallBay.HEIGHT, 0.001, "eye beyond the east wall")


func test_shared_door_and_floor_stay_separate_through_a_full_perspective_orbit() -> void:
	var world := _world_with_scene(_two_rooms("crypt")) as World
	var rig := world.rig
	for current in ["crypt", "gallery", "crypt"]:
		var scene := _two_rooms(current)
		var north: bool = current == "crypt"
		var square := Vector2i(6, 11) if north else Vector2i(5, 0)
		scene.entities = CRYPT.entities.duplicate(true)
		scene.entities[0].merge({"x": square.x - 4, "y": square.y}, true)
		Table.set_scene(scene)
		var fighter := world.get_node("Tokens/fighter") as Token
		var room := world.get_node("Room")
		var neighbour := world.get_node("Neighbours/gallery" if north else "Neighbours/crypt")
		var door := _segment_named(room, "wall_doorway") as WallBay
		var frame := _segment_named(room if north else neighbour, "frame") as WallBay
		var id := "door-north" if north else "door-south"
		var exits := []
		for side in [room, neighbour]:
			for bay in side.get_node("Walls").get_children():
				if bay.has_meta("exit_id"):
					exits.append(bay.get_meta("exit_id"))
		assert_eq(exits, [id])
		for tilt in [-1, 1]:
			rig.orbit(Vector2(0, tilt * 500))
			for zoom in [-1, 1]:
				for i in 4:
					rig.zoom_by(zoom * 3)
				rig._process(2.0)
				var lowest := 1.0
				var highest := 0.0
				var errors := {}
				for step in 72:
					rig.orbit(Vector2(-deg_to_rad(5) / 0.006, 0))
					rig._process(1.0 / 30.0)
					world._update_wall_view()
					lowest = minf(lowest, door.scale.y)
					highest = maxf(highest, door.scale.y)
					if not is_equal_approx(door.scale.y, frame.scale.y):
						errors["frame"] = step
					var aim := door.leaf_bounds() if door.scale.y > 0.5 else door.threshold_bounds()
					if world.pick_at(rig.unproject_position(aim.get_center())).target_id != id:
						errors["exit"] = step
					for dx in [-1, 0, 1]:
						var tile := square + Vector2i(dx, 0)
						var at := world.grid_to_world(current, tile.x, tile.y)
						var pick := world.pick_at(rig.unproject_position(at))
						if pick.square != tile or not pick.target_id.is_empty():
							errors["floor %s" % dx] = step
					var body := fighter.body_point()
					if world.pick_at(rig.unproject_position(body)).entity_id != "fighter":
						errors["figure"] = step
					var ray := body.direction_to(rig.global_position)
					for side in [room, neighbour]:
						for bay: WallBay in side.get_node("Walls").get_children():
							if bay.position.distance_to(body) < 6.0 and world._visual_aabb(bay).intersects_ray(body, ray) != null:
								errors["wall %s" % bay.position] = step
				assert_almost_eq(lowest, WallBay.BASE / WallBay.HEIGHT, 0.001)
				assert_almost_eq(highest, 1.0, 0.001)
				assert_eq(errors, {}, "%s tilt %s zoom %s" % [current, tilt, zoom])
