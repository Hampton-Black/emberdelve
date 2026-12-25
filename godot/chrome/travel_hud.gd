extends "res://dev/woodland/hud.gd"

## The same party, journal and voice on either side of a door. The walk owns the pins,
## survey and camera. Only the controls around them change for an expedition.

signal enter_site
signal camp

const QuietBar := preload("res://chrome/quiet_bar.gd")
const Subtitles := preload("res://chrome/subtitles.gd")
const HAND := preload("res://chrome/icons/hand.svg")
const ENTER := preload("res://chrome/icons/move-right.svg")

var party := preload("res://chrome/party_badge.gd").new()
var quiet := QuietBar.new()
var subtitles := Subtitles.new()
var warning := Label.new()
var camp_button := Button.new()
var enter_button := Button.new()
var stop_button := Button.new()


func _init() -> void:
	allow_rebuild = false
	compass.corner_only = true


func _ready() -> void:
	super._ready()
	$Scrims/Bottom.offset_top = -348
	# Keep the crest action with the other travel verbs, clear of the sign.
	vista_button.reparent(controls, false)
	vista_button.custom_minimum_size.y = 52
	message.position = Vector2(38, 158)
	var paper := _style(Palette.fade(Palette.LEATHER, 0.94), Palette.DIM_GOLD)
	paper.set_content_margin_all(20)
	message.add_theme_stylebox_override("panel", paper)
	title.add_theme_color_override("font_color", Palette.ACTIVE)
	text.add_theme_color_override("font_color", Palette.LIGHT_INK)
	cue.offset_left = 530
	cue.offset_right = -530
	cue.offset_top = 105
	cue.add_theme_constant_override("shadow_outline_size", 5)


func _build_controls() -> void:
	head.text = "THE DROWNED VALE"
	add_child(_label(head, Palette.px(17), ChromeFonts.label(Palette.px(17), 0.24), Palette.LABEL))
	head.position = Vector2(38, 24)
	party.travelling = true
	add_child(party)
	party.position = Vector2(38, 60)
	quiet.travelling = true
	add_child(quiet)
	quiet.set_anchors_and_offsets_preset(Control.PRESET_TOP_RIGHT)
	quiet.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	quiet.offset_top = 30
	quiet.offset_right = -162
	quiet.offset_left = -162

	add_child(_label(watch, 22, ChromeFonts.ui(700), Palette.LIGHT_INK))
	watch.custom_minimum_size.x = 352
	watch.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	watch.set_anchors_and_offsets_preset(Control.PRESET_CENTER_TOP)
	watch.grow_horizontal = Control.GROW_DIRECTION_BOTH
	watch.offset_top = 30
	watch.draw.connect(_draw_watch)
	add_child(_label(warning, 23, ChromeFonts.ui(700), Palette.ACTIVE))
	warning.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	warning.add_theme_stylebox_override("normal", _style(Palette.fade(Palette.LEATHER, 0.96), Palette.GOLD))
	warning.set_anchors_and_offsets_preset(Control.PRESET_CENTER_TOP)
	warning.grow_horizontal = Control.GROW_DIRECTION_BOTH
	warning.offset_top = 103
	warning.hide()

	add_child(controls)
	controls.mouse_filter = Control.MOUSE_FILTER_IGNORE
	controls.set_anchors_and_offsets_preset(Control.PRESET_BOTTOM_WIDE)
	controls.offset_top = -106
	controls.offset_bottom = -54
	controls.alignment = BoxContainer.ALIGNMENT_CENTER
	controls.add_theme_constant_override("separation", 10)
	_action(overview_button, "Survey", overview.emit, QuietBar.ICONS.Map, "M")
	_action(stop_button, "Stop", stop.emit, HAND, "Space")
	_action(camp_button, "Camp   ·   2 watches", camp.emit, QuietBar.ICONS.Rest)
	_action(enter_button, "Enter", enter_site.emit, ENTER)
	enter_button.add_theme_color_override("font_color", Palette.EXIT)
	enter_button.add_theme_color_override("icon_normal_color", Palette.EXIT)
	enter_button.hide()
	_action(compass_button, "Compass", toggle_compass, QuietBar.ICONS.Compass, "C")
	_bottom_line(help, 20, 39, Palette.LABEL)
	_bottom_line(hint, 23, 144, Palette.ACTIVE)
	add_child(subtitles)
	subtitles.set_anchors_and_offsets_preset(Control.PRESET_CENTER_BOTTOM)
	subtitles.grow_vertical = Control.GROW_DIRECTION_BEGIN
	subtitles.offset_left = -Palette.px(Subtitles.MEASURE) / 2.0
	subtitles.offset_right = -subtitles.offset_left
	subtitles.offset_top = -158
	subtitles.offset_bottom = -158


func _bottom_line(line: Label, font_size: int, above: int, colour: Color) -> void:
	add_child(_label(line, font_size, ChromeFonts.ui(500), colour))
	line.set_anchors_and_offsets_preset(Control.PRESET_BOTTOM_WIDE)
	line.offset_top = -above
	line.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	line.mouse_filter = Control.MOUSE_FILTER_IGNORE


