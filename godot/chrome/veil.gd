extends Control

## The veil dress (spec §2.3, §6.2): while the party explores, the room fills the window and the
## chrome is only what floats over it. The subtitles, the door choice and the frameless input sit
## in one column, bottom centre. A fight hands the floor to the chin (chr.8), and the ending page
## covers everything, so the veil is shown only between those.

const PROMPT := "TYPE AND PRESS ENTER"


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	var prompt := get_node_or_null("Column/InputRow/Prompt") as Label
	if prompt != null:
		prompt.text = PROMPT
		prompt.horizontal_alignment = HORIZONTAL_ALIGNMENT_LEFT
		prompt.add_theme_font_override("font", ChromeFonts.label(Palette.px(10), 0.24))
		prompt.add_theme_font_size_override("font_size", Palette.px(10))
		prompt.add_theme_color_override("font_color", Palette.fade(Palette.EMBER, 0.8))
	Table.scene_changed.connect(_refresh)
	Table.combat_changed.connect(_refresh)
	Table.started_changed.connect(_refresh)
	_refresh()


## Whether the veil is the dress right now.
static func dressed() -> bool:
	if Table.scene.is_empty() or Table.scene.get("ending") is Dictionary:
		return false
	return Table.combat_beat == null


func _refresh() -> void:
	visible = dressed()
