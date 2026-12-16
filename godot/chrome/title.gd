extends Control

## The click that starts the session, in Ember & Filigree (spec §6.9, emberdelve-chr.14).
##
## The opening is asked for by the client, not pushed on connect: a socket opening is not a
## player arriving. In the browser this click also unlocked audio; Godot has no such gate, but
## the click stays the trigger for two other reasons. The server's opening is guarded
## once-per-session and only `begin` asks past the guard, and restart clears that guard — so
## the title is also how the second session gets narrated.
##
## The room is already built underneath this by the time it is shown, so the title is a veil over
## a real crypt: a heavy scrim, EMBERDELVE in gold, and four pregen cards in filigree with hotkeys
## 1 to 4. No numbers on the cards: AC and hit points are the server's, and reach the client only
## once a hero exists. While the socket is down the cards dim and the foot waits for the table.

## The level 3 pregens (M5 phases 3a and 3b), as content ids, the words on their cards and the
## icon in their ring. Picking one is the click that starts the session; a click anywhere else
## starts it as the fighter.
const PREGENS := [
	["fighter", "FIGHTER", "Champion · chain mail, longsword", "sword"],
	["rogue", "ROGUE", "Thief · leather, shortsword, shortbow", "venetian-mask"],
	["cleric", "CLERIC", "Life · chain shirt, mace, holy symbol", "sun"],
	["wizard", "WIZARD", "Evoker · robe, dagger, spellbook", "wand-sparkles"],
]

const NAME := "EMBERDELVE"
const LINE := "Something has been working at the lid from the inside."
const CHOOSE := "CHOOSE WHO DESCENDS"
const SOUND := "SOUND ON · THE DM SPEAKS ALOUD"
const WAITING := "Waiting for the table…"
## Card size and gap at the 1600 board width (spec §6.9).
const CARD := Vector2(250, 150)
const GAP := 18
const BREATH_SECONDS := 1.2

var _cards: Array[Button] = []
var _foot: Label
var _waiting: HBoxContainer
var _breath: Tween


func _ready() -> void:
	_build()
	Table.started_changed.connect(func() -> void:
		visible = not Table.started
		_refresh())
	# Table mirrors `connected` but has no signal of its own; Net is what actually flips.
	Net.connected.connect(_refresh)
	Net.disconnected.connect(func(_reason: String) -> void: _refresh())
	gui_input.connect(_on_click)
	visible = not Table.started
	_refresh()


func _refresh() -> void:
	var up := Table.connected
	for card in _cards:
		card.disabled = not up
		card.modulate.a = 1.0 if up else 0.45
	_foot.visible = up
	_waiting.visible = not up
	if _breath != null:
		_breath.kill()
		_breath = null
	if not up and visible and is_inside_tree():
		_breath = create_tween().set_loops()
		_breath.tween_method(_breathe, 0.0, 1.0, BREATH_SECONDS)


## The three diamonds breathe one after another, as the DM's considering does.
func _breathe(phase: float) -> void:
	var dots := _waiting.get_node("Diamonds")
	for i in dots.get_child_count():
		var wave := 0.5 + 0.5 * cos(TAU * (phase - i * 0.18))
		(dots.get_child(i) as Control).modulate.a = 0.25 + 0.75 * wave


func _on_click(event: InputEvent) -> void:
	if not (event is InputEventMouseButton and event.pressed):
		return
	# A click with the socket down would hide the title forever and drop `begin` on the floor;
	# the opening is once-per-session, so that silence is the rest of the game.
	if Table.started or not Table.connected:
		return
	# Order matters and is the whole mechanism: take the floor, then ask for the opening. The
	# DM has it from this moment, not from the moment its first token lands — those are about
	# 700ms apart, and in that window the input box and the debug bar were live.
	_begin("")


func _begin(pregen: String) -> void:
	if Table.started or not Table.connected:
		return
	Table.set_started()
	Net.begin(pregen)


## 1 to 4 pick a card, as the click would.
func _unhandled_key_input(event: InputEvent) -> void:
	if not visible or not (event is InputEventKey) or not event.pressed or event.echo:
		return
	var i := (event as InputEventKey).keycode - KEY_1
	if i >= 0 and i < PREGENS.size():
		_begin(String(PREGENS[i][0]))
		get_viewport().set_input_as_handled()


