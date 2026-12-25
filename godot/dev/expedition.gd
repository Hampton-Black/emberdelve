extends Node

## ./gradlew expedition --args='--exercise'. Drive the real socket and both worlds on seed 1.
var vale
var dungeon
var terrain
var _shot := ""
var _step := "opening the title"


func _ready() -> void:
	for arg in OS.get_cmdline_user_args():
		if arg.begins_with("--shot="):
			_shot = arg.trim_prefix("--shot=").get_basename()
	Net.error.connect(_fail)
	Net.disconnected.connect(_fail)
	get_tree().create_timer(140).timeout.connect(_fail.bind("Timed out"))
	_run.call_deferred()


func _fail(reason: String) -> void:
	push_error("Expedition failed while %s. %s" % [_step, reason])
	get_tree().quit(1)


func _check(ok: bool, message: String) -> void:
	if not ok:
		_fail(message)


func _capture(tag: String) -> void:
	if _shot.is_empty():
		return
	await get_tree().process_frame
	await RenderingServer.frame_post_draw
	get_viewport().get_texture().get_image().save_png(_shot + "-" + tag + ".png")


func _settle() -> void:
	await get_tree().process_frame
	while Table.actions_held() or $Chrome/Fade.visible or (Table.on_foot and vale.pending):
		await get_tree().process_frame
	var sample := Table.crossing_metrics
	if sample != null and not sample.destination.is_empty():
		# Chrome observes control on the first frame after the fade has gone.
		await get_tree().process_frame
		_check(sample.times.has("ready") and not sample.control.is_empty(),
				"Missing first control for " + sample.destination)
	_check($Chrome/RegionView.visible == Table.on_foot and $Chrome/Frame.visible != Table.on_foot,
			"Both worlds visible or wrong viewport")
	_check(dungeon == $Chrome/Frame/Playfield/WorldView/SubViewport/World, "Recreated dungeon")
	_check(vale == $Chrome/RegionView/SubViewport/Vale, "Recreated region")
	if terrain:
		_check(terrain == vale.terrain, "Rebuilt the landscape")
	print("Expedition · ", _step, " · ", Table.scene.get("roomId", "on foot"))


func _key(code: Key) -> void:
	for down in [true, false]:
		var key := InputEventKey.new()
		key.keycode = code
		key.pressed = down
		Input.parse_input_event(key)
		await get_tree().process_frame


## Send the click through the full window, including the region's SubViewportContainer.
func _click_travel(control: Button) -> void:
	_check(control.is_visible_in_tree() and not control.disabled, "Unavailable: " + control.text)
	for down in [true, false]:
		var click := InputEventMouseButton.new()
		click.position = control.get_global_rect().get_center()
		click.button_index = MOUSE_BUTTON_LEFT
		click.pressed = down
		get_viewport().push_input(click, true)
		await get_tree().process_frame


func _cross(destination: String) -> void:
	_step = "crossing to " + destination
	for door in Table.room().exits:
		if (door.wayOut and destination == "Vale") or door.toRoomId == destination:
			Table.cross_exit(door.id)
			if door.wayOut:
				_check(not Table.leave_confirm.is_empty(), "Missing exit confirmation")
				Table.confirm_leave()
			await _settle()
			return
	_fail("No such door")


