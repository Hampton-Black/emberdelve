extends GutTest

const Sample := preload("res://dev/crypt_kit/sample.gd")
const EPS := 0.0001


func _check_box(node: Node3D, expected: AABB) -> void:
	var actual := MeshProp.aabb_of(node)
	assert_lt(actual.position.distance_to(expected.position), EPS, str(actual))
	assert_lt(actual.end.distance_to(expected.end), EPS, str(actual))


func test_imported_sockets_and_materials() -> void:
	var bounds := {
		Sample.ASHLAR: AABB(Vector3(-1, 0, -0.25), Vector3(2, 2, 0.5)),
		Sample.EDGE: AABB(Vector3(-0.5, -0.72, -0.36), Vector3(1, 0.72, 0.61)),
		Sample.BASALT: AABB(Vector3(-0.5, -3.8, -0.5), Vector3(1, 3.8, 1)),
		Sample.SCREE: AABB(Vector3(-0.5, -1.65, -0.5), Vector3(1, 1.65, 1)),
	}
	for scene: PackedScene in bounds:
		var piece := scene.instantiate() as Node3D
		add_child_autofree(piece)
		_check_box(piece, bounds[scene])
		assert_eq(piece.find_children("*", "CollisionObject3D").size(), 0)
		assert_eq(piece.find_children("*", "Light3D").size(), 0)
		for node in MeshProp.meshes(piece):
			for i in node.mesh.get_surface_count():
				var surface := node.get_active_material(i) as StandardMaterial3D
				assert_not_null(surface)
				assert_gt(surface.roughness, 0.8)
				assert_false(surface.emission_enabled)
				assert_eq(surface.cull_mode, BaseMaterial3D.CULL_BACK)


func test_fixed_and_generated_north_run() -> void:
	for generated in [false, true]:
		var sample := Sample.new()
		add_child_autofree(sample)
		sample.build(Sample.fixture(generated))
		var north := -8.0 if generated else -6.0
		var start := -7.5 if generated else -6.0
		var x := 0.0 if generated else 0.5
		assert_eq(sample.door.position, Vector3(x, 0, north))
		assert_eq(sample.door.get_meta("exit_id"), "door-north")
		assert_eq(sample.pillar.get_meta("mesh_path"), "kaykit_dungeon/pillar")
		assert_almost_eq(MeshProp.aabb_of(sample.pillar).size.y, 1.6, EPS)
		assert_eq(sample.replacements.size(), 2)
		for stone in sample.replacements:
			var bay := stone.get_parent() as WallBay
			assert_eq(bay.width, 2.0)
			assert_eq(bay.position.z, north)
			assert_eq(bay.basis, Basis.IDENTITY)
			_check_box(stone, AABB(Vector3(-1, 0, -0.25), Vector3(2, 2, 0.5)))
		# Walk the whole run including the original frame and short returns.
		# The leaf sits in the frame, so contributes no extra span.
		var cursor := start
		for bay: WallBay in sample.room.get_node("Walls").get_children():
			if bay == sample.door or not is_equal_approx(bay.position.z, north):
				continue
			assert_almost_eq(bay.position.x - bay.width / 2, cursor, EPS)
			cursor += bay.width
		assert_almost_eq(cursor, -start, EPS)
		assert_eq(sample.edges.size(), int(-2 * start))
		for i in sample.edges.size():
			_check_box(sample.edges[i], AABB(Vector3(start + i, -0.72, north - 0.36),
				Vector3(1, 0.72, 0.61)))
