extends GutTest
const SceneFixtures := preload("res://test/scene_fixtures.gd")

## Headless pins for the chrome: the crypt sits in a playfield, the log is rebuilt from
## Table, the box locks while the DM has the floor, and the title click takes the floor
## before it asks the server to begin.

const CRYPT := {
	"roomId": "crypt", "name": "The Crypt", "width": 12, "height": 12,
	"floorType": "STONE", "wallType": "CARVED", "lighting": "TORCHLIT",
	"mode": "EXPLORATION", "combat": null,
	"props": [],
	"entities": [{"id": "fighter", "kind": "fighter", "name": "Roderick", "x": 2, "y": 2,
		"hp": 12, "maxHp": 12, "isPlayerControlled": true, "ac": 17}],
}


func before_each() -> void:
	Table.reset()
	Clock.silence_now()
	await get_tree().process_frame
	await get_tree().process_frame
	Clock.use_backend(VoiceBackend.new())
	Table.set_scene(SceneFixtures.scene(CRYPT))
	Net.outbound.clear()


func after_each() -> void:
	Clock.silence_now()
	await get_tree().process_frame
	await get_tree().process_frame


func _transcript() -> RichTextLabel:
	var script: GDScript = load("res://chrome/transcript.gd")
	assert_not_null(script, "transcript.gd")
	if script == null:
		return RichTextLabel.new()
	var node: RichTextLabel = script.new()
	add_child_autofree(node)
	return node


func _input_box() -> LineEdit:
	var script: GDScript = load("res://chrome/input_box.gd")
	assert_not_null(script, "input_box.gd")
	if script == null:
		return LineEdit.new()
	var node: LineEdit = script.new()
	add_child_autofree(node)
	return node


func _title() -> Control:
	var script: GDScript = load("res://chrome/title.gd")
	assert_not_null(script, "title.gd")
	if script == null:
		return Control.new()
	var node: Control = script.new()
	add_child_autofree(node)
	return node


func _skill_check() -> Dictionary:
	return {
		"request": {"dice": "1d20", "modifier": 5, "advantage": "NORMAL",
			"purpose": "SKILL_CHECK", "actorId": "fighter", "targetId": null,
			"dc": 20, "skill": "ATHLETICS"},
		"faces": [17], "total": 22, "outcome": "SUCCESS",
	}


# ---- Transcript: rebuilt from Table, never appended to

func test_a_prose_line_is_coloured_by_who_spoke() -> void:
	Table.transcript.append({"kind": "prose", "speakerId": "narrator",
		"text": "The lid is stone."})
	var record := _transcript()
	assert_eq(record.text, "[color=#d8cbb2]The lid is stone.[/color]")


func test_the_players_line_is_a_different_blue() -> void:
	Table.transcript.append({"kind": "prose", "speakerId": "player",
		"text": "look at the sarcophagus"})
	var record := _transcript()
	assert_eq(record.text, "[color=#7fa8d0]look at the sarcophagus[/color]")


func test_a_second_skeletons_line_uses_the_hostile_green_not_narrator_tan() -> void:
	var crypt := CRYPT.duplicate(true)
	crypt["entities"] = CRYPT["entities"] + [
		{"id": "skeleton-2", "kind": "skeleton", "name": "Skrix", "x": 7, "y": 6,
			"hp": 6, "maxHp": 6, "isPlayerControlled": false},
	]
	Table.set_scene(SceneFixtures.scene(crypt))
	Table.transcript.append({"kind": "prose", "speakerId": "skeleton-2",
		"text": "Skrix hisses."})
	var record := _transcript()
	assert_eq(record.text, "[color=#c3b1dc]Skrix hisses.[/color]")


func test_a_brutes_line_uses_the_hostile_green_not_narrator_tan() -> void:
	var crypt := CRYPT.duplicate(true)
	crypt["entities"] = CRYPT["entities"] + [
		{"id": "brute", "kind": "brute", "name": "Brakk", "x": 5, "y": 5,
			"hp": 16, "maxHp": 16, "isPlayerControlled": false},
	]
	Table.set_scene(SceneFixtures.scene(crypt))
	Table.transcript.append({"kind": "prose", "speakerId": "brute",
		"text": "Brakk growls."})
	var record := _transcript()
	assert_eq(record.text, "[color=#c3b1dc]Brakk growls.[/color]")


func test_a_roll_line_names_who_rolled_and_takes_its_tone_from_tumble() -> void:
	Table.transcript.append({"kind": "roll", "result": _skill_check()})
	var record := _transcript()
	# Caption is already pinned in test_tumble; this pin is the log's layout around it,
	# and that the name comes from the scene rather than the speaker-colour table.
	assert_eq(record.text,
		"[color=#9ec46a]Roderick  ATHLETICS CHECK  DC 20  17 + 5 = 22  [b]SUCCESS[/b][/color]")


func test_prose_and_rolls_share_one_list_in_arrival_order() -> void:
	Table.transcript.append({"kind": "roll", "result": _skill_check()})
	Table.transcript.append({"kind": "prose", "speakerId": "narrator",
		"text": "The lid grinds."})
	var record := _transcript()
	var roll_at := record.text.find("Roderick")
	var prose_at := record.text.find("The lid grinds.")
	assert_ne(roll_at, -1)
	assert_ne(prose_at, -1)
	assert_lt(roll_at, prose_at)


func test_a_parley_renders_without_empty_lines_between_speakers() -> void:
	# emberdelve-7o6: narrator prose beside a quotation used to carry the model's newlines into
	# the record, and every exchange rendered with blank lines stacked between the speakers.
	var record := _transcript()
	Table.append_narration({"speakerId": "narrator", "text": "\n\nThe skeleton spits. \n\n\n"})
	Table.append_narration({"speakerId": "skeleton", "text": "None of your business."})
	Table.append_narration({"speakerId": "narrator", "text": "\nIt waits.\n"})
	await wait_frames(6)
	assert_eq(record.text,
		"[color=#d8cbb2]The skeleton spits.[/color]\n\n"
		+ "[color=#c3b1dc]None of your business.[/color]\n\n"
		+ "[color=#d8cbb2]It waits.[/color]")


func test_the_log_rebuilds_when_table_changes_and_nothing_else_writes_it() -> void:
	var record := _transcript()
	assert_eq(record.text, "")
	Table.say_as_player("heave the lid open")
	assert_eq(record.text, "[color=#7fa8d0]heave the lid open[/color]")


# ---- Input box: locked while the DM has the floor; local echo then the wire

func test_the_box_is_locked_while_the_dm_has_the_floor() -> void:
	var box := _input_box()
	Table.set_started()
	assert_false(box.editable)
	assert_eq(box.placeholder_text, "Wait for the DM…")
	box.text_submitted.emit("sneak a turn in")
	assert_eq(Table.transcript.size(), 0)
	assert_eq(Net.outbound.size(), 0)


func test_the_box_is_locked_while_disconnected() -> void:
	Table.connected = false
	Table.started = true
	Table.awaiting_dm = false
	var box := _input_box()
	assert_false(box.editable)
	box.text_submitted.emit("a turn while the socket is down")
	assert_eq(Table.transcript.size(), 0)
	assert_eq(Net.outbound.size(), 0)


func test_the_box_relocks_when_the_server_returns() -> void:
	Table.connected = false
	Table.started = true
	Table.awaiting_dm = false
	var box := _input_box()
	assert_false(box.editable)
	Net.connected.emit()
	assert_true(Table.connected)
	assert_true(box.editable)


func test_enter_echoes_locally_then_sends_free_text() -> void:
	var box := _input_box()
	Table.connected = true
	Table.started = true
	Table.awaiting_dm = false
	Table.started_changed.emit()
	assert_true(box.editable)

	var order: Array[String] = []
	Table.transcript_changed.connect(func() -> void:
		order.append("echo")
		order.append("sends_%d" % Net.outbound.size()))

	box.text_submitted.emit("look at the sarcophagus")

	assert_eq(order, ["echo", "sends_0"], "the keypress is acknowledged before the wire")
	assert_eq(Table.transcript.size(), 1)
	assert_eq(Table.transcript[0]["speakerId"], "player")
	assert_eq(Table.transcript[0]["text"], "look at the sarcophagus")
	assert_true(Table.awaiting_dm)
	assert_eq(box.text, "")
	assert_false(box.editable)

	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "freeText")
	assert_eq(Net.outbound[0]["actorId"], "fighter")
	assert_eq(Net.outbound[0]["text"], "look at the sarcophagus")


# ---- Title: take the floor, then ask for the opening

func test_a_title_click_is_refused_while_disconnected() -> void:
	Table.connected = false
	var title := _title()
	assert_true(title.visible)
	var card: Control = title.get_node("Plate/Pregens").get_child(0)
	assert_lt(card.modulate.a, 1.0, "the cards dim until the socket is up")

	var click := InputEventMouseButton.new()
	click.pressed = true
	title.gui_input.emit(click)

	assert_false(Table.started)
	assert_eq(Net.outbound.size(), 0)
	assert_true(title.visible)

	Net.connected.emit()
	assert_eq(title.modulate.a, 1.0)


func test_a_title_click_takes_the_floor_then_asks_the_server_to_begin() -> void:
	Table.connected = true
	var title := _title()
	assert_true(title.visible)
	assert_false(Table.started)

	var order: Array[String] = []
	Table.started_changed.connect(func() -> void:
		order.append("set_started")
		order.append("sends_%d" % Net.outbound.size()))

	var click := InputEventMouseButton.new()
	click.pressed = true
	title.gui_input.emit(click)

	assert_eq(order, ["set_started", "sends_0"],
		"the DM has the floor from this moment, not from the first token")
	assert_true(Table.started)
	assert_true(Table.awaiting_dm)
	assert_false(title.visible)

	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "begin")


func test_a_second_click_does_not_begin_again() -> void:
	Table.connected = true
	var title := _title()
	var click := InputEventMouseButton.new()
	click.pressed = true
	title.gui_input.emit(click)
	title.gui_input.emit(click)
	assert_eq(Net.outbound.size(), 1)


# ---- Scene tree

func test_the_project_boots_into_chrome_with_an_empty_stretching_world() -> void:
	assert_eq(ProjectSettings.get_setting("application/run/main_scene"),
		"res://chrome/chrome.tscn")
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)

	assert_eq(chrome.get_node_or_null("World"), null,
		"one World — the Node3D inside the SubViewport, not a second container")

	var view: SubViewportContainer = chrome.get_node_or_null("%WorldView")
	assert_not_null(view, "WorldView is the playfield hole, addressed by unique name")
	if view == null:
		return
	assert_true(view.stretch)
	assert_eq(view.texture_filter, CanvasItem.TEXTURE_FILTER_LINEAR,
		"locked look: linear sample at native resolution")

	var sub: SubViewport = view.get_node("SubViewport")
	assert_false(sub.snap_2d_transforms_to_pixel)
	var win := chrome.get_viewport().get_visible_rect().size
	assert_eq(view.size, win, "the veil: the room fills the window, the chrome floats over it")
	assert_eq(sub.size.x, int(view.size.x), "the SubViewport is the playfield, not the window")
	assert_eq(sub.size.y, int(view.size.y), "height follows the playfield Control")

	var world: Node3D = sub.get_node("World")
	assert_not_null(world.get_node_or_null("Camera3D"))
	assert_not_null(world.get_node_or_null("Room"), "Task 17 hangs the room here")
	assert_not_null(world.get_node_or_null("Props"), "Task 18 hangs props here")
	assert_not_null(world.get_node_or_null("Tokens"), "Task 19 hangs tokens here")
	assert_not_null(world.get_node_or_null("Overlay"), "Task 20 hangs the click overlay here")
	var cam: Camera3D = world.get_node("Camera3D")
	assert_eq(cam.projection, Camera3D.PROJECTION_PERSPECTIVE)

	assert_eq(chrome.get_node_or_null("Overlay/Log"), null,
		"the log left the overlay; it lives in the chin")
	assert_eq(chrome.get_node_or_null("Frame/Stone"), null, "no stone bezel around the room")
	var chin: Control = chrome.get_node_or_null("%Chin")
	assert_not_null(chin, "Chin holds the log while fighting")
	if chin == null:
		return
	assert_false(chin.visible, "exploring wears the veil; the chin is the combat dress")
	var record: RichTextLabel = chrome.get_node("%Chin/Row/Log/VBox/Transcript")
	assert_true(record.bbcode_enabled)
	assert_true(record.scroll_following)
	assert_true(record.selection_enabled)
	var input: LineEdit = chrome.get_node("%InputBox")
	assert_eq(input.placeholder_text, "What do you do?")
	assert_eq(input.get_parent(), chrome.get_node("%InputRow"), "the input floats in the veil")
	chin.visible = true
	await wait_process_frames(2)
	assert_true(chin is FiligreePanel, "artboard 7: the chin is a filigree box")
	assert_lt(chin.size.x, win.x * 0.3, "the chin is the bottom-right corner, not a wall")
	assert_almost_eq(chin.global_position.x + chin.size.x, win.x - 18.0, 2.0)
	assert_almost_eq(chin.global_position.y + chin.size.y, win.y - 18.0, 2.0)
	var row: Control = chrome.get_node("%Chin/Row")
	assert_eq(row.get_child(0), chrome.get_node("%Readout").get_parent(), "the readout sits on top")
	assert_eq(chrome.get_node("%ChinDice").get_parent(), chrome.get_node("%Readout").get_parent(),
		"the attack's die sits beside its line")
	assert_eq(row.get_child(1), chrome.get_node("%Chin/Row/Log"), "then the log")
	assert_eq((chrome.get_node("%ChinPrompt") as Label).text, "SAY SOMETHING, OR CLICK TO ACT")
	assert_null(chrome.get_node_or_null("%ChinStage"), "the verbs left the chin")
	var bar: Control = chrome.get_node_or_null("%ActionBar")
	assert_not_null(bar, "the action bar, bottom centre")
	if bar != null:
		assert_true(bar is FiligreePanel)
		assert_false(bar.visible, "no action bar while exploring")
		assert_eq(chrome.get_node("%CombatVerbs").get_parent(), bar.get_node("Col/Row"))
	chin.visible = false

	var lintel: Control = chrome.get_node_or_null("%Lintel")
	assert_not_null(lintel, "the room name sits on the lintel")
	if lintel == null:
		return
	assert_eq(lintel.location_text(), "THE CRYPT", "the server's name for the room")
	assert_true(lintel.visible)
	assert_not_null(chrome.get_node_or_null("%QuietBar"), "the quiet bar, top right")
	assert_not_null(chrome.get_node_or_null("%JournalPanel"), "the journal, behind L")
	assert_false(FileAccess.file_exists("res://chrome/exploration_bar.gd"),
		"the quiet bar replaced the exploration bar")

	assert_not_null(chrome.get_node_or_null("%DiceTray"),
		"the tray lives in the check overlay")
	assert_eq(chrome.get_node_or_null("Overlay/DiceTray"), null,
		"the tray left the overlay")
	assert_eq(world.get_node_or_null("DiceTray"), null,
		"not inside the World viewport")
	assert_eq(sub.get_node_or_null("DiceTray"), null)
	assert_not_null(chrome.get_node("Overlay/Toast"))
	assert_not_null(chrome.get_node("Overlay/Banner"))
	assert_not_null(chrome.get_node("Overlay/Title"))
	assert_eq(chrome.get_node_or_null("Overlay/CombatBar"), null,
		"the old 42px sky strip is gone")
	assert_not_null(chrome.get_node_or_null("%CombatChips"),
		"initiative lives over the playfield")
	assert_not_null(chrome.get_node_or_null("%CombatVerbs"),
		"verbs live in the action bar")
	assert_false(FileAccess.file_exists("res://chrome/defeat.gd"),
		"defeat.gd is gone; the ending page replaced it")
	assert_false(FileAccess.file_exists("res://chrome/defeat.gd.uid"))
	assert_eq(chrome.get_node_or_null("Overlay/Defeat"), null,
		"Overlay/Defeat is gone; the ending page replaced it")
	assert_not_null(chrome.get_node_or_null("Overlay/Ending"))
	var ending_restart: Node = null
	var ending_node: Node = chrome.get_node_or_null("Overlay/Ending")
	if ending_node != null:
		ending_restart = ending_node.find_child("Restart", true, false)
	assert_not_null(ending_restart, "DESCEND AGAIN is the way on")
	var debug_bar := chrome.get_node_or_null("Overlay/DebugBar")
	assert_not_null(debug_bar, "the debug bar is overlay chrome")
	if debug_bar == null:
		return
	assert_true(debug_bar is HBoxContainer)
	assert_eq(debug_bar.get_child_count(), 19)
	assert_eq(chrome.get_node("Overlay/Banner").visible, not Table.connected,
		"the banner is the developer's loop, not a modal")
	assert_true(chrome.get_node("Overlay/Title").visible)

	var record_size := record.get_theme_font_size("normal_font_size")
	assert_eq(record_size, 13, "chrome type matches the browser log, not the engine default")

	var tray: Control = chrome.get_node("%DiceTray")
	assert_eq(tray.get_parent().name, "CheckOverlay", "the tray is thrown over the room")

	var gallery := CRYPT.duplicate(true)
	gallery["roomId"] = "gallery"
	gallery["name"] = "The Long Gallery"
	Table.set_scene(SceneFixtures.scene(gallery))
	assert_eq(lintel.location_text(), "THE LONG GALLERY")

	var playfield: Control = chrome.get_node_or_null("Frame/Playfield")
	assert_not_null(playfield, "Playfield")
	if playfield != null:
		assert_lt(playfield.anchor_left, 0.06, "no left character column")
	var badge: Control = chrome.get_node_or_null("%PartyBadge")
	assert_not_null(badge, "the party floats over the playfield")
	if badge != null and view.size.x > 0.0:
		var over := view.get_global_rect()
		var at := badge.global_position + badge.size * 0.5
		assert_true(over.has_point(at), "the badge sits on the crypt, not beside it")


