extends "res://dev/woodland/vale_exercise.gd"

## Drive the survey and the actual client against the isolated server. Coordinates are
## a recorded seed 6 approach. The server still has to approve every click and step.
const BANKS := [263735,270501,276587,280644,287409,294175,300940,307707,314468,
	318528,317860,311777,305013,298251,292168,285407,278642,275935]


func _select(road: String) -> Dictionary:
	if road=="RETRACE":
		stage.sheet.retrace.pressed.emit()
	else:
		stage.sheet.buttons[road].pressed.emit()
	var result: Dictionary = await Table.woodland_preview
	await get_tree().process_frame
	_check(Table.woodland.has("plan"),"Plan absent from Table")
	return result


func _mark(cell: int) -> void:
	for pressed in [true,false]:
		var button := InputEventMouseButton.new()
		button.position = stage.sheet.point(cell)
		button.button_index = MOUSE_BUTTON_LEFT
		button.pressed = pressed
		stage.sheet._gui_input(button)
	await _settle()
	_check(int(Table.woodland.view.waypoint)==cell,"Map mark was moved")


func _open() -> void:
	await _key(KEY_M)
	await get_tree().process_frame
	_check(stage.sheet.visible,"Regional sheet missing")


func _commit() -> void:
	_check(not stage.sheet.go.disabled,"Missing start action")
	stage.sheet.go.pressed.emit()
	await _settle()
	_check(not stage.overview and not stage.sheet.visible,"Map remained open on departure")


func _look_across(seed_value: int) -> void:
	stage._reset(seed_value,96)
	await _settle()
	var land: Dictionary = Table.woodland.land
	var track: Array = land.chart.roads.filter(func(r): return r.id=="BRIDGE_ROAD")[0].cells
	await _mouse(MOUSE_BUTTON_LEFT,int(track[5]),true)
	while not Table.woodland.view.atCrest and not Table.woodland.view.route.is_empty():
		stage._process(1.0)
		await _settle()
		await get_tree().process_frame
	_check(Table.woodland.view.atCrest,"Road missed the overlook")
	await _walk(int(Table.woodland.view.route[3]))
	await _key(KEY_SPACE)
	await _settle()
	_check(Table.woodland.view.atCrest,"Missed the crest")
	await _wait_ms(1850)
	stage._frame()
	var before: Dictionary = Table.woodland.view.duplicate(true)
	await _capture("-opening"+str(seed_value))
	await _key(KEY_F)
	await _wait_ms(1310)
	stage._frame()
	await _capture("-vista"+str(seed_value))
	_check(stage.panorama and not stage.hud.pins.has("FORD"),"Panorama disclosed crossing")
	if stage.hud.pins.has("SHORE"):
		stage.hud.pins.SHORE.pressed.emit()
		await _settle()
		_check(Table.woodland.view.waypoint==before.markers.SHORE,"Lost landmark")
	var mouse := Vector2.ZERO
	var cell := -1
	var span := get_viewport().get_visible_rect().size
	for y in range(10,40):
		mouse = span*Vector2(0.46,y/100.0)
		cell = stage._cell(mouse)
		if cell>=0 and stage.terrain.point(cell).distance_to(stage.hero.position)>108 and land.ground[cell]!="w":
			break
		cell = -1
	_check(cell>=0,"No distant shore to mark")
	if cell<0:
		return
	var click := InputEventMouseButton.new()
	click.position = mouse
	click.button_index = MOUSE_BUTTON_LEFT
	click.pressed = true
	stage._unhandled_input(click)
	await _settle()
	await _open()
	_check(stage.sheet._cell(stage.sheet.point(cell))==cell,"Map moved the panorama pin")
	await _key(KEY_M)
	await _key(KEY_F)
	var now: Dictionary = Table.woodland.view
	_check(now.waypoint==cell and not stage.panorama,"Lost panorama pin")
	for key in ["at","explored","markers","passage","spent","steps"]:
		_check(before[key]==now[key],"Panorama changed "+key)
	_check_corner()
	print("REGION overlook ",seed_value," at ",now.at," marked ",cell," with ",now.markers.keys())


