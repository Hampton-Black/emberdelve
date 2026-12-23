extends "res://dev/woodland/exercise.gd"

## Seed 6 at 96 squares. Targets recorded from the map, never sent to a normal client.
const ROAD := 7619
const FORK := 8254
const BRANCH := 8983
const RIVER := [8992,10299,11751,13353,14955,16557,18167,17299,16139,14540,12942,11489,10617]


func _settle() -> void:
	while stage.pending:
		await get_tree().process_frame
	stage._frame()


func _walk(until := -1) -> void:
	await _settle()
	while not Table.woodland.view.route.is_empty() and Table.woodland.view.at != until:
		# Speed only the figure's animation. The server still receives each arrival.
		stage._process(1.0)
		await _settle()
		await get_tree().process_frame
	if until >= 0:
		_check(Table.woodland.view.at == until,"Failed to reach "+str(until))


func _key(code: Key, pressed := true) -> void:
	var button := InputEventKey.new()
	button.keycode = code
	button.pressed = pressed
	Input.parse_input_event(button)
	await get_tree().process_frame
	await get_tree().process_frame
	stage._frame()


func _mouse(button: MouseButton, cell: int, shift := false) -> void:
	var click := InputEventMouseButton.new()
	click.button_index = button
	click.pressed = true
	click.shift_pressed = shift
	click.position = stage.camera.unproject_position(stage.terrain.point(cell)+Vector3(0.04,0,0.04))
	stage._unhandled_input(click)
	await _settle()


func _preview_road() -> void:
	for shifted in [false,true,false,true]:
		await _key(KEY_SHIFT,shifted)
		stage._hover(ROAD,Input.is_key_pressed(KEY_SHIFT))
		var preview: Dictionary = await Table.woodland_preview
		_check(preview.route.back() == (FORK if shifted else ROAD),"Stationary modifier preview")
		_check(Table.woodland.view.steps == 0 and Table.woodland.view.markers.is_empty(),"Preview spent time or discovered")
	await _capture("-preview")
	await _mouse(MOUSE_BUTTON_LEFT,ROAD,true)
	await _key(KEY_SHIFT,false)
	_check(Table.woodland.view.following,"Shift release cancelled the walk")


func _point(at: Vector2) -> void:
	var move := InputEventMouseMotion.new()
	move.position = at
	get_viewport().push_input(move,true)
	await get_tree().process_frame
	stage._frame()


func _turn_aside() -> void:
	stage._reset(6,96)
	await _settle()
	var world = stage.terrain
	await _mouse(MOUSE_BUTTON_LEFT,ROAD)
	await _walk(ROAD)
	_check(Table.woodland.view.route.is_empty(),"Plain click went past the target")
	stage._send("follow",BRANCH)
	await _walk(14089)
	var paid: int = Table.woodland.view.spent
	stage._stop()
	await _settle()
	_check(Table.woodland.view.route.is_empty() and Table.woodland.view.spent == paid,"Stopping before the crossing")
	stage._send("follow",14528)
	await _walk(14674)
	_check(Table.woodland.view.following and stage.hud.pins.has("TRAIL"),"No trail to turn aside for")
	stage.hud.pins.TRAIL.pressed.emit()
	await _walk()
	_check("TRAIL" in Table.woodland.view.read,"Redirected walk missed the cart tracks")
	await _capture("-inspect")
	for target in [15403,14521,13649,12773,11897]:
		stage._send("walk",target)
		await _walk(target)
	_check(world == stage.terrain and "TRAIL" in Table.woodland.view.read,"Lost world or clues on return")
	print("VALE off-road return ",Table.woodland.view.steps," steps, cost ",Table.woodland.view.spent)


func _camera_trials() -> void:
	for control in ["drag","wheel","turn","panorama"]:
		stage._reset(6,96)
		await _settle()
		await _mouse(MOUSE_BUTTON_LEFT,ROAD,true)
		await _walk(6469)
		await _wait_ms(140)
		_check(stage._framing != null and stage._framing.is_running(),"No pullback")
		await _mouse(MOUSE_BUTTON_LEFT,6324)
		await _walk(6324)
		_check(Table.woodland.view.route.is_empty(),"Redirect through framing")
		match control:
			"drag":
				await _mouse(MOUSE_BUTTON_RIGHT,6324)
				var drag := InputEventMouseMotion.new()
				drag.relative = Vector2(50,12)
				stage._unhandled_input(drag)
				var up := InputEventMouseButton.new()
				up.button_index = MOUSE_BUTTON_RIGHT
				stage._input(up)
			"wheel":
				await _mouse(MOUSE_BUTTON_WHEEL_UP,6324)
			"turn":
				await _key(KEY_E)
			"panorama":
				await _key(KEY_F)
				_check(stage.panorama,"Vista unavailable")
				await _wait_ms(120)
				await _key(KEY_ESCAPE)
				_check(not stage.panorama,"Cannot leave mid-panorama")
				await _mouse(MOUSE_BUTTON_WHEEL_DOWN,6324)
		var taken := Vector3(stage.yaw,stage.pitch,stage.distance)
		stage._send("walk",6181)
		await _walk(6181)
		_check(stage._framing == null and taken.is_equal_approx(Vector3(stage.yaw,stage.pitch,stage.distance)),"Reframed after "+control)
		print("VALE manual control held after ",control)


