extends GutTest

const Backdrop := preload("res://world/surroundings/backdrop.gd")
const Sample := preload("res://dev/crypt_kit/sample.gd")


func test_authored_crypt_has_one_continuous_low_ring() -> void:
	var ring := Backdrop.new()
	add_child_autofree(ring)
	var crypt := Sample.fixture(false)
	ring.sync([crypt], "ABYSS")
	assert_eq(ring.edges.size(), 48)
	assert_eq(ring.corners.size(), 4)
	for side in 4:
		var normal: Vector2 = Backdrop.NORMALS[side]
		for i in 12:
			var p := normal * 6 + normal.orthogonal() * (i - 5.5)
			var socket := ring.edges[Vector3i(roundi(p.x * 2), roundi(p.y * 2), side)]
			assert_eq(socket.position, Vector3(p.x, -0.025, p.y))
			assert_almost_eq(-socket.basis.z, Vector3(normal.x, 0, normal.y), Vector3.ONE * 0.001)
			assert_eq(socket.get_child(0).scene_file_path, Backdrop.EDGE.resource_path)
	assert_lte(MeshProp.aabb_of(ring).end.y, 0.0)
	_assert_scenery(ring)


func _assert_scenery(ring: Node3D) -> void:
	for type in ["CollisionObject3D", "Light3D", "NavigationRegion3D", "WallBay"]:
		assert_eq(ring.find_children("*", type, true, false).size(), 0, type)
	for mesh in MeshProp.meshes(ring):
		assert_eq(mesh.cast_shadow, GeometryInstance3D.SHADOW_CASTING_SETTING_OFF)
		assert_eq(mesh.gi_mode, GeometryInstance3D.GI_MODE_DISABLED)
		assert_true(mesh.material_override is ShaderMaterial)


func test_partial_seam_and_concave_corner_follow_only_supplied_floors() -> void:
	var ring := Backdrop.new()
	add_child_autofree(ring)
	var here := {"width": 5, "height": 5, "visited": true}
	var extra := {"width": 3, "height": 4, "originX": 4, "originZ": -0.5, "visited": false}
	for look in Backdrop.LOOKS:
		ring.sync([here], look)
		var west := ring.edges[Vector3i(-5, 0, 3)]
		var east := ring.edges[Vector3i(5, 0, 1)]
		var signature := (east.get_child(1) as Node3D).transform
		var piece := east.get_child(1).scene_file_path
		assert_true(ring.sync([extra, here], look))
		assert_eq(ring.edges.size(), 20 + 14 - 8)
		assert_eq(ring.corners.size(), 5)
		assert_false(ring.corners.has(Vector2(2.5, 1.5)), "inside corner")
		assert_false(is_instance_valid(east))
		assert_true(ring.edges.has(Vector3i(5, 4, 1)), "short return")
		for z in [-4, -2, 0, 2]:
			for side in [1, 3]:
				assert_false(ring.edges.has(Vector3i(5, z, side)), "shared span")
		extra.visited = true
		extra.props = [{"appearance": "pillar"}]
		assert_false(ring.sync([here, extra], look), "order and disclosure are irrelevant")
		assert_eq(west, ring.edges[Vector3i(-5, 0, 3)])
		ring.sync([here], look)
		assert_eq(west, ring.edges[Vector3i(-5, 0, 3)])
		var restored := ring.edges[Vector3i(5, 0, 1)].get_child(1)
		assert_eq(restored.transform, signature)
		assert_eq(restored.scene_file_path, piece)
		_assert_scenery(ring)


func test_a_reveal_clears_even_distant_decor_without_removing_its_anchor() -> void:
	var ring := Backdrop.new()
	add_child_autofree(ring)
	var here := {"width": 12, "height": 12}
	var other := {"width": 12, "height": 6, "originZ": -12}
	for look in Backdrop.LOOKS:
		ring.sync([here], look)
		var removed := 0
		var features := ring._features.duplicate()
		var patches := ring._patches.duplicate()
		ring.sync([here, other], look)
		for key in features:
			if key.z == 0:
				removed += 1
				assert_false(is_instance_valid(features[key]))
				assert_true(ring.edges.has(key))
			else:
				assert_eq(ring._features[key], features[key])
		assert_gt(removed, 0)
		for patch in patches:
			if patch.y > 1:
				assert_eq(ring._patches[patch], patches[patch])
		for cells in ring._cells.values():
			for p in cells:
				if Rect2(-6, -15, 12, 6).grow(1.49).has_point(Vector2(p)):
					fail_test("rock under revealed floor at %s" % p)


func test_foreground_ruins_cut_and_restore_without_reselection() -> void:
	var ring := Backdrop.new()
	add_child_autofree(ring)
	for look in ["SUNKEN_VAULT", "BURIED_CRYPT"]:
		ring.sync([{"width": 12, "height": 12}], look)
		var south := 0
		for key in ring._features:
			if key.z != 2:
				continue
			south += 1
			var node := ring._features[key]
			var bounds := node.get_aabb()
			for perspective in [true, false]:
				var eye := Vector3(0, 1, 2.3) * (14 if perspective else 1)
				ring.set_view(ring.floors[0], eye, perspective)
				assert_lte((node.transform * bounds).end.y, 0.101)
				assert_almost_eq((node.transform * bounds).position.y, bounds.position.y, 0.001)
				ring.set_view(ring.floors[0], eye * Vector3(1, 1, -1), perspective)
				assert_eq(node.transform, Transform3D.IDENTITY)
				assert_eq(node, ring._features[key])
		assert_gt(south, 0)


func test_live_world_keeps_its_choice_and_clears_even_a_repeated_site() -> void:
	Table.reset()
	var world := preload("res://world/world.tscn").instantiate() as World
	add_child_autofree(world)
	var scene := preload("res://test/scene_fixtures.gd").scene(Sample.fixture(true))
	scene.entities = []
	scene.backdrop = "SUNKEN_VAULT"
	Table.set_scene(scene)
	var ring := world.backdrop
	var first: Node3D = ring.edges.values()[0]
	Table.set_scene(scene.duplicate(true))
	assert_true(is_instance_valid(first))
	for look in ["SUNKEN_VAULT", "BURIED_CRYPT", "ABYSS"]:
		Table.expect_restart()
		scene.backdrop = look
		Table.set_scene(scene.duplicate(true))
		assert_false(is_instance_valid(first))
		assert_eq(ring.look, look)
		assert_eq(world.backdrop, ring)
		first = ring.edges.values()[0]
	Table.reset()


func test_falloff_follows_the_active_room_without_moving_the_ring() -> void:
	var ring := Backdrop.new()
	add_child_autofree(ring)
	var a := {"width": 8, "height": 8, "lighting": "DARK"}
	var b := {"width": 8, "height": 8, "originX": 8, "lighting": "TORCHLIT"}
	ring.sync([b, a], "SUNKEN_VAULT")
	ring.set_lighting(b)
	var anchor := ring.edges[Vector3i(-8, 1, 3)]
	var bright: float = ring._stone.get_shader_parameter("brightness")
	for mat in ring._materials:
		assert_eq(mat.get_shader_parameter("active_floor"), 1)
		assert_eq(mat.get_shader_parameter("count"), 2)
	assert_false(ring.sync([a, b], "SUNKEN_VAULT"))
	ring.set_lighting(a)
	for mat in ring._materials:
		assert_eq(mat.get_shader_parameter("active_floor"), 0)
		assert_lt(mat.get_shader_parameter("brightness"), bright)
	assert_eq(anchor, ring.edges[Vector3i(-8, 1, 3)])
