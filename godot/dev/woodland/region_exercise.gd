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
	_check(stage.camera.projection==Camera3D.PROJECTION_ORTHOGONAL,"Map camera inactive")
	_check(stage.sheet._cell(stage.sheet.point(0))==-1,"Map allowed an off-region pin")


func _compare_cover(tag: String) -> void:
	var sheet = stage.sheet
	var before: Dictionary = Table.woodland.view.duplicate(true)
	var plan: Dictionary = Table.woodland.get("plan",{}).duplicate(true)
	var initial: bool = sheet._fog.material.get_shader_parameter("grey")
	if tag=="-map":
		var trial := "--grey" in OS.get_cmdline_user_args()
		_check(initial==trial and sheet.cover_button.visible==trial,"Unexpected survey appearance")
	if not initial:
		sheet.cover_button.pressed.emit()
	_check(sheet._fog.material.get_shader_parameter("grey"),"Grey view missing")
	await _capture(tag+"-grey")
	if tag=="-map" and not stage._shot.is_empty():
		# Screenshot-only counterexample. Show what present-day water would
		# tell us on the old survey. No party knowledge or orders change.
		var surface := Image.create(1,1,false,Image.FORMAT_R8)
		surface.fill(Color.WHITE)
		stage.terrain.water.set_shader_parameter("sight",ImageTexture.create_from_image(surface))
		await _capture("-map-shoreline")
		stage.terrain.water.set_shader_parameter("sight",stage.terrain.sight)
	sheet.cover_button.pressed.emit()
	_check(not sheet._fog.material.get_shader_parameter("grey"),"Fog did not return")
	if initial:
		sheet.cover_button.pressed.emit()
	_check(not stage.pending and before==Table.woodland.view and plan==Table.woodland.get("plan",{}),"Cover changed the walk or preview")


func _compare_scale(tag: String) -> void:
	var sheet = stage.sheet
	var view: Dictionary = Table.woodland.view.duplicate(true)
	var at := int(view.at)
	var start: Vector2 = sheet.point(at)
	sheet.zoom_button.pressed.emit()
	stage._frame()
	await get_tree().process_frame
	_check(sheet.point(at).distance_to(sheet._centre())<0.1,"Party slipped when zoomed")
	_check(sheet._cell(sheet.point(at))==at,"Party cell moved in the close view")
	_check(sheet.point(at).distance_to(stage.camera.unproject_position(stage.terrain.point(at)))<0.1,"Ink offset from terrain")
	await _capture(tag)
	if tag in ["-close","-overlook"]:
		await _compare_cover(tag)
	var pointer: Vector2 = sheet.point(at)+Vector2(52,-37)
	var under := int(sheet._cell(pointer))
	var wheel := InputEventMouseButton.new()
	wheel.position = pointer
	wheel.pressed = true
	wheel.button_index = MOUSE_BUTTON_WHEEL_UP
	sheet._gui_input(wheel)
	stage._frame()
	_check(sheet._cell(pointer)==under,"Wheel lost its anchor")
	var press := InputEventMouseButton.new()
	press.button_index = MOUSE_BUTTON_LEFT
	press.position = pointer
	press.pressed = true
	sheet._gui_input(press)
	var drag := InputEventMouseMotion.new()
	drag.position = pointer+Vector2(124,-52)
	drag.button_mask = MOUSE_BUTTON_MASK_LEFT
	sheet._gui_input(drag)
	stage._frame()
	press.position = drag.position
	press.pressed = false
	sheet._gui_input(press)
	_check(sheet._cell(drag.position)==under,"Drag lost its anchor")
	sheet.zoom_button.pressed.emit()
	stage._frame()
	_check(start.is_equal_approx(sheet.point(at)),"Whole Vale lost its framing")
	_check(not stage.pending and view==Table.woodland.view,"Zooming issued a command")


