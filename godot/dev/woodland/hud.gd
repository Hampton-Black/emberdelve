extends CanvasLayer

signal rebuild(seed_value: int, size: int)
signal switch_walk
signal take_view
signal stop
signal overview
signal inspect(place: String)
signal take_bundle
signal enter_site
signal camp
signal point_at(place: String)

const GOLD := Color("efc589")
const INK := Color("152225f5")
var seed_input := LineEdit.new()
var sizes := OptionButton.new()
var watch := Label.new()
var stock := Label.new()
var take_button := Button.new()
var enter_button: Button
var camp_button: Button
var warning: Label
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
var allow_rebuild := true
var help := Label.new()
var pins := {}
var head := Label.new()
var switch_button := Button.new()
var vista_button := Button.new()
var _vale := false
var _regional := false
var _panorama := false
var _on_map := false
var _captions := {}
var _noticed := {}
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
	_label(head,26,ChromeFonts.label(26,0.05),GOLD)
	head.text = "THE BORROWED LIGHT"
	chapter.add_child(head)
	chapter.add_child(_label(watch,21,ChromeFonts.ui(500),Color.WHITE))
	chapter.add_child(_label(stock,19,ChromeFonts.ui(500),GOLD))
	stock.hide()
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
	if not allow_rebuild:
		for control in controls.get_children():
			control.hide()
	controls.add_child(_button(compass_button,"",toggle_compass))
	controls.add_child(_button(overview_button,"Overview",overview.emit))
	controls.add_child(_button(Button.new(),"Stop",stop.emit))
	if not allow_rebuild:
		enter_button = Button.new()
		camp_button = Button.new()
		warning = Label.new()
		controls.add_child(_button(camp_button, "Camp  ·  2 watches", camp.emit))
		camp_button.tooltip_text = "Rest for the night. An attack can interrupt your rest."
		camp_button.hide()
		chapter.add_child(_label(warning, 19, ChromeFonts.ui(700), Color("ffba8c")))
		warning.hide()
		chapter.add_child(_button(enter_button, "Enter", enter_site.emit))
		enter_button.hide()
		var subtitles := preload("res://chrome/subtitles.gd").new()
		add_child(subtitles)
		subtitles.set_anchors_and_offsets_preset(Control.PRESET_CENTER_BOTTOM)
		subtitles.grow_vertical = Control.GROW_DIRECTION_BEGIN
		subtitles.offset_left = -470
		subtitles.offset_right = 470
		subtitles.offset_top = -126
		subtitles.offset_bottom = -126
	add_child(_button(switch_button,"",switch_walk.emit))
	switch_button.hide()
	switch_button.position = Vector2(25,114)
	switch_button.tooltip_text = "Start the other walk with the same seed. This resets the current walk."
	add_child(_button(vista_button,"Take in the view   ·   F",take_view.emit))
	vista_button.set_anchors_and_offsets_preset(Control.PRESET_CENTER_TOP)
	vista_button.grow_horizontal = Control.GROW_DIRECTION_BOTH
	vista_button.offset_top = 96
	vista_button.hide()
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
	box.add_child(_button(take_button,"Take torch and potion",take_bundle.emit))
	take_button.hide()
	message.hide()
	add_child(_label(cue,29,ChromeFonts.narration(),Color.WHITE))
	cue.mouse_filter = Control.MOUSE_FILTER_IGNORE
	cue.set_anchors_and_offsets_preset(Control.PRESET_TOP_WIDE)
	cue.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	cue.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	cue.offset_left = 310
	cue.offset_right = -310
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
		if _vale:
			help.text = "Click to walk or inspect   ·   Shift-click to follow road   ·   Space to stop   ·   Alt for labels   ·   Right drag or Q / E to turn   ·   M for overview"
			if _panorama:
				help.text = "Click to mark   ·   Right drag to orbit   ·   Wheel to zoom   ·   M for overview   ·   F to return"
		if not allow_rebuild and not _panorama:
			help.text = "Click to walk or inspect   ·   Shift-click to follow   ·   Space to stop   ·   Alt for labels   ·   Q / E to turn   ·   M for overview   ·   L for journal"
	var right := -160 if compass.always and not compass_button.visible else -24
	controls.offset_left = right - controls.get_combined_minimum_size().x
	controls.offset_right = right