func _other_seeds() -> void:
	for width in [64,128]:
		stage.hud.seed_input.text = "8"
		stage.hud.sizes.selected = stage.hud.sizes.get_item_index(width)
		stage.hud._generate(false)
		await _settle()
		_check(Table.woodland.land["size"] == width and Table.woodland.view.spent == 0,"Failed to rebuild")
		stage._toggle_map()
		await _capture("-size"+str(width))
		stage._toggle_map()
	stage._reset(6,96)
	await _settle()


func _run() -> void:
	while Table.woodland.is_empty():
		await get_tree().process_frame
	stage.set_process(false)
	stage.set_physics_process(false)
	await _wait_ms(300)
	_check_corner()
	await _capture("-woods")
	await _preview_road()
	await _walk(6181)
	await _key(KEY_SPACE)
	await _settle()
	_check(Table.woodland.view.route.is_empty(),"Stop at crest")
	await _wait_ms(1900)
	stage._frame()
	_check(is_equal_approx(stage.pitch,28.0) and is_equal_approx(stage.distance,24.0),"Crest pullback unfinished")
	await _capture("-crest")
	await _key(KEY_F)
	await _wait_ms(1350)
	stage._frame()
	await _capture("-view")
	var cost: int = Table.woodland.view.spent
	await _mouse(MOUSE_BUTTON_LEFT,8254)
	_check(Table.woodland.view.waypoint == 8254 and Table.woodland.view.spent == cost,"Panorama pick")
	await _key(KEY_M)
	await _capture("-overview")
	await _key(KEY_M)
	await _key(KEY_F)
	stage._send("waypoint",BRANCH)
	await _settle()
	stage._send("follow",6477)
	await _walk(FORK)
	_check(Table.woodland.view.route.is_empty() and Table.woodland.view.waypoint == BRANCH,"Pin picked branch")
	await _wait_ms(650)
	stage._frame()
	await _capture("-fork")
	stage._send("follow",BRANCH)
	await _walk(16431)
	_check(Table.woodland.view.following and not stage.hud.pins.has("FORD"),"Minor trail interrupted")
	cost = Table.woodland.view.spent
	await _wait_ms(2250)
	stage._frame()
	var label: Label = stage.hud._captions.TRAIL
	_check(not label.visible and stage.hud.pins.TRAIL.self_modulate.a == 0.0,"Permanent label or diamond")
	await _key(KEY_ALT)
	_check(label.visible and not "TRAIL" in Table.woodland.view.read,"Unread trail label missing")
	await _capture("-alt")
	await _key(KEY_ALT,false)
	_check(not label.visible and Table.woodland.view.spent == cost,"Alt stuck or spent time")
	await _point(stage.hud.pins.TRAIL.get_global_rect().get_center())
	_check(label.visible and stage.marker=="TRAIL","Hover missed the tracks")
	await _capture("-hover")
	await _point(Vector2(4,4))
	_check(not label.visible and Table.woodland.view.spent == cost,"Hover changed the walk")
	await _walk()
	_check("BRIDGE" in Table.woodland.view.markers and Table.woodland.view.cue.begins_with("Stopped"),"Missing bridge pause")
	print("VALE bridge pause ",Table.woodland.view.steps," steps, cost ",Table.woodland.view.spent)
	await _turn_aside()
	if "--quick" not in OS.get_cmdline_user_args():
		await _camera_trials()
		await _other_seeds()
	stage.hud.switch_button.pressed.emit()
	await _settle()
	await _wait_ms(400)
	_check(Table.woodland.land.stretch == "RIVER","Walk selector failed")
	await _capture("-bridge")
	_check("TOWER" in Table.woodland.view.markers,"Cannot spot tower")
	_check(stage.camera.is_position_in_frustum(stage.terrain.shown.TOWER.position+Vector3.UP*4),"Tower outside framing")
	await _key(KEY_M)
	stage.hud.pins.TOWER.pressed.emit()
	await _settle()
	await _capture("-pin")
	await _key(KEY_M)
	stage.hud.message.hide()
	var world = stage.terrain
	var angle: float = stage.yaw
	for target in RIVER:
		stage._send("walk",target)
		await _walk(target)
		_check(world == stage.terrain and is_equal_approx(stage.yaw,angle),"Terrain or camera reset")
		if target != RIVER.back():
			_check(Table.woodland.view.waypoint == RIVER.back(),"Lost tower pin")
		if target == 16557:
			_check(not stage.hud.pins.has("FORD"),"Leaked ford")
		if target == 18167:
			_check(stage.hud.pins.has("FORD"),"Missing ford")
			await _capture("-ford")
	_check(Table.woodland.view.waypoint == -1,"Tower arrival")
	stage.hud.pins.TOWER.pressed.emit()
	await _walk()
	_check("TOWER" in Table.woodland.view.read and "FORD" in Table.woodland.view.markers,"Lost discoveries")
	_check(stage.terrain._cutaway,"Tower still covers party on arrival")
	await _wait_ms(1100)
	stage._frame()
	await _capture("-tower")
	print("VALE upstream and back ", Table.woodland.view.steps," steps, cost ",Table.woodland.view.spent)
	if not failure:
		get_tree().quit()
