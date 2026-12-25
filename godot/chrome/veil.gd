extends Control

## The veil dress (spec §2.3, §6.2): while the party explores, the room fills the window and the
## chrome is only what floats over it. The subtitles, the door choice and the frameless input sit
## in one column, bottom centre. A fight hands the floor to the chin. The ending keeps the
## subtitle column under the page for the DM's closing lines.

const PROMPT := "TYPE AND PRESS ENTER"
const FLOOR_HELD := "THE DM HAS THE FLOOR"
## Where the floor line sits: the top edge of the bottom scrim, at the 1920 base.
const FLOOR_LINE_FROM_BOTTOM := 456

var _floor: TextureRect


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	var initiative: Label = $Column/Initiative
	initiative.add_theme_font_override("font", ChromeFonts.label(Palette.px(13), 0.20))
	initiative.add_theme_font_size_override("font_size", Palette.px(13))
	initiative.add_theme_color_override("font_color", Palette.ACTIVE)
	initiative.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	var prompt := get_node_or_null("Column/InputRow/Prompt") as Label
	if prompt != null:
		prompt.text = PROMPT
		prompt.horizontal_alignment = HORIZONTAL_ALIGNMENT_LEFT
		prompt.add_theme_font_override("font", ChromeFonts.label(Palette.px(10), 0.24))
		prompt.add_theme_font_size_override("font_size", Palette.px(10))
		prompt.add_theme_color_override("font_color", Palette.fade(Palette.EMBER, 0.8))
	_build_floor_line()
	Table.scene_changed.connect(_refresh)
	Table.combat_changed.connect(_refresh)
	Table.started_changed.connect(_refresh)
	Table.transcript_changed.connect(_refresh)
	_refresh()


## A 1 px ember line, fading out at both ends, across the top of the bottom scrim while the DM
## has the floor (spec §6.3).
func _build_floor_line() -> void:
	var fade := Gradient.new()
	fade.offsets = PackedFloat32Array([0.0, 0.5, 1.0])
	fade.colors = PackedColorArray([Palette.fade(Palette.EMBER, 0.0),
		Palette.fade(Palette.EMBER, 0.8), Palette.fade(Palette.EMBER, 0.0)])
	var tex := GradientTexture2D.new()
	tex.gradient = fade
	tex.width = 256
	tex.height = 1
	_floor = TextureRect.new()
	_floor.name = "FloorLine"
	_floor.texture = tex
	_floor.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_floor.stretch_mode = TextureRect.STRETCH_SCALE
	_floor.mouse_filter = MOUSE_FILTER_IGNORE
	_floor.set_anchors_preset(PRESET_BOTTOM_WIDE)
	_floor.offset_top = -FLOOR_LINE_FROM_BOTTOM
	_floor.offset_bottom = -FLOOR_LINE_FROM_BOTTOM + 1
	add_child(_floor)
	move_child(_floor, 0)


## Whether the veil is the dress right now.
static func dressed() -> bool:
	if Table.scene.is_empty():
		return false
	return Table.combat_beat == null


func _refresh() -> void:
	visible = dressed()
	$Column/Initiative.visible = Table.combat_held()
	# The clearing has no exploration turn between the last blow and the road.
	var can_prompt := not Table.combat_held() and not Table.scene.get("ending") is Dictionary \
			and not Table.in_clearing()
	$Column/InputRow.visible = can_prompt
	var held := Table.awaiting_dm and Table.started and can_prompt
	if _floor != null:
		_floor.visible = held
	var prompt := get_node_or_null("Column/InputRow/Prompt") as Label
	if prompt != null:
		prompt.text = FLOOR_HELD if held else PROMPT


func floor_held() -> bool:
	return _floor != null and _floor.visible
