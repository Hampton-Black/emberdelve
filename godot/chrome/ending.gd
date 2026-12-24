extends Control

## The delve's last page: one sentence, a ledger, DESCEND AGAIN. Spec §9 (M4), and its look and
## place from the chrome spec §6.9 (emberdelve-chr.15, closing emberdelve-vq3).
##
## Derived from the ending report the server ships, never from hit points. A dead token with no
## report is a body on the board, not a crash and not this page.
##
## Centred over the playfield, which dims under it. The chin is left alone: the player wants to
## read the DM's last lines, and a page that covered them would be the stranded page vq3 named
## turned inside out.

const IMPACT_SECONDS := 0.22
const DEATH_A_SECONDS := 0.8
const ASH := Palette.MUTED_DIM
const DAYLIGHT := Palette.LIGHT_INK
## The panel's width at the 1600 board width (spec §6.9).
const WIDTH := 520
const BREATH_SECONDS := 1.2
const LAYING_OUT := "Laying out the site…"

var _dim: ColorRect
var _thin: TextureRect
var _field: CenterContainer
var _panel: FiligreePanel
var _diamond: ChromeDiamond
var _sentence: Label
var _rows: VBoxContainer
var _hurt: Label
var _restart: Button
var _working: HBoxContainer
var _breath: Tween
var _gen := 0


func delay_for(report: Dictionary) -> float:
	if String(report.get("ending", "")) in ["PARTY_LOST", "LOST"]:
		return IMPACT_SECONDS + DEATH_A_SECONDS
	return 0.0


func _ready() -> void:
	visible = false
	mouse_filter = MOUSE_FILTER_IGNORE
	_build()
	resized.connect(_layout)
	Table.scene_changed.connect(_apply)
	Table.started_changed.connect(_apply)
	# A generated site is laid out and dressed before the server answers, which can take a few
	# seconds; a failed dress pass answers with an error instead, and the button is offered again.
	Table.errored.connect(func(_message: String) -> void: _ready_to_descend())
	_apply()


