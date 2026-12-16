extends VBoxContainer

## How much light the party carries (spec §6.1): a header and four segments read off
## `SceneState.partyLight`. FULL lights four, LOW two, GUTTERING one, FAILING one that pulses,
## OUT none, and at OUT the label goes theirs-red. The server owns the level (invariant #1);
## this only draws it.

const SEGMENTS := {"FULL": 4, "LOW": 2, "GUTTERING": 1, "FAILING": 1, "OUT": 0}
const TORCH_ICON := preload("res://chrome/icons/torch.svg")
## One breath of the failing segment, in seconds.
const PULSE_SECONDS := 1.4

var _label: Label
var _icon: TextureRect
var _bar: HBoxContainer
var _segments: Array[ColorRect] = []
var _pulse: Tween


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	add_theme_constant_override("separation", Palette.px(5))
	_build()
	Table.scene_changed.connect(_refresh)
	_refresh()


func _build() -> void:
	var header := HBoxContainer.new()
	header.name = "Header"
	header.mouse_filter = MOUSE_FILTER_IGNORE
	header.add_theme_constant_override("separation", Palette.px(5))
	add_child(header)

	_icon = TextureRect.new()
	_icon.name = "Icon"
	_icon.texture = TORCH_ICON
	_icon.mouse_filter = MOUSE_FILTER_IGNORE
	_icon.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_icon.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	_icon.custom_minimum_size = Vector2(Palette.px(12), Palette.px(12))
	_icon.size_flags_vertical = SIZE_SHRINK_CENTER
	header.add_child(_icon)

	_label = Label.new()
	_label.name = "Label"
	_label.mouse_filter = MOUSE_FILTER_IGNORE
	_label.add_theme_font_override("font", ChromeFonts.label(Palette.px(11), 0.2))
	_label.add_theme_font_size_override("font_size", Palette.px(11))
	_label.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	header.add_child(_label)

	_bar = HBoxContainer.new()
	_bar.name = "Segments"
	_bar.mouse_filter = MOUSE_FILTER_IGNORE
	_bar.add_theme_constant_override("separation", Palette.px(3))
	add_child(_bar)
	for i in 4:
		var seg := ColorRect.new()
		seg.name = "Segment%d" % i
		seg.mouse_filter = MOUSE_FILTER_IGNORE
		seg.custom_minimum_size = Vector2(Palette.px(18), Palette.px(4))
		_bar.add_child(seg)
		_segments.append(seg)


func level() -> String:
	var value := String(Table.scene.get("partyLight", "FULL"))
	return value if SEGMENTS.has(value) else "FULL"


## How many of the four segments are lit. FAILING lights one, and it is the one that pulses.
func lit() -> int:
	return SEGMENTS[level()]


func label_text() -> String:
	return "LIGHT · %s" % level()


func _refresh() -> void:
	var now := level()
	var out := now == "OUT"
	_label.text = label_text()
	_label.add_theme_color_override("font_color", Palette.THEIRS_TEXT if out else Palette.LABEL)
	_icon.modulate = Palette.THEIRS_TEXT if out else Palette.LIGHT_METER
	for i in _segments.size():
		_segments[i].color = Palette.LIGHT_METER if i < lit() else Palette.TRACK
		_segments[i].modulate.a = 1.0
	_set_pulse(now == "FAILING")


func is_pulsing() -> bool:
	return _pulse != null and _pulse.is_valid()


func _set_pulse(on: bool) -> void:
	if _pulse != null:
		_pulse.kill()
		_pulse = null
	if not on or not is_inside_tree():
		return
	var seg := _segments[0]
	_pulse = create_tween().set_loops()
	_pulse.tween_property(seg, "modulate:a", 0.3, PULSE_SECONDS * 0.5) \
		.set_trans(Tween.TRANS_SINE)
	_pulse.tween_property(seg, "modulate:a", 1.0, PULSE_SECONDS * 0.5) \
		.set_trans(Tween.TRANS_SINE)
