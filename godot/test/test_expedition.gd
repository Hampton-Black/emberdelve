extends GutTest

const Fixtures := preload("res://test/scene_fixtures.gd")
const Ending := preload("res://chrome/ending.gd")
const HERO := {"id":"rogue", "kind":"rogue", "name":"Wren", "x":2, "y":2,
	"hp":19, "maxHp":24, "isPlayerControlled":true, "ac":14}


func before_each() -> void:
	Table.reset()
	await wait_process_frames(2)
	Clock.use_backend(VoiceBackend.new())
	Net.outbound.clear()


func after_each() -> void:
	Clock.silence_now()
	Table.reset()


func _road(full: bool) -> Dictionary:
	var data := {"view":{"at":36, "spent":54, "explored":[0,64], "known":[], "visible":[36],
		"markers":{}, "fronts":{}, "route":[], "read":[], "cue":"", "note":"", "waypoint":-1,
		"waypointNearby":false, "reachedWaypoint":-1, "atCrest":false, "nearby":[], "canTake":false},
		"members":[HERO], "entrance":{"id":"ABANDONED_MINE", "name":"Abandoned Mine", "completed":false},
		"watches":3, "fraction":0.5, "deadline":11, "warning":"", "canCamp":true, "potions":2, "torches":1}
	if full:
		var heights := []
		heights.resize(64)
		heights.fill(0)
		data.land = {"width":8,"rows":8,"size":96,"seed":1,"ground":"p".repeat(64),"heights":heights}
		data.party = [{"entityId":"rogue"}]
	return {"type":"woodland","data":data}


func _board() -> Dictionary:
	return Fixtures.scene({"roomId":"entrance", "name":"Pit head", "width":12, "height":12,
		"mode":"EXPLORATION", "combat":null, "objectiveName":"equipment cache", "entities":[HERO],
		"floorType":"STONE", "wallType":"CARVED", "lighting":"TORCHLIT"})


func _words(texts: Array, journal_only := false) -> void:
	for text in texts:
		Net.dispatch({"type":"journey", "journalOnly":journal_only,
			"segment":{"speakerId":"narrator", "text":text}})


func _reading(full: bool, title: String, lines: Array) -> void:
	var card := _road(full)
	card.data.newCue = true
	card.data.view.cue = title
	card.data.view.note = " ".join(lines)
	Net.dispatch(card)
	if full:
		Net.dispatch({"type":"narrationEnd"})
	_words(lines)