func set_overview(on_map: bool) -> void:
	_on_map = on_map
	if Table.woodland.has("members"):
		_show_expedition(Table.woodland)
	overview_button.text = "Follow" if on_map else "Overview"
	compass_button.visible = on_map
	_layout_compass()
	hint.text = ""
	if on_map:
		help.text = "Click to mark   ·   Right click to clear   ·   C to switch compass   ·   M to return"
		if _regional:
			help.text = "Click to mark   ·   Right click to clear   ·   Wheel to zoom   ·   Drag to pan   ·   M to return"
	else:
		compass.reveal()


func set_panorama(active: bool) -> void:
	_panorama = active
	cue.visible = not active and not _on_map
	vista_button.text = "Return to the road   ·   F" if active else "Take in the view   ·   F"
	hint.text = ""
	_layout_compass()


func _generate(fresh: bool) -> void:
	seed_input.release_focus()
	var value := seed_input.text
	if fresh:
		value = str(_random.randi_range(1,9999999))
	if not value.is_valid_int() or int(value) < -2147483648 or int(value) > 2147483647:
		show_note("Invalid seed","Use a whole number between −2147483648 and 2147483647.")
		return
	rebuild.emit(int(value),sizes.get_selected_id())


func show_note(heading: String, body: String,offer := false) -> void:
	take_button.visible = offer
	title.text = heading
	text.text = body
	message.reset_size()
	message.show()


func _show_expedition(data: Dictionary) -> void:
	var adventurer: Dictionary = data.members[0]
	watch.text = "WATCH  %.2f / %d" % [data.watches + data.fraction, data.deadline]
	watch.text += "    ·    Bell sounded" if data.watches >= data.deadline else "    ·    Before the bell"
	stock.show()
	stock.text = "%s    %d/%d HP    ·    %d potions    ·    %d torches" % [
		adventurer.name, adventurer.hp, adventurer.maxHp, data.potions, data.torches]
	warning.visible = not _on_map and not data.warning.is_empty()
	warning.text = data.warning + "\nTurn back to avoid the meeting."
	camp_button.visible = not _on_map
	camp_button.disabled = not data.canCamp
	enter_button.visible = not _on_map and not data.entrance.is_empty()
	if enter_button.visible:
		enter_button.text = ("Revisit " if data.entrance.completed else "Enter ") + data.entrance.name
	_layout_compass()


func update_view(rebuilt: bool) -> void:
	var data: Dictionary = Table.woodland
	var view: Dictionary = data.view
	var scale_width := int(data.land["size"])
	if rebuilt:
		_vale = data.land.has("stretch")
		_regional = data.land.has("chart")
		switch_button.visible = _vale and not _regional
		if _vale:
			var ridge: bool = data.land.stretch == "RIDGE"
			head.text = "THE DROWNED VALE    /    " + ("RIDGE ROAD" if ridge else "RIVER WALK")
			switch_button.text = "Try river walk" if ridge else "Try ridge road"
			message.position.y = 178
			if _regional:
				head.text = "THE DROWNED VALE"
				message.position.y = 128
			set_overview(_on_map)
		seed_input.text = str(int(data.land.seed))
		sizes.selected = sizes.get_item_index(scale_width)
		for b in pins.values():
			b.queue_free()
		pins.clear()
		_captions.clear()
		_noticed.clear()
		cue.text = ""
	watch.text = "Seed %d    /    %d squares    ·    %.2f watches" % [
		data.land.seed,scale_width,data.get("stationaryWatches",0) + view.spent/(2.0*scale_width)]
	if _vale:
		watch.text += "    ·    %d steps" % view.steps
	stock.visible = view.get("supplies")!=null
	if stock.visible:
		stock.text = "Packed    ·    %d torch    ·    %d healing potion" % [view.supplies.torches,view.supplies.potions]
	if data.has("members"):
		_show_expedition(data)
		message.position.y = 148 + (55 if warning.visible else 0) + (52 if enter_button.visible else 0)
	elif _regional:
		message.position.y = 148 if stock.visible else 128
	if not view.get("canTake",false):
		take_button.hide()
	if _on_map and _regional:
		message.hide()
	elif not view.note.is_empty():
		cue.text = ""
		show_note(view.cue,view.note,view.canTake and view.cue==view.labels.get("BUNDLE"))
	elif not view.cue.is_empty() and (not _vale or view.cue not in view.labels.values()):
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
			if _vale:
				var caption := _label(Label.new(),22,ChromeFonts.ui(700),GOLD)
				caption.add_theme_stylebox_override("normal",_style(INK))
				caption.mouse_filter = Control.MOUSE_FILTER_IGNORE
				caption.gui_input.connect(_caption_input.bind(p))
				pin.add_child(caption)
				_captions[p] = caption
				_noticed[p] = Time.get_ticks_msec()
		if _vale and _captions[p].text!=view.labels[p]:
			_captions[p].text = view.labels[p]
			_captions[p].reset_size()
		pins[p].text = "◇" if p in view.read else "◆"


