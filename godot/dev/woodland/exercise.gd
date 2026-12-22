extends Node

## Optional smoke run of the live dev scene and loopback connection. No gameplay shortcuts.
var stage
var failure := false


func _ready() -> void:
	stage = get_parent()
	Net.disconnected.connect(_fail)
	get_tree().create_timer(145).timeout.connect(func(): _fail("Timeout waiting for prototype"))
	_run.call_deferred()


func _fail(reason: String) -> void:
	failure = true
	push_error(reason)
	get_tree().quit(1)


func _check(ok: bool, what: String) -> void:
	if not ok:
		_fail(what)


func _capture(tag: String) -> void:
	if stage._shot.is_empty():
		return
	await get_tree().process_frame
	await RenderingServer.frame_post_draw
	get_viewport().get_texture().get_image().save_png(stage._shot.get_basename()+tag+".png")


func _wait_ms(duration: int) -> void:
	# Match the HUD's clock even when saving a screenshot takes a long frame.
	var deadline := Time.get_ticks_msec() + duration
	while Time.get_ticks_msec() < deadline:
		await get_tree().process_frame
	await get_tree().process_frame


func _map_click(button: MouseButton, cell: int) -> void:
	var click := InputEventMouseButton.new()
	click.button_index = button
	click.pressed = true
	click.position = stage.camera.unproject_position(stage.terrain.point(cell))
	stage._unhandled_input(click)
	while stage.pending:
		await get_tree().process_frame


func _check_corner() -> void:
	var dial = stage.hud.compass
	_check(dial.always and dial.visible, "Expected persistent compass")
	_check(dial.position.x > get_viewport().get_visible_rect().size.x * 0.8, "Corner position")
	_check(stage.hud.controls.get_global_rect().end.x < dial.position.x - 62, "Controls cover compass")


