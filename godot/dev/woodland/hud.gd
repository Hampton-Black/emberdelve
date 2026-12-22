extends CanvasLayer

signal rebuild(seed_value: int, size: int)
signal stop
signal overview
signal inspect(place: String)
signal point_at(place: String)

const GOLD := Color("efc589")
const INK := Color("152225f5")
var seed_input := LineEdit.new()
var sizes := OptionButton.new()
var watch := Label.new()
var title := Label.new()
var text := Label.new()
var cue := Label.new()
var hint := Label.new()
var message := PanelContainer.new()
var party_pin := Label.new()
var overview_button := Button.new()
var compass := preload("res://dev/woodland/compass.gd").new()
var waypoint := preload("res://dev/woodland/waypoint.gd").new()
var compass_button := Button.new()
var controls := HBoxContainer.new()
var help := Label.new()
var pins := {}
var _expiry := 0
var _random := RandomNumberGenerator.new()


func _style(colour: Color, edge := Color("886d4b")) -> StyleBoxFlat:
	var box := StyleBoxFlat.new()
	box.bg_color = colour
	box.border_color = edge
	box.set_border_width_all(1)
	box.set_corner_radius_all(7)
	box.content_margin_left = 15
	box.content_margin_right = 15
	box.content_margin_top = 8
	box.content_margin_bottom = 8
	return box


func _label(label: Label, size: int, font: Font, colour: Color) -> Label:
	label.add_theme_font_override("font",font)
	label.add_theme_font_size_override("font_size",size)
	label.add_theme_color_override("font_color",colour)
	label.add_theme_color_override("font_shadow_color",Color("111813ae"))
	label.add_theme_constant_override("shadow_offset_y",2)
	return label


func _button(b: Button, caption: String, action: Callable) -> Button:
	if not caption.is_empty():
		b.text = caption
	b.add_theme_font_override("font",ChromeFonts.ui(700))
	b.add_theme_font_size_override("font_size",22)
	b.add_theme_color_override("font_color",Color("f7ebd1"))
	b.add_theme_stylebox_override("normal",_style(Color("283939"),Color("526058")))
	b.add_theme_stylebox_override("hover",_style(Color("435656"),GOLD))
	b.focus_mode = Control.FOCUS_NONE
	b.pressed.connect(action)
	return b


func _ready() -> void:
	add_child(waypoint)
	waypoint.hide()
	add_child(_label(party_pin,36,ChromeFonts.ui(700),GOLD))
	party_pin.text = "▼"
	party_pin.mouse_filter = Control.MOUSE_FILTER_IGNORE
	party_pin.add_theme_constant_override("outline_size",6)
	party_pin.add_theme_color_override("font_outline_color",INK)
	party_pin.hide()
	var top := PanelContainer.new()
	add_child(top)
	top.add_theme_stylebox_override("panel",_style(INK))
	top.position = Vector2(25,24)
	var chapter := VBoxContainer.new()
	top.add_child(chapter)
	var head := _label(Label.new(),26,ChromeFonts.label(26,0.05),GOLD)
	head.text = "THE BORROWED LIGHT"
	chapter.add_child(head)
	chapter.add_child(_label(watch,21,ChromeFonts.ui(500),Color.WHITE))
	watch.text = "Opening the woodland…"
	add_child(controls)
	controls.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	controls.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	controls.offset_left = -24
	controls.offset_right = -24
	controls.offset_top = 24
	controls.add_theme_constant_override("separation",8)
	seed_input.custom_minimum_size = Vector2(155,48)
	seed_input.placeholder_text = "Seed"
	seed_input.max_length = 11
	seed_input.add_theme_font_override("font",ChromeFonts.ui(700))
	seed_input.add_theme_font_size_override("font_size",23)
	seed_input.add_theme_stylebox_override("normal",_style(INK))
	seed_input.tooltip_text = "Enter a seed to replay a layout"
	controls.add_child(seed_input)
	seed_input.text_submitted.connect(func(_s): _generate(false))
	for n in [64,96,128]:
		sizes.add_item("%d sq" % n,n)
	sizes.selected = 1
	controls.add_child(_button(sizes,"",func(): pass))
	controls.add_child(_button(Button.new(),"Rebuild",_generate.bind(false)))
	controls.add_child(_button(Button.new(),"New seed",_generate.bind(true)))
	controls.add_child(_button(compass_button,"",toggle_compass))
	controls.add_child(_button(overview_button,"Overview",overview.emit))
	controls.add_child(_button(Button.new(),"Stop",stop.emit))
	add_child(message)
	message.add_theme_stylebox_override("panel",_style(INK))
	message.position = Vector2(25,139)
	message.custom_minimum_size.x = 460
	message.mouse_filter = Control.MOUSE_FILTER_IGNORE
	var box := VBoxContainer.new()
	message.add_child(box)
	box.mouse_filter = Control.MOUSE_FILTER_IGNORE
	box.add_child(_label(title,23,ChromeFonts.ui(700),GOLD))
	box.add_child(_label(text,24,ChromeFonts.voice(),Color("f9edda")))
	text.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	text.custom_minimum_size.x = 430
	message.hide()
	add_child(_label(cue,29,ChromeFonts.narration(),Color.WHITE))
	cue.set_anchors_and_offsets_preset(Control.PRESET_TOP_WIDE)
	cue.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	cue.offset_top = 160
	var base := PanelContainer.new()
	add_child(base)
	base.add_theme_stylebox_override("panel",_style(INK))
	base.set_anchors_and_offsets_preset(Control.PRESET_CENTER_BOTTOM)
	base.grow_horizontal = Control.GROW_DIRECTION_BOTH
	base.grow_vertical = Control.GROW_DIRECTION_BEGIN
	base.offset_bottom = -24
	base.offset_top = -24
	var bottom := VBoxContainer.new()
	base.add_child(bottom)
	bottom.add_child(_label(hint,23,ChromeFonts.ui(700),GOLD))
	hint.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	bottom.add_child(_label(help,20,ChromeFonts.ui(500),Color("e2decb")))
	add_child(compass)
	set_overview(false)