func _run() -> void:
	while not Table.expedition:
		await get_tree().process_frame
	Clock.set_enabled(false)
	if $Chrome/Overlay/Toast.text == $Chrome/Overlay/Toast.NO_DM:
		$Chrome/Overlay/Toast.hide()
	vale = $Chrome/RegionView/SubViewport/Vale
	dungeon = $Chrome/Frame/Playfield/WorldView/SubViewport/World
	_step = "choosing the rogue"
	await _key(KEY_2)
	while not Table.on_foot:
		await get_tree().process_frame
	await _settle()
	_check(Table.woodland.members[0].kind == "rogue", "Wrong hero")
	terrain = vale.terrain
	_check(vale.hud.quiet.count_text("Potion") == str(int(Table.woodland.potions)), "Potion count")
	_check(vale.hud.quiet.count_text("Torch") == str(int(Table.woodland.torches)), "Torch count")
	await _capture("start")
	_step = "camping at the safe start"
	await _click_travel(vale.hud.camp_button)
	await _settle()
	_check(Table.woodland.watches == 2, "Camp did not spend two watches")
	_step = "opening the survey"
	await _click_travel(vale.hud.overview_button)
	_check(vale.sheet.visible, "Survey button did not open the survey")
	await _key(KEY_M)
	_check(not vale.sheet.visible, "M did not close the survey")
	await _key(KEY_M)
	_check(vale.sheet.visible, "M did not open the survey")
	vale.sheet.buttons.PILGRIMAGE.pressed.emit()
	while not Table.woodland.has("plan"):
		await get_tree().process_frame
	_check(not vale.sheet.go.disabled, "Pilgrim road unavailable")
	await _capture("survey")
	_step = "walking the pilgrim road"
	vale.sheet.go.pressed.emit()
	while vale.pending:
		await get_tree().process_frame
	_check(not vale.hud.stop_button.disabled and vale.hud.camp_button.disabled,
			"The moving party should be able to stop before camping")
	await _capture("walking")
	await _finish_walk()
	_check(vale.hud.warning.visible, "No sign ahead of the meeting")
	_step = "reading the warning on the road"
	await _capture("sign")
	await _click_travel(vale.hud.quiet.button("Journal"))
	var journal := $Chrome.get_node("%JournalPanel")
	_check(journal.is_visible_in_tree(), "The book did not open the journal in the Vale")
	_check(journal.position.y > vale.hud.warning.get_global_rect().end.y,
			"The journal covers the sign")
	_check(journal.transcript().get_parsed_text().contains(Table.woodland.warning),
			"The journal lost the sign")
	var opening: String = journal.transcript().get_parsed_text()
	_check(opening.count("we’ll regroup at the old mine") == 1 and opening.contains("reliquary"),
			"The journal needs one commission and Nell’s message")
	await _capture("journal")
	await _key(KEY_L)
	_check(not journal.visible, "L did not close the journal")
	var cell := int(Table.woodland.view.at)
	var watch := int(Table.woodland.watches)
	_step = "camping by the tracks"
	vale.hud.camp_button.pressed.emit()
	while Table.on_foot or Table.combat_held():
		await get_tree().process_frame
	await _settle()
	_check(Table.scene.roomId == "clearing", "No clearing")
	await get_tree().create_timer(1.5).timeout
	await _capture("camp")
	_step = "shooting the ambusher"
	var combat: Dictionary = Table.scene.combat
	_check(combat.activeId == "rogue" and not combat.rangedTargets.is_empty(), "No shot")
	var foe: String = combat.rangedTargets[0]
	var verdict := "Your shot kills %s." % Table.entity(foe).name
	Net.shoot(combat.activeId, foe)
	while not Table.on_foot and Table.entity(foe).get("hp", 0) > 0:
		await get_tree().process_frame
	_check(not Table.on_foot and $Chrome/Frame.visible, "Lost the clearing before the last blow")
	var fell := Time.get_ticks_msec()
	await get_tree().create_timer(0.8).timeout
	_check(not Table.on_foot and Table.transcript.back().text.contains(verdict),
			"The last shot needs its verdict before returning to camp")
	_check(not $Chrome.get_node("%InputRow").is_visible_in_tree(), "A clearing offered exploration")
	await _capture("victory")
	while not Table.on_foot:
		await get_tree().process_frame
	print("Clearing visible after last blow: ", Time.get_ticks_msec() - fell, " ms")
	await _settle()
	_check(Table.woodland.view.at == cell and Table.woodland.watches == watch + 2,
			"The camp changed the position or spent another night")
	_step = "resuming the pilgrim road"
	vale._send("follow", -1, "PILGRIMAGE")
	await _finish_walk()
	# The surveyed destination is the road end. Inspect the discovered entrance on foot.
	vale._pick_landmark("ABBEY")
	await _finish_walk()
	_check(vale.hud.enter_button.visible, "No entrance on approach")
	_check(vale.hud.text.text.contains("I can hear Nell") and Table.transcript.back().text == vale.hud.text.text,
			"The journal should match the abbey inspection card")
	await _capture("door")
	for trip in 2:
		_step = "entering the abbey"
		await _click_travel(vale.hud.enter_button)
		while Table.on_foot:
			await get_tree().process_frame
		await _settle()
		_check(Table.scene.roomId == "entrance", "Lost the entrance")
		if trip == 0:
			await _cross("Vale")
			_check(Table.on_foot and vale.hud.enter_button.visible, "Did not return to the door")
			await _capture("return")
	await _cross("objective")
	await _capture("objective")
	Net.use_prop("reliquary", "take")
	while not Table.scene.holdingObjective:
		await get_tree().process_frame
	await _cross("entrance")
	await _cross("Vale")
	while not $Chrome/Overlay/Ending.visible:
		await get_tree().process_frame
	_check(Table.scene.ending.ending == "WON" and Table.scene.ending.sites == ["Drowned Abbey"],
			"Incorrect ending")
	await _capture("ending")
	_step = "starting another expedition"
	await _key(KEY_ENTER)
	while Table.started:
		await get_tree().process_frame
	_check(Table.woodland.is_empty() and $Chrome/Overlay/Title.visible, "Stale expedition")
	terrain = null
	await _key(KEY_1)
	while not Table.on_foot:
		await get_tree().process_frame
	await _settle()
	_check(Table.woodland.land.seed == 2 and Table.woodland.watches == 0, "Old survey or watches")
	_check(Table.woodland.members[0].kind == "fighter", "Hero selection did not reset")
	print("Expedition exercise passed")
	Net.disconnected.disconnect(_fail)
	Net.close()
	await get_tree().process_frame
	get_tree().quit()


func _finish_walk() -> void:
	# Only shorten the animation. Every individual arrival must be accepted by the server.
	while vale.pending or not Table.woodland.view.route.is_empty():
		if not vale.pending:
			vale._process(1.0)
		await get_tree().process_frame
	await _settle()