func _button(b: Button, caption: String, action: Callable) -> Button:
	super._button(b, caption, action)
	var normal := _style(Palette.fade(Palette.SLOT_BOTTOM, 0.95), Palette.DIM_GOLD)
	b.add_theme_stylebox_override("normal", normal)
	b.add_theme_stylebox_override("hover", _style(Palette.SLOT_TOP, Palette.ACTIVE))
	b.add_theme_stylebox_override("pressed", _style(Palette.LEATHER, Palette.GOLD))
	b.add_theme_stylebox_override("disabled", _style(Palette.fade(Palette.GROUND, 0.56), Palette.TRACK))
	b.add_theme_color_override("font_color", Palette.LIGHT_INK)
	b.add_theme_color_override("font_hover_color", Palette.ACTIVE)
	b.add_theme_color_override("font_disabled_color", Palette.MUTED_DIM)
	return b


func _action(b: Button, caption: String, action: Callable, icon: Texture2D, key := "") -> void:
	controls.add_child(_button(b, caption, action))
	b.icon = icon
	b.add_theme_constant_override("icon_max_width", 24)
	b.add_theme_constant_override("h_separation", 12)
	b.add_theme_color_override("icon_normal_color", Palette.GOLD)
	b.add_theme_color_override("icon_hover_color", Palette.ACTIVE)
	b.add_theme_color_override("icon_disabled_color", Palette.MUTED_DIM)
	if key.is_empty():
		return
	var cap := _label(Label.new(), 17, ChromeFonts.ui(700), Palette.LABEL)
	cap.text = key
	cap.mouse_filter = Control.MOUSE_FILTER_IGNORE
	cap.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	cap.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	var style := _style(Palette.TRACK, Palette.DIM_GOLD)
	style.set_content_margin_all(2)
	style.set_corner_radius_all(4)
	cap.add_theme_stylebox_override("normal", style)
	b.add_child(cap)
	cap.set_anchors_and_offsets_preset(Control.PRESET_CENTER_RIGHT)
	cap.offset_right = -12
	cap.offset_left = -12 - (58 if key == "Space" else 26)
	cap.offset_top = -13
	cap.offset_bottom = 13
	for state in ["normal", "hover", "pressed", "disabled"]:
		b.get_theme_stylebox(state).content_margin_right = 14 - cap.offset_left


## Each slot is one watch. A fraction can advance without a change to the integer clock.
func _draw_watch() -> void:
	var data := Table.woodland
	if not data.has("deadline"):
		return
	var count := int(data.deadline)
	var stride := (watch.size.x + 4) / count
	var colour := Palette.THEIRS_TEXT if data.watches >= count else Palette.ACTIVE
	for i in count:
		var slot := Rect2(i * stride, watch.size.y + 9, stride - 4, 7)
		watch.draw_rect(slot, Palette.TRACK)
		watch.draw_rect(slot, Palette.DIM_GOLD, false, 1.0)
		slot.size.x *= clampf(data.watches + data.fraction - i, 0.0, 1.0)
		watch.draw_rect(slot, colour)


func _layout_compass() -> void:
	quiet.show_camera(not _on_map)
	$Scrims.visible = not _on_map
	overview_button.text = "Return to road" if _on_map else "Survey"
	compass_button.text = "Compass · Always" if compass.always else "Compass · On cue"
	if _on_map:
		help.text = "Click to mark   ·   Right click to clear   ·   Wheel to zoom   ·   Drag to pan"
	elif _panorama:
		help.text = "Click to mark   ·   Right drag to orbit   ·   Wheel to zoom   ·   F to return"
	else:
		help.text = "Click to walk or inspect   ·   Shift-click to follow   ·   Alt for labels   ·   Right drag or Q / E to turn   ·   L for journal"
	if Table.woodland.has("members"):
		_refresh_controls(false)


func _refresh_controls(_rebuilt: bool) -> void:
	var data := Table.woodland
	var late: bool = data.watches >= data.deadline
	watch.text = "WATCH   %.2f / %d" % [data.watches + data.fraction, data.deadline]
	watch.text += "    ·    Bell sounded" if late else "    ·    Before the bell"
	watch.add_theme_color_override("font_color", Palette.THEIRS_TEXT if late else Palette.LIGHT_INK)
	watch.queue_redraw()
	warning.visible = not _on_map and not data.warning.is_empty()
	if warning.visible:
		warning.text = data.warning + "\nTurn back to avoid the meeting."
		cue.text = ""
	cue.visible = not _on_map and not _panorama and not warning.visible
	stop_button.disabled = data.view.route.is_empty()
	stop_button.visible = not _on_map or not stop_button.disabled
	camp_button.visible = not _on_map
	camp_button.disabled = not data.canCamp
	camp_button.tooltip_text = "Stop before camping." if camp_button.disabled else \
			"Rest for the night. An attack can interrupt your rest."
	enter_button.visible = not _on_map and not data.entrance.is_empty()
	if enter_button.visible:
		enter_button.text = ("Revisit " if data.entrance.completed else "Enter ") + data.entrance.name