# ---- Party badge: reads Table, floats over the playfield, ignores the pointer

func _badge() -> Control:
	var script: GDScript = load("res://chrome/party_badge.gd")
	assert_not_null(script, "party_badge.gd")
	if script == null:
		return Control.new()
	var node: Control = script.new()
	add_child_autofree(node)
	return node


func test_the_party_badge_names_the_player_and_their_armour() -> void:
	var badge := _badge()
	var name_l: Label = badge.find_child("Name", true, false)
	var hp_l: Label = badge.find_child("Hp", true, false)
	var ac_l: Label = badge.find_child("Ac", true, false)
	assert_not_null(name_l, "Name")
	assert_not_null(hp_l, "Hp")
	assert_not_null(ac_l, "Ac")
	if name_l == null or hp_l == null or ac_l == null:
		return
	assert_eq(name_l.text, "Roderick")
	assert_eq(hp_l.text, "12/12")
	assert_eq(ac_l.text, "17", "the armour class the server sent, not a table of kinds")


## Shield moves the number mid-fight, and the combat view carries it (emberdelve-chr.3).
func test_the_party_badge_shows_the_armour_class_the_fight_says() -> void:
	var badge := _badge()
	var ac_l: Label = badge.find_child("Ac", true, false)
	var shielded: Dictionary = SceneFixtures.scene(CRYPT).duplicate(true)
	shielded["mode"] = "COMBAT"
	shielded["combat"] = {"order": [], "activeId": "skeleton", "round": 1, "armour": {"fighter": 22}}
	Table.set_scene(shielded)
	assert_eq(Table.ac_of("fighter"), 22)
	assert_eq(ac_l.text, "22")


func test_the_hp_bar_shortens_without_changing_colour() -> void:
	var badge := _badge()
	var fill: ColorRect = badge.find_child("HpFill", true, false)
	assert_not_null(fill, "HpFill")
	if fill == null:
		return
	assert_eq(fill.color, Color("7fae56"))
	assert_almost_eq(fill.anchor_right, 1.0, 0.001)

	Table.scene["entities"][0]["hp"] = 6
	Table.scene_changed.emit()
	var hp_l: Label = badge.find_child("Hp", true, false)
	assert_not_null(hp_l, "Hp")
	if hp_l == null:
		return
	assert_eq(hp_l.text, "6/12")
	assert_almost_eq(fill.anchor_right, 0.5, 0.001)
	assert_eq(fill.color, Color("7fae56"), "green is allegiance, not a wound warning")


func test_the_badge_ignores_the_pointer() -> void:
	var badge := _badge()
	assert_eq(badge.mouse_filter, Control.MOUSE_FILTER_IGNORE)
	for child in badge.find_children("*", "Control", true, false):
		assert_eq((child as Control).mouse_filter, Control.MOUSE_FILTER_IGNORE,
			"%s must not shadow the board" % child.name)


func test_q_and_e_step_the_corner_through_chrome() -> void:
	# Production: the rig sits in a SubViewport and never sees window keys. Chrome forwards.
	# Isolation tests that parent CameraRig to GUT's root cannot fail if this path is removed.
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(2)
	var world: Node3D = chrome.get_node_or_null("%WorldView/SubViewport/World")
	assert_not_null(world, "World sits in the playfield SubViewport")
	if world == null:
		return
	assert_not_null(world.rig, "World.rig")
	if world.rig == null:
		return
	assert_eq(world.rig.corner, 0)
	var q := InputEventKey.new()
	q.keycode = KEY_Q
	q.pressed = true
	chrome._unhandled_input(q)
	assert_eq(world.rig.corner, 3, "Q turns counter-clockwise through Chrome")
	var e := InputEventKey.new()
	e.keycode = KEY_E
	e.pressed = true
	chrome._unhandled_input(e)
	assert_eq(world.rig.corner, 0, "E turns clockwise, back to the start")


func test_the_window_opens_larger_than_the_plan_s_720p_default() -> void:
	# 1280×720 makes the overlay feel like a postage stamp and the default 16px type
	# huge inside it. A 1080p viewport is the same density with room to see the room.
	assert_eq(ProjectSettings.get_setting("display/window/size/viewport_width"), 1920)
	assert_eq(ProjectSettings.get_setting("display/window/size/viewport_height"), 1080)


# ---- Ending page: derived from the report, never from hit points

func _ending_page() -> Control:
	var script: GDScript = load("res://chrome/ending.gd")
	assert_not_null(script, "ending.gd")
	if script == null:
		return Control.new()
	var node: Control = script.new()
	add_child_autofree(node)
	return node


func _ending_report(kind: String, extra: Dictionary = {}) -> Dictionary:
	var report := {
		"ending": kind,
		"partyNames": ["Roderick"],
		"roomName": "The Ashen Crypt",
		"objectiveName": "reliquary",
		"roomsEntered": 1,
		"roomsInSite": 2,
		"potionsUsed": 0,
		"potionsBrought": 2,
		"torchesUsed": 0,
		"torchesBrought": 2,
		"fights": 0,
		"objective": "LEFT_WHERE_IT_LAY",
		"lootTaken": 0,
		"lootInSite": 6,
	}
	for key in extra:
		report[key] = extra[key]
	return report


func test_ledger_counts_loot_taken_of_loot_in_the_site() -> void:
	var script: GDScript = load("res://chrome/ending.gd")
	var rows: Array = script.ledger(_ending_report("EXTRACTED_WITHOUT", {
		"lootTaken": 2,
		"lootInSite": 6,
	}))
	assert_true(rows.has(["LOOT", "2 / 6"]), str(rows))


func test_zero_hp_without_an_ending_report_shows_no_page() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["entities"][0]["hp"] = 0
	Table.scene.erase("ending")
	Table.scene_changed.emit()
	await wait_frames(1)
	assert_false(page.visible, "the page is not derived from hit points")


func test_party_lost_sentence_is_ash() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["ending"] = _ending_report("PARTY_LOST")
	Table.scene_changed.emit()
	await wait_seconds(page.IMPACT_SECONDS + page.DEATH_A_SECONDS + 0.05)
	assert_true(page.visible)
	var sentence: Label = page.find_child("Sentence", true, false)
	assert_not_null(sentence, "Sentence")
	if sentence == null:
		return
	assert_eq(sentence.text, "Roderick fell in the Ashen Crypt.")
	assert_eq(sentence.get_theme_color("font_color"), page.ASH)


func test_extracted_with_objective_is_daylight() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["ending"] = _ending_report("EXTRACTED_WITH_OBJECTIVE", {
		"objective": "CARRIED_OUT",
		"hurt": "barely marked",
	})
	Table.scene_changed.emit()
	await wait_frames(1)
	assert_true(page.visible)
	var sentence: Label = page.find_child("Sentence", true, false)
	assert_not_null(sentence, "Sentence")
	if sentence == null:
		return
	assert_eq(sentence.text, "Roderick came out with the reliquary.")
	assert_eq(sentence.get_theme_color("font_color"), page.DAYLIGHT)


func test_extracted_without_is_daylight_and_immediate() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["ending"] = _ending_report("EXTRACTED_WITHOUT", {"hurt": "bloodied"})
	Table.scene_changed.emit()
	await wait_frames(1)
	assert_true(page.visible, "extraction shows the page at once")
	var sentence: Label = page.find_child("Sentence", true, false)
	assert_not_null(sentence, "Sentence")
	if sentence == null:
		return
	assert_eq(sentence.text, "Roderick came out.")
	assert_eq(sentence.get_theme_color("font_color"), page.DAYLIGHT)


func test_party_lost_waits_for_the_fall() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["ending"] = _ending_report("PARTY_LOST")
	Table.scene_changed.emit()
	await wait_frames(1)
	assert_false(page.visible, "the page waits for IMPACT_SECONDS + Death_A")
	await wait_seconds(page.IMPACT_SECONDS + page.DEATH_A_SECONDS + 0.05)
	assert_true(page.visible)


func test_descend_again_is_live_while_the_dm_speaks() -> void:
	var page := _ending_page()
	Table.set_started()
	Table.awaiting_dm = true
	Table.scene["ending"] = _ending_report("EXTRACTED_WITHOUT", {"hurt": "barely marked"})
	Table.scene_changed.emit()
	await wait_frames(1)
	Table.say_as_player("last words")
	var restart: Button = page.find_child("Restart", true, false)
	assert_not_null(restart, "Restart")
	if restart == null:
		return
	assert_false(restart.disabled)
	restart.pressed.emit()
	assert_true(Table._restarting, "expect_restart before Net.restart")
	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "restart")
	var next_site := SceneFixtures.scene(CRYPT)
	next_site["delveNumber"] = 2
	Table.set_scene(next_site)
	assert_true(Table.started, "an extraction skips hero selection")
	assert_true(Table.awaiting_dm, "hold input for the next opening")
	assert_eq(Table.transcript, [])
	assert_false(page.visible)
	Table.end_narration()
	await wait_frames(1)
	assert_false(Table.awaiting_dm)


func test_the_ledger_is_rows_of_the_reports_figures() -> void:
	var script: GDScript = load("res://chrome/ending.gd")
	var rows: Array = script.ledger(_ending_report("EXTRACTED_WITH_OBJECTIVE", {
		"roomsEntered": 3, "roomsInSite": 5, "potionsUsed": 1, "fights": 2,
		"objective": "CARRIED_OUT"}))
	assert_eq(rows, [
		["ROOMS", "3 / 5"], ["POTIONS", "1 / 2"], ["TORCHES", "0 / 2"], ["FIGHTS", "2"],
		["LOOT", "0 / 6"], ["THE RELIQUARY", "carried out"]])
	assert_eq(script.hurt_line("barely marked"), "Barely marked.")
	assert_eq(script.hurt_line(""), "")


func test_a_loss_greys_the_diamond_and_an_extraction_lights_it() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["ending"] = _ending_report("EXTRACTED_WITHOUT", {"hurt": "bloodied"})
	Table.scene_changed.emit()
	await wait_frames(1)
	var diamond: ChromeDiamond = page.find_child("Line", true, false).get_children().filter(
		func(n: Node) -> bool: return n is ChromeDiamond)[0]
	assert_eq(diamond.color, Palette.EMBER)
	assert_eq((page.find_child("Hurt", true, false) as Label).text, "Bloodied.")
	assert_eq(page.find_child("Ledger", true, false).get_child_count(), 6)
	Table.scene["ending"] = _ending_report("PARTY_LOST")
	Table.scene_changed.emit()
	await wait_frames(1)
	assert_eq(diamond.color, Palette.DISABLED)
	assert_false((page.find_child("Hurt", true, false) as Label).visible)


func test_enter_descends_again_and_the_button_waits_for_the_site() -> void:
	Table.set_started()
	var page := _ending_page()
	Table.scene["ending"] = _ending_report("EXTRACTED_WITHOUT")
	Table.scene_changed.emit()
	await wait_frames(1)
	var key := InputEventKey.new()
	key.keycode = KEY_ENTER
	key.pressed = true
	page._unhandled_key_input(key)
	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "restart")
	var restart: Button = page.find_child("Restart", true, false)
	var working: Control = page.find_child("Working", true, false)
	assert_false(restart.visible)
	assert_true(working.visible, "Laying out the site… while the server works")
	page._unhandled_key_input(key)
	assert_eq(Net.outbound.size(), 1, "a second Enter sends nothing")
	Table.errored.emit("dress pass failed")
	assert_true(restart.visible, "an error offers the button again")
	assert_false(working.visible)


func test_ending_page_delay_matches_the_token_impact() -> void:
	var page := _ending_page()
	var token_script: GDScript = load("res://world/tokens/token.gd")
	assert_not_null(token_script, "token.gd")
	if token_script == null:
		return
	assert_eq(page.IMPACT_SECONDS, token_script.IMPACT_SECONDS)
	assert_eq(page.DEATH_A_SECONDS, 0.8)
	assert_eq(page.delay_for(_ending_report("PARTY_LOST")),
		page.IMPACT_SECONDS + page.DEATH_A_SECONDS)
	assert_eq(page.delay_for(_ending_report("EXTRACTED_WITHOUT")), 0.0)


func test_ending_hides_input_and_bars_and_dismisses_leave_confirm() -> void:
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	Table.set_started()
	Table.awaiting_dm = false
	var title: Control = chrome.get_node_or_null("Overlay/Title")
	if title != null:
		title.visible = false
	Table.leave_confirm = {"exit_id": "stair-south", "holding": false}
	Table.leave_confirm_changed.emit()
	var next := Table.scene.duplicate(true)
	next["ending"] = _ending_report("EXTRACTED_WITHOUT", {"hurt": "barely marked"})
	Table.set_scene(next)
	await wait_frames(2)
	var input: LineEdit = chrome.get_node_or_null("%InputBox")
	assert_not_null(input, "InputBox")
	if input != null:
		assert_false(input.visible)
	var quiet: Control = chrome.get_node_or_null("%QuietBar")
	assert_not_null(quiet, "QuietBar")
	if quiet != null:
		assert_false(quiet.visible)
	var debug_bar: Control = chrome.get_node_or_null("Overlay/DebugBar")
	if debug_bar != null:
		assert_false(debug_bar.visible)
	var confirm: Control = chrome.get_node_or_null("%LeaveConfirm")
	if confirm != null:
		assert_false(confirm.visible)
	var transcript: Control = chrome.get_node_or_null("%Chin/Row/Log/VBox/Transcript")
	assert_not_null(transcript, "transcript stays")
	if transcript != null:
		assert_true(transcript.visible)
	var ending: Control = chrome.get_node_or_null("Overlay/Ending")
	assert_not_null(ending, "Ending")
	if ending != null:
		assert_true(ending.visible)
		var chin: Control = chrome.get_node_or_null("%Chin")
		var view: Control = chrome.get_node_or_null("%WorldView")
		var panel: Control = ending.get_node("Field/Panel")
		var dim: Control = ending.get_node("Dim")
		if chin != null:
			assert_lt(panel.global_position.y + panel.size.y, chin.global_position.y + 1.0,
				"the page never reaches the chin")
			var close: Control = chin if chin.visible else chrome.get_node("%Subtitles").get_parent()
			assert_almost_eq(dim.global_position.y + dim.size.y, close.global_position.y, 1.0,
				"the dim stops where the DM's last lines are, so they stay readable")
		if view != null and view.size.x > 0.0:
			var middle := panel.global_position.x + panel.size.x * 0.5
			assert_almost_eq(middle, ending.global_position.x + ending.size.x * 0.5, 2.0,
				"the page sits in the middle (emberdelve-vq3)")
	assert_true(Table.leave_confirm.is_empty())


func test_ending_page_is_sized_to_its_content() -> void:
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	Table.set_started()
	var title: Control = chrome.get_node_or_null("Overlay/Title")
	if title != null:
		title.visible = false
	var next := Table.scene.duplicate(true)
	next["ending"] = _ending_report("EXTRACTED_WITHOUT", {"hurt": "barely marked"})
	Table.set_scene(next)
	await wait_frames(2)
	var ending: Control = chrome.get_node_or_null("Overlay/Ending")
	assert_not_null(ending, "Ending")
	if ending == null:
		return
	assert_true(ending.visible)
	var panel: Control = ending.get_node("Field/Panel")
	var content_h: float = panel.get_combined_minimum_size().y
	assert_gt(content_h, 40.0, "the page has a sentence, a ledger and a button")
	assert_almost_eq(panel.size.y, content_h, 8.0,
		"the panel's height is its content, not a tall empty plate")
	assert_almost_eq(panel.size.x, float(Palette.px(520)), 2.0, "520 wide at the board width")
	var chin: Control = chrome.get_node_or_null("%Chin")
	if chin != null:
		assert_lt(panel.global_position.y + panel.size.y, chin.global_position.y + 1.0,
			"the page never reaches the chin")


# ---- Combat bar: ceremony math, end-turn lock, allegiance HP

func _combat_bar() -> Control:
	var script: GDScript = load("res://chrome/combat_bar.gd")
	assert_not_null(script, "combat_bar.gd")
	if script == null:
		return Control.new()
	var node: Control = script.new()
	add_child_autofree(node)
	return node


func _combat_view() -> Dictionary:
	return {
		"order": [
			{"entityId": "fighter", "name": "Roderick", "initiative": 18,
				"isPlayerControlled": true},
			{"entityId": "skeleton", "name": "Vessk", "initiative": 11,
				"isPlayerControlled": false},
		],
		"activeId": "fighter", "round": 1, "movementRemaining": 6, "actionAvailable": true,
		"legalMoves": [{"x": 3, "y": 2}], "legalTargets": [],
	}


