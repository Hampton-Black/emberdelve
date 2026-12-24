@tool
extends FiligreePanel

## The whole record, opened from the quiet bar or with L (spec §2.3, §6.1). The veil shows the
## last two lines as subtitles; this is where the rest is. It is the same transcript.gd over the
## same Table list as the chin log, so the two cannot disagree, and it owns nothing.
##
## L toggles it only when nothing else wants the key: the input box takes letters first, so a
## word with an L in it never opens the journal. Escape closes it.

const TRANSCRIPT := preload("res://chrome/transcript.gd")

var _log: RichTextLabel


func _ready() -> void:
	# A tool script only because its frame is one; in the editor it stays an empty frame.
	if Engine.is_editor_hint():
		return
	visible = false
	mouse_filter = MOUSE_FILTER_STOP
	Table.world_changed.connect(close_journal)
	_build()


func _build() -> void:
	var col := VBoxContainer.new()
	col.name = "Column"
	col.add_theme_constant_override("separation", Palette.px(10))
	add_child(col)

	var header := HBoxContainer.new()
	header.name = "Header"
	col.add_child(header)

	var title := Label.new()
	title.name = "Title"
	title.text = "JOURNAL"
	title.size_flags_horizontal = SIZE_EXPAND_FILL
	title.add_theme_font_override("font", ChromeFonts.label(Palette.px(13), 0.24))
	title.add_theme_font_size_override("font_size", Palette.px(13))
	title.add_theme_color_override("font_color", Palette.LABEL)
	header.add_child(title)

	var close := Button.new()
	close.name = "Close"
	close.text = "CLOSE · L"
	close.flat = true
	close.focus_mode = FOCUS_NONE
	close.add_theme_font_override("font", ChromeFonts.label(Palette.px(10), 0.2))
	close.add_theme_font_size_override("font_size", Palette.px(10))
	close.add_theme_color_override("font_color", Palette.MUTED)
	close.add_theme_color_override("font_hover_color", Palette.LIGHT_INK)
	close.pressed.connect(close_journal)
	header.add_child(close)

	var rule := ColorRect.new()
	rule.name = "Rule"
	rule.color = Palette.fade(Palette.GOLD, 0.3)
	rule.custom_minimum_size = Vector2(0, 1)
	rule.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_child(rule)

	_log = RichTextLabel.new()
	_log.name = "Transcript"
	_log.bbcode_enabled = true
	_log.scroll_following = true
	_log.selection_enabled = true
	_log.focus_mode = FOCUS_CLICK
	_log.size_flags_vertical = SIZE_EXPAND_FILL
	_log.add_theme_font_override("normal_font", ChromeFonts.narration())
	_log.add_theme_font_size_override("normal_font_size", Palette.px(16))
	_log.add_theme_color_override("default_color", Palette.INK)
	_log.add_theme_stylebox_override("normal", StyleBoxEmpty.new())
	_log.add_theme_stylebox_override("focus", StyleBoxEmpty.new())
	_log.set_script(TRANSCRIPT)
	col.add_child(_log)


func transcript() -> RichTextLabel:
	return _log


func toggle() -> void:
	if visible:
		close_journal()
	else:
		open_journal()


func open_journal() -> void:
	# The Vale has a compass and a discovery line above the party.
	set_anchor(SIDE_TOP, 0.24 if Table.on_foot else 0.12, true)
	set_anchor(SIDE_BOTTOM, 0.74 if Table.on_foot else 0.62, true)
	visible = true
	_log.scroll_to_line(maxi(0, _log.get_line_count() - 1))


func close_journal() -> void:
	visible = false


func _unhandled_input(event: InputEvent) -> void:
	if Engine.is_editor_hint() or not (event is InputEventKey):
		return
	var key := event as InputEventKey
	if not key.pressed or key.echo:
		return
	if key.keycode == KEY_L and not key.ctrl_pressed and not key.meta_pressed \
			and (Table.on_foot or not Table.scene.is_empty()):
		toggle()
		get_viewport().set_input_as_handled()
	elif key.keycode == KEY_ESCAPE and visible:
		close_journal()
		get_viewport().set_input_as_handled()
