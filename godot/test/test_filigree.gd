extends GutTest

## The gold frame is one scene, with the spec's margins (spec §5.3, emberdelve-chr.2).

const SCENE := preload("res://chrome/filigree_panel.tscn")


func _panel() -> FiligreePanel:
	var panel: FiligreePanel = SCENE.instantiate()
	add_child_autofree(panel)
	return panel


func test_content_sits_22_by_20_inside_the_frame() -> void:
	var panel := _panel()
	var child := Control.new()
	child.custom_minimum_size = Vector2(100, 40)
	panel.add_child(child)
	await wait_process_frames(2)
	assert_eq(panel.size, Vector2(144, 80))
	assert_eq(child.position, Vector2(22, 20))


func test_the_frame_is_a_20px_9_slice_with_no_centre() -> void:
	var frame := _panel().frame_style()
	assert_eq(frame.texture_margin_left, 20.0)
	assert_eq(frame.texture_margin_bottom, 20.0)
	assert_false(frame.draw_center, "the leather is drawn under it, not by it")
	assert_eq(frame.texture.get_width(), 60)


func test_a_1080p_window_uses_the_small_frame() -> void:
	assert_false(_panel().uses_large_frame())