func _commit() -> void:
	_check(not stage.sheet.go.disabled,"Missing start action")
	stage.sheet.go.pressed.emit()
	await _settle()
	_check(not stage.overview and not stage.sheet.visible,"Map remained open on departure")
	_check(stage.camera.projection==Camera3D.PROJECTION_PERSPECTIVE,"Walking camera not restored")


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


func _inspect(place: String) -> void:
	_check(place in Table.woodland.view.nearby,"Out of sight: "+place)
	stage.hud.pins[place].pressed.emit()
	await _walk()
	_check(place in Table.woodland.view.read and stage.hud.message.visible,"Failed to inspect "+place)
	_check(stage.hud.title.text==stage.hud._captions[place].text,"Outdated label for "+place)


func _mine_camp() -> void:
	var seed_value := int(Table.woodland.land.seed)
	var tag := "-mine"+str(seed_value)
	await _capture(tag+"-brief")
	await _open()
	var to_mine := await _select("ORE_CARTS")
	_check(not stage.hud.pins.has("MINE_SIGN") and not stage.hud.pins.has("DOOR"),"Survey revealed evidence")
	await _commit()
	await _walk(int(to_mine.route.back()))
	await _wait_ms(450)
	await _key(KEY_ALT,true)
	var hud = stage.hud
	var kind := "Paw prints" if seed_value==6 else "Gnawed timber"
	_check(hud._captions.MINE_SIGN.text==kind and hud._captions.BUNDLE.text=="Oilcloth bundle","Alt revealed details")
	_check(hud._captions.NOTE.text=="Paper on a post" and Table.woodland.view.read.is_empty(),"Read a note in passing")
	_check(not hud.take_button.visible and not hud.stock.visible,"Premature supplies")
	stage._send("preview",-1,"MINE_SIGN")
	var preview: Dictionary = await Table.woodland_preview
	_check(preview.label=="Inspect · "+kind,"Hover revealed details")
	await _capture(tag+"-before")
	var caption: Label = hud._captions.MINE_SIGN
	for pressed in [true,false]:
		var click := InputEventMouseButton.new()
		click.button_index = MOUSE_BUTTON_LEFT
		click.pressed = pressed
		click.position = caption.get_global_rect().get_center()
		get_viewport().push_input(click,true)
		await get_tree().process_frame
	await _key(KEY_ALT,false)
	await _walk()
	_check("MINE_SIGN" in Table.woodland.view.read,"Alt label was unresponsive")
	_check(hud.title.text==("Wolf tracks" if seed_value==6 else "Rat marks"),"Wrong tracks")
	stage._send("preview",-1,"MINE_SIGN")
	preview = await Table.woodland_preview
	_check(preview.label=="Inspect · "+hud.title.text and preview.cost==0,"Stale observation on hover")
	await _capture(tag+"-tracks")
	await _inspect("NOTE")
	_check(hud.title.text=="Rendezvous note","Wrong note")
	stage._send("walk",int(to_mine.route.back()))
	await _walk(int(to_mine.route.back()))
	await _inspect("BUNDLE")
	_check(hud.take_button.is_visible_in_tree(),"Missing take action")
	await _capture(tag+"-bundle")
	for pressed in [true,false]:
		var click := InputEventMouseButton.new()
		click.button_index = MOUSE_BUTTON_LEFT
		click.pressed = pressed
		click.position = hud.take_button.get_global_rect().get_center()
		get_viewport().push_input(click,true)
		await get_tree().process_frame
	await _settle()
	_check(hud.stock.visible and not stage.terrain.shown.BUNDLE.get_node("Oilcloth").visible,"Pack did not move")
	await _inspect("MINE")
	await _key(KEY_ALT,true)
	await _capture(tag+"-after")
	await _key(KEY_ALT,false)
	await _inspect("BUNDLE")
	_check(hud.title.text=="Empty oilcloth" and not hud.take_button.visible,"Second bundle")
	print("REGION camp ",seed_value," ",kind," · ",Table.woodland.view.steps," steps, packed ",Table.woodland.view.supplies)