func _compass(origin: int, width: int) -> void:
	var dial = stage.hud.compass
	_check_corner()
	_check(dial.north.is_equal_approx(Vector2.UP) and dial.bearing == Vector2.ZERO, "Initial north")
	stage._toggle_map()
	_check(not dial.visible and stage.hud.compass_button.text == "Compass · Always", "Initial compass mode")
	var north := origin - width * 10
	await _map_click(MOUSE_BUTTON_LEFT, north)
	stage._toggle_map()
	_check(dial.bearing.is_equal_approx(dial.north), "Aligned bearings")
	await _capture("-north")
	stage._toggle_map()
	var target := north + 14
	await _map_click(MOUSE_BUTTON_LEFT, target)
	_check(Table.woodland.view.waypoint == target and Table.woodland.view.route.is_empty(), "Map picking")
	await _capture("-marked")
	stage._toggle_map()
	_check_corner()
	_check(dial.visible and dial.bearing.is_equal_approx(Vector2(14,-10).normalized()), "Target bearing")
	_check(not stage.hud.waypoint.visible, "Distant marker on foot")
	await _capture("-compass")
	stage.yaw = PI / 2
	stage._frame()
	_check(dial.north.is_equal_approx(Vector2.RIGHT), "North after orbit")
	_check(dial.bearing.is_equal_approx(Vector2(10,14).normalized()), "Target after orbit")
	await _capture("-turned")
	stage.yaw = 0
	await _wait_ms(3100)
	_check_corner()
	stage.hud.compass_button.pressed.emit()
	stage._frame()
	_check(is_equal_approx(dial.position.x, get_viewport().get_visible_rect().size.x / 2), "On-cue position")
	await _wait_ms(3100)
	_check(not dial.visible, "Contextual compass did not fade")
	var alt := InputEventKey.new()
	alt.keycode = KEY_ALT
	alt.pressed = true
	Input.parse_input_event(alt)
	await get_tree().process_frame
	await get_tree().process_frame
	_check(dial.visible, "Hold Alt for compass")
	alt.pressed = false
	Input.parse_input_event(alt)
	await get_tree().process_frame
	await get_tree().process_frame
	_check(not dial.visible, "Release Alt after fade")
	stage.hud.compass_button.pressed.emit()
	stage._toggle_map()
	await _map_click(MOUSE_BUTTON_RIGHT, target)
	stage._toggle_map()
	_check(dial.bearing == Vector2.ZERO and Table.woodland.view.waypoint == -1, "Clear mark")
	_check(Table.woodland.view.at == origin and Table.woodland.view.spent == 0, "Compass moved party")
	_check(not stage.hud.waypoint.visible, "Manual clear triggered an arrival")
	var nearby := origin + 4 - 4 * width
	stage._toggle_map()
	await _map_click(MOUSE_BUTTON_LEFT, nearby)
	stage._toggle_map()
	_check(stage.hud.waypoint.visible and Table.woodland.view.waypoint == nearby, "Missing nearby marker")
	await _capture("-nearby")
	stage.hud.compass_button.pressed.emit()
	await _wait_ms(3100)
	_check(not dial.visible, "On-cue dial stayed visible after switching back")
	_check(stage.hud.waypoint.visible, "Nearby marker faded with compass")
	if "--idle" in OS.get_cmdline_user_args():
		await _wait_ms(35000)
		_check(not dial.visible and stage.hud.waypoint.visible, "Idle changed the compass view")
		_check(Table.woodland.view.waypoint == nearby and Table.woodland.view.spent == 0, "Idle changed the walk")
		print("WOODLAND idle waypoint verified")
	stage.hud.compass_button.pressed.emit()
	# The road passes within two squares of the pin and continues beyond it.
	stage._send("walk",nearby + 1)
	while stage.pending or (Table.woodland.view.waypoint >= 0 and not Table.woodland.view.route.is_empty()):
		await get_tree().process_frame
	_check(Table.woodland.view.reachedWaypoint == nearby and Table.woodland.view.waypoint == -1, "Pin stayed on arrival")
	_check(not Table.woodland.view.route.is_empty(), "Clearing the pin interrupted the walk")
	_check(stage.hud.waypoint.visible and dial.bearing == Vector2.ZERO, "Arrival cue missing")
	_check(stage.hud.waypoint.position.is_equal_approx(stage.camera.unproject_position(stage.terrain.point(nearby))), "Pulse moved off the pin")
	await _wait_ms(250)
	await _capture("-arrival")
	await _wait_ms(850)
	while stage.pending or not Table.woodland.view.route.is_empty():
		await get_tree().process_frame
	_check(Table.woodland.view.at == nearby + 1, "Walk stopped at the pin")
	_check(not stage.hud.waypoint.visible, "Arrival pulse stayed on screen")
	stage._reset(7,width)
	while stage.pending:
		await get_tree().process_frame
	_check_corner()
	print("WOODLAND compass and arrival verified")