func test_readings_leave_the_road_open_and_a_new_inspection_waits_one_sentence() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	var chrome := preload("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	Net.dispatch({"type":"regionTitle"})
	Table.set_started()
	var start := ["You’ve been hired to recover the reliquary from the Drowned Abbey.",
		"Bring news of the missing crew if you can."]
	_reading(true, "The order’s commission", start)
	await wait_process_frames(3)
	var vale := chrome.get_node("RegionView/SubViewport/Vale")
	assert_eq(voice.spoken, [start[0]])
	assert_false(Table.actions_held())
	assert_eq(vale.hud.text.text, " ".join(start))
	assert_eq(vale.hud.subtitles.current_text(), start[0])
	assert_false(vale.hud.subtitles.get_global_rect().intersects(vale.hud.controls.get_global_rect()))
	vale.hud.inspect.emit("BUNDLE")
	assert_eq(Net.outbound.back().action, "walk")
	assert_eq(Net.outbound.back().place, "BUNDLE")
	var note := ["“The rest is below.", "Follow the white marks.”"]
	_reading(false, "Oilcloth bundle", note)
	assert_eq(vale.hud.text.text, " ".join(note), "the whole note is legible immediately")
	assert_eq(voice.spoken, [start[0]])
	voice.release()
	await wait_process_frames(3)
	assert_eq(voice.spoken, [start[0], note[0]])
	assert_eq(vale.hud.subtitles.current_text(), note[0])
	assert_eq(Table.transcript.front().text, " ".join(start))
	vale._send("walk", 37)
	assert_eq(Net.outbound.back().cell, 37)
	var step := _road(false)
	step.data.view.at = 37
	Net.dispatch(step)
	assert_eq(Table.woodland.view.at, 37)
	voice.release()
	await wait_process_frames(3)
	assert_eq(voice.spoken, [start[0], note[0], note[1]])
	assert_eq(Table.transcript.back().text, " ".join(note))
	voice.release()
	await wait_process_frames(2)
	assert_false(Net.outbound.any(func(msg): return msg.type == "spoken"))


func test_readings_keep_the_card_and_journal_with_voice_off() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(false)
	Net.dispatch({"type":"regionTitle"})
	Table.set_started()
	_reading(true, "The order’s commission", ["The old road.", "A note from Nell."])
	await wait_process_frames(2)
	assert_false(Table.actions_held())
	_reading(false, "Split slate", ["Second bell.", "Pell called for help."])
	await wait_process_frames(2)
	assert_eq(Table.woodland.view.note, "Second bell. Pell called for help.")
	assert_eq(Table.transcript.map(func(line): return line.text),
		["The old road. A note from Nell.", "Second bell. Pell called for help."])
	assert_true(voice.spoken.is_empty() and voice.primed.is_empty())
	assert_true(Net.outbound.is_empty())


func test_the_sign_and_walk_arrive_under_speech_and_only_the_latest_cue_follows() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	Net.dispatch(_road(true))
	_words(["High on the ridge.", "The mine comes into sight."])
	await wait_process_frames(2)
	assert_eq(voice.spoken, ["High on the ridge."])
	var sign := _road(false)
	sign.data.merge({"watches":4, "warning":"Fresh prints.", "newCue":true}, true)
	sign.data.view.at = 37
	Net.dispatch(sign)
	assert_eq(Table.woodland.view.at, 37)
	assert_eq(Table.woodland.warning, "Fresh prints.")
	assert_eq(Table.woodland.watches, 4)
	assert_true(Table.woodland.view.route.is_empty())
	assert_false(Table.actions_held())
	_words(["Fresh prints."])
	var step := _road(false)
	step.data.view.at = 38
	Net.dispatch(step)
	assert_eq(Table.woodland.view.at, 38)
	assert_eq(voice.spoken, ["High on the ridge."], "finish this sentence")
	voice.release()
	await wait_process_frames(3)
	assert_eq(voice.spoken, ["High on the ridge.", "Fresh prints."])
	assert_eq(Table.transcript.map(func(line): return line.text),
		["High on the ridge. The mine comes into sight.", "Fresh prints."])
	assert_true(Net.outbound.is_empty(), "a watch cannot acknowledge a combat opening")
	voice.release()
	await wait_process_frames(2)


func test_a_crossing_keeps_the_journal_but_drops_road_speech_and_shows_the_room() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	Net.dispatch(_road(true))
	_words(["Still speaking.", "Last on the road."])
	await wait_process_frames(2)
	var sighting := _road(false)
	sighting.data.newCue = true
	Net.dispatch(sighting)
	_words(["In sight: Abandoned Mine."], true)
	Net.dispatch({"type":"scene", "scene":_board()})
	Table.append_narration({"speakerId":"narrator", "text":"Inside."})
	Table.end_narration()
	await wait_process_frames(2)
	assert_false(Table.on_foot)
	assert_true(Table.can_walk())
	assert_eq(voice.spoken, ["Still speaking."])
	voice.release()
	await wait_process_frames(3)
	assert_eq(voice.spoken, ["Still speaking.", "Inside."])
	assert_eq(Table.transcript.map(func(line): return line.text),
		["Still speaking. Last on the road.", "In sight: Abandoned Mine.", "Inside."])
	assert_true(Net.outbound.is_empty(), "the mine opening still has the floor")
	voice.release()
	await wait_process_frames(2)
	assert_eq(Net.outbound.map(func(message): return message.type), ["spoken"])


func test_entry_and_exit_time_control_independently_of_speech() -> void:
	var chrome := preload("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	Net.dispatch({"type":"regionTitle"})
	Table.set_started()
	Net.dispatch(_road(true))
	await wait_seconds(0.5)
	chrome.get_node("RegionView/SubViewport/Vale").hud.enter_button.pressed.emit()
	var entry := Table.crossing_metrics
	assert_eq(Net.outbound.back().crossingId, entry.id)
	assert_true(entry.times.is_empty(), "sending the request is not an arrival")
	Net.dispatch({"type":"scene", "scene":_board()})
	Table.append_narration({"speakerId":"narrator", "text":"Inside."})
	Table.end_narration()
	await wait_process_frames(2)
	assert_true(entry.times.has("first_subtitle"))
	assert_true(entry.times.received <= entry.times.ready)
	assert_true(entry.times.ready <= entry.times.first_narration)
	assert_eq(entry.control, "", "the fade still covers the board")
	await wait_seconds(0.5)
	assert_eq(entry.control, "walk")
	assert_false(entry.times.has("playback_end_1"))
	voice.release()
	await wait_process_frames(3)
	assert_gt(entry.times.playback_end_1, entry.times.control_walk)
	Net.free_text("rogue", "Look here.")
	Table.end_narration()
	assert_null(Table.crossing_metrics, "a reply without a crossing has no sample")
	await wait_process_frames(2)
	Net.free_text("rogue", "Go back outside.")
	var leaving := Table.crossing_metrics
	var road := _road(false)
	road.data.newCue = true
	Net.dispatch(road.duplicate(true))
	Table.end_narration()
	await wait_seconds(0.5)
	assert_eq(leaving.destination, "vale")
	assert_eq(leaving.control, "walk")
	_words(["One more watch."])
	await wait_process_frames(2)
	assert_gt(leaving.times.first_narration, leaving.times.control_walk)
	voice.release()
	await wait_process_frames(2)
	Net.dispatch(road)
	_words(["A later sighting."])
	await wait_process_frames(2)
	voice.release()
	await wait_process_frames(2)
	assert_true(leaving.times.has("playback_end_1"))
	assert_false(leaving.times.has("playback_end_2"), "another cue belongs to the road")


func test_a_held_opening_names_the_wait_and_records_control_only_after_initiative() -> void:
	var chrome := preload("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	Net.dispatch({"type":"regionTitle"})
	Table.set_started()
	Net.dispatch(_road(true))
	await wait_seconds(0.5)
	chrome.get_node("RegionView/SubViewport/Vale").hud.enter_button.pressed.emit()
	var entry := Table.crossing_metrics
	var fight := _board()
	fight.mode = "COMBAT"
	fight.combat = {"activeId":"rogue", "order":[]}
	Net.dispatch({"type":"scene", "scene":fight})
	Table.append_narration({"speakerId":"narrator", "text":"A wolf leaps."})
	Table.end_narration()
	await wait_seconds(0.5)
	var pending := chrome.get_node("%Veil/Column/Initiative") as Label
	assert_true(pending.is_visible_in_tree())
	assert_false(chrome.get_node("%InputRow").is_visible_in_tree())
	assert_eq(entry.control, "")
	assert_false(entry.times.has("initiative"))
	assert_eq(Net.outbound.back().type, "travel")
	voice.release()
	await wait_process_frames(3)
	assert_false(pending.is_visible_in_tree())
	assert_eq(Net.outbound.back().type, "spoken")
	assert_eq(entry.control, "turn")
	assert_true(entry.times.playback_end_1 <= entry.times.initiative)
	assert_true(entry.times.initiative <= entry.times.control_turn)
	await wait_seconds(Table.CEREMONY_MS / 1000.0 + 0.2)


func test_an_old_end_of_turn_cannot_release_a_new_fight() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	Net.dispatch(_road(true))
	_words(["A watch has passed underground."])
	Net.dispatch({"type":"narrationEnd"}) # The return from the mine.
	await wait_process_frames(2)
	var fight := _board()
	fight.mode = "COMBAT"
	fight.combat = {"activeId":"wolf", "order":[]}
	Net.dispatch({"type":"scene", "scene":fight})
	Table.append_narration({"speakerId":"narrator", "text":"The wolf leaps."})
	Table.end_narration()
	voice.release()
	await wait_process_frames(3)
	assert_eq(voice.spoken, ["A watch has passed underground.", "The wolf leaps."])
	assert_true(Table.combat_held())
	assert_true(Net.outbound.is_empty(), "the clearing still needs its own spoken acknowledgement")
	voice.release()
	await wait_process_frames(3)
	assert_eq(Table.mode, "COMBAT")
	assert_eq(Net.outbound.map(func(message): return message.type), ["spoken"])
	await wait_seconds(Table.CEREMONY_MS / 1000.0 + 0.2)


func _clearing(enemy: String) -> Dictionary:
	return Fixtures.scene({"roomId":"clearing", "name":"Clearing", "width":12, "height":12,
		"mode":"COMBAT", "combat":{"activeId":"rogue", "order":[]}, "floorType":"GRASS",
		"entities":[HERO, {"id":enemy, "hp":4, "isPlayerControlled":false}]})


func _last_blow() -> void:
	Net.dispatch(_road(true))
	Net.dispatch({"type":"scene", "scene":_clearing("wolf")})
	Net.dispatch({"type":"narrationEnd"})
	await wait_seconds(Table.CEREMONY_MS / 1000.0 + 0.2)
	assert_eq(Table.mode, "COMBAT")
	Net.outbound.clear()
	Net.dispatch({"type":"diffs", "diffs":[
		{"kind":"StatChanged", "stat":"hp", "entityId":"wolf", "from":4, "to":0},
		{"kind":"ModeChanged", "mode":"EXPLORATION"}, {"kind":"CombatChanged", "combat":null}]})
	Net.dispatch({"type":"narration", "segment":{
		"speakerId":"narrator", "text":"A graze from your Fire Bolt kills Greyfang."}})


func test_the_last_blow_stays_on_the_board_until_the_voice_finishes() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	await _last_blow()
	await wait_process_frames(3) # The board update can arrive after the voice starts.
	Net.dispatch(_road(false))
	Net.dispatch({"type":"narrationEnd"})
	await wait_process_frames(2)
	assert_false(Table.on_foot)
	assert_false(Table.can_walk())
	assert_eq(Table.entity("wolf").get("hp", -1), 0)
	assert_eq(voice.spoken, ["A graze from your Fire Bolt kills Greyfang."])
	voice.release()
	await wait_process_frames(3)
	assert_true(Table.on_foot)
	assert_true(Net.outbound.is_empty())


func test_a_silent_clearing_has_a_moment_for_the_death_and_the_caption() -> void:
	Clock.set_enabled(false)
	await _last_blow()
	Net.dispatch(_road(false))
	Net.dispatch({"type":"narrationEnd"})
	await wait_process_frames(3)
	assert_false(Table.on_foot)
	assert_eq(Table.entity("wolf").get("hp", -1), 0)
	assert_string_contains(Table.transcript.back().text, "kills Greyfang")
	await wait_seconds(Table.SILENT_VICTORY_MS / 1000.0 + 0.2)
	assert_true(Table.on_foot)
	assert_true(Net.outbound.is_empty())


func test_a_second_camp_fight_waits_for_the_kill_and_its_own_opening() -> void:
	var voice = preload("res://test/test_clock.gd").HeldVoice.new()
	Clock.use_backend(voice)
	Clock.set_enabled(true)
	await _last_blow()
	var next := _clearing("bat")
	next.combat.activeId = "bat"
	Net.dispatch({"type":"scene", "scene":next})
	Net.dispatch({"type":"narration", "segment":{"speakerId":"narrator", "text":"A bat dives."}})
	Net.dispatch({"type":"narrationEnd"})
	await wait_process_frames(3)
	assert_eq(Table.entity("wolf").get("hp", -1), 0)
	assert_eq(voice.spoken.size(), 1)
	voice.release()
	await wait_process_frames(3)
	assert_true(Table.combat_held())
	assert_true(Table.entity("wolf").is_empty())
	assert_true(Net.outbound.is_empty())
	voice.release()
	await wait_process_frames(3)
	assert_eq(Table.mode, "COMBAT")
	assert_eq(Net.outbound.map(func(message): return message.type), ["spoken"])
	await wait_seconds(Table.CEREMONY_MS / 1000.0 + 0.2)


func test_the_travel_controls_follow_the_party_and_keep_the_sign_clear() -> void:
	var chrome := preload("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	Net.dispatch({"type":"regionTitle"})
	Table.set_started()
	Net.dispatch(_road(true))
	await wait_seconds(0.5)
	var vale := chrome.get_node("RegionView/SubViewport/Vale")
	var hud = vale.hud
	var portrait: PartyRing = hud.party.get_node("Plate/Member/Portrait")
	assert_eq(portrait.letter, "W")
	assert_almost_eq(portrait.fraction, 19.0 / 24, 0.001)
	assert_eq(hud.party.get_node("Plate/Member/Col/TravelStats").text, "Rogue   ·   19/24 HP   ·   AC 14")
	assert_false(hud.party.get_global_rect().intersects(hud.message.get_global_rect()))
	assert_eq(hud.quiet.count_text("Potion"), "2")
	assert_eq(hud.quiet.count_text("Torch"), "1")
	assert_true(hud.quiet.button("Potion").disabled and hud.quiet.button("Torch").disabled)
	assert_false(hud.quiet.button("Rest").visible)
	assert_false(hud.camp_button.disabled)
	hud.quiet.button("RotateRight").pressed.emit()
	var yaw: float = vale.yaw
	hud.quiet.button("RotateLeft").pressed.emit()
	assert_almost_eq(vale.yaw, yaw - PI / 2, 0.001)
	assert_true(Net.outbound.is_empty())

	var moving := _road(false)
	moving.data.view.route = [37]
	moving.data.canCamp = false
	Net.dispatch(moving)
	assert_true(hud.camp_button.disabled)
	assert_false(hud.stop_button.disabled)
	hud.stop_button.pressed.emit()
	assert_eq(Net.outbound.back().action, "stop")
	assert_eq(Net.outbound.back().actorId, "rogue")

	var tracks := _road(false)
	tracks.data.merge({"watches":11, "warning":"Fresh prints.",
		"entrance":{}, "potions":0, "torches":3}, true)
	tracks.data.view.cue = "Fresh prints."
	Net.dispatch(tracks)
	await wait_process_frames(2)
	assert_true(hud.warning.is_visible_in_tree())
	assert_string_contains(hud.warning.text, "Fresh prints.")
	assert_false(hud.cue.is_visible_in_tree(), "do not print the sign twice")
	assert_string_contains(hud.watch.text, "Bell sounded")
	assert_false(hud.warning.get_global_rect().intersects(hud.watch.get_global_rect()))
	assert_false(hud.enter_button.visible)
	assert_true(hud.stop_button.disabled)
	assert_false(hud.camp_button.disabled)
	assert_eq(hud.quiet.count_text("Potion"), "0")
	assert_eq(hud.quiet.count_text("Torch"), "3")
	hud.overview_button.pressed.emit()
	assert_true(vale.overview)
	assert_false(hud.camp_button.visible or hud.warning.visible)
	assert_false(hud.quiet.button("RotateLeft").is_visible_in_tree())
	hud.overview_button.pressed.emit()
	assert_false(vale.overview)
	assert_true(hud.warning.visible and not hud.camp_button.disabled)
	Net.dispatch(_road(false))
	assert_true(hud.cue.visible and hud.cue.text.is_empty(), "the old sign shouldn't reappear")
	vale._hover(37, false)
	assert_eq(Net.outbound.back().action, "preview")
	Net.dispatch({"type":"woodland","data":{"id":vale.serial, "route":[37], "cost":48, "label":"Walk"}})
	assert_string_contains(hud.hint.text, "0.25 watches")
	assert_true(Table.woodland.view.route.is_empty())


func test_chrome_and_crossings_keep_both_worlds_and_the_survey_alive() -> void:
	var chrome := preload("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	Net.dispatch({"type":"regionTitle"})
	Table.set_started()
	Net.dispatch(_road(true))
	await wait_seconds(0.5)
	var surface := chrome.get_node("RegionView") as SubViewportContainer
	var frame := chrome.get_node("Frame") as Control
	var vale := surface.get_node("SubViewport/Vale")
	var dungeon := chrome.get_node("%WorldView/SubViewport/World")
	var landscape: Node = vale.terrain
	var camera: Camera3D = vale.camera
	assert_ne(landscape.get_world_3d(), dungeon.get_world_3d())
	assert_true(surface.visible and not frame.visible)
	assert_true(vale.hud.enter_button.visible)
	assert_null(vale.hud.seed_input)
	assert_string_contains(vale.hud.watch.text, "3.50 / 11")
	_words(["In sight: Abandoned Mine."], true)
	await wait_process_frames(2)
	var journal := chrome.get_node("%JournalPanel") as Control
	var press := InputEventKey.new()
	press.keycode = KEY_L
	press.pressed = true
	vale.hud.quiet.button("Journal").pressed.emit()
	assert_true(journal.is_visible_in_tree(), "the road has access to the same journal")
	assert_almost_eq(journal.anchor_top, 0.24, 0.001)
	assert_string_contains(journal.transcript().get_parsed_text(), "Abandoned Mine.")
	vale.hud.enter_button.pressed.emit()
	assert_eq(Net.outbound.back().type, "travel")
	assert_eq(Net.outbound.back().actorId, "rogue")
	assert_eq(Net.outbound.back().place, "ABANDONED_MINE")
	Net.dispatch({"type":"scene","scene":_board()})
	Net.dispatch({"type":"narrationEnd"})
	await wait_seconds(0.5)
	assert_true(frame.visible and not surface.visible)
	assert_false(journal.visible, "the journal closes when the party crosses")
	assert_same(journal, chrome.get_node("%JournalPanel"))
	journal._unhandled_input(press)
	assert_almost_eq(journal.anchor_top, 0.12, 0.001)
	journal.close_journal()
	assert_false(vale.can_process())
	assert_string_contains(chrome.get_node("Frame/Lintel").objective_text(), "equipment cache")
	Table.scene_changed.emit()
	Table.transcript_changed.emit()
	var returning := _road(false)
	returning.data.members = [HERO.merged({"hp":8}, true)]
	returning.data.entrance.completed = true
	Net.dispatch(returning)
	await wait_seconds(0.5)
	assert_true(surface.visible and not frame.visible)
	assert_eq(vale.hud.enter_button.text, "Revisit Abandoned Mine")
	assert_almost_eq(vale.hud.party.get_node("Plate/Member/Portrait").fraction, 8.0 / 24, 0.001)
	vale.hud.quiet.button("Journal").pressed.emit()
	assert_true(journal.visible)
	journal._unhandled_input(press)
	assert_false(journal.visible)
	assert_false(dungeon.can_process())
	assert_same(landscape, vale.terrain)
	assert_same(camera, vale.camera)
	assert_same(vale, surface.get_node("SubViewport/Vale"))
	assert_same(dungeon, chrome.get_node("%WorldView/SubViewport/World"))
	assert_eq(Table.woodland.view.at, 36)
	assert_eq(Table.woodland.land.seed, 1)


func test_a_client_joining_after_defeat_needs_no_board_or_survey() -> void:
	var chrome := preload("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	Net.dispatch({"type":"regionOver","ending":"LOST","sites":[],"loot":0,"watches":4})
	await wait_seconds(1.2)
	assert_true(chrome.get_node("Overlay/Ending").visible)
	assert_false(chrome.get_node("Overlay/Title").visible)
	assert_false(Table.scene.has("roomId"))
	assert_true(Table.woodland.is_empty())


func test_only_the_region_report_ends_the_journey_and_restart_clears_the_survey() -> void:
	Net.dispatch({"type":"regionTitle"})
	Net.dispatch(_road(true))
	Table.set_scene(_board())
	var page := Ending.new()
	add_child_autofree(page)
	var report := {"type":"regionOver","ending":"WON","sites":["Abandoned Mine","Drowned Abbey"],
			"loot":1,"watches":14}
	Net.dispatch(report)
	await wait_process_frames(3)
	assert_true(page.visible)
	assert_eq(Ending.ledger(report), [["SITES COMPLETED","2"],["","Abandoned Mine"],
			["","Drowned Abbey"],["LOOT","1"],["WATCHES SPENT","14"]])
	assert_true(page._rows.has_node("AbandonedMine"))
	assert_true(page._rows.has_node("DrownedAbbey"))
	assert_eq(page._restart.tooltip_text, "NEW EXPEDITION")
	assert_gt(page.delay_for({"ending":"LOST"}), 0.0)
	page._restart.pressed.emit()
	assert_eq(Net.outbound.back().type, "restart")
	Net.dispatch({"type":"regionTitle"})
	assert_false(Table.started)
	assert_true(Table.woodland.is_empty())
	assert_true(Table.scene.is_empty())
	assert_false(page.visible)
