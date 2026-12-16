extends VBoxContainer

## The narration as subtitles over the world (spec §2.3, §6.2): the speaker's label, the line
## before, and the line being spoken now. Both lines are the last two prose entries of
## Table.transcript, the one list the chin log and the journal also read, so nothing here can
## disagree with the record, and a line appears exactly when the voice queue commits it. With
## the voice off, lines are committed on arrival, as they always were.
##
## The current line is never trimmed: a sentence the narrator is still saying stays whole. The
## earlier line has been said, so it may run out at one line with an ellipsis.

const NARRATOR_LABEL := "THE DM"
## The current line's measure, at the 1920 base.
const MEASURE := 940

var _speaker_row: HBoxContainer
var _speaker: Label
var _diamond: ChromeDiamond
var _earlier: Label
var _current: Label


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	alignment = ALIGNMENT_END
	add_theme_constant_override("separation", Palette.px(8))
	_build()
	Table.transcript_changed.connect(_refresh)
	Table.scene_changed.connect(_refresh)
	_refresh()


func _build() -> void:
	_speaker_row = HBoxContainer.new()
	_speaker_row.name = "Speaker"
	_speaker_row.mouse_filter = MOUSE_FILTER_IGNORE
	_speaker_row.alignment = BoxContainer.ALIGNMENT_CENTER
	_speaker_row.add_theme_constant_override("separation", Palette.px(6))
	add_child(_speaker_row)

	_diamond = ChromeDiamond.new(Palette.px(7), Palette.EMBER)
	_diamond.name = "Diamond"
	_speaker_row.add_child(_diamond)

	_speaker = Label.new()
	_speaker.name = "Label"
	_speaker.mouse_filter = MOUSE_FILTER_IGNORE
	_speaker.add_theme_font_override("font", ChromeFonts.label(Palette.px(11), 0.24))
	_speaker.add_theme_font_size_override("font_size", Palette.px(11))
	_speaker.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	_speaker_row.add_child(_speaker)

	_earlier = _line("Earlier", Palette.px(18), Palette.MUTED_DIM)
	_earlier.text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
	_earlier.autowrap_mode = TextServer.AUTOWRAP_OFF
	add_child(_earlier)

	_current = _line("Current", Palette.px(28), Palette.LIGHT_INK)
	_current.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	add_child(_current)


func _line(node_name: String, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.custom_minimum_size = Vector2(Palette.px(MEASURE), 0)
	l.size_flags_horizontal = SIZE_SHRINK_CENTER
	l.add_theme_font_override("font", ChromeFonts.narration())
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	l.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	l.add_theme_constant_override("shadow_offset_x", 0)
	l.add_theme_constant_override("shadow_offset_y", 2)
	l.add_theme_constant_override("shadow_outline_size", Palette.px(6))
	return l


## The last two prose entries, oldest first. Rolls share the list and are skipped.
func lines() -> Array[Dictionary]:
	var out: Array[Dictionary] = []
	for i in range(Table.transcript.size() - 1, -1, -1):
		var entry: Dictionary = Table.transcript[i]
		if entry.get("kind") != "prose":
			continue
		out.push_front(entry)
		if out.size() == 2:
			break
	return out


func current_text() -> String:
	return _current.text


func earlier_text() -> String:
	return _earlier.text


## Who is speaking the current line, and in what colour: THE DM in ember with its diamond, the
## hero by name in their voice colour, a creature by the name the server gave it.
func speaker_of(entry: Dictionary) -> Dictionary:
	var id := String(entry.get("speakerId", "narrator"))
	match Casting.kind_for(id):
		"narrator":
			return {"label": NARRATOR_LABEL, "color": Palette.EMBER, "dm": true}
		"player":
			return {"label": _hero_name().to_upper(), "color": Palette.PLAYER_VOICE, "dm": false}
		"skeleton":
			return {"label": String(Table.entity(id).get("name", id)).to_upper(),
				"color": Palette.HOSTILE_VOICE, "dm": false}
	return {"label": String(Table.entity(id).get("name", id)).to_upper(),
		"color": Palette.GOLD, "dm": false}


func _hero_name() -> String:
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			return String(e.get("name", ""))
	return ""


func _refresh() -> void:
	var shown := lines()
	visible = not shown.is_empty()
	if shown.is_empty():
		_current.text = ""
		_earlier.text = ""
		return
	var now: Dictionary = shown[shown.size() - 1]
	_current.text = String(now.get("text", ""))
	_earlier.text = String(shown[0].get("text", "")) if shown.size() == 2 else ""
	_earlier.visible = not _earlier.text.is_empty()
	var who := speaker_of(now)
	_speaker.text = String(who["label"])
	_speaker.add_theme_color_override("font_color", who["color"])
	_diamond.visible = bool(who["dm"])
	# The player's own line, while the DM considers it, is in their voice and a size down.
	var theirs := Casting.kind_for(String(now.get("speakerId", ""))) == "player"
	_current.add_theme_color_override("font_color",
		Palette.PLAYER_VOICE if theirs else Palette.LIGHT_INK)
	_current.add_theme_font_size_override("font_size", Palette.px(22 if theirs else 28))
	_speaker_row.visible = not _speaker.text.is_empty()