func _run() -> void:
	while Table.woodland.is_empty():
		await get_tree().process_frame
	await get_tree().create_timer(0.65).timeout
	var origin: int = Table.woodland.view.at
	var land: Dictionary = Table.woodland.land
	var centre: Vector2 = stage.camera.unproject_position(stage.terrain.point(origin))
	_check(stage._cell(centre)==origin,"Floor picking missed the party")
	await _capture("")
	stage._toggle_map()
	await _capture("-map")
	stage._toggle_map()
	await _compass(origin, int(land.width))
	await get_tree().process_frame
	# Follow a visible stretch of the road. Stop before the requested destination.
	var target := -1
	for id in Table.woodland.view.known:
		var i := int(id)
		if land.ground[i]=="p" and i<origin-5*land.width:
			target = i
			break
	_check(target>=0,"No known stretch of road")
	var click := InputEventMouseButton.new()
	click.button_index = MOUSE_BUTTON_LEFT
	click.pressed = true
	click.position = stage.camera.unproject_position(stage.terrain.point(target) + Vector3(0.1,0,0.1))
	_check(stage._cell(click.position)==target,"Road picking missed the goal")
	stage._unhandled_input(click)
	while int(Table.woodland.view.at)==origin:
		await get_tree().process_frame
	stage.hud.stop.emit()
	while stage.pending:
		await get_tree().process_frame
	var paid: int = Table.woodland.view.spent
	_check(paid>0 and Table.woodland.view.route.is_empty(),"Stop failed")
	await get_tree().create_timer(0.5).timeout
	_check(paid==int(Table.woodland.view.spent),"Clock advanced after stopping")
	print("WOODLAND stop at ",Table.woodland.view.at," spent ",paid)
	# Walk up to the first landmark using an actual preview, then inspect it.
	for attempt in 4:
		if stage.hud.pins.has("POST"):
			break
		stage._send("walk",target)
		while stage.pending or not Table.woodland.view.route.is_empty():
			await get_tree().process_frame
	if not stage.hud.pins.has("POST"):
		_fail("Expected road post")
		return
	stage.hud.pins.POST.pressed.emit()
	while stage.pending or not Table.woodland.view.route.is_empty():
		await get_tree().process_frame
	_check("POST" in Table.woodland.view.read,"Inspection failed")
	await _capture("-post")
	# Recorded waypoints on seed 7. The server must accept every leg from party knowledge.
	await _follow([[50,72],[44,69],[39,68],"LAMP"])
	_check("silver thread" in stage.hud.text.text,"Missing connection to post")
	await _capture("-lamp")
	await _follow([[36,64],[33,58],[31,54],"FORD"])
	await _capture("-river")
	await _follow([[29,48],[29,44],[34,42],[41,41],[46,35],[51,32]])
	await _follow([[55,27],"CAVE"])
	await _capture("-ridge")
	# Pin the solid watchtower support from the seed 7 playtest, then walk through the doorway.
	stage._send("waypoint",2564)
	while stage.pending:
		await get_tree().process_frame
	_check(Table.woodland.view.waypoint == 2564, "Tower pin missing")
	await _follow([[55,33],[60,36],[63,38],[67,33],[67,28]])
	_check(Table.woodland.view.waypoint == -1, "Pin on tower support stayed marked")
	await _follow(["TOWER"])
	await _capture("-tower")
	for n in [64,128,96]:
		stage.hud.seed_input.text = str(24 if n!=96 else 7)
		stage.hud.sizes.selected = stage.hud.sizes.get_item_index(n)
		stage.hud._generate(false)
		while stage.pending:
			await get_tree().process_frame
		_check(int(Table.woodland.land.width)==n and Table.woodland.view.spent==0,"Rebuild failed")
		await _capture("-"+str(n))
	_check(Table.woodland.land.ground==land.ground,"Restoring a seed failed")
	print("WOODLAND controls checked, seed 7 restored")
	if not failure:
		get_tree().quit()


func _follow(waypoints: Array) -> void:
	for step in waypoints:
		if step is String:
			if not stage.hud.pins.has(step):
				_fail("Missing marker " + step)
				return
			stage.hud.pins[step].pressed.emit()
		else:
			stage._send("walk",step[1]*96 + step[0])
		while stage.pending or not Table.woodland.view.route.is_empty():
			await get_tree().process_frame
		if Table.woodland.view.cue.begins_with("Stopped") and step is Array:
			print("WOODLAND ", Table.woodland.view.cue," at ",Table.woodland.view.at)
			stage._send("walk",step[1]*96 + step[0])
			while stage.pending or not Table.woodland.view.route.is_empty():
				await get_tree().process_frame
		print("WOODLAND ", step, " at ", Table.woodland.view.at," spent ",Table.woodland.view.spent)
		if step is String:
			_check(step in Table.woodland.view.read,"Failed to inspect " + step)
		elif int(Table.woodland.view.at) != step[1]*96 + step[0]:
			_fail("Failed to walk to " + str(step))
			return