func _label(node_name: String, font: Font, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	return l


func _build() -> void:
	_dim = ColorRect.new()
	_dim.name = "Dim"
	_dim.color = Palette.OVERLAY_DIM
	_dim.mouse_filter = MOUSE_FILTER_STOP
	_dim.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	add_child(_dim)

	var gradient := Gradient.new()
	gradient.set_color(0, Palette.OVERLAY_DIM)
	gradient.set_color(1, Palette.fade(Palette.OVERLAY_DIM, 0.22))
	var tex := GradientTexture2D.new()
	tex.gradient = gradient
	tex.fill_from = Vector2(0, 0)
	tex.fill_to = Vector2(0, 1)
	tex.width = 4
	tex.height = 64
	_thin = TextureRect.new()
	_thin.name = "Thin"
	_thin.texture = tex
	_thin.stretch_mode = TextureRect.STRETCH_SCALE
	_thin.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_thin.mouse_filter = MOUSE_FILTER_STOP
	_thin.set_anchors_and_offsets_preset(PRESET_BOTTOM_WIDE)
	_thin.offset_top = 0
	add_child(_thin)

	_field = CenterContainer.new()
	_field.name = "Field"
	_field.mouse_filter = MOUSE_FILTER_IGNORE
	_field.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	add_child(_field)

	_panel = FiligreePanel.new()
	_panel.name = "Panel"
	_panel.mouse_filter = MOUSE_FILTER_STOP
	_panel.custom_minimum_size.x = Palette.px(WIDTH)
	_field.add_child(_panel)

	var col := VBoxContainer.new()
	col.name = "Col"
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_theme_constant_override("separation", Palette.px(18))
	_panel.add_child(col)

	var lead := _label("Lead", ChromeFonts.label(Palette.px(12), 0.3), Palette.px(12),
		Palette.DIM_GOLD)
	lead.text = "THE DELVE ENDS"
	lead.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	col.add_child(lead)

	_sentence = _label("Sentence", ChromeFonts.narration(), Palette.px(30), DAYLIGHT)
	_sentence.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_sentence.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_sentence.custom_minimum_size.x = Palette.px(WIDTH - 2 * 24)
	col.add_child(_sentence)

	# The lintel's diamond, lit on an extraction and grey on a loss, set in the rule as the title
	# sets it: beside a sentence that wraps to two lines it stood off on its own.
	var line := HBoxContainer.new()
	line.name = "Line"
	line.mouse_filter = MOUSE_FILTER_IGNORE
	line.add_theme_constant_override("separation", Palette.px(14))
	_diamond = ChromeDiamond.new(Palette.px(12), Palette.EMBER)
	line.add_child(_diamond)
	for side in 2:
		var rule := ColorRect.new()
		rule.name = "Rule%d" % side
		rule.color = Palette.fade(Palette.GOLD, 0.3)
		rule.custom_minimum_size.y = 1
		rule.size_flags_horizontal = SIZE_EXPAND_FILL
		rule.size_flags_vertical = SIZE_SHRINK_CENTER
		rule.mouse_filter = MOUSE_FILTER_IGNORE
		line.add_child(rule)
	line.move_child(line.get_child(1), 0)
	col.add_child(line)

	_rows = VBoxContainer.new()
	_rows.name = "Ledger"
	_rows.mouse_filter = MOUSE_FILTER_IGNORE
	_rows.add_theme_constant_override("separation", Palette.px(9))
	col.add_child(_rows)

	_hurt = _label("Hurt", ChromeFonts.narration(), Palette.px(16), Palette.MUTED)
	_hurt.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	col.add_child(_hurt)

	_restart = Button.new()
	_restart.name = "Restart"
	_restart.tooltip_text = "DESCEND AGAIN"
	_restart.focus_mode = FOCUS_ALL
	_restart.size_flags_horizontal = SIZE_SHRINK_CENTER
	_restart.custom_minimum_size = Vector2(Palette.px(240), Palette.px(48))
	_restart.add_theme_stylebox_override("normal", _pill(false))
	_restart.add_theme_stylebox_override("pressed", _pill(false))
	_restart.add_theme_stylebox_override("hover", _pill(true))
	_restart.add_theme_stylebox_override("focus", _pill(true))
	_restart.pressed.connect(_descend)
	var face := HBoxContainer.new()
	face.name = "Face"
	face.mouse_filter = MOUSE_FILTER_IGNORE
	face.alignment = BoxContainer.ALIGNMENT_CENTER
	face.add_theme_constant_override("separation", Palette.px(12))
	face.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	var word := _label("Word", ChromeFonts.label(Palette.px(14), 0.24), Palette.px(14),
		Palette.LIGHT_INK)
	word.text = "DESCEND AGAIN"
	word.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	face.add_child(word)
	var key := _label("Key", ChromeFonts.ui(500), Palette.px(11), Palette.MUTED_DIM)
	key.text = "ENTER"
	key.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	face.add_child(key)
	_restart.add_child(face)
	col.add_child(_restart)

	_working = HBoxContainer.new()
	_working.name = "Working"
	_working.visible = false
	_working.mouse_filter = MOUSE_FILTER_IGNORE
	_working.alignment = BoxContainer.ALIGNMENT_CENTER
	_working.custom_minimum_size.y = Palette.px(48)
	_working.add_theme_constant_override("separation", Palette.px(10))
	var dots := HBoxContainer.new()
	dots.name = "Diamonds"
	dots.mouse_filter = MOUSE_FILTER_IGNORE
	dots.add_theme_constant_override("separation", Palette.px(5))
	for d in 3:
		var dot := ChromeDiamond.new(Palette.px(7), Palette.EMBER)
		dot.size_flags_vertical = SIZE_SHRINK_CENTER
		dots.add_child(dot)
	_working.add_child(dots)
	var text := _label("Text", ChromeFonts.narration(), Palette.px(16), Palette.MUTED)
	text.text = LAYING_OUT
	_working.add_child(text)
	col.add_child(_working)


## The gold-keyed pill of the mockup: leather in a 1.5 px gold ring, glowing on hover and focus.
func _pill(lit: bool) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Palette.SLOT_BOTTOM
	style.border_color = Palette.GOLD
	style.set_border_width_all(2 if lit else 1)
	style.set_corner_radius_all(Palette.px(24))
	style.corner_detail = 12
	if lit:
		style.shadow_color = Palette.fade(Palette.ACTIVE, 0.35)
		style.shadow_size = Palette.px(18)
	return style


## The dim and the page cover the playfield and stop where the DM's last lines are: the chin in
## a fight's dress, the veil's narration column otherwise. Under that line the dim thins out
## instead of stopping, so the newest line reads and the room is still one dimmed scene.
func _layout() -> void:
	var stop := size.y
	var chin := get_node_or_null("%Chin") as Control
	var column := get_node_or_null("%Subtitles") as Control
	if chin != null and chin.visible:
		stop = chin.global_position.y - global_position.y
	elif column != null and column.get_parent() is Control:
		stop = (column.get_parent() as Control).global_position.y - global_position.y
	stop = clampf(stop, 0.0, size.y)
	for node: Control in [_dim, _field]:
		node.offset_bottom = stop - size.y
	_thin.offset_top = stop - size.y


func _report() -> Dictionary:
	var ending: Variant = Table.scene.get("ending")
	if ending is Dictionary:
		return ending
	return {}


func _apply() -> void:
	_gen += 1
	var mine := _gen
	var report := _report()
	if report.is_empty() or not Table.started:
		visible = false
		modulate.a = 1.0
		_ready_to_descend()
		return
	_fill(report)
	var wait := delay_for(report)
	if wait <= 0.0:
		_reveal(false)
		return
	visible = false
	await get_tree().create_timer(wait).timeout
	if mine != _gen:
		return
	_reveal(true)


func _reveal(fade: bool) -> void:
	visible = true
	_layout()
	_layout.call_deferred()
	if fade:
		modulate.a = 0.0
		var tween := create_tween()
		tween.tween_property(self, "modulate:a", 1.0, 0.28)
	else:
		modulate.a = 1.0


func _fill(report: Dictionary) -> void:
	var regional := report.has("sites")
	_panel.get_node("Col/Lead").text = "THE DROWNED VALE" if regional else "THE DELVE ENDS"
	_restart.tooltip_text = "NEW EXPEDITION" if regional else "DESCEND AGAIN"
	_restart.get_node("Face/Word").text = _restart.tooltip_text
	_working.get_node("Text").text = "Returning to the title…" if regional else LAYING_OUT
	var names := _join_names(report.get("partyNames", []))
	var kind := String(report.get("ending", ""))
	var room := _room_in_the(String(report.get("roomName", "")))
	var objective := _objective(report)
	var lost := kind in ["PARTY_LOST", "LOST"]
	match kind:
		"WON":
			_sentence.text = "You brought out the reliquary and fulfilled the order’s contract."
		"LOST":
			_sentence.text = "The party fell in the Drowned Vale."
		"PARTY_LOST":
			_sentence.text = "%s fell in the %s." % [names, room]
		"EXTRACTED_WITH_OBJECTIVE":
			_sentence.text = "%s came out with the %s." % [names, objective]
		_:
			_sentence.text = "%s came out." % names
	_sentence.add_theme_color_override("font_color", ASH if lost else DAYLIGHT)
	_diamond.color = Palette.DISABLED if lost else Palette.EMBER

	for row in _rows.get_children():
		_rows.remove_child(row)
		row.queue_free()
	for pair in ledger(report):
		_rows.add_child(_row(pair[0], pair[1]))
	var hurt := String(report.get("hurt", "")) if report.get("hurt") != null else ""
	_hurt.text = hurt_line(hurt)
	_hurt.visible = _hurt.text != ""


func _row(label: String, value: String) -> HBoxContainer:
	var row := HBoxContainer.new()
	row.name = (value if label.is_empty() else label).capitalize().replace(" ", "")
	row.mouse_filter = MOUSE_FILTER_IGNORE
	var l := _label("Label", ChromeFonts.label(Palette.px(12), 0.18), Palette.px(12),
		Palette.DIM_GOLD)
	l.text = label
	l.size_flags_horizontal = SIZE_EXPAND_FILL
	row.add_child(l)
	var v := _label("Value", ChromeFonts.label(Palette.px(15), 0.06), Palette.px(15),
		Palette.LABEL)
	v.text = value
	row.add_child(v)
	return row


static func _objective(report: Dictionary) -> String:
	return String(report.get("objectiveName", "reliquary"))


## The ledger as label and value, in the order of spec §6.9. Every figure is the report's.
static func ledger(report: Dictionary) -> Array:
	if report.has("sites"):
		var rows := [["SITES COMPLETED", str(report.sites.size())]]
		for site in report.sites:
			rows.append(["", site])
		rows.append(["LOOT", str(int(report.loot))])
		rows.append(["WATCHES SPENT", str(int(report.watches))])
		return rows
	var fate := "left where it lay"
	match String(report.get("objective", "")):
		"CARRIED_OUT":
			fate = "carried out"
		"FELL_WITH_HIM":
			fate = "lost with the party"
	return [
		["ROOMS", "%d / %d" % [int(report.get("roomsEntered", 0)), int(report.get("roomsInSite", 0))]],
		["POTIONS", "%d / %d" % [
			int(report.get("potionsUsed", 0)), int(report.get("potionsBrought", 0))]],
		["TORCHES", "%d / %d" % [
			int(report.get("torchesUsed", 0)), int(report.get("torchesBrought", 0))]],
		["FIGHTS", str(int(report.get("fights", 0)))],
		# A count, never a value: the hoard's prize and each alcove's cache (M1 spec §7f).
		["LOOT", "%d / %d" % [int(report.get("lootTaken", 0)), int(report.get("lootInSite", 0))]],
		["THE %s" % _objective(report).to_upper(), fate],
	]


## The server's word for how hurt the party came out, as a sentence: "Barely marked."
static func hurt_line(hurt: String) -> String:
	var said := hurt.strip_edges()
	if said == "":
		return ""
	return said.substr(0, 1).to_upper() + said.substr(1) + "."


func _join_names(raw: Variant) -> String:
	var parts: PackedStringArray = PackedStringArray()
	if raw is Array:
		for item in raw:
			parts.append(String(item))
	if parts.is_empty():
		return ""
	return " and ".join(parts)


func _room_in_the(room_name: String) -> String:
	var titled := room_name.strip_edges()
	if titled.to_lower().begins_with("the "):
		return titled.substr(4)
	return titled


func _unhandled_key_input(event: InputEvent) -> void:
	if not visible or not (event is InputEventKey) or not event.pressed or event.echo:
		return
	var code := (event as InputEventKey).keycode
	if (code == KEY_ENTER or code == KEY_KP_ENTER) and _restart.visible:
		_descend()
		get_viewport().set_input_as_handled()


func _descend() -> void:
	if not _restart.visible or _restart.disabled:
		return
	Clock.silence_now()
	Table.expect_restart()
	_restart.disabled = true
	_restart.visible = false
	_working.visible = true
	if _breath != null:
		_breath.kill()
	_breath = create_tween().set_loops()
	_breath.tween_method(_breathe, 0.0, 1.0, BREATH_SECONDS)
	Net.restart()


func _breathe(phase: float) -> void:
	var dots := _working.get_node("Diamonds")
	for i in dots.get_child_count():
		var wave := 0.5 + 0.5 * cos(TAU * (phase - i * 0.18))
		(dots.get_child(i) as Control).modulate.a = 0.25 + 0.75 * wave


func _ready_to_descend() -> void:
	if _breath != null:
		_breath.kill()
		_breath = null
	_restart.disabled = false
	_restart.visible = true
	_working.visible = false