func _abbey() -> void:
	stage._reset(8,64)
	await _settle()
	await _open()
	var road := await _select("BRIDGE_ROAD")
	await _commit()
	await _walk(int(road.route.back()))
	var view: Dictionary = Table.woodland.view
	_check(view.markers.has("LEDGER") and view.markers.has("ABBEY_SIGN"),"Missing evidence on direct walk")
	_check(view.read.is_empty() and view.passage.is_empty() and not view.markers.has("MINE"),"Unexpected detour")
	await _key(KEY_ALT,true)
	await _capture("-abbey")
	await _key(KEY_ALT,false)
	await _inspect("LEDGER")
	await _inspect("ABBEY")
	_check("Nell" in stage.hud.text.text,"Missing message at the abbey")
	print("REGION abbey ",Table.woodland.view.steps," steps, read ",Table.woodland.view.read)


func _shore() -> void:
	# The available roads stop at the limits of sight. These footsteps were
	# recorded on seed 6, including the three former wall overlaps (m6o.21).
	stage._send("follow",205447)
	await _walk(208206)
	_check("BELLS" in stage.hud.pins,"No alternative visible at the fork")
	for step in [202115,196701,191287,185873,180458,175044,169630,164216,158802,156095,153389,152034]:
		stage._send("walk",step)
		await _walk(step)
	stage.yaw = -0.36
	stage.pitch = 36
	stage._frame()
	await get_tree().physics_frame
	var wall = stage.terrain.shown.DAM
	var wheel := InputEventMouseButton.new()
	wheel.position = stage.camera.unproject_position(wall.to_global(Vector3(6,1.64,0.4)))
	wheel.button_index = MOUSE_BUTTON_LEFT
	wheel.pressed = true
	stage._unhandled_input(wheel)
	await _walk()
	_check("DAM" in Table.woodland.view.read,"Unresponsive sluice wheel")
	await _capture("-sluices")
	await _inspect("GAUGE")
	for step in [153389,151358,151359]:
		var feet: Vector3 = stage.terrain.point(step)
		for part in wall.get_children():
			if part is MeshInstance3D:
				_check(not part.get_aabb().has_point(part.to_local(feet)),"Masonry covers recorded step")
	for step in [151358,151359,152044,152050,152054,152062,152071,152080,152089,152098,152107,152116,159566,164982]:
		stage._send("walk",step)
		await _walk(step)
	_check("DOOR" not in stage.hud.pins,"Steps named a hidden doorway")
	await _inspect("STEPS")
	stage._send("walk",169717)
	await _walk()
	_check("MINE" not in stage.hud.pins and "DOOR" in stage.hud.pins,"No independent way to the door")
	_check(stage.hud._captions.DOOR.text=="Sealed doorway","Premature identification")
	await _open()
	await _capture("-sealed")
	await _key(KEY_M)
	await _inspect("DOOR")
	_check(stage.hud._captions.DOOR.text=="Ancient Prison","Missing new name")
	await _capture("-door")
	await _open()
	await _capture("-identified")
	print("REGION shore ",Table.woodland.view.steps," steps, found ",Table.woodland.view.read)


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
	if "--shore" in OS.get_cmdline_user_args():
		await _shore()
		if not failure:
			get_tree().quit()
		return
	if "--stories" in OS.get_cmdline_user_args():
		await _mine_camp()
		if "--quick" not in OS.get_cmdline_user_args():
			stage._reset(5,96)
			await _settle()
			await _wait_ms(350)
			await _mine_camp()
			await _abbey()
		if not failure:
			get_tree().quit()
		return
	await _capture("-woods")
	await _open()
	await _capture("-map")
	await _compare_cover("-map")
	await _compare_scale("-close")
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
	await _compare_scale("-overlook")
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
	await _compare_cover("-retrace")
	await _compare_scale("-banks")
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
			await _open()
			await _compare_scale("-endmap"+str(width))
			await _key(KEY_M)
			print("REGION seed 8 width ",width," completed ",Table.woodland.view.steps," steps")
	if not failure:
		get_tree().quit()
