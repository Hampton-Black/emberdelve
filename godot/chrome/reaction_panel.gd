extends Control

## The reaction panel (spec §6.8, artboard 8): when the server offers the hero a costly reaction
## (M5: Shield, `ServerMessage.ReactionPrompt`), a filigree panel opens beside the creature whose
## blow set it off. REACTION in reaction blue; a cap bar that drains over the offer's `timeoutMs`;
## what happened; what is on offer; and two answers, CAST SHIELD · R and Let it go · Esc.
##
## The server declines on its own clock and Table drops the offer when it does, so a player who
## walks away never stalls the enemy round: the bar here only shows that clock, it does not keep
## one. The answer goes through Table.answer_reaction, and the server decides what it does.
## Opportunity attacks stay automatic and never come here.

const WIDTH := 300
## How far right of the attacker's head the panel sits, at the 1600 board width.
const BESIDE := 40

## What each spell on offer is called on the panel and what it buys. Closed, like the server's.
const OFFERS := {
	"SHIELD": {"verb": "CAST SHIELD", "line": "Shield · +5 AC until your next turn"},
}

var _panel: FiligreePanel
var _label: Label
var _cap_back: ColorRect
var _cap: ColorRect
var _trigger: Label
var _offer: Label
var _take: Button
var _decline: Button
var _offered_at := 0
var _offer_key := {}


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	_build()
	Table.reaction_changed.connect(_refresh)
	Table.combat_changed.connect(_refresh)
	_refresh()


func _build() -> void:
	_panel = FiligreePanel.new()
	_panel.name = "Panel"
	_panel.mouse_filter = MOUSE_FILTER_STOP
	_panel.custom_minimum_size = Vector2(Palette.px(WIDTH), 0)
	add_child(_panel)
	var col := VBoxContainer.new()
	col.name = "Col"
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_theme_constant_override("separation", Palette.px(6))
	_panel.add_child(col)

	_label = _text("Label", ChromeFonts.label(Palette.px(11), 0.3), Palette.px(11), Palette.REACTION)
	_label.text = "REACTION"
	col.add_child(_label)
	_cap_back = ColorRect.new()
	_cap_back.name = "CapBack"
	_cap_back.color = Palette.TRACK
	_cap_back.custom_minimum_size = Vector2(0, 3)
	_cap_back.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_child(_cap_back)
	_cap = ColorRect.new()
	_cap.name = "Cap"
	_cap.color = Palette.REACTION
	_cap.mouse_filter = MOUSE_FILTER_IGNORE
	_cap.set_anchors_and_offsets_preset(PRESET_LEFT_WIDE)
	_cap_back.add_child(_cap)
	_trigger = _text("Trigger", ChromeFonts.narration(), Palette.px(14), Palette.LIGHT_INK)
	_trigger.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_trigger.custom_minimum_size.x = Palette.px(WIDTH - 44)
	col.add_child(_trigger)
	_offer = _text("Offer", ChromeFonts.ui(500), Palette.px(12), Palette.INK)
	col.add_child(_offer)

	var row := HBoxContainer.new()
	row.name = "Answers"
	row.mouse_filter = MOUSE_FILTER_IGNORE
	row.add_theme_constant_override("separation", Palette.px(8))
	col.add_child(row)
	_take = _button("Take", Palette.REACTION, true)
	_take.pressed.connect(func() -> void: Table.answer_reaction(true))
	row.add_child(_take)
	_decline = _button("Decline", Palette.DIM_GOLD, false)
	_decline.text = "Let it go · Esc"
	_decline.pressed.connect(func() -> void: Table.answer_reaction(false))
	row.add_child(_decline)