func _open_our_turn() -> void:
	# Backdated so the bar is assembled: these tests are about the lock and the names, not
	# the drums.
	Table.combat_beat = {
		"view": _combat_view(),
		"opened_at": Time.get_ticks_msec() - 1200,
		"closing_at": null,
	}
	Table.combat_changed.emit()


func test_chip_delay_is_the_same_number_sfx_uses() -> void:
	var bar := _combat_bar()
	assert_eq(bar.chip_delay(0), Sfx.CHIP_DELAY_MS)
	assert_eq(bar.chip_delay(1), Sfx.CHIP_DELAY_MS + Sfx.CHIP_STAGGER_MS)
	assert_eq(bar.chip_delay(2), Sfx.CHIP_DELAY_MS + 2 * Sfx.CHIP_STAGGER_MS)


func test_ceremony_arrival_is_zero_before_the_delay() -> void:
	var bar := _combat_bar()
	assert_eq(bar.arrival(1000, 1000, 400, 260), 0.0)
	assert_eq(bar.arrival(1399, 1000, 400, 260), 0.0)


func test_ceremony_arrival_is_one_after_the_duration() -> void:
	var bar := _combat_bar()
	assert_eq(bar.arrival(1660, 1000, 400, 260), 1.0)


func test_ceremony_arrival_interpolates_through_the_duration() -> void:
	var bar := _combat_bar()
	assert_almost_eq(bar.arrival(1530, 1000, 400, 260), 0.5, 0.001)


func test_a_backdated_open_has_already_assembled() -> void:
	# Mid-fight reconnect: Table backdates opened_at by CEREMONY_MS, so every piece of
	# chrome is past its delay+duration the moment the bar mounts.
	var bar := _combat_bar()
	var now := 10_000
	var opened := now - 1200
	assert_eq(bar.arrival(now, opened, bar.BAR_IN_DELAY_MS, bar.BAR_IN_MS), 1.0)
	assert_eq(bar.arrival(now, opened, bar.chip_delay(0), bar.CHIP_IN_MS), 1.0)
	assert_eq(bar.arrival(now, opened, bar.chip_delay(1), bar.CHIP_IN_MS), 1.0)
	assert_eq(bar.arrival(now, opened, bar.CHROME_DELAY_MS, bar.CHROME_IN_MS), 1.0)


func test_a_mid_fight_reconnect_lands_with_the_bar_already_assembled() -> void:
	var fighting := CRYPT.duplicate(true)
	fighting["mode"] = "COMBAT"
	fighting["combat"] = _combat_view()
	Table.set_scene(SceneFixtures.scene(fighting))
	var bar := _combat_bar()
	var now := Time.get_ticks_msec()
	assert_eq(bar.arrival(now, int(Table.combat_beat["opened_at"]),
		bar.chip_delay(1), bar.CHIP_IN_MS), 1.0)


func test_the_bar_keeps_drawing_after_the_fight_ends() -> void:
	_open_our_turn()
	Table.scene["combat"] = null
	Table.combat_beat["closing_at"] = Time.get_ticks_msec()
	var bar := _combat_bar()
	await wait_frames(1)
	assert_true(bar.visible)
	var chip := bar.find_child("Chip_fighter", true, false)
	assert_not_null(chip)
	if chip == null:
		return
	var name_l: Label = chip.find_child("Name", true, false)
	assert_not_null(name_l)
	if name_l == null:
		return
	assert_eq(name_l.text, "Roderick")


func test_end_turn_is_locked_while_the_dm_has_the_floor() -> void:
	Table.awaiting_dm = true
	_open_our_turn()
	var bar := _combat_bar()
	await wait_frames(1)
	var end: Button = bar.find_child("EndTurn", true, false)
	assert_not_null(end, "EndTurn")
	if end == null:
		return
	assert_true(end.disabled)
	end.pressed.emit()
	assert_eq(Net.outbound.size(), 0)


func test_end_turn_sends_the_active_actor_when_the_floor_is_clear() -> void:
	Table.awaiting_dm = false
	_open_our_turn()
	var bar := _combat_bar()
	await wait_frames(1)
	var end: Button = bar.find_child("EndTurn", true, false)
	assert_not_null(end, "EndTurn")
	if end == null:
		return
	assert_false(end.disabled)
	end.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "endTurn")
	assert_eq(Net.outbound[0]["actorId"], "fighter")


func test_health_colour_is_allegiance_and_length_is_hit_points() -> void:
	var bar := _combat_bar()
	assert_eq(bar.allegiance_color(true), Color("7fae56"))
	assert_eq(bar.allegiance_color(false), Color("b83a30"))
	assert_almost_eq(bar.hp_fraction(6, 12), 0.5, 0.0001)
	assert_almost_eq(bar.hp_fraction(0, 7), 0.0, 0.0001)
	assert_almost_eq(bar.hp_fraction(7, 7), 1.0, 0.0001)


func test_attack_and_move_follow_server_offers_and_cancel_targeting() -> void:
	Table.awaiting_dm = false
	_open_with(["ATTACK", "GRAPPLE"], ["skeleton", "skeleton-2"])
	var bar := _combat_bar()
	await wait_process_frames(2)
	var attack := _button(bar, "Attack")
	var move := _button(bar, "Move")
	assert_false(attack.disabled)
	assert_false(move.disabled)
	_button(bar, "Grapple").pressed.emit()
	assert_eq(Table.shove_mode, "GRAPPLE")
	var one := InputEventKey.new()
	one.pressed = true
	one.unicode = "1".unicode_at(0)
	bar._unhandled_key_input(one)
	assert_eq(Table.shove_mode, "")
	Table.arm_shove("AREA:SHATTER")
	move.pressed.emit()
	assert_eq(Table.shove_mode, "")
	assert_eq(Net.outbound.size(), 0, "selecting a default action waits for the board click")

	# Even with movement and an action left, a paralyzed hero cannot use either.
	Table.combat_beat["view"]["actions"] = []
	Table.combat_beat["view"]["legalMoves"] = []
	Table.combat_changed.emit()
	assert_true(attack.disabled)
	assert_true(move.disabled)
	assert_lt(attack.modulate.a, 0.5)
	assert_lt(move.modulate.a, 0.5)


# ---- M5 phase 1: the verbs the server offers (spec §15c P1-Q5)

func _open_with(actions: Array, targets: Array = [], push_targets: Array = []) -> void:
	_open_our_turn()
	Table.combat_beat["view"]["actions"] = actions
	Table.combat_beat["view"]["legalTargets"] = targets
	Table.combat_beat["view"]["pushTargets"] = push_targets
	Table.combat_changed.emit()


func _bar_script() -> GDScript:
	return preload("res://chrome/combat_bar.gd")


func _button(bar: Node, node_name: String) -> Button:
	var btn: Button = bar.find_child(node_name, true, false)
	assert_not_null(btn, node_name)
	return btn


func test_each_verb_is_lit_only_when_the_server_offers_it() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK", "DASH", "POTION"])
	await wait_frames(1)
	var dash := _button(bar, "Dash")
	var dodge := _button(bar, "Dodge")
	var potion := _button(bar, "Potion")
	if dash == null or dodge == null or potion == null:
		return
	assert_gt(dash.modulate.a, 0.9)
	assert_false(dash.disabled)
	assert_lt(dodge.modulate.a, 0.5, "DODGE is not in actions")
	assert_true(dodge.disabled)
	assert_gt(potion.modulate.a, 0.9, "the bonus row reads the same list")
	dodge.pressed.emit()
	assert_eq(Net.outbound.size(), 0, "a dim verb sends nothing")


func test_dash_disengage_and_dodge_send_their_own_messages() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["DASH", "DISENGAGE", "DODGE"])
	await wait_frames(1)
	for pair in [["Dash", "dash"], ["Disengage", "disengage"], ["Dodge", "dodge"]]:
		Net.outbound.clear()
		var btn := _button(bar, pair[0])
		if btn == null:
			continue
		btn.pressed.emit()
		assert_eq(Net.outbound.size(), 1, pair[0])
		if Net.outbound.is_empty():
			continue
		assert_eq(Net.outbound[0]["type"], pair[1])
		assert_eq(Net.outbound[0]["actorId"], "fighter")


func test_potion_in_a_fight_is_the_use_item_message() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["POTION"])
	await wait_frames(1)
	var potion := _button(bar, "Potion")
	if potion == null:
		return
	potion.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	if Net.outbound.is_empty():
		return
	assert_eq(Net.outbound[0]["type"], "useItem")
	assert_eq(String(Net.outbound[0]["item"]).to_upper(), "POTION")


func test_stand_shows_only_when_offered() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK"])
	await wait_frames(1)
	var stand := _button(bar, "Stand")
	if stand == null:
		return
	assert_false(stand.visible)
	_open_with(["ATTACK", "STAND"])
	assert_true(stand.visible)
	stand.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	if not Net.outbound.is_empty():
		assert_eq(Net.outbound[0]["type"], "stand")


func test_shove_opens_its_two_ways_and_push_needs_a_push_target() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK", "SHOVE"], ["skeleton"], [])
	await wait_frames(1)
	var ways: Control = bar.find_child("ShoveWays", true, false)
	var shove := _button(bar, "Shove")
	var push := _button(bar, "Push")
	assert_not_null(ways, "ShoveWays")
	if ways == null or shove == null or push == null:
		return
	assert_false(ways.visible)
	shove.pressed.emit()
	assert_true(ways.visible)
	assert_true(push.disabled, "nothing listed in pushTargets")
	assert_eq(Net.outbound.size(), 0, "opening the choice sends nothing")


func test_with_one_foe_in_reach_picking_a_way_sends_the_shove() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["SHOVE"], ["skeleton"], ["skeleton"])
	await wait_frames(1)
	var shove := _button(bar, "Shove")
	var knock := _button(bar, "KnockDown")
	if shove == null or knock == null:
		return
	shove.pressed.emit()
	knock.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	if Net.outbound.is_empty():
		return
	assert_eq(Net.outbound[0]["type"], "shove")
	assert_eq(Net.outbound[0]["targetId"], "skeleton")
	assert_eq(Net.outbound[0]["mode"], "KNOCK_DOWN")
	assert_eq(Table.shove_mode, "", "nothing left armed")


func test_with_two_foes_in_reach_picking_a_way_arms_the_board() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["SHOVE"], ["skeleton", "brute"], ["brute"])
	await wait_frames(1)
	var shove := _button(bar, "Shove")
	var knock := _button(bar, "KnockDown")
	if shove == null or knock == null:
		return
	shove.pressed.emit()
	knock.pressed.emit()
	assert_eq(Net.outbound.size(), 0, "the board click picks the foe")
	assert_eq(Table.shove_mode, "KNOCK_DOWN")
	shove.pressed.emit()
	assert_eq(Table.shove_mode, "", "closing Shove disarms it")


func test_grapple_with_one_foe_sends_it_and_with_two_arms_the_board() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["GRAPPLE"], ["skeleton"])
	await wait_frames(1)
	var grapple := _button(bar, "Grapple")
	if grapple == null:
		return
	grapple.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	if not Net.outbound.is_empty():
		assert_eq(Net.outbound[0], {"type": "grapple", "actorId": "fighter",
			"targetId": "skeleton"})
	Net.outbound.clear()
	_open_with(["GRAPPLE"], ["skeleton", "brute"])
	grapple.pressed.emit()
	assert_eq(Net.outbound.size(), 0, "the board click picks the foe")
	assert_eq(Table.shove_mode, "GRAPPLE")


func test_escape_and_let_go_show_only_when_offered() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK"])
	await wait_frames(1)
	var escape := _button(bar, "Escape")
	var release := _button(bar, "Release")
	if escape == null or release == null:
		return
	assert_false(escape.visible)
	assert_false(release.visible)
	_open_with(["ESCAPE", "RELEASE"])
	assert_true(escape.visible)
	assert_true(release.visible)
	escape.pressed.emit()
	release.pressed.emit()
	assert_eq(Net.outbound.size(), 2)
	if Net.outbound.size() == 2:
		assert_eq(Net.outbound[0]["type"], "escape")
		assert_eq(Net.outbound[1]["type"], "release")


func test_class_features_show_for_the_hero_who_has_them_with_their_counts() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK"])
	await wait_frames(1)
	var wind := _button(bar, "SecondWind")
	var surge := _button(bar, "ActionSurge")
	var aim := _button(bar, "SteadyAim")
	var dash := _button(bar, "CunningDash")
	if wind == null or surge == null or aim == null or dash == null:
		return
	assert_false(wind.visible, "a rogue's view carries no counted features")
	assert_false(aim.visible)
	Table.combat_beat["view"]["featureUses"] = {"SECOND_WIND": 2, "ACTION_SURGE": 0}
	_open_with(["ATTACK", "SECOND_WIND"])
	Table.combat_beat["view"]["featureUses"] = {"SECOND_WIND": 2, "ACTION_SURGE": 0}
	Table.combat_changed.emit()
	assert_true(wind.visible)
	assert_eq(_bar_script().slot_uses(wind), "2", "the uses left sit on the slot")
	assert_true(wind.tooltip_text.begins_with("SECOND WIND ×2"))
	assert_false(wind.disabled)
	assert_true(surge.visible, "shown at 0, dimmed, so the player knows it is spent")
	assert_true(surge.disabled)
	wind.pressed.emit()
	assert_eq(Net.outbound.back(), {"type": "secondWind", "actorId": "fighter"})
	_open_with(["STEADY_AIM", "CUNNING_DASH"])
	assert_true(aim.visible)
	assert_true(dash.visible)
	dash.pressed.emit()
	assert_eq(Net.outbound.back(), {"type": "cunningAction", "actorId": "fighter",
		"action": "DASH"})


func test_shoot_shows_for_a_bow_and_with_one_foe_in_range_sends_at_once() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK"])
	await wait_frames(1)
	var shoot := _button(bar, "Shoot")
	if shoot == null:
		return
	assert_false(shoot.visible, "no bow, no button")
	_open_with(["SHOOT"])
	Table.combat_beat["view"]["rangedTargets"] = ["skeleton"]
	Table.combat_changed.emit()
	assert_true(shoot.visible)
	shoot.pressed.emit()
	assert_eq(Net.outbound.back(), {"type": "shoot", "actorId": "fighter",
		"targetId": "skeleton"})
	Table.combat_beat["view"]["rangedTargets"] = ["skeleton", "brute"]
	Table.combat_changed.emit()
	var sent := Net.outbound.size()
	shoot.pressed.emit()
	assert_eq(Net.outbound.size(), sent, "two in range: the board picks")
	assert_eq(Table.shove_mode, "SHOOT")


func test_cast_opens_the_spells_and_sends_each_the_way_it_aims() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK"])
	await wait_frames(1)
	var cast := _button(bar, "Cast")
	if cast == null:
		return
	assert_false(cast.visible, "no spells, no button")
	_open_with(["CAST"])
	Table.combat_beat["view"]["spellSlots"] = {"1": 3, "2": 2}
	Table.combat_beat["view"]["spells"] = [
		{"spell": "FIRE_BOLT", "slotLevel": 0, "targets": ["skeleton"], "area": false},
		{"spell": "MAGIC_MISSILE", "slotLevel": 1, "targets": ["skeleton", "brute"],
			"area": false},
		{"spell": "BURNING_HANDS", "slotLevel": 1, "targets": [], "area": true},
	]
	Table.combat_changed.emit()
	assert_true(cast.visible)
	assert_eq(_bar_script().slot_uses(cast), "5", "every slot left, on the slot")
	assert_true(cast.tooltip_text.begins_with("CAST · 1st ×3 2nd ×2"), "by level, on hover")
	cast.pressed.emit()
	var bolt := _button(bar, "Spell_FIRE_BOLT")
	var missile := _button(bar, "Spell_MAGIC_MISSILE")
	var hands := _button(bar, "Spell_BURNING_HANDS")
	if bolt == null or missile == null or hands == null:
		return
	assert_eq(missile.text, "MAGIC MISSILE · 1st")
	bolt.pressed.emit()
	assert_eq(Net.outbound.back(), {"type": "cast", "actorId": "fighter", "spell": "FIRE_BOLT",
		"targetId": "skeleton"}, "one creature in reach: it goes")
	cast.pressed.emit()
	var sent := Net.outbound.size()
	missile.pressed.emit()
	assert_eq(Net.outbound.size(), sent, "two: the board picks")
	assert_eq(Table.shove_mode, "CAST:MAGIC_MISSILE")
	hands.pressed.emit()
	assert_eq(Table.shove_mode, "AREA:BURNING_HANDS")
	assert_eq(Net.outbound.back(), {"type": "footprints", "actorId": "fighter",
		"spell": "BURNING_HANDS"}, "an area spell asks where it can go")


func test_channel_divinity_shows_its_pool_and_sends_each_option() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["TURN_UNDEAD"])
	Table.combat_beat["view"]["featureUses"] = {"CHANNEL_DIVINITY": 2}
	Table.combat_changed.emit()
	await wait_frames(1)
	var turn := _button(bar, "TurnUndead")
	var preserve := _button(bar, "PreserveLife")
	if turn == null or preserve == null:
		return
	assert_true(turn.visible)
	assert_eq(_bar_script().slot_uses(turn), "2")
	assert_true(turn.tooltip_text.begins_with("TURN UNDEAD ×2"))
	assert_true(preserve.visible, "shown with the pool, dimmed until bloodied")
	assert_true(preserve.disabled)
	turn.pressed.emit()
	assert_eq(Net.outbound.back(), {"type": "turnUndead", "actorId": "fighter"})