func _run() -> void:
	while Table.woodland.is_empty():
		await get_tree().process_frame
	stage.set_process(false)
	stage.set_physics_process(false)
	await _wait_ms(300)
	var land: Dictionary = Table.woodland.land
	var world = stage.terrain
	_check(land.chart.districts.size()==37 and land.chart.sites.size()==2,"Unexpected survey coverage")
	_check_corner()
	await _capture("-woods")
	await _open()
	await _capture("-map")
	await _mark(int(land.chart.sites.ABBEY))
	var unavailable := await _select("RETRACE")
	_check(unavailable.route.is_empty() and stage.sheet.go.disabled,"Map-only site reached")
	var mine := await _select("ORE_CARTS")
	_check(mine.route.back()==land.chart.sites.MINE,"Missing mine road")
	stage.sheet.cancel.pressed.emit()
	_check(not Table.woodland.has("plan") and Table.woodland.view.route.is_empty(),"Cancel committed walk")
	var bridge := await _select("BRIDGE_ROAD")
	_check(Table.woodland.view.steps==0 and Table.woodland.view.markers.is_empty(),"Opening map leaked information")
	await _capture("-plan")
	await _commit()
	_check(Table.woodland.view.route==bridge.route,"Walk differs from preview")
	await _walk(199376)
	await _wait_ms(1900)
	stage._frame()
	await _capture("-crest")
	var frame := Vector3(stage.distance,stage.yaw,stage.pitch)
	var paid: int = Table.woodland.view.spent
	var remaining: Array = Table.woodland.view.route.duplicate()
	await _open()
	await _select("ORE_CARTS")
	stage.sheet.cancel.pressed.emit()
	await _key(KEY_ALT,true)
	await _key(KEY_M)
	_check(not stage.hud.pins.has("MINE") and not stage.hud.pins.has("ABBEY"),"Map label leaked on foot")
	await _key(KEY_ALT,false)
	_check(remaining==Table.woodland.view.route and Table.woodland.view.spent==paid,"Map interrupted the route")
	_check(frame.is_equal_approx(Vector3(stage.distance,stage.yaw,stage.pitch)),"Map moved the camera")
	await _walk()
	_check(Table.woodland.view.markers.has("BRIDGE") and not stage.hud.pins.has("FORD"),"Missing span pause")
	_check(Table.woodland.view.steps==132 and Table.woodland.view.spent==264,"Unexpected cost to bridge")
	await _capture("-bridge")
	var bank: int = Table.woodland.view.at
	await _open()
	await _mark(BANKS.back())
	var blocked := await _select("RETRACE")
	_check(blocked.route.is_empty(),"Marked tower gave away a way across")
	await _capture("-scouted")
	await _key(KEY_M)
	for target in BANKS:
		stage._send("walk",target)
		await _walk(target)
		if target!=BANKS.back():
			_check(Table.woodland.view.waypoint==BANKS.back(),"Early waypoint arrival")
	_check(Table.woodland.view.waypoint==-1 and stage.hud.pins.has("FORD"),"Ford or arrival missed")
	await _open()
	await _mark(bank)
	var back := await _select("RETRACE")
	_check(back.route.size()>100,"Missing detour in retrace")
	await _capture("-retrace")
	paid = Table.woodland.view.spent
	await _commit()
	await _walk(bank)
	_check(Table.woodland.view.spent==paid+back.cost and world==stage.terrain,"Retrace changed cost or rebuilt world")
	print("REGION bridge, ford and return ",Table.woodland.view.steps," steps, cost ",Table.woodland.view.spent)
	if "--quick" not in OS.get_cmdline_user_args():
		for seed_value in [1,2]:
			await _look_across(seed_value)
		for width in [128,64]:
			stage._reset(8,width)
			await _settle()
			await _wait_ms(250)
			_check(Table.woodland.land["size"]==width,"Unexpected rebuilt width")
			await _open()
			var order := await _select("BRIDGE_ROAD" if width==64 else "PASS")
			await _commit()
			var end: int = order.route.back()
			await _walk(end)
			_check(Table.woodland.view.spent==order.cost,"Wrong travel charge")
			await _capture("-end"+str(width))
			_check("ABBEY" in Table.woodland.view.markers if width==64 else "continues" in Table.woodland.view.cue,"Route ended early")
			print("REGION seed 8 width ",width," completed ",Table.woodland.view.steps," steps")
	if not failure:
		get_tree().quit()