func _text(node_name: String, font: Font, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	return l


func _button(node_name: String, border: Color, strong: bool) -> Button:
	var b := Button.new()
	b.name = node_name
	b.focus_mode = FOCUS_NONE
	b.add_theme_font_override("font", ChromeFonts.label(Palette.px(11), 0.14) if strong
		else ChromeFonts.ui(500))
	b.add_theme_font_size_override("font_size", Palette.px(11) if strong else Palette.px(12))
	b.add_theme_color_override("font_color", Palette.LIGHT_INK if strong else Palette.MUTED)
	b.add_theme_color_override("font_hover_color", Palette.ACTIVE)
	for state in ["normal", "hover", "pressed"]:
		var style := StyleBoxFlat.new()
		style.bg_color = Palette.fade(border, 0.18 if strong else 0.0) if state == "normal" \
			else Palette.fade(border, 0.3)
		style.border_color = border
		style.set_border_width_all(1)
		style.set_corner_radius_all(2)
		style.content_margin_left = Palette.px(10)
		style.content_margin_right = Palette.px(10)
		style.content_margin_top = Palette.px(5)
		style.content_margin_bottom = Palette.px(5)
		b.add_theme_stylebox_override(state, style)
	return b


## The line that says what happened: "Vessk's blow lands · 15 against your AC 16."
static func trigger_line(prompt: Dictionary) -> String:
	var attacker := Table.entity(String(prompt.get("attackerId", "")))
	var who := String(attacker.get("name", "It")) if not attacker.is_empty() else "It"
	var ac := Table.ac_of(String(prompt.get("reactorId", "")))
	var total := int(prompt.get("attackTotal", 0))
	if ac > 0:
		return "%s's blow lands · %d against your AC %d." % [who, total, ac]
	return "%s's blow lands · %d." % [who, total]


## What is on offer, by the server's spell name; a spell the table does not know reads plainly.
static func offer_of(prompt: Dictionary) -> Dictionary:
	var spell := String(prompt.get("spell", ""))
	if OFFERS.has(spell):
		return OFFERS[spell]
	var called := spell.replace("_", " ")
	return {"verb": "CAST %s" % called, "line": called.capitalize()}


## How much of the cap is left, 1 to 0, over the offer's timeoutMs.
static func cap_left(now_ms: int, offered_at: int, timeout_ms: int) -> float:
	return clampf(1.0 - float(now_ms - offered_at) / float(maxi(timeout_ms, 1)), 0.0, 1.0)


func _refresh() -> void:
	var prompt := Table.reaction
	visible = not prompt.is_empty()
	if prompt.is_empty():
		_offer_key = {}
		set_process(false)
		return
	if prompt != _offer_key:
		_offer_key = prompt
		_offered_at = Time.get_ticks_msec()
	var offer := offer_of(prompt)
	_trigger.text = trigger_line(prompt)
	_offer.text = String(offer["line"])
	_take.text = "%s · R" % String(offer["verb"])
	set_process(true)
	_process(0.0)


func _process(_delta: float) -> void:
	var prompt := Table.reaction
	if prompt.is_empty():
		set_process(false)
		return
	_cap.anchor_right = cap_left(Time.get_ticks_msec(), _offered_at,
		int(prompt.get("timeoutMs", 8000)))
	_cap.offset_right = 0.0
	_place(String(prompt.get("attackerId", "")))


## Beside the creature that set it off, kept on screen.
func _place(attacker_id: String) -> void:
	_panel.size = _panel.get_combined_minimum_size()
	var world := get_node_or_null("%WorldView/SubViewport/World")
	var at := size * 0.5
	if world != null and world.has_method("entity_screen_point") and not attacker_id.is_empty():
		var head: Vector2 = world.entity_screen_point(attacker_id)
		if head != Vector2.ZERO:
			at = head + Vector2(Palette.px(BESIDE), -_panel.size.y * 0.5)
	var most := size - _panel.size - Vector2.ONE * Palette.px(18)
	_panel.position = Vector2(clampf(at.x, Palette.px(18), maxf(most.x, Palette.px(18))),
		clampf(at.y, Palette.px(92), maxf(most.y, Palette.px(92)))).round()


func _unhandled_key_input(event: InputEvent) -> void:
	if not visible or Table.reaction.is_empty() or not (event is InputEventKey) \
			or not event.pressed or event.echo:
		return
	var key := (event as InputEventKey).keycode
	if key == KEY_R:
		Table.answer_reaction(true)
		get_viewport().set_input_as_handled()
	elif key == KEY_ESCAPE:
		Table.answer_reaction(false)
		get_viewport().set_input_as_handled()