func test_a_shield_prompt_shows_on_their_turn_and_sends_the_answer() -> void:
	_crypt_with_vessk()
	_open_their_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var panel: Control = chrome.get_node("%ReactionPanel")
	assert_false(panel.visible)
	assert_null(chrome.find_child("ReactionPrompt", true, false), "the chip-row prompt is gone")
	Table._show_reaction(_shield_prompt("offer"), 8000)
	assert_true(panel.visible)
	assert_eq((panel.get_node("Panel/Col/Label") as Label).text, "REACTION")
	assert_eq((panel.get_node("Panel/Col/Trigger") as Label).text,
		"Vessk's blow would hit · 18 against your AC 17.")
	assert_eq((panel.get_node("Panel/Col/Offer") as Label).text,
		"Shield · +5 AC until your next turn")
	var take: Button = panel.get_node("Panel/Col/Answers/Take")
	assert_eq(take.text, "CAST SHIELD · R")
	take.pressed.emit()
	assert_eq(Net.outbound.back(), {"type": "react", "actorId": "fighter", "promptId": "offer", "take": true})
	assert_false(panel.visible, "answered once, gone")
	var sent := Net.outbound.size()
	Table.answer_reaction(false)
	assert_eq(Net.outbound.size(), sent, "nothing on offer, nothing sent")


func test_exploration_shows_no_chips_or_verbs() -> void:
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var chips: Control = chrome.get_node_or_null("%CombatChips")
	var verbs: Control = chrome.get_node_or_null("%CombatVerbs")
	assert_not_null(chips, "CombatChips")
	assert_not_null(verbs, "CombatVerbs")
	if chips == null or verbs == null:
		return
	assert_false(chips.visible)
	assert_false(verbs.visible)


func test_an_exploration_check_shows_the_die_without_combat_verbs() -> void:
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	Table.active_roll = {"result": _skill_check(), "started_at": Time.get_ticks_msec()}
	Table.roll_thrown.emit(_skill_check())
	var verbs: Control = chrome.get_node_or_null("%CombatVerbs")
	var tray: Control = chrome.get_node_or_null("%DiceTray")
	var chin: Control = chrome.get_node_or_null("%Chin")
	assert_not_null(verbs, "CombatVerbs")
	assert_not_null(tray, "DiceTray")
	assert_not_null(chin, "Chin")
	if verbs == null or tray == null or chin == null:
		return
	assert_false(verbs.visible, "a check is not a fight")
	assert_false(chin.visible, "a check does not bring the chin up")
	var overlay: Control = chrome.get_node("%CheckOverlay")
	assert_eq(tray.get_parent(), overlay, "the die is thrown over the room, centred")
	var win := chrome.get_viewport().get_visible_rect().size
	assert_almost_eq(tray.global_position.x + tray.size.x * 0.5, win.x * 0.5, 4.0)
	assert_not_null(Table.active_roll, "the throw is in the air")


func test_a_combat_attack_shows_the_verbs_in_the_bar_and_the_die_in_the_chin() -> void:
	Table.set_started()
	_open_our_turn()
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var attack := {
		"request": {"dice": "1d20", "modifier": 5, "advantage": "NORMAL",
			"purpose": "ATTACK", "actorId": "fighter", "targetId": "skeleton",
			"dc": 15, "skill": null},
		"faces": [14], "total": 19, "outcome": "HIT",
	}
	Table.active_roll = {"result": attack, "started_at": Time.get_ticks_msec()}
	Table.roll_thrown.emit(attack)
	var verbs: Control = chrome.get_node_or_null("%CombatVerbs")
	var tray: Control = chrome.get_node_or_null("%DiceTray")
	var bar: Control = chrome.get_node_or_null("%ActionBar")
	assert_not_null(verbs, "CombatVerbs")
	assert_not_null(tray, "DiceTray")
	assert_not_null(bar, "ActionBar")
	if verbs == null or tray == null or bar == null:
		return
	assert_true(verbs.visible)
	assert_true(bar.visible)
	# An attack does not take the screen (chrome spec §8.1): its die is the chin's.
	assert_false(chrome.get_node("%CheckOverlay").visible, "the check overlay stays down")
	assert_true(chrome.get_node("%ChinDice").throws(attack))
	assert_false(tray.throws(attack))
	assert_true(bar.get_global_rect().has_point(verbs.global_position + Vector2(8, 8)),
		"the verbs sit in the action bar")
	assert_eq(chrome.get_node("%InputBox").get_parent(), chrome.get_node("%Chin/Row/Log/VBox"),
		"in a fight the input is the chin's boxed line")
	Table.awaiting_dm = false
	Table.transcript_changed.emit()
	assert_eq((chrome.get_node("%InputBox") as LineEdit).placeholder_text,
		"Talk, taunt, try something odd…", "open on your turn")


func test_an_enemy_turn_does_not_write_acting_in_the_chin() -> void:
	# The waiting label wrapped to one glyph per line in a skinny column. The log
	# already says who is acting; the chin does not need a second copy.
	Table.set_started()
	Table.combat_beat = {
		"view": {
			"order": [
				{"entityId": "fighter", "name": "Roderick", "initiative": 18,
					"isPlayerControlled": true},
				{"entityId": "skeleton", "name": "Vessk", "initiative": 11,
					"isPlayerControlled": false},
			],
			"activeId": "skeleton", "round": 1, "movementRemaining": 6, "actionAvailable": true,
			"legalMoves": [], "legalTargets": [{"x": 2, "y": 2}],
		},
		"opened_at": Time.get_ticks_msec() - 1200,
		"closing_at": null,
	}
	Table.combat_changed.emit()
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var verbs: Control = chrome.get_node_or_null("%CombatVerbs")
	assert_not_null(verbs, "CombatVerbs")
	if verbs == null:
		return
	assert_false(verbs.visible, "the enemy turn does not occupy the chin")
	var waiting: Control = chrome.find_child("Waiting", true, false)
	if waiting != null:
		assert_false(waiting.visible, "no vertical 'is acting' column")


func test_combat_puts_chips_over_the_playfield_and_verbs_in_the_chin() -> void:
	Table.set_started()
	_open_our_turn()
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var title: Control = chrome.get_node_or_null("Overlay/Title")
	if title != null:
		title.visible = false
	var chips: Control = chrome.get_node_or_null("%CombatChips")
	var verbs: Control = chrome.get_node_or_null("%CombatVerbs")
	var view: Control = chrome.get_node_or_null("%WorldView")
	var chin: Control = chrome.get_node_or_null("%Chin")
	assert_not_null(chips, "CombatChips")
	assert_not_null(verbs, "CombatVerbs")
	assert_not_null(view, "WorldView")
	assert_not_null(chin, "Chin")
	if chips == null or verbs == null or view == null or chin == null:
		return
	assert_true(chips.visible)
	assert_true(verbs.visible)
	var chip := chips.find_child("Chip_fighter", true, false)
	assert_not_null(chip, "Chip_fighter")
	if chip != null and view.size.x > 0.0:
		assert_true(view.get_global_rect().has_point(chip.global_position + chip.size * 0.5),
			"chips sit over the crypt")
	var bar: Control = chrome.get_node("%ActionBar")
	if verbs.size.x > 0.0:
		assert_true(bar.get_global_rect().has_point(verbs.global_position + Vector2(8, 8)),
			"verbs sit in the action bar")
		assert_false(chin.get_global_rect().intersects(bar.get_global_rect()),
			"the action bar and the chin do not overlap")
	assert_not_null(verbs.find_child("Attack", true, false))
	assert_not_null(verbs.find_child("Move", true, false))
	assert_not_null(chrome.get_node("%EndTurnHost").find_child("EndTurn", true, false),
		"End Turn is the action bar's round button")
	assert_eq(chips.mouse_filter, Control.MOUSE_FILTER_IGNORE)


# ---- Quiet bar: potion, torch, rest, journal and the camera, top right in every mode

func _quiet_bar() -> Control:
	var script: GDScript = load("res://chrome/quiet_bar.gd")
	assert_not_null(script, "quiet_bar.gd")
	if script == null:
		return Control.new()
	var node: Control = script.new()
	add_child_autofree(node)
	return node


func _exploration_scene(extra: Dictionary = {}) -> Dictionary:
	var flat := CRYPT.duplicate(true)
	flat["potions"] = 2
	flat["torches"] = 2
	flat["rope"] = 0
	flat["canSpendTorch"] = false
	flat["canRest"] = true
	for key in extra:
		flat[key] = extra[key]
	return SceneFixtures.scene(flat)


func test_the_quiet_bar_shows_counts_and_closes_its_verbs_in_combat() -> void:
	Table.set_scene(_exploration_scene({"canSpendTorch": true}))
	var bar := _quiet_bar()
	await wait_frames(1)
	var potion: Button = bar.find_child("Potion", true, false)
	var torch: Button = bar.find_child("Torch", true, false)
	assert_not_null(potion, "Potion")
	assert_not_null(torch, "Torch")
	if potion == null or torch == null:
		return
	assert_eq(bar.count_text("Potion"), "2")
	assert_eq(bar.count_text("Torch"), "2")
	assert_eq(potion.tooltip_text, "Potion (2)")
	assert_false(potion.disabled)
	assert_false(torch.disabled)

	# The beat by hand: real diffs would leave the ceremony's hold on the Clock for the next test.
	Table.combat_beat = {"view": _combat_view(), "opened_at": 0, "closing_at": null}
	Table.combat_changed.emit()
	await wait_frames(1)
	assert_true(bar.visible, "the bar stands in combat (§4)")
	assert_true(potion.disabled, "the potion is the bonus action in a fight")
	assert_true(torch.disabled)
	assert_string_contains(potion.tooltip_text, "Not during combat")


func test_the_quiet_bar_opens_again_after_a_fight_without_a_crossing() -> void:
	# emberdelve-0v6: the bar stayed gone until the next room entry.
	Table.set_scene(_exploration_scene({"canSpendTorch": true}))
	var bar := _quiet_bar()
	var rest_btn: Button = bar.find_child("Rest", true, false)
	Table.apply_diffs([
		{"kind": "ModeChanged", "mode": "COMBAT"},
		{"kind": "CombatChanged", "combat": _combat_view()},
	])
	await wait_seconds(1.4)
	assert_true(rest_btn.disabled, "closed while fighting")
	Table.apply_diffs([
		{"kind": "ModeChanged", "mode": "EXPLORATION"},
		{"kind": "CombatChanged", "combat": null},
	])
	await wait_frames(2)
	assert_true(rest_btn.disabled, "still closed while the combat chrome dissolves")
	await wait_seconds(Table.COMBAT_CLOSE_MS / 1000.0 + 0.3)
	assert_false(rest_btn.disabled, "open once the dissolve is over, in the same room")


func test_quiet_buttons_grey_when_the_server_says_so() -> void:
	Table.set_scene(_exploration_scene({
		"potions": 0, "torches": 1, "canSpendTorch": false,
	}))
	var bar := _quiet_bar()
	await wait_frames(1)
	var potion: Button = bar.find_child("Potion", true, false)
	var torch: Button = bar.find_child("Torch", true, false)
	assert_not_null(potion, "Potion")
	assert_not_null(torch, "Torch")
	if potion == null or torch == null:
		return
	assert_true(potion.disabled)
	assert_true(torch.disabled)
	assert_string_contains(potion.tooltip_text, "None left")


func test_quiet_buttons_lock_while_the_dm_has_the_floor() -> void:
	Table.set_scene(_exploration_scene({"canSpendTorch": true}))
	Table.awaiting_dm = true
	var bar := _quiet_bar()
	await wait_frames(1)
	var potion: Button = bar.find_child("Potion", true, false)
	assert_not_null(potion, "Potion")
	if potion == null:
		return
	assert_true(potion.disabled)
	potion.pressed.emit()
	assert_eq(Net.outbound.size(), 0)
	var left: Button = bar.find_child("RotateLeft", true, false)
	assert_false(left.disabled, "the camera stays live while the DM speaks")


func test_quiet_buttons_redraw_on_awaiting_dm_transition() -> void:
	Table.set_scene(_exploration_scene({"canSpendTorch": true}))
	var bar := _quiet_bar()
	await wait_frames(1)
	var potion: Button = bar.find_child("Potion", true, false)
	assert_not_null(potion, "Potion")
	if potion == null:
		return
	assert_false(potion.disabled, "floor is clear after mount")

	Table.awaiting_dm = true
	Table.transcript_changed.emit()
	await wait_frames(1)
	assert_true(potion.disabled)

	Table.awaiting_dm = false
	Table.transcript_changed.emit()
	await wait_frames(1)
	assert_false(potion.disabled)


func test_a_potion_click_sends_use_item_with_no_model() -> void:
	Table.set_scene(_exploration_scene())
	Table.awaiting_dm = false
	var bar := _quiet_bar()
	await wait_frames(1)
	var potion: Button = bar.find_child("Potion", true, false)
	assert_not_null(potion, "Potion")
	if potion == null:
		return
	potion.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "useItem")
	assert_eq(Net.outbound[0]["actorId"], "fighter")
	assert_eq(Net.outbound[0]["item"], "potion")


func test_rest_button_greys_when_can_rest_is_false() -> void:
	Table.set_scene(_exploration_scene({"canRest": false}))
	var bar := _quiet_bar()
	await wait_frames(1)
	var rest_btn: Button = bar.find_child("Rest", true, false)
	assert_not_null(rest_btn, "Rest")
	if rest_btn == null:
		return
	assert_true(rest_btn.disabled)
	assert_string_contains(rest_btn.tooltip_text, "Not while a hostile is in the room")


func test_rest_button_locks_while_the_dm_has_the_floor() -> void:
	Table.set_scene(_exploration_scene())
	Table.awaiting_dm = true
	var bar := _quiet_bar()
	await wait_frames(1)
	var rest_btn: Button = bar.find_child("Rest", true, false)
	assert_not_null(rest_btn, "Rest")
	if rest_btn == null:
		return
	assert_true(rest_btn.disabled)
	rest_btn.pressed.emit()
	assert_eq(Net.outbound.size(), 0)


func test_a_rest_click_sends_rest_with_no_model() -> void:
	Table.set_scene(_exploration_scene())
	Table.awaiting_dm = false
	var bar := _quiet_bar()
	await wait_frames(1)
	var rest_btn: Button = bar.find_child("Rest", true, false)
	assert_not_null(rest_btn, "Rest")
	if rest_btn == null:
		return
	rest_btn.pressed.emit()
	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0]["type"], "rest")
	assert_eq(Net.outbound[0]["actorId"], "fighter")


func test_the_quiet_bar_rests_at_55_percent_until_hovered_or_focused() -> void:
	Table.set_scene(_exploration_scene())
	var bar := _quiet_bar()
	await wait_frames(1)
	assert_almost_eq(bar.modulate.a, 0.55, 0.001)
	var rest_btn: Button = bar.find_child("Rest", true, false)
	rest_btn.grab_focus()
	await wait_frames(1)
	assert_true(bar.is_lifted(), "focus lifts it")
	rest_btn.release_focus()
	await wait_frames(1)
	assert_almost_eq(bar.modulate.a, 0.55, 0.001)


func test_inspect_inventory_and_map_ship_hidden() -> void:
	Table.set_scene(_exploration_scene())
	var bar := _quiet_bar()
	await wait_frames(1)
	for verb in ["Inspect", "Inventory", "Map"]:
		var btn: Button = bar.find_child(verb, true, false)
		assert_not_null(btn, verb)
		if btn != null:
			assert_false(btn.visible, verb + " has nothing behind it yet")


func test_the_camera_buttons_ask_for_the_same_turn_as_q_and_e() -> void:
	Table.set_scene(_exploration_scene())
	var bar := _quiet_bar()
	await wait_frames(1)
	var steps: Array[int] = []
	bar.rotate_requested.connect(func(n: int) -> void: steps.append(n))
	(bar.find_child("RotateLeft", true, false) as Button).pressed.emit()
	(bar.find_child("RotateRight", true, false) as Button).pressed.emit()
	assert_eq(steps, [-1, 1] as Array[int])


func test_quiet_bar_tracks_the_check_overlay_and_stays_for_attacks() -> void:
	Table.set_scene(_exploration_scene())
	var chrome := _veil_chrome()
	var bar: Control = chrome.get_node("%QuietBar")
	await wait_process_frames(2)
	assert_true(bar.visible)
	var check := _skill_check()
	Table.active_roll = {"result": check, "started_at": Time.get_ticks_msec()}
	Table.roll_thrown.emit(check)
	assert_false(bar.visible)
	Table.active_roll["started_at"] -= 15000
	await wait_process_frames(2)
	assert_null(Table.active_roll)
	assert_true(bar.visible, "no scene change needed to restore the bar")
	var attack := {"request": {"dice": "1d20", "modifier": 5, "advantage": "NORMAL",
		"purpose": "ATTACK", "actorId": "fighter", "targetId": "skeleton", "dc": 15, "skill": null},
		"faces": [7], "total": 12, "outcome": "MISS"}
	Table.active_roll = {"result": attack, "started_at": Time.get_ticks_msec()}
	Table.roll_thrown.emit(attack)
	Table.transcript_changed.emit()
	assert_true(bar.visible, "the chin die never covers the quiet bar")


