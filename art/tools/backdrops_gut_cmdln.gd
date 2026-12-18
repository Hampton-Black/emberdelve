# Standalone surroundings comparison. Launch with preview_backdrops.py.
extends SceneTree
const LOOKS = {"ABYSS": 1, "BURIED_CRYPT": 2, "SUNKEN_VAULT": 3}
var table
var world
var rig
var selected = 1
var controls
var buttons = []
var wide
var new_site
var first = true
const NAMES = ["Void", "Abyss", "Buried Crypt", "Sunken Vault"]


class Switches:
	extends CanvasLayer
	var on_key: Callable

	func _input(ev):
		if not ev is InputEventKey or not ev.pressed or ev.echo:
			return
		if ev.ctrl_pressed or ev.meta_pressed or ev.alt_pressed:
			return
		if ev.keycode in [KEY_BRACKETLEFT, KEY_BRACKETRIGHT]:
			if get_viewport().gui_get_focus_owner() is LineEdit:
				return
			get_viewport().set_input_as_handled()
			on_key.call(1 if ev.keycode == KEY_BRACKETRIGHT else -1)


func _initialize():
	start.call_deferred()


func start():
	table = root.get_node("Table")
	var clock = root.get_node("Clock")
	clock.set_enabled(false)
	var net = root.get_node("Net")
	net.hello.connect(
		func(_demo, voice, dm):
			print("Server dm=", dm, " voice=", voice, " speech=", clock.is_enabled())
	)
	change_scene_to_file("res://chrome/chrome.tscn")
	await scene_changed
	world = current_scene.get_node("%WorldView/SubViewport/World")
	rig = world.rig
	make_bar()
	table.site_reset.connect(reset_art)
	table.scene_changed.connect(refresh)
	root.title = "Emberdelve   ·   Surroundings preview"
	net.open()
	if "verify" in OS.get_cmdline_user_args():
		await verify(net)


func reset_art():
	first = true
	world.backdrop.show()


func refresh():
	if table.scene.is_empty():
		return
	if first:
		first = false
		var theme = table.scene.get("backdrop", "ABYSS")
		selected = LOOKS.get(theme, 1)
		print("Site backdrop ", theme, "  selected ", NAMES[selected])
		rig._wanted_zoom = .70
		rig._zoom = .70
	choose_art(selected)


func choose_art(id):
	selected = posmod(id, 4)
	var ring = world.backdrop
	ring.visible = selected != 0
	if ring.visible:
		var choice = LOOKS.find_key(selected)
		if choice != ring.look:
			ring.sync(table.scene.rooms, choice)
			ring.set_lighting(table.room())
			world._update_wall_view(true)
	for k in buttons.size():
		buttons[k].set_pressed_no_signal(k == selected)
	root.title = "Emberdelve   ·   " + NAMES[selected] + "   ·   [  ]  Change backdrop"


func make_button(row, title):
	var b = Button.new()
	b.text = title
	b.focus_mode = Control.FOCUS_NONE
	b.mouse_default_cursor_shape = Control.CURSOR_POINTING_HAND
	b.add_theme_font_override("font", load("res://chrome/fonts/AlegreyaSans-Medium.ttf"))
	b.add_theme_font_size_override("font_size", 17)
	b.add_theme_color_override("font_color", Color("e0d6c8"))
	b.add_theme_color_override("font_pressed_color", Color("201309"))
	b.add_theme_color_override("font_hover_pressed_color", Color("201309"))
	for state in ["normal", "hover", "pressed", "hover_pressed"]:
		var box = StyleBoxFlat.new()
		box.bg_color = (
			Color("e5bc7e")
			if state.contains("pressed")
			else (Color("423326") if state == "hover" else Color("16151aef"))
		)
		box.set_corner_radius_all(4)
		box.content_margin_left = 10
		box.content_margin_right = 10
		box.content_margin_top = 5
		box.content_margin_bottom = 5
		b.add_theme_stylebox_override(state, box)
	row.add_child(b)
	return b


func make_bar():
	controls = Switches.new()
	controls.layer = 60
	controls.on_key = func(step): choose_art(selected + step)
	root.add_child(controls)
	var row = HBoxContainer.new()
	row.add_theme_constant_override("separation", 3)
	controls.add_child(row)
	row.set_anchors_and_offsets_preset(Control.PRESET_TOP_RIGHT)
	row.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	row.offset_right = -34
	row.offset_top = 109
	for i in [1, 2, 3, 0]:
		var b = make_button(row, NAMES[i])
		b.toggle_mode = true
		b.pressed.connect(choose_art.bind(i))
		buttons.append(b)
	buttons.push_front(buttons.pop_back())
	wide = make_button(row, "Wide")
	wide.toggle_mode = true
	wide.pressed.connect(func(): rig._wanted_zoom = .70 if rig._wanted_zoom >= 1. else 1.25)
	new_site = make_button(row, "New delve")
	var dialog = ConfirmationDialog.new()
	dialog.title = "Explore a new delve"
	dialog.dialog_text = "End this run and generate five new rooms?"
	dialog.ok_button_text = "New delve"
	controls.add_child(dialog)
	new_site.pressed.connect(func(): dialog.popup_centered())
	dialog.confirmed.connect(
		func():
			if not table.started or table.awaiting_dm:
				return
			table.expect_restart()
			root.get_node("Net").restart()
	)
	process_frame.connect(
		func():
			if not is_instance_valid(rig):
				return
			wide.set_pressed_no_signal(rig._wanted_zoom < 1.)
			wide.disabled = table.mode == "COMBAT"
			new_site.disabled = table.awaiting_dm or table.mode == "COMBAT"
			controls.visible = table.started and not table.scene.get("ending") is Dictionary
			row.offset_top = 110 if table.mode != "COMBAT" else 96
	)


func verify(net):
	for stop in 4:
		await net.scene
		for frame in 6:
			await RenderingServer.frame_post_draw
		if (
			not LOOKS.has(table.scene.get("backdrop", ""))
			or selected != LOOKS[table.scene.backdrop]
			or not world.backdrop.visible
			or world.backdrop.look != table.scene.backdrop
		):
			quit(2)
			return
		if stop == 3:
			break
		for option in [2, 3, 1, 0]:
			choose_art(option)
			await RenderingServer.frame_post_draw
			if (
				world.backdrop.visible != (option != 0)
				or (option != 0 and LOOKS[world.backdrop.look] != option)
			):
				quit(3)
				return
		table.expect_restart()
		net.restart()
	print("PASS site choice")
	quit()