func _caption_input(event: InputEvent,place: String) -> void:
	if event is InputEventMouseButton and event.button_index==MOUSE_BUTTON_LEFT and event.pressed:
		inspect.emit(place)


func position_pins(camera: Camera3D, markers: Dictionary, party: Vector3, on_map: bool, hovered: String) -> void:
	if Time.get_ticks_msec()>_expiry:
		cue.text = ""
	party_pin.visible = on_map and not _regional
	var view: Dictionary = Table.woodland.view
	vista_button.visible = not on_map and (_panorama or view.atCrest)
	if on_map:
		party_pin.position = camera.unproject_position(party) - party_pin.size*Vector2(0.5,0.88)
	var occupied: Array[Rect2] = []
	for p in pins:
		if on_map and _regional:
			pins[p].hide()
			continue
		var pos: Vector3 = markers[p].global_position
		var high: bool = p=="TOWER" and party.distance_to(pos)>5.0
		var b: Button = pins[p]
		if _vale:
			var nearby: bool = p in view.nearby
			var caption: Label = _captions[p]
			var age := Time.get_ticks_msec()-int(_noticed[p])
			var labels := not on_map and nearby and Input.is_key_pressed(KEY_ALT)
			caption.mouse_filter = Control.MOUSE_FILTER_STOP if labels else Control.MOUSE_FILTER_IGNORE
			var highlight: bool = b.is_hovered() or labels or (_regional and p==hovered)
			caption.modulate.a = 1.0 if highlight else clampf((2200-age)/600.0,0,1) if nearby and not on_map else 0.0
			caption.visible = caption.modulate.a>0
			caption.position = Vector2((b.size.x-caption.size.x)*0.5,-caption.size.y-6)
			b.self_modulate.a = 1.0 if on_map else 0.0
			b.size = b.get_combined_minimum_size() if on_map else Vector2(54,62)
			if not on_map and not nearby and not _panorama and p not in ["TOWER","SHORE"]:
				b.visible = false
				continue
			pos.y += 0.0 if on_map else 3.6 if high else 4.0 if p=="ABBEY" else 1.9 if p in ["MINE","DAM"] else 0.8
		else:
			pos.y += 6.8 if high else 2.9 if p=="CAVE" else 2.45 if p in ["POST","LAMP","TOWER"] else 1.75
		b.visible = not camera.is_position_behind(pos)
		if b.visible:
			b.position = camera.unproject_position(pos) - b.size*0.5
			if _vale and not on_map:
				var caption: Label = _captions[p]
				var body := camera.unproject_position(party + Vector3.UP*0.9)
				if caption.get_global_rect().grow(40).has_point(body):
					caption.position.y = body.y-b.position.y-caption.size.y-55
				if caption.visible:
					var area := caption.get_global_rect().grow(2)
					for j in occupied.size():
						var collision := false
						for rect in occupied:
							if area.intersects(rect):
								area.position.y = rect.position.y-area.size.y
								collision = true
						if not collision:
							break
					caption.position.y = area.position.y+2-b.position.y
					occupied.append(area)