func test_the_close_is_readable_without_an_input_on_extraction_or_loss() -> void:
	Table.set_started()
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	for kind in ["EXTRACTED_WITH_OBJECTIVE", "PARTY_LOST"]:
		if kind == "PARTY_LOST":
			_open_our_turn()
		Table.scene.ending = _ending_report(kind)
		Table.scene_changed.emit()
		Table.line_said.emit(_said("narrator", "The last embers go out.", false))
		Table.combat_beat = null
		Table.combat_changed.emit()
		await wait_process_frames(2)
		var subs: Control = chrome.get_node("%Subtitles")
		assert_true(subs.is_visible_in_tree())
		assert_eq(subs.current_text(), "The last embers go out.")
		assert_false(chrome.get_node("%InputRow").is_visible_in_tree())
		assert_false(chrome.get_node("%QuietBar").is_visible_in_tree())


# ---- Light meter and journal

func _light_meter(level: String) -> Control:
	Table.set_scene(_exploration_scene({"partyLight": level}))
	var node: Control = load("res://chrome/light_meter.gd").new()
	add_child_autofree(node)
	return node


func test_the_light_meter_lights_segments_from_party_light() -> void:
	for pair in [["FULL", 4], ["LOW", 2], ["GUTTERING", 1], ["FAILING", 1], ["OUT", 0]]:
		var meter := _light_meter(pair[0])
		await wait_frames(1)
		assert_eq(meter.lit(), pair[1], pair[0])
		assert_eq(meter.label_text(), "LIGHT · " + pair[0])
		assert_eq(meter.is_pulsing(), pair[0] == "FAILING", pair[0] + " pulse")


func test_the_light_meter_label_goes_red_at_out() -> void:
	var meter := _light_meter("OUT")
	await wait_frames(1)
	var label: Label = meter.find_child("Label", true, false)
	assert_eq(label.get_theme_color("font_color"), Palette.THEIRS_TEXT)


func test_the_light_meter_follows_a_party_light_diff() -> void:
	var meter := _light_meter("FULL")
	await wait_frames(1)
	Table.apply_diffs([{"kind": "PartyLightChanged", "partyLight": "GUTTERING"}])
	await wait_frames(1)
	assert_eq(meter.lit(), 1)


func test_the_journal_holds_the_whole_transcript_and_toggles_on_l() -> void:
	Table.set_scene(_exploration_scene())
	var journal: Control = load("res://chrome/journal_panel.gd").new()
	add_child_autofree(journal)
	await wait_frames(1)
	assert_false(journal.visible, "closed until asked for")
	Table.say_as_player("I lift the lid.")
	Table.awaiting_dm = false
	await wait_frames(1)
	assert_string_contains(journal.transcript().get_parsed_text(), "I lift the lid.")
	var press := InputEventKey.new()
	press.keycode = KEY_L
	press.pressed = true
	journal._unhandled_input(press)
	assert_true(journal.visible)
	journal._unhandled_input(press)
	assert_false(journal.visible)


# ---- Debug bar: eight buttons, exact wire dictionaries, locked while the DM has the floor

const DEBUG_BUTTONS := [
	["roll d20", {"type": "debugRoll", "actorId": "fighter", "skill": "PERCEPTION",
		"difficulty": "MEDIUM"}],
	["reveal", {"type": "debugReveal", "propId": "alcove"}],
	["spawn skeleton", {"type": "debugSpawnSkeleton"}],
	["spawn ghoul", {"type": "debugSpawn", "kind": "ghoul"}],
	["zombie", {"type": "debugSpawn", "kind": "zombie"}],
	["goblin", {"type": "debugSpawn", "kind": "goblin"}],
	["hobgoblin", {"type": "debugSpawn", "kind": "hobgoblin"}],
	["ogre", {"type": "debugSpawn", "kind": "ogre"}],
	["rat", {"type": "debugSpawn", "kind": "rat"}],
	["wolf", {"type": "debugSpawn", "kind": "wolf"}],
	["bat", {"type": "debugSpawn", "kind": "bat"}],
	["ooze", {"type": "debugSpawn", "kind": "ooze"}],
	["spider", {"type": "debugSpawn", "kind": "spider"}],
	["owlbear", {"type": "debugSpawn", "kind": "owlbear"}],
	["start combat", {"type": "debugStartCombat"}],
	["combat mode", {"type": "debugSetMode", "mode": "COMBAT"}],
	["explore mode", {"type": "debugSetMode", "mode": "EXPLORATION"}],
	["re-open", {"type": "debugOpen"}],
	["resend scene", {"type": "debugScene"}],
]


func _debug_bar() -> HBoxContainer:
	var script: GDScript = load("res://chrome/debug_bar.gd")
	assert_not_null(script, "debug_bar.gd")
	if script == null:
		return HBoxContainer.new()
	var node: HBoxContainer = script.new()
	add_child_autofree(node)
	return node


func test_the_debug_bar_has_nineteen_buttons_with_the_right_labels() -> void:
	var bar := _debug_bar()
	assert_eq(bar.get_child_count(), 19)
	if bar.get_child_count() != 9:
		return
	for i in DEBUG_BUTTONS.size():
		var button := bar.get_child(i) as Button
		assert_not_null(button, "button %d" % i)
		if button == null:
			continue
		assert_eq(button.text, DEBUG_BUTTONS[i][0])


func test_pressing_a_debug_button_sends_the_exact_dictionary() -> void:
	var bar := _debug_bar()
	if bar.get_child_count() != DEBUG_BUTTONS.size():
		assert_eq(bar.get_child_count(), 19)
		return
	for i in DEBUG_BUTTONS.size():
		Net.outbound.clear()
		var button := bar.get_child(i) as Button
		assert_not_null(button, "button %d" % i)
		if button == null:
			continue
		button.pressed.emit()
		assert_eq(Net.outbound.size(), 1, "button %s" % DEBUG_BUTTONS[i][0])
		if Net.outbound.is_empty():
			continue
		assert_eq(Net.outbound[0], DEBUG_BUTTONS[i][1], "button %s" % DEBUG_BUTTONS[i][0])


func test_a_click_on_the_world_view_sends_move_to() -> void:
	# Production clicks land on WorldView (a Control). World._unhandled_input never
	# sees them — the same SubViewport isolation that made Chrome forward Q/E.
	Table.set_started()
	Table.awaiting_dm = false
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var title: Control = chrome.get_node_or_null("Overlay/Title")
	if title != null:
		title.visible = false
	var world: Node3D = chrome.get_node_or_null("%WorldView/SubViewport/World")
	assert_not_null(world, "World sits in the playfield SubViewport")
	if world == null:
		return
	assert_true(world.has_method("handle_pointer"),
		"World.handle_pointer is the viewport-local click seam Chrome forwards onto")
	var cam: Camera3D = world.get_node("Camera3D") as Camera3D
	assert_not_null(cam, "Camera3D")
	if cam == null or not world.has_method("grid_to_world"):
		return
	var square := Vector2i(4, 3)
	var ground: Vector3 = world.grid_to_world("crypt", square.x, square.y)
	var viewport_pos: Vector2 = cam.unproject_position(ground)
	var view: SubViewportContainer = chrome.get_node("%WorldView")
	var window_pos: Vector2 = view.get_global_transform_with_canvas() * viewport_pos
	var click := InputEventMouseButton.new()
	click.button_index = MOUSE_BUTTON_LEFT
	click.pressed = true
	click.position = viewport_pos
	click.global_position = window_pos
	Net.outbound.clear()
	view.gui_input.emit(click)
	assert_eq(Net.outbound.size(), 1, "clicking the board through WorldView sends moveTo")
	if Net.outbound.is_empty():
		return
	assert_eq(Net.outbound[0]["type"], "moveTo")
	assert_eq(int(Net.outbound[0]["x"]), square.x)
	assert_eq(int(Net.outbound[0]["y"]), square.y)


func test_hover_uses_control_local_position() -> void:
	# WorldView.gui_input delivers Control-local pixels in event.position.
	# SubViewportContainer then pushes the same event into the 3D world;
	# World must not convert it again or the hover sits a board away.
	Table.set_started()
	Table.awaiting_dm = false
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var title: Control = chrome.get_node_or_null("Overlay/Title")
	if title != null:
		title.visible = false
	var view: SubViewportContainer = chrome.get_node_or_null("%WorldView")
	assert_not_null(view, "WorldView")
	if view == null:
		return
	var world: Node3D = view.get_node("SubViewport/World")
	var cam: Camera3D = world.get_node("Camera3D") as Camera3D
	assert_not_null(cam, "Camera3D")
	if cam == null:
		return
	var square := Vector2i(4, 3)
	var ground: Vector3 = world.grid_to_world("crypt", square.x, square.y)
	var viewport_pos: Vector2 = cam.unproject_position(ground)
	var motion := InputEventMouseMotion.new()
	motion.position = viewport_pos
	motion.global_position = view.get_global_transform_with_canvas() * viewport_pos
	view.gui_input.emit(motion)
	var hover: MeshInstance3D = world.get_node_or_null("Overlay/Hover")
	assert_not_null(hover, "Overlay/Hover")
	if hover == null:
		return
	assert_true(hover.visible, "hover is showing")
	assert_eq(world.world_to_grid(hover.position), square,
		"hover sits on the tile under the cursor")


func test_world_inside_a_subviewport_does_not_rehandle_the_pointer() -> void:
	# Chrome already forwarded the Control-local event. A second pass through
	# World._unhandled_input would divide by scale again.
	Table.set_started()
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	assert_not_null(packed, "chrome.tscn")
	if packed == null:
		return
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var world: Node3D = chrome.get_node_or_null("%WorldView/SubViewport/World")
	assert_not_null(world, "World sits in the playfield SubViewport")
	if world == null:
		return
	assert_true(world.get_viewport() is SubViewport)
	var motion := InputEventMouseMotion.new()
	motion.position = Vector2(800, 400)
	motion.global_position = Vector2(800, 400)
	Net.outbound.clear()
	world._unhandled_input(motion)
	world._unhandled_input(InputEventMouseButton.new())
	var hover: MeshInstance3D = world.get_node_or_null("Overlay/Hover")
	if hover != null:
		assert_false(hover.visible, "SubViewport World must not place hover from _unhandled_input")


func test_debug_buttons_are_locked_while_the_dm_has_the_floor() -> void:
	var bar := _debug_bar()
	for child in bar.get_children():
		assert_false((child as Button).disabled, "floor is clear after reset")

	Table.awaiting_dm = true
	Table.started_changed.emit()
	for child in bar.get_children():
		assert_true((child as Button).disabled)

	Table.awaiting_dm = false
	Table.transcript_changed.emit()
	for child in bar.get_children():
		assert_false((child as Button).disabled)


# ---- Way-out confirm (emberdelve-4h9.4)

func _leave_confirm() -> Control:
	var script: GDScript = load("res://chrome/leave_confirm.gd")
	assert_not_null(script, "leave_confirm.gd")
	if script == null:
		return Control.new()
	var node: Control = script.new()
	add_child_autofree(node)
	return node


func test_way_out_confirm_names_whether_the_reliquary_is_carried() -> void:
	var scene := CRYPT.duplicate(true)
	scene["exits"] = [{
		"id": "stair-south", "x": 6, "y": 0, "direction": "SOUTH",
		"toRoomId": "", "wayOut": true,
	}]
	scene["holdingObjective"] = true
	Table.set_scene(SceneFixtures.scene(scene))
	Table.cross_exit("stair-south")
	var confirm := _leave_confirm()
	await wait_frames(1)
	assert_true(confirm.visible)
	var prompt: Label = confirm.find_child("Prompt", true, false)
	assert_not_null(prompt, "Prompt")
	if prompt == null:
		return
	assert_eq(prompt.text, "Leave the site, with the reliquary?")
	assert_not_null(confirm.find_child("Leave", true, false), "LEAVE")
	assert_not_null(confirm.find_child("Stay", true, false), "STAY")

	Table.stay()
	await wait_frames(1)
	assert_false(confirm.visible)


func test_way_out_confirm_without_the_objective_says_without() -> void:
	var scene := CRYPT.duplicate(true)
	scene["exits"] = [{
		"id": "stair-south", "x": 6, "y": 0, "direction": "SOUTH",
		"toRoomId": "", "wayOut": true,
	}]
	scene["holdingObjective"] = false
	Table.set_scene(SceneFixtures.scene(scene))
	Table.cross_exit("stair-south")
	var confirm := _leave_confirm()
	await wait_frames(1)
	var prompt: Label = confirm.find_child("Prompt", true, false)
	assert_not_null(prompt, "Prompt")
	if prompt == null:
		return
	assert_eq(prompt.text, "Leave the site, without the reliquary?")


# ---- M5 phase 3a: the pregen picker

func test_the_title_offers_each_pregen_and_a_pick_begins_as_that_hero() -> void:
	Table.connected = true
	var packed: PackedScene = load("res://chrome/chrome.tscn")
	var chrome: Node = packed.instantiate()
	add_child_autofree(chrome)
	var title: Control = chrome.get_node("Overlay/Title")
	var row := title.get_node("Plate/Pregens")
	assert_eq(row.get_child_count(), 4)
	var rogue: Button = row.get_node("Pregen_rogue")
	assert_eq((rogue.get_node("Frame/Col/Name") as Label).text, "ROGUE")
	assert_eq((rogue.get_node("Key") as Label).text, "2")
	Net.outbound.clear()
	rogue.pressed.emit()
	assert_true(Table.started)
	var begins := Net.outbound.filter(func(m: Dictionary) -> bool: return m["type"] == "begin")
	assert_eq(begins.size(), 1)
	assert_eq(begins[0].get("pregen"), "rogue")


func test_a_click_off_the_buttons_begins_with_no_pregen_named() -> void:
	Table.connected = true
	var title := _title()
	var click := InputEventMouseButton.new()
	click.pressed = true
	title.gui_input.emit(click)
	assert_eq(Net.outbound.size(), 1)
	assert_false(Net.outbound[0].has("pregen"))


func test_a_number_key_begins_as_the_pregen_on_that_card() -> void:
	Table.connected = true
	var title := _title()
	var key := InputEventKey.new()
	key.keycode = KEY_4
	key.pressed = true
	title._unhandled_key_input(key)
	assert_true(Table.started)
	assert_eq(Net.outbound.size(), 1)
	assert_eq(Net.outbound[0].get("pregen"), "wizard")


func test_the_cards_wait_for_the_table_while_the_socket_is_down() -> void:
	Table.connected = false
	var title := _title()
	var row := title.get_node("Plate/Pregens")
	for card in row.get_children():
		assert_true((card as Button).disabled, "%s waits for the socket" % card.name)
	assert_true((title.get_node("Plate/Waiting") as Control).visible)
	assert_false((title.get_node("Plate/Sound") as Control).visible)
	var key := InputEventKey.new()
	key.keycode = KEY_1
	key.pressed = true
	title._unhandled_key_input(key)
	assert_false(Table.started)
	assert_true(Net.outbound.is_empty())
	Table.connected = true
	title._refresh()
	assert_false((row.get_child(0) as Button).disabled)
	assert_true((title.get_node("Plate/Sound") as Control).visible)


func test_a_pregen_card_carries_no_numbers() -> void:
	# AC and hit points are the server's, and arrive with the hero; a card is a choice of kit.
	var title := _title()
	var digits := RegEx.create_from_string("[0-9]")
	for card in title.get_node("Plate/Pregens").get_children():
		for part in ["Frame/Col/Name", "Frame/Col/Kit"]:
			var text: String = (card.get_node(part) as Label).text
			assert_null(digits.search(text), "%s says %s" % [card.name, text])


# ---- Lintel line

func _lintel() -> Control:
	var node: Control = load("res://chrome/lintel.gd").new()
	add_child_autofree(node)
	return node


func test_the_lintel_names_the_room_and_what_you_came_for() -> void:
	var lintel := _lintel()
	await wait_frames(1)
	assert_eq(lintel.location_text(), "THE CRYPT")
	assert_eq(lintel.objective_text(), "The reliquary lies somewhere below.")
	var holding := CRYPT.duplicate(true)
	holding["holdingObjective"] = true
	Table.set_scene(SceneFixtures.scene(holding))
	await wait_frames(1)
	assert_eq(lintel.objective_text(), "You carry the reliquary. The way out is behind you.")


func test_the_lintel_drops_the_objective_line_in_combat() -> void:
	var lintel := _lintel()
	await wait_frames(1)
	var line: Control = lintel.find_child("ObjectiveLine", true, false)
	assert_true(line.visible)
	Table.combat_beat = {"view": _combat_view(), "opened_at": 0, "closing_at": null}
	Table.combat_changed.emit()
	await wait_frames(1)
	assert_false(line.visible, "location and meter stay; the objective line drops")
	assert_not_null(lintel.find_child("LightMeter", true, false))