func _label(node_name: String, text: String, font: Font, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.text = text
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	return l


static func _scrim_texture() -> GradientTexture2D:
	var gradient := Gradient.new()
	gradient.set_color(0, Palette.fade(Palette.GROUND, 0.7))
	gradient.set_color(1, Palette.fade(Palette.GROUND, 0.86))
	var tex := GradientTexture2D.new()
	tex.gradient = gradient
	tex.fill = GradientTexture2D.FILL_RADIAL
	tex.fill_from = Vector2(0.5, 0.46)
	tex.fill_to = Vector2(1.1, 1.1)
	tex.width = 256
	tex.height = 256
	return tex


func _build() -> void:
	mouse_filter = MOUSE_FILTER_STOP
	for old in ["Veil", "Plate"]:
		var node := get_node_or_null(old)
		if node != null:
			remove_child(node)
			node.queue_free()

	var scrim := TextureRect.new()
	scrim.name = "Scrim"
	scrim.texture = _scrim_texture()
	scrim.stretch_mode = TextureRect.STRETCH_SCALE
	scrim.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	scrim.mouse_filter = MOUSE_FILTER_IGNORE
	scrim.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	add_child(scrim)

	var plate := VBoxContainer.new()
	plate.name = "Plate"
	plate.mouse_filter = MOUSE_FILTER_IGNORE
	plate.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	plate.offset_top = Palette.px(150)
	plate.offset_bottom = -Palette.px(54)
	plate.add_theme_constant_override("separation", 0)
	add_child(plate)

	var name_l := _label("Name", NAME, ChromeFonts.label(Palette.px(76), 0.32), Palette.px(76),
		Palette.GOLD)
	name_l.add_theme_color_override("font_shadow_color", Palette.fade(Palette.EMBER, 0.45))
	name_l.add_theme_constant_override("shadow_outline_size", Palette.px(14))
	name_l.add_theme_constant_override("shadow_offset_x", 0)
	name_l.add_theme_constant_override("shadow_offset_y", 0)
	plate.add_child(name_l)

	plate.add_child(_spacer(18))
	var rule := HBoxContainer.new()
	rule.name = "Rule"
	rule.mouse_filter = MOUSE_FILTER_IGNORE
	rule.alignment = BoxContainer.ALIGNMENT_CENTER
	rule.add_theme_constant_override("separation", Palette.px(14))
	rule.add_child(_rule_line())
	rule.add_child(ChromeDiamond.new(Palette.px(12), Palette.EMBER))
	rule.add_child(_rule_line())
	plate.add_child(rule)

	plate.add_child(_spacer(22))
	plate.add_child(_label("Line", LINE, ChromeFonts.narration(), Palette.px(22),
		Palette.LIGHT_INK))
	plate.add_child(_spacer(92))
	plate.add_child(_label("Choose", CHOOSE, ChromeFonts.label(Palette.px(12), 0.3),
		Palette.px(12), Palette.DIM_GOLD))
	plate.add_child(_spacer(18))

	var row := HBoxContainer.new()
	row.name = "Pregens"
	row.mouse_filter = MOUSE_FILTER_IGNORE
	row.alignment = BoxContainer.ALIGNMENT_CENTER
	row.add_theme_constant_override("separation", Palette.px(GAP))
	plate.add_child(row)
	for i in PREGENS.size():
		var card := _card(PREGENS[i], i)
		row.add_child(card)
		_cards.append(card)

	var push := Control.new()
	push.mouse_filter = MOUSE_FILTER_IGNORE
	push.size_flags_vertical = SIZE_EXPAND_FILL
	plate.add_child(push)
	_foot = _label("Sound", SOUND, ChromeFonts.ui(500), Palette.px(12), Palette.QUIET)
	_foot.modulate.a = 0.55
	plate.add_child(_foot)
	_waiting = HBoxContainer.new()
	_waiting.name = "Waiting"
	_waiting.mouse_filter = MOUSE_FILTER_IGNORE
	_waiting.alignment = BoxContainer.ALIGNMENT_CENTER
	_waiting.add_theme_constant_override("separation", Palette.px(10))
	var dots := HBoxContainer.new()
	dots.name = "Diamonds"
	dots.mouse_filter = MOUSE_FILTER_IGNORE
	dots.add_theme_constant_override("separation", Palette.px(5))
	for d in 3:
		dots.add_child(ChromeDiamond.new(Palette.px(7), Palette.EMBER))
	_waiting.add_child(dots)
	var wait_l := _label("Text", WAITING, ChromeFonts.narration(), Palette.px(15), Palette.MUTED)
	_waiting.add_child(wait_l)
	plate.add_child(_waiting)


func _spacer(px_at_1600: int) -> Control:
	var c := Control.new()
	c.mouse_filter = MOUSE_FILTER_IGNORE
	c.custom_minimum_size.y = Palette.px(px_at_1600)
	return c


func _rule_line() -> ColorRect:
	var line := ColorRect.new()
	line.color = Palette.fade(Palette.GOLD, 0.4)
	line.custom_minimum_size = Vector2(Palette.px(180), 1)
	line.size_flags_vertical = SIZE_SHRINK_CENTER
	line.mouse_filter = MOUSE_FILTER_IGNORE
	return line


## One pregen card: a filigree panel inside a flat button, so the glow is the button's and the
## frame is the shared one.
func _card(pregen: Array, index: int) -> Button:
	var button := Button.new()
	button.name = "Pregen_%s" % pregen[0]
	button.custom_minimum_size = Vector2(Palette.px(int(CARD.x)), Palette.px(int(CARD.y)))
	button.focus_mode = FOCUS_ALL
	button.tooltip_text = "%s · %s" % [pregen[1], pregen[2]]
	button.set_meta("pregen", pregen[0])
	var glow := StyleBoxFlat.new()
	glow.draw_center = false
	glow.border_color = Palette.GOLD
	glow.set_border_width_all(2)
	glow.set_corner_radius_all(3)
	glow.shadow_color = Palette.fade(Palette.ACTIVE, 0.35)
	glow.shadow_size = Palette.px(22)
	button.add_theme_stylebox_override("normal", StyleBoxEmpty.new())
	button.add_theme_stylebox_override("disabled", StyleBoxEmpty.new())
	button.add_theme_stylebox_override("hover", glow)
	button.add_theme_stylebox_override("focus", glow)
	button.add_theme_stylebox_override("pressed", glow)
	button.pressed.connect(_begin.bind(String(pregen[0])))

	var frame := FiligreePanel.new()
	frame.name = "Frame"
	frame.mouse_filter = MOUSE_FILTER_IGNORE
	frame.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	button.add_child(frame)
	var col := VBoxContainer.new()
	col.name = "Col"
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.alignment = BoxContainer.ALIGNMENT_CENTER
	col.add_theme_constant_override("separation", Palette.px(8))
	frame.add_child(col)

	var ring := Control.new()
	ring.name = "Ring"
	ring.mouse_filter = MOUSE_FILTER_IGNORE
	ring.custom_minimum_size = Vector2(Palette.px(46), Palette.px(46))
	ring.size_flags_horizontal = SIZE_SHRINK_CENTER
	ring.draw.connect(func() -> void:
		var r := ring.size.x * 0.5
		ring.draw_circle(Vector2(r, r), r - 1.5, Palette.fade(Palette.GROUND, 0.6))
		ring.draw_arc(Vector2(r, r), r - 1.5, 0.0, TAU, 64, Palette.GOLD, 1.5, true))
	col.add_child(ring)
	var icon := TextureRect.new()
	icon.name = "Icon"
	icon.texture = load("res://chrome/icons/%s.svg" % pregen[3])
	icon.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	icon.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	icon.modulate = Palette.GOLD
	icon.mouse_filter = MOUSE_FILTER_IGNORE
	icon.set_anchors_and_offsets_preset(PRESET_CENTER)
	var side := Palette.px(22)
	icon.offset_left = -side * 0.5
	icon.offset_top = -side * 0.5
	icon.offset_right = side * 0.5
	icon.offset_bottom = side * 0.5
	ring.add_child(icon)
	col.add_child(_label("Name", String(pregen[1]), ChromeFonts.label(Palette.px(20), 0.12),
		Palette.px(20), Palette.LIGHT_INK))
	col.add_child(_label("Kit", String(pregen[2]), ChromeFonts.ui(400), Palette.px(13),
		Palette.MUTED))

	var key := _label("Key", str(index + 1), ChromeFonts.label(Palette.px(11), 0.0),
		Palette.px(11), Palette.DIM_GOLD)
	key.set_anchors_and_offsets_preset(PRESET_BOTTOM_RIGHT)
	key.offset_left = -Palette.px(26)
	key.offset_top = -Palette.px(26)
	key.offset_right = -Palette.px(14)
	key.offset_bottom = -Palette.px(10)
	button.add_child(key)
	return button