func toggle_compass() -> void:
	compass.always = not compass.always
	_layout_compass()
	compass.reveal()


func _layout_compass() -> void:
	compass_button.text = "Compass · Always" if compass.always else "Compass · On cue"
	if not compass_button.visible:
		var compass_hint := "C for compass mode" if compass.always else "Alt for compass"
		help.text = "Click to walk or inspect ◆   ·   Space to stop   ·   Right drag to orbit   ·   Wheel to zoom   ·   Q / E to turn   ·   %s   ·   M for overview" % compass_hint
	var right := -160 if compass.always and not compass_button.visible else -24
	controls.offset_left = right - controls.get_combined_minimum_size().x
	controls.offset_right = right


func set_overview(on_map: bool) -> void:
	overview_button.text = "Follow" if on_map else "Overview"
	compass_button.visible = on_map
	_layout_compass()
	hint.text = ""
	if on_map:
		help.text = "Click to mark   ·   Right click to clear   ·   C to switch compass   ·   M to return"
	else:
		compass.reveal()


func _generate(fresh: bool) -> void:
	seed_input.release_focus()
	var value := seed_input.text
	if fresh:
		value = str(_random.randi_range(1,9999999))
	if not value.is_valid_int() or int(value) < -2147483648 or int(value) > 2147483647:
		show_note("Invalid seed","Use a whole number between −2147483648 and 2147483647.")
		return
	rebuild.emit(int(value),sizes.get_selected_id())


func show_note(heading: String, body: String) -> void:
	title.text = heading
	text.text = body
	message.reset_size()
	message.show()


func update_view(rebuilt: bool) -> void:
	var data: Dictionary = Table.woodland
	var view: Dictionary = data.view
	if rebuilt:
		seed_input.text = str(int(data.land.seed))
		sizes.selected = sizes.get_item_index(int(data.land.width))
		for b in pins.values():
			b.queue_free()
		pins.clear()
		cue.text = ""
	watch.text = "Seed %d    /    %d squares    ·    %.2f watches" % [
		data.land.seed,data.land.width,view.spent/(2.0*data.land.width)]
	if not view.note.is_empty():
		cue.text = ""
		show_note(view.cue,view.note)
	elif not view.cue.is_empty():
		cue.text = view.cue
		_expiry = Time.get_ticks_msec()+3500
	for p in view.markers:
		if not pins.has(p):
			var pin := Button.new()
			add_child(pin)
			move_child(pin,0)
			pin.focus_mode = Control.FOCUS_NONE
			pin.custom_minimum_size = Vector2(38,38)
			pin.add_theme_stylebox_override("normal",_style(INK))
			pin.add_theme_stylebox_override("hover",_style(Color("554934"),GOLD))
			pin.add_theme_color_override("font_color",GOLD)
			pin.pressed.connect(inspect.emit.bind(p))
			pin.mouse_entered.connect(point_at.emit.bind(p))
			pin.mouse_exited.connect(point_at.emit.bind(""))
			pins[p] = pin
		pins[p].text = "◇" if p in view.read else "◆"


func position_pins(camera: Camera3D, markers: Dictionary, party: Vector3, on_map: bool) -> void:
	if Time.get_ticks_msec()>_expiry:
		cue.text = ""
	party_pin.visible = on_map
	if on_map:
		party_pin.position = camera.unproject_position(party) - party_pin.size*Vector2(0.5,0.88)
	for p in pins:
		var pos: Vector3 = markers[p].global_position
		var high: bool = p=="TOWER" and party.distance_to(pos)>5.0
		pos.y += 6.8 if high else 2.9 if p=="CAVE" else 2.45 if p in ["POST","LAMP","TOWER"] else 1.75
		var b: Button = pins[p]
		b.visible = not camera.is_position_behind(pos)
		if b.visible:
			b.position = camera.unproject_position(pos) - b.size*0.5