func test_clearing_names_the_place_without_delve_clocks_or_objective() -> void:
	var lintel := _lintel()
	var field := CRYPT.duplicate(true)
	field.merge({"roomId": "clearing", "name": "Woodland Clearing", "floorType": "GRASS",
			"wallType": "THICKET", "lighting": "DAYLIGHT"}, true)
	Table.set_scene(SceneFixtures.scene(field))
	assert_eq(lintel.location_text(), "WOODLAND CLEARING")
	assert_false(lintel.get_node("LightMeter").visible)
	assert_false(lintel.get_node("Divider").visible)
	assert_false(lintel.get_node("Text/ObjectiveLine").visible)
	Table.set_scene(SceneFixtures.scene(CRYPT))
	assert_true(lintel.get_node("LightMeter").visible)
	assert_true(lintel.get_node("Text/ObjectiveLine").visible)


# ---- chr.5: the veil ----

func _veil_chrome() -> Node:
	var chrome: Node = load("res://chrome/chrome.tscn").instantiate()
	add_child_autofree(chrome)
	return chrome


func _prose(speaker: String, text: String) -> Dictionary:
	return {"kind": "prose", "speakerId": speaker, "text": text}


func _said(speaker: String, text: String, spoken := true, dropped := false) -> Dictionary:
	return {"speakerId": speaker, "text": text, "spoken": spoken, "dropped": dropped}


func test_subtitles_show_only_the_line_being_said() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var subs: Control = chrome.get_node("%Subtitles")
	assert_false(subs.visible, "nothing said, nothing up")
	Table.line_said.emit(_said("narrator", "Cold air spills from the crypt."))
	Table.line_said.emit(_said("narrator", "A lid has been moved, and not by you."))
	assert_true(subs.visible)
	assert_eq(subs.current_text(), "A lid has been moved, and not by you.",
		"the sentence in the voice, not the paragraph")
	assert_null(subs.get_node_or_null("Earlier"), "no earlier line: the log is the record")
	assert_eq(subs.get_node("Speaker/Label").text, "THE DM")


func test_a_spoken_subtitle_waits_for_the_voice_then_lingers_briefly() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var subs: Control = chrome.get_node("%Subtitles")
	Table.line_said.emit(_said("narrator", "The torches gutter."))
	var now := Time.get_ticks_msec()
	assert_false(subs.fade_due(now + 2000), "still being said")
	subs.voice_finished(now)
	assert_false(subs.fade_due(now + subs.LINGER_MS - 1))
	assert_true(subs.fade_due(now + subs.LINGER_MS), "gone soon after the last word")


func test_a_voice_that_never_finishes_does_not_pin_the_line_up() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var subs: Control = chrome.get_node("%Subtitles")
	var line := "The torches gutter."
	Table.line_said.emit(_said("narrator", line))
	var now := Time.get_ticks_msec()
	assert_true(subs.fade_due(now + 3 * subs.reading_ms(line) + 50))


func test_an_unspoken_line_stays_as_long_as_it_takes_to_read() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var subs: Control = chrome.get_node("%Subtitles")
	var line := "The torches gutter."
	Table.line_said.emit(_said("narrator", line, false))
	var now := Time.get_ticks_msec()
	assert_false(subs.fade_due(now + 1000))
	assert_true(subs.fade_due(now + subs.reading_ms(line) + 50))
	assert_gt(subs.reading_ms("A long sentence. ".repeat(10)), subs.reading_ms(line))


func test_a_line_cut_from_the_voice_never_comes_up() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var subs: Control = chrome.get_node("%Subtitles")
	Table.line_said.emit(_said("narrator", "Dropped by the next turn.", false, true))
	assert_false(subs.visible)


func test_a_subtitle_fades_out_and_goes() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var subs: Control = chrome.get_node("%Subtitles")
	Table.line_said.emit(_said("narrator", "Gone."))
	subs.voice_finished(Time.get_ticks_msec() - subs.LINGER_MS)
	await wait_seconds(subs.FADE_SECONDS + 0.2)
	assert_false(subs.visible)
	Table.line_said.emit(_said("narrator", "Back."))
	assert_true(subs.visible)
	assert_eq(subs.modulate.a, 1.0, "a new line comes up whole")


func test_narration_reaches_the_subtitles_a_sentence_at_a_time() -> void:
	var seen: Array = []
	var catch := func(line: Dictionary) -> void: seen.append(line)
	Table.line_said.connect(catch)
	Clock.set_enabled(false)
	Table.append_narration({"speakerId": "narrator", "text": "One."})
	Table.append_narration({"speakerId": "narrator", "text": "Two."})
	await wait_process_frames(3)
	Table.line_said.disconnect(catch)
	Clock.set_enabled(true)
	assert_eq(seen.size(), 2)
	if seen.size() == 2:
		assert_eq(seen[1]["text"], "Two.", "the sentence, though the record joins them")
		assert_false(seen[1]["spoken"], "voice off: read, not heard")


func test_the_current_subtitle_is_never_trimmed() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var long_line := "The torches gutter. ".repeat(12).strip_edges()
	Table.line_said.emit(_said("narrator", long_line))
	await wait_process_frames(2)
	var current: Label = chrome.get_node("%Subtitles/Current")
	assert_eq(current.text, long_line, "a line still being spoken stays whole")
	assert_eq(current.text_overrun_behavior, TextServer.OVERRUN_NO_TRIMMING)
	assert_ne(current.autowrap_mode, TextServer.AUTOWRAP_OFF, "it wraps rather than cuts")


func test_the_debug_bar_sits_at_the_very_top() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(3)
	var bar: Control = chrome.get_node("Overlay/DebugBar")
	var rect := bar.get_global_rect()
	assert_lt(rect.position.y, 8.0, "on the top edge, not floating over the room")
	var mid: float = (chrome.get_node("Overlay") as Control).get_global_rect().get_center().x
	assert_almost_eq(rect.get_center().x, mid, 4.0, "centred between the lintel and the quiet bar")


func test_a_hostile_speaker_is_named_in_violet() -> void:
	var subs: Control = _veil_chrome().get_node("%Subtitles")
	var found := {}
	for e in Table.scene.get("entities", []):
		if not bool(e.get("isPlayerControlled", false)):
			found = e
			break
	if found.is_empty():
		pass_test("no hostile in the fixture scene")
		return
	var said: Dictionary = subs.speaker_of(_prose(String(found["id"]), "\"Go back.\""))
	assert_eq(said["color"], Palette.HOSTILE_VOICE)


func test_the_veil_is_the_dress_until_a_fight() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var veil: Control = chrome.get_node("%Veil")
	var chin: Control = chrome.get_node("%Chin")
	assert_true(veil.visible)
	assert_false(chin.visible)
	_open_our_turn()
	await wait_process_frames(1)
	assert_false(veil.visible, "a fight hands the floor to the chin")
	assert_true(chin.visible)
	var input: LineEdit = chrome.get_node("%InputBox")
	assert_eq(input.get_parent(), chrome.get_node("%Chin/Row/Log/VBox"))
	assert_true(input.get_theme_stylebox("normal") is StyleBoxFlat, "boxed in the chin")
	Table.combat_beat = null
	Table.combat_changed.emit()
	await wait_process_frames(1)
	assert_true(veil.visible)
	assert_eq(input.get_parent(), chrome.get_node("%InputRow"))
	assert_true(input.get_theme_stylebox("normal") is StyleBoxEmpty, "frameless over the room")


func test_the_party_ring_is_the_hero_and_the_empty_seats_are_dashed() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var badge: Control = chrome.get_node("%PartyBadge")
	var ring: PartyRing = badge.get_node("Plate/Member/Portrait")
	assert_false(ring.empty)
	assert_gt(ring.fraction, 0.0)
	assert_true((badge.get_node("Empty0") as PartyRing).empty)
	assert_true((badge.get_node("Empty1") as PartyRing).empty)
	assert_false(badge.get_node("Plate/Member/Col/Stats").visible, "numbers are for a fight")
	assert_false(badge.is_framed())
	_open_our_turn()
	await wait_process_frames(1)
	assert_true(badge.get_node("Plate/Member/Col/Stats").visible)
	assert_true(badge.is_framed(), "a fight puts the party on its filigree plate")
	assert_eq(badge.get_node("Plate/Member/Col/Head/Class").text, "Fighter")


# ---- chr.6: the DM considers ----

func test_the_considering_rule_waits_600_ms_and_yields_to_any_answer() -> void:
	var rule: GDScript = load("res://chrome/considering.gd")
	assert_false(rule.shows(-1, 5000, false), "the player has the floor")
	assert_false(rule.shows(1000, 1599, false), "inside the grace")
	assert_true(rule.shows(1000, 1600, false), "a tool-free turn, unanswered")
	assert_false(rule.shows(1000, 9000, true), "a die or a line answered it")


func test_a_tool_free_turn_shows_the_dm_considering_until_the_first_line() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	Table.set_started()
	Table.end_narration()
	await wait_process_frames(2)
	var beat: Control = chrome.get_node("%Considering")
	Table.say_as_player("I wait and listen.")
	await wait_process_frames(2)
	assert_false(beat.visible, "not before 600 ms")
	assert_true(chrome.get_node("%Veil").floor_held(), "the floor line is up at once")
	assert_eq(chrome.get_node("%Veil/Column/InputRow/Prompt").text, "THE DM HAS THE FLOOR")
	assert_eq(chrome.get_node("%Subtitles/Current").get_theme_color("font_color"),
		Palette.PLAYER_VOICE, "the player's own line is in their voice")
	await wait_seconds(0.7)
	assert_true(beat.visible, "nothing answered in 600 ms")
	Table.transcript.append(_prose("narrator", "Somewhere below, water drips."))
	Table.transcript_changed.emit()
	assert_false(beat.visible, "it leaves on the first committed line")


func test_a_die_within_600_ms_means_the_beat_never_shows() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	Table.set_started()
	Table.end_narration()
	await wait_process_frames(2)
	var beat: Control = chrome.get_node("%Considering")
	Table.say_as_player("I search the niche.")
	await wait_seconds(0.2)
	Table.roll_thrown.emit(_skill_check())
	await wait_seconds(0.7)
	assert_false(beat.visible, "the die is the cover")


# ---- chr.7: the door tag ----

func _two_rooms(visited_gallery: bool) -> Dictionary:
	var flat := CRYPT.duplicate(true)
	flat["exits"] = [
		{"id": "door-north", "x": 6, "y": 0, "direction": "NORTH", "toRoomId": "gallery",
			"wayOut": false},
		{"id": "stair-south", "x": 6, "y": 11, "direction": "SOUTH", "toRoomId": "",
			"wayOut": true},
	]
	var scene := SceneFixtures.scene(flat)
	scene["rooms"].append({"roomId": "gallery", "name": "The Long Gallery", "width": 8,
		"height": 6, "props": [], "exits": [], "visited": visited_gallery, "coveredWalls": [],
		"originX": 0.0, "originZ": -10.0})
	return scene


func test_a_door_tag_names_the_room_beyond_once_it_is_known() -> void:
	Table.set_scene(_two_rooms(true))
	var tag: GDScript = load("res://chrome/door_tag.gd")
	var said: Dictionary = tag.words(Table.exit_by_id("door-north"))
	assert_eq(said["title"], "NORTH DOOR")
	assert_eq(said["caption"], "to The Long Gallery · click to cross")
	Table.set_scene(_two_rooms(false))
	said = tag.words(Table.exit_by_id("door-north"))
	assert_eq(said["caption"], "to somewhere unseen · click to cross",
		"a room never stood in keeps its name")


func test_a_door_tag_to_an_unnamed_room_says_unseen_instead_of_erroring() -> void:
	# A generated room is unnamed until dressed, and arrives as null (playtest 2026-12-17).
	var scene := _two_rooms(true)
	scene["rooms"].back()["name"] = null
	Table.set_scene(scene)
	var tag: GDScript = load("res://chrome/door_tag.gd")
	var said: Dictionary = tag.words(Table.exit_by_id("door-north"))
	assert_eq(said["caption"], "to somewhere unseen · click to cross")


func test_the_way_out_tag_says_leaving_ends_the_delve() -> void:
	Table.set_scene(_two_rooms(true))
	var tag: GDScript = load("res://chrome/door_tag.gd")
	var said: Dictionary = tag.words(Table.exit_by_id("stair-south"))
	assert_eq(said["title"], "THE WAY OUT")
	assert_eq(said["caption"], "leaving ends the delve")


func test_the_door_tag_shows_on_hover_and_leaves_with_it() -> void:
	Table.set_scene(_two_rooms(true))
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var world: Node = chrome.get_node("%WorldView/SubViewport/World")
	var tag: Control = chrome.get_node("%DoorTag")
	world.door_hovered.emit("door-north", Vector2(900, 300))
	await wait_process_frames(1)
	assert_true(tag.visible)
	assert_eq(tag.get_node("Column/Title").text, "NORTH DOOR")
	world.door_hovered.emit("", Vector2.ZERO)
	assert_false(tag.visible)
	world.door_hovered.emit("door-north", Vector2(900, 300))
	_open_our_turn()
	assert_false(tag.visible, "no door tag in a fight")


func test_hovering_a_door_reports_it_without_sending_anything() -> void:
	Table.set_scene(_two_rooms(true))
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var world: Node = chrome.get_node("%WorldView/SubViewport/World")
	var seen: Array = []
	world.door_hovered.connect(func(id: String, _at: Vector2) -> void: seen.append(id))
	world._report_door({"kind": "exit", "exit_id": "door-north", "square": Vector2i(6, 0)})
	world._report_door({"kind": "exit", "exit_id": "door-north", "square": Vector2i(6, 0)})
	world._report_door({"kind": "move", "square": Vector2i(3, 3)})
	assert_eq(seen, ["door-north", ""], "once on, once off")
	assert_true(Net.outbound.is_empty(), "a hover is not a crossing")


# ---- chr.8: the flip and the combat layout ----

func _attack_roll(actor: String, target: String, face: int, total: int, ac: int,
		outcome: String) -> Dictionary:
	return {
		"request": {"dice": "1d20", "modifier": total - face, "advantage": "NORMAL",
			"purpose": "ATTACK", "actorId": actor, "targetId": target, "dc": ac,
			"skill": null},
		"faces": [face], "total": total, "outcome": outcome,
	}


func test_the_move_line_counts_feet_over_the_most_seen_this_turn() -> void:
	var bar: GDScript = load("res://chrome/action_bar.gd")
	assert_eq(bar.move_line(3, 6), "Move · 15 / 30 ft")
	assert_eq(bar.move_line(0, 6), "Move · 0 / 30 ft")
	assert_eq(bar.move_line(12, 6), "Move · 60 / 60 ft", "a Dash raises the ceiling")


func test_the_pips_are_the_servers_and_the_enemy_turn_spends_them() -> void:
	var bar: GDScript = load("res://chrome/action_bar.gd")
	var view := {"actionAvailable": true, "bonusActionAvailable": false,
		"reactionAvailable": true}
	assert_eq(bar.pips(view, true), {"action": true, "bonus": false, "reaction": true})
	assert_eq(bar.pips(view, false), {"action": false, "bonus": false, "reaction": false})


func test_the_action_bar_heads_with_the_hero_and_spends_what_the_view_says() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var view := _combat_view()
	view["bonusActionAvailable"] = false
	view["reactionAvailable"] = true
	Table.combat_beat = {"view": view, "opened_at": Time.get_ticks_msec() - 2400,
		"closing_at": null}
	Table.combat_changed.emit()
	await wait_process_frames(2)
	var bar: Control = chrome.get_node("%ActionBar")
	assert_true(bar.visible)
	var hero := Table.entity("fighter")
	assert_eq(bar.get_node("Col/Header/Name").text, String(hero["name"]))
	assert_eq(bar.get_node("Col/Header/Hp").text,
		"HP %d/%d" % [int(hero["hp"]), int(hero["maxHp"])])
	assert_eq(bar.get_node("Col/Header/Ac").text, "AC %d" % Table.ac_of("fighter"))
	assert_false((bar.get_node("Col/Row/Economy/Action/Pip") as EconomyPip).spent)
	assert_true((bar.get_node("Col/Row/Economy/Bonus/Pip") as EconomyPip).spent)
	assert_false((bar.get_node("Col/Row/Economy/Reaction/Pip") as EconomyPip).spent)
	assert_eq(bar.get_node("Col/Row/Economy/Move").text, "Move · 30 / 30 ft")
	assert_almost_eq(bar.modulate.a, 1.0, 0.001, "a backdated open has already risen")
	Table.combat_beat = null
	Table.combat_changed.emit()
	assert_false(bar.visible)


func test_the_turn_cards_sit_in_one_plate_and_mark_whose_turn_it_is() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	_open_our_turn()
	await wait_process_frames(2)
	var chips: Control = chrome.get_node("%CombatChips")
	var plate: Control = chips.get_node("Plate")
	assert_true(plate is FiligreePanel)
	var win := chrome.get_viewport().get_visible_rect().size
	assert_almost_eq(plate.global_position.x + plate.size.x * 0.5, win.x * 0.5, 2.0,
		"the plate is centred")
	assert_eq(chips.get_node("Plate/Row/RoundColumn/Round").text, "1")
	var ours: Control = chips.find_child("Chip_fighter", true, false)
	var theirs: Control = chips.find_child("Chip_skeleton", true, false)
	assert_eq((ours.find_child("Initiative", true, false) as Label).text, "18")
	var ours_style: StyleBoxFlat = (ours.get_node("Card") as PanelContainer) \
		.get_theme_stylebox("panel")
	assert_eq(ours_style.border_color, Palette.GOLD, "the hero's card is gold on their turn")
	assert_eq(ours.get_node("Point").modulate.a, 1.0, "with the ember point under it")
	assert_eq(theirs.get_node("Point").modulate.a, 0.0)
	var view := _combat_view()
	view["activeId"] = "skeleton"
	Table.combat_beat["view"] = view
	Table.combat_changed.emit()
	await wait_process_frames(1)
	var theirs_style: StyleBoxFlat = (theirs.get_node("Card") as PanelContainer) \
		.get_theme_stylebox("panel")
	assert_eq(theirs_style.border_color, Palette.THEIRS, "the foe's card is red on its turn")
	assert_eq(ours.get_node("Point").modulate.a, 0.0)


func test_the_combat_word_is_for_the_sting_and_a_reconnect_skips_it() -> void:
	assert_true(ChromeFlip.COMBAT_WORD)
	var bar := _combat_bar()
	var opened := 10_000
	assert_eq(bar.word_presence(opened, opened), 0.0, "not before the bar")
	var risen: int = opened + bar.CHROME_DELAY_MS + bar.CHROME_IN_MS
	assert_eq(bar.word_presence(risen, opened), 1.0, "up while the chrome rises")
	var gone: int = risen + ChromeFlip.WORD_HOLD_MS + ChromeFlip.WORD_OUT_MS
	assert_eq(bar.word_presence(gone, opened), 0.0, "gone once the sting is over")
	assert_eq(bar.word_presence(Time.get_ticks_msec(), Time.get_ticks_msec() - 5000), 0.0,
		"a backdated reconnect lands without it")


func test_the_flip_constants_are_unchanged() -> void:
	var bar := _combat_bar()
	assert_eq(bar.BAR_IN_DELAY_MS, 120)
	assert_eq(bar.BAR_IN_MS, 200)
	assert_eq(bar.CHIP_IN_MS, 260)
	assert_eq(bar.CHROME_DELAY_MS, 760)
	assert_eq(bar.CHROME_IN_MS, 320)


func test_the_readout_is_one_line_and_damage_leaves_it_alone() -> void:
	var readout: GDScript = load("res://chrome/chin_readout.gd")
	var hit := _attack_roll("fighter", "skeleton", 14, 19, 15, "HIT")
	assert_eq(readout.line_for(hit), "%s 14 + 5 = 19 vs AC 15 · HIT"
		% String(Table.entity("fighter").get("name", "fighter")))
	var damage := {
		"request": {"dice": "1d8", "modifier": 3, "advantage": "NORMAL", "purpose": "DAMAGE",
			"actorId": "fighter", "targetId": "skeleton", "dc": null, "skill": null},
		"faces": [5], "total": 8, "outcome": "SUCCESS",
	}
	assert_eq(readout.line_for(damage), "")


func test_the_chin_reads_out_the_fights_last_decided_roll() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	Table.transcript.append({"kind": "roll", "result": _skill_check()})
	Table.combat_opened.emit(2)
	_open_our_turn()
	var line: Label = chrome.get_node("%Readout")
	assert_false(line.visible, "a check from the walk here is not the fight's")
	Table.transcript.append({"kind": "roll",
		"result": _attack_roll("fighter", "skeleton", 14, 19, 15, "HIT")})
	Table.transcript.append({"kind": "roll", "result": {
		"request": {"dice": "1d8", "modifier": 3, "advantage": "NORMAL", "purpose": "DAMAGE",
			"actorId": "fighter", "targetId": "skeleton", "dc": null, "skill": null},
		"faces": [5], "total": 8, "outcome": "SUCCESS"}})
	Table.transcript_changed.emit()
	assert_true(line.visible)
	assert_string_ends_with(line.text, "14 + 5 = 19 vs AC 15 · HIT")


func test_the_party_frame_tucks_under_the_lintel_in_a_fight() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	var badge: Control = chrome.get_node("%PartyBadge")
	assert_eq(badge.position, Vector2(38, 180))
	_open_our_turn()
	await wait_process_frames(1)
	assert_eq(badge.position, Vector2(Palette.px(20), Palette.px(94)))
	assert_true(badge.is_framed())


func test_no_hit_chance_percentage_anywhere_in_a_fight() -> void:
	var chrome := _veil_chrome()
	await wait_process_frames(2)
	_open_our_turn()
	Table.transcript.append({"kind": "roll",
		"result": _attack_roll("fighter", "skeleton", 14, 19, 15, "HIT")})
	Table.transcript_changed.emit()
	await wait_process_frames(2)
	var found: Array = []
	var stack: Array = [chrome]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		stack.append_array(node.get_children())
		if (node is Label or node is Button) and node.is_visible_in_tree() \
				and String(node.text).contains("%"):
			found.append("%s: %s" % [node.name, node.text])
	assert_eq(found, [], "the chrome never prints a chance to hit")


# ---- chr.9: the slot grid and its tabs (chrome spec §6.7, §12 answers 3 and 4)

## The server's CombatVerb enum, read from its source so a new verb cannot slip past the table.
func _server_verbs() -> Array[String]:
	var path := ProjectSettings.globalize_path("res://").path_join(
		"../server/src/main/java/dm/model/CombatVerb.java")
	var text := FileAccess.get_file_as_string(path)
	var out: Array[String] = []
	if text == "":
		return out
	var comment := RegEx.create_from_string("/\\*[\\s\\S]*?\\*/")
	text = comment.sub(text, "", true)
	var body := text.substr(text.find("enum CombatVerb"))
	body = body.substr(body.find("{") + 1)
	body = body.substr(0, body.find("}"))
	var name := RegEx.create_from_string("[A-Z][A-Z_]+")
	for m in name.search_all(body):
		out.append(m.get_string())
	return out


func test_every_combat_verb_has_a_tab_and_an_icon() -> void:
	var verbs := _server_verbs()
	assert_gt(verbs.size(), 15, "read the server's CombatVerb enum")
	for verb in verbs:
		assert_true(ActionTabs.TABS.has(verb), "%s has a tab in ActionTabs" % verb)
		assert_true(ActionTabs.ICONS.has(verb), "%s has an icon" % verb)
	var slotted: Array[String] = []
	for pair in ActionTabs.SLOTS:
		slotted.append(String(pair[1]))
	for verb in verbs:
		assert_true(slotted.has(verb), "%s has a slot" % verb)


func test_an_unknown_verb_falls_into_common() -> void:
	assert_eq(ActionTabs.tab_of("SOMETHING_NEW"), ActionTabs.Tab.COMMON)
	assert_eq(ActionTabs.tab_of("POTION"), ActionTabs.Tab.ITEMS)
	assert_eq(ActionTabs.tab_of("CAST"), ActionTabs.Tab.CLASS, "spells sit under the class tab")
	assert_false(ActionTabs.SHOWN.has(ActionTabs.Tab.PASSIVES), "PASSIVES is hidden")


func test_the_lucide_licence_ships_beside_the_icons() -> void:
	assert_true(FileAccess.file_exists("res://chrome/icons/LICENSE-lucide.txt"))
	assert_string_contains(FileAccess.get_file_as_string("res://chrome/icons/LICENSE-lucide.txt"),
		"ISC")


func test_hotkeys_run_one_to_zero_on_the_first_row_only() -> void:
	assert_eq(ActionTabs.hotkey(0), "1")
	assert_eq(ActionTabs.hotkey(8), "9")
	assert_eq(ActionTabs.hotkey(9), "0")
	assert_eq(ActionTabs.hotkey(10), "", "the second row has no hotkeys")


func test_verbs_are_square_slots_with_icons_in_a_grid_of_twenty() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK", "DASH", "POTION"])
	await wait_frames(1)
	var attack := _button(bar, "Attack")
	if attack == null:
		return
	assert_eq(attack.text, "", "a slot is an icon, not a word")
	assert_not_null(attack.icon)
	assert_eq(attack.custom_minimum_size, Vector2(Palette.px(42), Palette.px(42)))
	assert_true(attack.tooltip_text.begins_with("ATTACK"), "the name is the hover line")
	var grid := attack.get_parent() as GridContainer
	assert_not_null(grid, "slots sit in a grid")
	if grid == null:
		return
	assert_eq(grid.columns, 10)
	var places := 0
	for child in grid.get_children():
		if child.visible:
			places += 1
	assert_eq(places, 20, "two rows of ten, empty wells included")
	assert_eq((attack.get_node("Key") as Label).text, "1")


func test_potion_is_a_bonus_slot_under_items() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK", "POTION"])
	await wait_frames(1)
	var potion := _button(bar, "Potion")
	if potion == null:
		return
	assert_not_null(potion.get_node_or_null("Bonus"), "a bonus action wears the diamond")
	assert_null(_button(bar, "Attack").get_node_or_null("Bonus"))
	assert_false(potion.get_parent().visible, "COMMON shows first")
	bar.select_tab(ActionTabs.Tab.ITEMS)
	assert_true(potion.get_parent().visible)
	assert_false(_button(bar, "Attack").get_parent().visible)
	var strip: Button = bar.find_child("Tab_%d" % ActionTabs.Tab.ITEMS, true, false)
	assert_eq(strip.text, "ITEMS")


func test_the_class_tab_is_named_for_the_hero_and_shows_only_with_something_in_it() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK"])
	await wait_frames(1)
	var strip: Button = bar.find_child("Tab_%d" % ActionTabs.Tab.CLASS, true, false)
	assert_not_null(strip)
	if strip == null:
		return
	assert_false(strip.visible, "nothing of the class to show")
	bar.select_tab(ActionTabs.Tab.CLASS)
	assert_eq(bar.current_tab(), ActionTabs.Tab.COMMON, "an empty tab cannot be chosen")
	_open_with(["ATTACK", "SECOND_WIND"])
	Table.combat_beat["view"]["featureUses"] = {"SECOND_WIND": 1}
	Table.combat_changed.emit()
	assert_true(strip.visible)
	assert_eq(strip.text, "FIGHTER")


func test_a_hotkey_presses_its_slot_only_when_the_server_offers_it() -> void:
	Table.awaiting_dm = false
	var bar := _combat_bar()
	_open_with(["ATTACK", "DASH"])
	await wait_frames(1)
	assert_eq(bar.slot_for_key("1"), _button(bar, "Attack"))
	var dash := _button(bar, "Dash")
	var dash_key := (dash.get_node("Key") as Label).text
	assert_eq(bar.slot_for_key(dash_key), dash)
	Net.outbound.clear()
	var press := InputEventKey.new()
	press.pressed = true
	press.unicode = dash_key.unicode_at(0)
	bar._unhandled_key_input(press)
	assert_eq(Net.outbound.size(), 1, "the hotkey sends Dash")
	var dodge := _button(bar, "Dodge")
	Net.outbound.clear()
	press.unicode = (dodge.get_node("Key") as Label).text.unicode_at(0)
	bar._unhandled_key_input(press)
	assert_eq(Net.outbound.size(), 0, "an unlit slot ignores its hotkey")


# ---- chr.10: the check overlay in filigree (artboards 3 and 4)

func _overlay_script() -> GDScript:
	return load("res://chrome/check_overlay.gd")


func test_the_check_sum_is_the_die_then_the_bonus_then_the_total_against_the_dc() -> void:
	var terms: Array = _overlay_script().terms(_skill_check())
	assert_eq(terms.size(), 3)
	assert_eq(terms[0]["value"], "17")
	assert_eq(terms[0]["caption"], "the die")
	assert_eq(terms[1]["sign"], "+")
	assert_eq(terms[1]["value"], "5")
	assert_eq(terms[1]["caption"], "athletics")
	assert_eq(terms[2]["sign"], "=")
	assert_eq(terms[2]["value"], "22")
	assert_eq(terms[2]["caption"], "vs 20")


func test_a_negative_bonus_is_a_minus_and_no_bonus_is_no_term() -> void:
	var check := _skill_check()
	check["request"]["modifier"] = -1
	var terms: Array = _overlay_script().terms(check)
	assert_eq(terms[1]["sign"], "−")
	assert_eq(terms[1]["value"], "1")
	check["request"]["modifier"] = 0
	assert_eq(_overlay_script().terms(check).size(), 2, "die and total only")


func test_a_save_names_its_ability_in_words() -> void:
	var request := {"skill": null, "ability": "STR"}
	assert_eq(_overlay_script().bonus_caption(request), "strength")
	assert_eq(_overlay_script().bonus_caption({"skill": "SLEIGHT_OF_HAND"}), "sleight of hand")


func test_the_lead_is_the_narrators_last_sentence() -> void:
	var transcript := [
		{"kind": "prose", "speakerId": "narrator", "text": "Dust lifts. The lid groans."},
		{"kind": "prose", "speakerId": "player", "text": "I heave it."},
	]
	assert_eq(_overlay_script().lead_line(transcript), "The lid groans.")
	assert_eq(_overlay_script().lead_line([]), "")


func test_the_dc_is_drawn_the_moment_the_die_is_thrown() -> void:
	var chrome: Node = (load("res://chrome/chrome.tscn") as PackedScene).instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	Table.active_roll = {"result": _skill_check(), "started_at": Time.get_ticks_msec()}
	Table.roll_thrown.emit(_skill_check())
	var overlay: Control = chrome.get_node("%CheckOverlay")
	assert_true(overlay.visible, "a check takes the screen at once")
	var col := overlay.get_node("Panel/Col")
	assert_eq((col.get_node("Dc") as Label).text, "20", "the DC is up before the die moves")
	assert_eq((col.get_node("Label") as Label).text, "ATHLETICS CHECK")
	assert_false((col.get_node("Outcome") as Label).visible, "no verdict while it tumbles")


func test_the_verdict_reads_once_the_die_lands_and_the_panel_leaves_with_the_narration() -> void:
	var chrome: Node = (load("res://chrome/chrome.tscn") as PackedScene).instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	# Backdated past the landing, so the reveal has happened.
	Table.active_roll = {"result": _skill_check(), "started_at": Time.get_ticks_msec() - 4000}
	Table.roll_thrown.emit(_skill_check())
	await wait_process_frames(2)
	var overlay: Control = chrome.get_node("%CheckOverlay")
	var outcome: Label = overlay.get_node("Panel/Col/Outcome")
	assert_true(outcome.visible)
	assert_eq(outcome.text, "SUCCESS")
	Table.dice_dismiss_at = Time.get_ticks_msec() - 2000
	await wait_process_frames(3)
	assert_false(overlay.visible, "gone once the narration has taken over")


func test_an_attack_hides_the_chin_line_until_its_own_entry_lands() -> void:
	Table.set_started()
	_open_our_turn()
	var chrome: Node = (load("res://chrome/chrome.tscn") as PackedScene).instantiate()
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var attack := {
		"request": {"dice": "1d20", "modifier": 5, "advantage": "NORMAL",
			"purpose": "ATTACK", "actorId": "fighter", "targetId": "skeleton",
			"dc": 15, "skill": null},
		"faces": [14], "total": 19, "outcome": "HIT",
	}
	Table.active_roll = {"result": attack, "started_at": Time.get_ticks_msec()}
	Table.roll_thrown.emit(attack)
	var readout: Control = chrome.get_node("%Readout")
	assert_eq(readout.modulate.a, 0.0, "the old line does not sit beside a new die")
	Table.transcript.append({"kind": "roll", "result": attack})
	Table.transcript_changed.emit()
	await wait_process_frames(1)
	assert_eq(readout.modulate.a, 1.0, "the landed swing reads")


func test_the_overlay_adds_no_clock_of_its_own() -> void:
	var source := (_overlay_script() as GDScript).source_code
	for call in ["Clock.hold", "Clock.mark", "Clock.speak"]:
		assert_false(source.contains(call), "timing is the tray's and Table's, not %s" % call)
	assert_false(source.contains("create_timer"))


# ---- chr.11: the enemy-round plate and the target plate (artboard 8, §6.7)

func _crypt_with_vessk(armour := {}) -> void:
	var crypt := CRYPT.duplicate(true)
	crypt["entities"].append({"id": "skeleton", "kind": "skeleton", "name": "Vessk", "x": 3,
		"y": 2, "hp": 9, "maxHp": 13, "isPlayerControlled": false, "ac": 14})
	if not armour.is_empty():
		crypt["mode"] = "COMBAT"
		var view := _combat_view()
		view["armour"] = armour
		crypt["combat"] = view
	Table.set_scene(SceneFixtures.scene(crypt))


func _open_their_turn() -> void:
	var view := _combat_view()
	view["activeId"] = "skeleton"
	view["actionAvailable"] = true
	Table.combat_beat = {"view": view, "opened_at": Time.get_ticks_msec() - 1200,
		"closing_at": null}
	Table.combat_changed.emit()


func test_the_enemy_round_turns_the_action_bar_into_one_plate() -> void:
	Table.set_started()
	_crypt_with_vessk()
	_open_their_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var plate: Control = chrome.get_node("%ActionBar/Col/Row/EnemyRound")
	assert_true(plate.visible)
	assert_eq((plate.get_node("Line/Title") as Label).text, "THE ENEMY ROUND")
	assert_eq((plate.get_node("Sub") as Label).text, "Your actions return on your turn")
	assert_false(chrome.get_node("%CombatVerbs").visible, "the verbs give way")
	assert_eq((chrome.get_node("%ActionBar/Col/Row/Economy/Move") as Label).text,
		"Move · new turn next")
	_open_our_turn()
	await wait_process_frames(1)
	assert_false(plate.visible, "your turn brings the verbs back")
	assert_true(chrome.get_node("%CombatVerbs").visible)


func test_the_chin_input_is_locked_through_the_enemy_round() -> void:
	Table.set_started()
	Table.awaiting_dm = false
	Table.connected = true
	_crypt_with_vessk()
	_open_their_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var input: LineEdit = chrome.get_node("%InputBox")
	assert_false(input.editable)
	assert_eq(input.placeholder_text, "Wait for your turn…")
	input.text_submitted.emit("I spit at it")
	assert_true(Net.outbound.is_empty(), "nothing typed goes out on their turn")
	_open_our_turn()
	await wait_process_frames(1)
	assert_true(input.editable, "open again on your turn")
	Table.connected = false


func test_the_target_plate_names_the_creature_and_prints_the_wires_armour() -> void:
	Table.set_started()
	_crypt_with_vessk({"fighter": 17, "skeleton": 12})
	_open_our_turn()
	Table.combat_beat["view"]["armour"] = {"fighter": 17, "skeleton": 12}
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var world: Node = chrome.get_node("%WorldView/SubViewport/World")
	var plate: Control = chrome.get_node("%TargetPlate")
	world.target_hovered.emit("skeleton", Vector2(900, 400))
	await wait_process_frames(1)
	assert_true(plate.visible)
	assert_eq((plate.get_node("Column/Row/Name") as Label).text, "Vessk")
	assert_eq((plate.get_node("Column/Row/Ac") as Label).text, "AC 12",
		"the fight's armour, not the scene's 14")
	var fill: ColorRect = plate.get_node("Column/HpBack/HpFill")
	assert_eq(fill.color, Palette.THEIRS, "colour is allegiance")
	assert_almost_eq(fill.anchor_right, 9.0 / 13.0, 0.01, "length is hit points")
	world.target_hovered.emit("", Vector2.ZERO)
	assert_false(plate.visible)


func test_the_target_plate_leaves_when_the_turn_passes() -> void:
	Table.set_started()
	_crypt_with_vessk()
	_open_our_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var plate: Control = chrome.get_node("%TargetPlate")
	plate.show_for("skeleton", Vector2(900, 400))
	assert_true(plate.visible)
	_open_their_turn()
	assert_false(plate.visible, "nothing to aim on their turn")


func test_hovering_a_target_reports_it_once_and_sends_nothing() -> void:
	Table.set_started()
	_crypt_with_vessk()
	_open_our_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var world: Node = chrome.get_node("%WorldView/SubViewport/World")
	var seen: Array = []
	world.target_hovered.connect(func(id: String, _at: Vector2) -> void: seen.append(id))
	world._report_target({"kind": "attack", "target_id": "skeleton", "square": Vector2i(3, 2)})
	world._report_target({"kind": "attack", "target_id": "skeleton", "square": Vector2i(3, 2)})
	world._report_target({"kind": "move", "square": Vector2i(3, 3)})
	assert_eq(seen, ["skeleton", ""], "once on, once off")
	assert_true(Net.outbound.is_empty(), "a hover is not a swing")


# ---- chr.12: the Shield prompt as the filigree reaction panel (artboard 8)

func _panel_script() -> GDScript:
	return load("res://chrome/reaction_panel.gd")


func test_the_cap_drains_over_the_offers_timeout() -> void:
	assert_eq(_panel_script().cap_left(1000, 1000, 8000), 1.0)
	assert_almost_eq(_panel_script().cap_left(5000, 1000, 8000), 0.5, 0.001)
	assert_eq(_panel_script().cap_left(10000, 1000, 8000), 0.0, "never below empty")


func test_esc_lets_it_go_and_r_casts() -> void:
	_crypt_with_vessk()
	_open_their_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var panel: Control = chrome.get_node("%ReactionPanel")
	Table._show_reaction(_shield_prompt("first"), 8000)
	var esc := InputEventKey.new()
	esc.keycode = KEY_ESCAPE
	esc.pressed = true
	panel._unhandled_key_input(esc)
	assert_eq(Net.outbound.back(), {"type": "react", "actorId": "fighter", "promptId": "first", "take": false})
	Table._show_reaction(_shield_prompt("offer"), 8000)
	var r := InputEventKey.new()
	r.keycode = KEY_R
	r.pressed = true
	panel._unhandled_key_input(r)
	assert_eq(Net.outbound.back(), {"type": "react", "actorId": "fighter", "promptId": "offer", "take": true})


func test_a_timed_out_offer_closes_the_panel_without_an_answer() -> void:
	_crypt_with_vessk()
	_open_their_turn()
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var panel: Control = chrome.get_node("%ReactionPanel")
	Table._show_reaction(_shield_prompt("offer"), 100)
	assert_true(panel.visible)
	await wait_seconds(0.3)
	assert_false(panel.visible, "the server declined on its clock; the panel goes with it")
	assert_true(Net.outbound.is_empty(), "a timeout sends nothing: the server already declined")


func test_an_unknown_spell_reads_plainly() -> void:
	assert_eq(_panel_script().offer_of({"spell": "HELLISH_REBUKE"})["verb"], "CAST HELLISH REBUKE")


func _shield_prompt(id: String) -> Dictionary:
	return {"type": "reactionPrompt", "promptId": id, "reactorId": "fighter",
		"attackerId": "skeleton", "spell": "SHIELD", "timeoutMs": 8000,
		"attack": {"request": {"dice": "1d20", "modifier": 5, "advantage": "NORMAL",
			"purpose": "ATTACK", "actorId": "skeleton", "targetId": "fighter",
			"dc": 17, "skill": null}, "faces": [13], "total": 18, "outcome": "HIT"}}


func test_shield_animates_one_die_and_only_the_final_miss_reaches_the_table() -> void:
	_crypt_with_vessk()
	_open_their_turn()
	var chrome := _veil_chrome()
	var panel: Control = chrome.get_node("%ReactionPanel")
	watch_signals(Table)
	var offer := _shield_prompt("block")
	Net.dispatch(offer)
	await wait_process_frames(3)
	assert_false(panel.visible, "the offer cannot give away the die in flight")
	assert_signal_not_emitted(Table, "strike")
	await wait_seconds(Tumble.reveal_at(1) / 1000.0 + 0.2)
	assert_true(panel.visible)
	assert_true(Table.transcript.is_empty())
	Table.answer_reaction(true)
	var miss: Dictionary = offer.attack.duplicate(true)
	miss.outcome = "MISS"
	miss.request.dc = 22
	Net.dispatch({"type": "reactionResult", "promptId": "old", "result": offer.attack})
	Net.dispatch({"type": "reactionResult", "promptId": "block", "result": miss})
	await wait_process_frames(3)
	assert_signal_emit_count(Table, "roll_thrown", 1)
	assert_signal_emit_count(Table, "strike", 1)
	assert_false(get_signal_parameters(Table, "strike")[2])
	assert_eq(Table.transcript.back().result, miss)
	assert_eq(Table.rolls, [miss])


func test_an_old_timer_cannot_close_another_offer_for_the_same_attack_total() -> void:
	Table._show_reaction(_shield_prompt("old"), 80)
	Table._show_reaction(_shield_prompt("new"), 2000)
	await wait_seconds(0.2)
	assert_eq(Table.reaction.get("promptId"), "new")
	Table.answer_reaction(false)


func test_simultaneous_saves_share_one_throw_and_reveal_each_verdict() -> void:
	_crypt_with_vessk()
	_open_our_turn()
	var chrome := _veil_chrome()
	var overlay: Control = chrome.get_node("%CheckOverlay")
	var first := _skill_check()
	first.request.merge({"purpose": "SAVE", "skill": null, "ability": "DEX"}, true)
	var second := first.duplicate(true)
	second.request.actorId = "skeleton"
	second.request.advantage = "ADVANTAGE"
	second.merge({"faces": [9, 3], "total": 14, "outcome": "FAILURE"}, true)
	watch_signals(Table)
	Net.dispatch({"type": "saveGroup", "results": [first, second]})
	await wait_process_frames(4)
	assert_true(overlay.visible)
	assert_eq(Table.active_roll.group, [first, second])
	var names := overlay.get_node("Panel/Col/Savers")
	assert_true(names.is_visible_in_tree())
	assert_eq(names.get_child(1).text, "Vessk")
	assert_false(overlay.get_node("Panel/Col/Terms").visible)
	assert_true(Table.transcript.is_empty())
	await wait_seconds(Tumble.reveal_at(2) / 1000.0 + 0.2)
	assert_signal_emit_count(Table, "roll_thrown", 1)
	assert_eq(Table.rolls.size(), 2)
	assert_eq(Table.transcript.size(), 2)
	var row := overlay.get_node("Panel/Col/Terms")
	assert_true(row.is_visible_in_tree())
	assert_eq(row.get_child_count(), 2)
	assert_eq(row.get_child(0).get_node("Verdict").text, Tumble.caption(first).outcome)
	assert_eq(row.get_child(1).get_node("Verdict").text, Tumble.caption(second).outcome)
	# A later individual save uses the ordinary single-die panel again.
	Table.add_roll(first)
	await wait_seconds(Tumble.IMPACT_BEAT_MS / 1000.0 + 0.1)
	assert_true(overlay.visible)
	assert_false(names.visible)
	assert_true(overlay.get_node("Panel/Col/Roller").visible)
	await wait_seconds(Tumble.reveal_at(1) / 1000.0 + 0.2)
	assert_eq(Table.transcript.size(), 3)
	assert_true(overlay.get_node("Panel/Col/Outcome").is_visible_in_tree())


func test_combat_fits_the_server_choices_between_the_plate_and_lower_panels() -> void:
	Table.started = true
	var scene := SceneFixtures.scene(CRYPT)
	var chrome := load("res://chrome/chrome.tscn").instantiate() as CanvasLayer
	add_child_autofree(chrome)
	await wait_process_frames(4)
	var world := chrome.get_node("%WorldView/SubViewport/World") as World
	var rig := world.rig
	assert_eq(rig.usable_rect.size, chrome.get_node("%WorldView").size)
	scene.mode = "COMBAT"
	scene.combat = _combat_view()
	scene.combat.legalMoves = [{"x": 0, "y": 11}, {"x": 11, "y": 0}]
	Table.set_scene(scene)
	await wait_process_frames(4)
	rig._process(2.0)
	assert_gt(rig.usable_rect.position.y, 0.0)
	assert_lt(rig.usable_rect.end.y, chrome.get_node("%Chin").global_position.y)
	for cell in scene.combat.legalMoves:
		var tile := world.grid_to_world("crypt", cell.x, cell.y)
		var at := rig.unproject_position(tile)
		assert_true(rig.usable_rect.has_point(at), str(at))
		assert_eq(world.pick_at(at).square, Vector2i(cell.x, cell.y))


func test_camera_gestures_cancel_on_exit_and_respect_the_journal_prompt_and_text() -> void:
	Table.started = true
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var view: SubViewportContainer = chrome.get_node("%WorldView")
	var rig: CameraRig = view.get_node("SubViewport/World/Camera3D")
	var wheel := InputEventMouseButton.new()
	wheel.pressed = true
	wheel.button_index = MOUSE_BUTTON_WHEEL_UP
	wheel.position = view.size / 2
	view.gui_input.emit(wheel)
	assert_gt(rig._wanted_zoom, 1.25)
	var drag := InputEventMouseButton.new()
	drag.pressed = true
	drag.button_index = MOUSE_BUTTON_RIGHT
	drag.position = wheel.position
	var motion := InputEventMouseMotion.new()
	motion.relative = Vector2(80, 5)
	motion.position = wheel.position + motion.relative
	motion.button_mask = MOUSE_BUTTON_MASK_RIGHT
	view.gui_input.emit(drag)
	view.gui_input.emit(motion)
	var turned := rig._angles
	assert_lt(turned.x, PI / 4)
	var click := InputEventMouseButton.new()
	click.button_index = MOUSE_BUTTON_LEFT
	click.pressed = true
	click.position = wheel.position + Vector2(170, 0)
	view.gui_input.emit(click)
	view.mouse_exited.emit()
	view.gui_input.emit(motion)
	assert_eq(rig._angles, turned)
	for panel in [chrome.get_node("%JournalPanel"), chrome.get_node("%ReactionPanel")]:
		view.gui_input.emit(drag)
		panel.show()
		view.gui_input.emit(wheel)
		view.gui_input.emit(motion)
		panel.hide()
		view.gui_input.emit(motion)
		assert_eq(rig._angles, turned)
		assert_almost_eq(rig._wanted_zoom, 1.25 * 1.085, 0.0001)
	chrome.get_node("%InputBox").grab_focus()
	var e := InputEventKey.new()
	e.keycode = KEY_E
	e.pressed = true
	chrome._unhandled_input(e)
	assert_eq(rig.corner, 0)
	assert_true(Net.outbound.is_empty())


func test_still_pointer_reprojects_when_the_camera_turns_and_clears_on_exit() -> void:
	Table.started = true
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var view: SubViewportContainer = chrome.get_node("%WorldView")
	var world: World = view.get_node("SubViewport/World")
	var hover: MeshInstance3D = world.get_node("Overlay/Hover")
	var motion := InputEventMouseMotion.new()
	motion.position = world.rig.unproject_position(world.grid_to_world("crypt", 4, 2))
	view.gui_input.emit(motion)
	assert_true(hover.visible)
	var before := hover.position
	world.rig.rotate_by(1)
	world.rig._process(1.0)
	assert_true(hover.visible)
	assert_ne(hover.position, before)
	assert_eq(world.world_to_grid(hover.position), world.pick_at(motion.position).square)
	view.mouse_exited.emit()
	assert_false(hover.visible)
	assert_true(Net.outbound.is_empty())


func test_area_aims_use_the_floor_behind_the_golem_through_the_live_hud() -> void:
	# Seed 158 hoard. The centres of (6,4) and (6,2) can hit the golem at
	# (7,3). All three cones contain six squares, so compare the actual tiles.
	var room := CRYPT.duplicate(true)
	room.merge({"roomId": "hoard", "width": 15, "height": 13, "mode": "COMBAT"}, true)
	room.entities = [
		{"id": "wizard", "kind": "wizard", "name": "Corwin", "x": 6, "y": 3,
			"hp": 20, "maxHp": 20, "isPlayerControlled": true},
		{"id": "brute", "kind": "brute", "name": "Brakk", "x": 7, "y": 3,
			"hp": 16, "maxHp": 16, "isPlayerControlled": false}]
	room.combat = _combat_view()
	room.combat.order[0].entityId = "wizard"
	room.combat.order[1].entityId = "brute"
	room.combat.activeId = "wizard"
	room.combat.legalTargets = ["brute"]
	var cones := [
		{"aim": {"x": 6, "y": 4}, "squares": [{"x": 6, "y": 4}, {"x": 5, "y": 5},
			{"x": 6, "y": 5}, {"x": 7, "y": 5}, {"x": 5, "y": 6}, {"x": 6, "y": 6}]},
		{"aim": {"x": 6, "y": 2}, "squares": [{"x": 6, "y": 2}, {"x": 6, "y": 1},
			{"x": 7, "y": 1}, {"x": 5, "y": 0}, {"x": 6, "y": 0}, {"x": 7, "y": 0}]},
		{"aim": {"x": 7, "y": 3}, "squares": [{"x": 7, "y": 3}, {"x": 8, "y": 2},
			{"x": 8, "y": 3}, {"x": 8, "y": 4}, {"x": 9, "y": 3}, {"x": 9, "y": 4}]}]
	Table.started = true
	Table.set_scene(SceneFixtures.scene(room))
	var chrome := _veil_chrome()
	await wait_process_frames(4)
	var view: Control = chrome.get_node("%WorldView")
	var world: World = view.get_node("SubViewport/World")
	var footprint := world.get_node("Overlay/Footprint")
	var brute := world.get_node("Tokens/brute") as Token
	for corner in 4:
		world.rig.rotate_by(1)
		for cone in cones:
			Table.arm_shove("AREA:BURNING_HANDS")
			Net.dispatch({"type": "footprints", "spell": "BURNING_HANDS", "footprints": cones})
			world.rig._process(1.0)
			var motion := InputEventMouseMotion.new()
			var cell: Dictionary = cone.aim
			motion.position = world.rig.unproject_position(world.grid_to_world("hoard", cell.x, cell.y))
			view.gui_input.emit(motion)
			assert_eq(footprint.get_child_count(), cone.squares.size())
			for i in footprint.get_child_count():
				var s: Dictionary = cone.squares[i]
				assert_eq(world.world_to_grid(footprint.get_child(i).position), Vector2i(s.x, s.y))
			var click := InputEventMouseButton.new()
			click.position = motion.position
			click.pressed = true
			click.button_index = MOUSE_BUTTON_LEFT
			Net.outbound.clear()
			view.gui_input.emit(click)
			assert_eq(Net.outbound.size(), 1)
			if not Net.outbound.is_empty():
				assert_eq(Net.outbound[0], {"type": "castArea", "actorId": "wizard",
					"spell": "BURNING_HANDS", "x": cell.x, "y": cell.y})
			var body := world.rig.unproject_position(brute.body_point())
			assert_eq(world.pick_at(body).entity_id, "brute")
