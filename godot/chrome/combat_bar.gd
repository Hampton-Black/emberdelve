extends Control

## Combat chrome: who is up, what is left of their turn, and how to end it.
##
## Reads the server's CombatView and displays it. Nothing here decides whose turn it is or
## whether a button should work — movementRemaining and actionAvailable arrive already decided.
##
## Draws from [member Table.combat_beat], never from scene.combat, because the bar outlives
## the fight and has to keep names and initiative totals while it dissolves.
##
## Timed from opened_at rather than from a frame-zero clock, so a mid-fight reconnect
## backdates past the ceremony and the bar appears already assembled. Chip delays are
## [member Sfx.CHIP_DELAY_MS] / [member Sfx.CHIP_STAGGER_MS] — the same numbers the sting
## uses, so the two rhythms interleave instead of colliding.
##
## Chips live on this node (over the playfield). The verbs live on %CombatVerbs in the action bar
## when that host exists; isolation tests host them here.
##
## The verbs are slots in a two-by-ten grid, one grid per tab (chrome spec §6.7): the tab comes
## from the client's ActionTabs table, and each slot carries its icon, a hotkey on the first row,
## a diamond for a bonus action and the uses left. Each is lit or dim from `CombatView.actions` and
## nothing else; End Turn is the round button beside the grid. Attack and Move stay
## indicators — the board is where you aim them. Shove opens KNOCK DOWN and PUSH; with one foe
## it can reach, picking a way sends it, otherwise the next click on a foe does.

const BAR_IN_DELAY_MS := 120
const BAR_IN_MS := 200
const CHIP_IN_MS := 260
const CHROME_DELAY_MS := 760
const CHROME_IN_MS := 320

const INK := Palette.INK
const YOURS := Palette.YOURS
const THEIRS := Palette.THEIRS

var _font: SystemFont
var _row: HBoxContainer
var _round: Label
var _round_col: VBoxContainer
var _word: HBoxContainer
var _track: HBoxContainer
var _attack: Button
var _shove: Button
var _dash: Button
var _disengage: Button
var _dodge: Button
var _grapple: Button
var _escape: Button
var _release: Button
var _surge: Button
var _shoot: Button
var _second_wind: Button
var _steady_aim: Button
var _cunning_dash: Button
var _cunning_disengage: Button
var _knock_down: Button
var _push: Button
var _potion: Button
var _move: Button
var _stand: Button
var _end: Button
var _controls: VBoxContainer
var _shove_ways: HBoxContainer
var _cast: Button
var _turn_undead: Button
var _preserve_life: Button
## The spells on offer, one button each, rebuilt from CombatView.spells while open.
var _spell_row: HFlowContainer
var _spells_open := false
## Shield, asked on the enemy's turn: lives on the chip row, which is the part still showing.
var _prompt: HBoxContainer
var _prompt_text: Label
## Whether KNOCK DOWN and PUSH are showing. A view state, like a hover: the choice itself goes
## to Table.shove_mode once it is made.
var _shove_open := false
## The tab the player is looking at, and its strip and grids (spec §6.7).
var _tab := ActionTabs.Tab.COMMON
var _tabs: HBoxContainer
var _grids := {}

## The grid is two rows of ten (spec §6.7).
const SLOT_COUNT := 20
const SLOT_COLUMNS := 10


func chip_delay(which: int) -> int:
	return Sfx.CHIP_DELAY_MS + which * Sfx.CHIP_STAGGER_MS


## 0 before [param delay_ms], 1 after delay+duration. A backdated [param opened_at] jumps
## this to 1, which is how a reconnect skips the drums.
func arrival(now_ms: int, opened_at: int, delay_ms: int, duration_ms: int) -> float:
	var elapsed := now_ms - opened_at
	if elapsed <= delay_ms:
		return 0.0
	if elapsed >= delay_ms + duration_ms:
		return 1.0
	return float(elapsed - delay_ms) / float(maxi(duration_ms, 1))


func allegiance_color(is_player: bool) -> Color:
	return YOURS if is_player else THEIRS


func hp_fraction(hp: int, max_hp: int) -> float:
	return clampf(float(hp) / float(maxi(max_hp, 1)), 0.0, 1.0)


func _verbs_host() -> Control:
	var host := get_node_or_null("%CombatVerbs") as Control
	return host if host != null else self


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	_font = SystemFont.new()
	_font.font_names = PackedStringArray(["Menlo", "Monaco", "Courier New", "monospace"])
	_build()
	Table.combat_changed.connect(_redraw)
	Table.scene_changed.connect(_redraw)
	Table.transcript_changed.connect(_redraw)
	Table.started_changed.connect(_redraw)
	Table.errored.connect(func(_m: String) -> void: _redraw())
	Table.shove_changed.connect(_redraw)
	Table.reaction_changed.connect(_redraw)
	_redraw()


func _build() -> void:
	# Artboard 7: the cards sit in one filigree plate at top centre, which grows to hold them.
	var plate := FiligreePanel.new()
	plate.name = "Plate"
	plate.mouse_filter = MOUSE_FILTER_IGNORE
	plate.set_anchors_preset(PRESET_CENTER_TOP)
	plate.grow_horizontal = GROW_DIRECTION_BOTH
	add_child(plate)
	_row = HBoxContainer.new()
	_row.name = "Row"
	_row.mouse_filter = MOUSE_FILTER_IGNORE
	_row.add_theme_constant_override("separation", Palette.px(12))
	plate.add_child(_row)
	_build_word()

	# ROUND over the number, the way the board sets it.
	_round_col = VBoxContainer.new()
	_round_col.name = "RoundColumn"
	_round_col.mouse_filter = MOUSE_FILTER_IGNORE
	_round_col.alignment = BoxContainer.ALIGNMENT_CENTER
	_round_col.add_theme_constant_override("separation", 0)
	_row.add_child(_round_col)
	var round_word := Label.new()
	round_word.name = "RoundWord"
	round_word.text = "ROUND"
	round_word.mouse_filter = MOUSE_FILTER_IGNORE
	round_word.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	round_word.add_theme_font_override("font", ChromeFonts.label(Palette.px(10), 0.3))
	round_word.add_theme_font_size_override("font_size", Palette.px(10))
	round_word.add_theme_color_override("font_color", Palette.LABEL)
	_round_col.add_child(round_word)
	_round = Label.new()
	_round.name = "Round"
	_round.mouse_filter = MOUSE_FILTER_IGNORE
	_round.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_round.add_theme_font_override("font", ChromeFonts.label(Palette.px(26), 0.0))
	_round.add_theme_font_size_override("font_size", Palette.px(26))
	_round.add_theme_color_override("font_color", Palette.GOLD)
	_round_col.add_child(_round)

	_prompt = HBoxContainer.new()
	_prompt.name = "ReactionPrompt"
	_prompt.mouse_filter = MOUSE_FILTER_IGNORE
	_prompt.add_theme_constant_override("separation", 6)
	_prompt.visible = false
	_prompt_text = _label("PromptText", 11)
	_prompt_text.add_theme_color_override("font_color", Palette.ACTIVE)
	_prompt.add_child(_prompt_text)
	var take := _verb("TakeShield", "SHIELD")
	take.pressed.connect(func() -> void: Table.answer_reaction(true))
	_prompt.add_child(take)
	var decline := _verb("DeclineShield", "TAKE THE HIT")
	decline.pressed.connect(func() -> void: Table.answer_reaction(false))
	_prompt.add_child(decline)

	_track = HBoxContainer.new()
	_track.name = "Track"
	_track.mouse_filter = MOUSE_FILTER_IGNORE
	_track.add_theme_constant_override("separation", Palette.px(6))
	_track.size_flags_horizontal = SIZE_EXPAND_FILL
	_track.alignment = BoxContainer.ALIGNMENT_CENTER
	_row.add_child(_track)
	_row.add_child(_prompt)

	_controls = VBoxContainer.new()
	_controls.name = "Controls"
	_controls.mouse_filter = MOUSE_FILTER_IGNORE
	_controls.add_theme_constant_override("separation", 8)
	_controls.size_flags_horizontal = SIZE_EXPAND_FILL
	_controls.size_flags_vertical = SIZE_EXPAND_FILL
	_verbs_host().add_child(_controls)
	if _verbs_host() != self:
		# The host is a plain Control in the action bar: fill it, or the rows wrap at its minimum.
		_controls.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
		_controls.grow_vertical = GROW_DIRECTION_BEGIN
		_controls.alignment = BoxContainer.ALIGNMENT_END

	# Choices an armed verb opens sit above the grid; the controls grow upward to hold them, so
	# the grid never moves under the pointer.
	_spell_row = HFlowContainer.new()
	_spell_row.name = "SpellRow"
	_spell_row.mouse_filter = MOUSE_FILTER_IGNORE
	_spell_row.add_theme_constant_override("h_separation", 6)
	_spell_row.add_theme_constant_override("v_separation", 6)
	_spell_row.visible = false
	_controls.add_child(_spell_row)

	_shove_ways = HBoxContainer.new()
	_shove_ways.name = "ShoveWays"
	_shove_ways.mouse_filter = MOUSE_FILTER_IGNORE
	_shove_ways.add_theme_constant_override("separation", 6)
	_shove_ways.visible = false
	_controls.add_child(_shove_ways)
	_knock_down = _verb("KnockDown", "KNOCK DOWN")
	_knock_down.pressed.connect(func() -> void: _choose_shove("KNOCK_DOWN"))
	_shove_ways.add_child(_knock_down)
	_push = _verb("Push", "PUSH")
	_push.pressed.connect(func() -> void: _choose_shove("PUSH"))
	_shove_ways.add_child(_push)

	_build_tabs()

	_attack = _slot("Attack", "ATTACK", "ATTACK")
	_shoot = _slot("Shoot", "SHOOT", "SHOOT")
	_shoot.pressed.connect(_choose_shoot)
	_shove = _slot("Shove", "SHOVE", "SHOVE")
	_shove.pressed.connect(_toggle_shove)
	_grapple = _slot("Grapple", "GRAPPLE", "GRAPPLE")
	_grapple.pressed.connect(_choose_grapple)
	_dash = _slot_sends("Dash", "DASH", "DASH")
	_disengage = _slot_sends("Disengage", "DISENGAGE", "DISENGAGE")
	_dodge = _slot_sends("Dodge", "DODGE", "DODGE")
	_move = _slot("Move", "MOVE", "MOVE")
	_stand = _slot_sends("Stand", "STAND", "STAND")
	_escape = _slot_sends("Escape", "ESCAPE", "ESCAPE")
	_release = _slot_sends("Release", "LET GO", "RELEASE")
	_second_wind = _slot_sends("SecondWind", "SECOND WIND", "SECOND_WIND")
	_second_wind.visible = false
	_surge = _slot_sends("ActionSurge", "ACTION SURGE", "ACTION_SURGE")
	_steady_aim = _slot_sends("SteadyAim", "STEADY AIM", "STEADY_AIM")
	_steady_aim.visible = false
	_cunning_dash = _slot_sends("CunningDash", "CUNNING DASH", "CUNNING_DASH")
	_cunning_dash.visible = false
	_cunning_disengage = _slot_sends("CunningDisengage", "CUNNING DISENGAGE", "CUNNING_DISENGAGE")
	_cunning_disengage.visible = false
	_cast = _slot("Cast", "CAST", "CAST")
	_cast.pressed.connect(_toggle_spells)
	_cast.visible = false
	_turn_undead = _slot_sends("TurnUndead", "TURN UNDEAD", "TURN_UNDEAD")
	_turn_undead.visible = false
	_preserve_life = _slot_sends("PreserveLife", "PRESERVE LIFE", "PRESERVE_LIFE")
	_preserve_life.visible = false
	_potion = _slot_sends("Potion", "POTION", "POTION")
	for tab in ActionTabs.SHOWN:
		var grid := _grid(tab)
		for i in SLOT_COUNT:
			var well := SlotWell.new(Palette.px(42))
			well.name = "Well%d" % i
			grid.add_child(well)

	_end = _verb("EndTurn", "END TURN")
	_end.add_theme_color_override("font_color", Palette.THEIRS_TEXT)
	_end.add_theme_color_override("font_hover_color", Palette.THEIRS_TEXT)
	_end.add_theme_color_override("font_disabled_color", Palette.THEIRS_TEXT)
	_end.add_theme_stylebox_override("normal", _btn_style(Palette.SLOT_BOTTOM, Palette.THEIRS))
	_end.add_theme_stylebox_override("hover", _btn_style(Palette.SLOT_TOP, Palette.THEIRS))
	_end.add_theme_stylebox_override("pressed", _btn_style(Palette.SLOT_BOTTOM, Palette.THEIRS))
	_end.add_theme_stylebox_override("disabled", _btn_style(Palette.SLOT_BOTTOM, Palette.THEIRS))
	_end.pressed.connect(_end_turn)
	# Artboard 7: a round button at the action bar's right end, when the chrome gives it a place.
	var end_host := get_node_or_null("%EndTurnHost") as Control
	if end_host != null:
		var round_end := _btn_style(Palette.SLOT_BOTTOM, Palette.GOLD)
		round_end.set_corner_radius_all(Palette.px(47))
		round_end.set_border_width_all(2)
		var side := Palette.px(78)
		_end.custom_minimum_size = Vector2(side, side)
		_end.size_flags_horizontal = SIZE_SHRINK_CENTER
		_end.add_theme_font_override("font", ChromeFonts.label(Palette.px(11), 0.1))
		_end.add_theme_font_size_override("font_size", Palette.px(11))
		_end.add_theme_color_override("font_color", Palette.LABEL)
		_end.add_theme_color_override("font_hover_color", Palette.ACTIVE)
		_end.add_theme_color_override("font_disabled_color", Palette.MUTED)
		for state in ["normal", "pressed", "disabled"]:
			_end.add_theme_stylebox_override(state, round_end)
		var lit := round_end.duplicate() as StyleBoxFlat
		lit.border_color = Palette.ACTIVE
		_end.add_theme_stylebox_override("hover", lit)
		_end.autowrap_mode = TextServer.AUTOWRAP_WORD
		end_host.add_child(_end)
	else:
		_controls.add_child(_end)


func _verb(node_name: String, caption: String) -> Button:
	var btn := Button.new()
	btn.name = node_name
	btn.text = caption
	btn.focus_mode = Control.FOCUS_NONE
	btn.mouse_filter = MOUSE_FILTER_STOP
	btn.size_flags_horizontal = SIZE_EXPAND_FILL
	btn.add_theme_font_override("font", _font)
	btn.add_theme_font_size_override("font_size", 11)
	btn.add_theme_color_override("font_color", INK)
	btn.add_theme_color_override("font_hover_color", Palette.LIGHT_INK)
	btn.add_theme_color_override("font_disabled_color", INK)
	btn.add_theme_stylebox_override("normal", _btn_style(Palette.SLOT_BOTTOM, Palette.DIM_GOLD))
	btn.add_theme_stylebox_override("hover", _btn_style(Palette.SLOT_TOP, Palette.GOLD))
	btn.add_theme_stylebox_override("pressed", _btn_style(Palette.SLOT_BOTTOM, Palette.DIM_GOLD))
	btn.add_theme_stylebox_override("disabled", _btn_style(Palette.SLOT_BOTTOM, Palette.DIM_GOLD))
	return btn


func _label(node_name: String, size_px: int) -> Label:
	var label := Label.new()
	label.name = node_name
	label.add_theme_font_override("font", _font)
	label.add_theme_font_size_override("font_size", size_px)
	label.add_theme_color_override("font_color", INK)
	label.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	label.mouse_filter = MOUSE_FILTER_IGNORE
	return label


func _btn_style(bg: Color, border: Color) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = bg
	style.border_color = border
	style.set_border_width_all(1)
	style.set_corner_radius_all(3)
	style.content_margin_left = 13.0
	style.content_margin_right = 13.0
	style.content_margin_top = 6.0
	style.content_margin_bottom = 6.0
	return style


## "COMBAT" in Cinzel between two gold rules, under the cards (spec §6.6), for the sting only.
func _build_word() -> void:
	_word = HBoxContainer.new()
	_word.name = "CombatWord"
	_word.mouse_filter = MOUSE_FILTER_IGNORE
	_word.alignment = BoxContainer.ALIGNMENT_CENTER
	_word.add_theme_constant_override("separation", Palette.px(22))
	_word.set_anchors_preset(PRESET_CENTER_TOP)
	_word.grow_horizontal = GROW_DIRECTION_BOTH
	_word.position.y = Palette.px(150)
	_word.modulate.a = 0.0
	_word.visible = ChromeFlip.COMBAT_WORD
	add_child(_word)
	for side in ["RuleLeft", "Word", "RuleRight"]:
		if side == "Word":
			var word := Label.new()
			word.name = side
			word.text = "COMBAT"
			word.mouse_filter = MOUSE_FILTER_IGNORE
			word.add_theme_font_override("font", ChromeFonts.label(Palette.px(34), 0.42))
			word.add_theme_font_size_override("font_size", Palette.px(34))
			word.add_theme_color_override("font_color", Palette.LIGHT_INK)
			_word.add_child(word)
		else:
			var rule := ColorRect.new()
			rule.name = side
			rule.color = Palette.fade(Palette.GOLD, 0.55)
			rule.custom_minimum_size = Vector2(Palette.px(130), 1)
			rule.size_flags_vertical = SIZE_SHRINK_CENTER
			rule.mouse_filter = MOUSE_FILTER_IGNORE
			_word.add_child(rule)


## How much of the word shows: in with the bar, out once the chrome has risen and held.
func word_presence(now_ms: int, opened_at: int) -> float:
	var leave := CHROME_DELAY_MS + CHROME_IN_MS + ChromeFlip.WORD_HOLD_MS
	return arrival(now_ms, opened_at, BAR_IN_DELAY_MS, BAR_IN_MS) \
		* (1.0 - arrival(now_ms, opened_at, leave, ChromeFlip.WORD_OUT_MS))


## A turn card (spec §6.7): active yours in gold, active theirs in red, waiting in dim gold.
func _chip_style(active: bool, yours := true, down := false) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Palette.SLOT_TOP if active else Palette.SLOT_BOTTOM
	if down:
		style.border_color = Palette.DISABLED
	elif active:
		style.border_color = Palette.GOLD if yours else Palette.THEIRS
	else:
		style.border_color = Palette.DIM_GOLD
	style.set_border_width_all(2 if active else 1)
	style.set_corner_radius_all(3)
	if active:
		style.shadow_color = Palette.fade(style.border_color, 0.35)
		style.shadow_size = Palette.px(6)
	style.content_margin_left = 6.0
	style.content_margin_right = 6.0
	style.content_margin_top = 4.0
	style.content_margin_bottom = 6.0
	return style


func _redraw() -> void:
	var beat = Table.combat_beat
	var verbs := _verbs_host()
	if beat == null or Table.scene.get("ending") is Dictionary:
		visible = false
		if verbs != self:
			verbs.visible = false
		mouse_filter = MOUSE_FILTER_IGNORE
		set_process(false)
		return
	visible = true
	mouse_filter = MOUSE_FILTER_IGNORE
	_sync(beat)
	_paint()
	set_process(not _settled())


func _settled() -> bool:
	var beat = Table.combat_beat
	if beat == null:
		return true
	var now := Time.get_ticks_msec()
	if beat["closing_at"] != null:
		return arrival(now, int(beat["closing_at"]), 0, Table.COMBAT_CLOSE_MS) >= 1.0
	var last := CHROME_DELAY_MS + CHROME_IN_MS
	if ChromeFlip.COMBAT_WORD:
		last += ChromeFlip.WORD_HOLD_MS + ChromeFlip.WORD_OUT_MS
	return now - int(beat["opened_at"]) >= last


func _process(_delta: float) -> void:
	_paint()
	if _settled():
		set_process(false)


func _sync(beat: Dictionary) -> void:
	var combat: Dictionary = beat["view"]
	var closing: bool = beat["closing_at"] != null
	_round.text = str(int(combat.get("round", 1)))

	var wanted: Array[String] = []
	var order_i := 0
	for combatant in combat.get("order", []):
		var entity_id := String(combatant["entityId"])
		wanted.append(entity_id)
		var chip := _track.get_node_or_null("Chip_%s" % entity_id) as Control
		if chip == null:
			chip = _make_chip(combatant)
			_track.add_child(chip)
			_track.move_child(chip, order_i)
		_fill_chip(chip, combatant, String(combat.get("activeId", "")), closing)
		order_i += 1
	for child in _track.get_children():
		var entity_id := String(child.name).trim_prefix("Chip_")
		if not wanted.has(entity_id):
			child.queue_free()

	var active := Table.entity(String(combat.get("activeId", "")))
	var yours := (not active.is_empty() and bool(active["isPlayerControlled"])) and not closing
	_show_prompt()
	_attack.visible = yours
	_move.visible = yours
	_end.visible = yours
	if not yours:
		_shove_open = false
		_shove_ways.visible = false
		_stand.visible = false
		_escape.visible = false
		_release.visible = false
		for feature in [_shoot, _surge, _second_wind, _steady_aim, _cunning_dash,
				_cunning_disengage, _cast, _turn_undead, _preserve_life]:
			feature.visible = false
		_spells_open = false
		_spell_row.visible = false
	var verbs := _verbs_host()
	if verbs != self:
		verbs.visible = yours
	if yours:
		var squares := int(combat.get("movementRemaining", 0))
		_move.modulate.a = 1.0 if squares > 0 else 0.32
		var attack_ready := bool(combat.get("actionAvailable", false))
		_attack.modulate.a = 1.0 if attack_ready else 0.32
		var offered := offered_verbs(combat)
		_light(_shove, offered.has("SHOVE"))
		_light(_dash, offered.has("DASH"))
		_light(_disengage, offered.has("DISENGAGE"))
		_light(_dodge, offered.has("DODGE"))
		_light(_potion, offered.has("POTION"))
		_light(_stand, offered.has("STAND"))
		_stand.visible = offered.has("STAND")
		_light(_grapple, offered.has("GRAPPLE"))
		_mark_armed(_grapple, Table.shove_mode == "GRAPPLE")
		# Only there when they mean something: held, or holding.
		_light(_escape, offered.has("ESCAPE"))
		_escape.visible = offered.has("ESCAPE")
		_light(_release, offered.has("RELEASE"))
		_release.visible = offered.has("RELEASE")
		_show_features(combat, offered)
		_show_spells(combat, offered)
		# Only for a hero with a bow, and lit when someone is in range and in sight.
		_shoot.visible = offered.has("SHOOT") or not combat.get("rangedTargets", []).is_empty() \
			or Table.shove_mode == "SHOOT"
		_light(_shoot, offered.has("SHOOT"))
		_mark_armed(_shoot, Table.shove_mode == "SHOOT")
		if not offered.has("SHOVE"):
			_shove_open = false
		_shove_ways.visible = _shove_open
		_light(_knock_down, _shove_open)
		_light(_push, _shove_open and not combat.get("pushTargets", []).is_empty())
		_mark_armed(_knock_down, Table.shove_mode == "KNOCK_DOWN")
		_mark_armed(_push, Table.shove_mode == "PUSH")
		_end.disabled = Table.awaiting_dm
		_end.text = "…" if Table.awaiting_dm else "END TURN"
		_end.modulate.a = 0.35 if Table.awaiting_dm else 1.0
	_layout_slots()


## The card's size at the 1920 base: the board's 84 × 104 at 1600, wide enough for a name in
## Cinzel.
const CARD_SIZE := Vector2(100, 116)


func _make_chip(combatant: Dictionary) -> Control:
	# The card, with the ember point under it; the point keeps its place when unlit, so the row
	# never shifts as the turn moves.
	var chip := VBoxContainer.new()
	chip.name = "Chip_%s" % String(combatant["entityId"])
	chip.mouse_filter = MOUSE_FILTER_IGNORE
	chip.add_theme_constant_override("separation", 3)
	var panel := PanelContainer.new()
	panel.name = "Card"
	panel.mouse_filter = MOUSE_FILTER_IGNORE
	panel.custom_minimum_size = CARD_SIZE
	chip.add_child(panel)
	panel.add_theme_stylebox_override("panel", _chip_style(false))

	var col := VBoxContainer.new()
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.alignment = BoxContainer.ALIGNMENT_CENTER
	col.add_theme_constant_override("separation", 4)
	panel.add_child(col)

	# Initiative large, the name small under it, then the allegiance bar.
	var init_l := Label.new()
	init_l.name = "Initiative"
	init_l.mouse_filter = MOUSE_FILTER_IGNORE
	init_l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	init_l.add_theme_font_override("font", ChromeFonts.label(Palette.px(28), 0.0))
	init_l.add_theme_font_size_override("font_size", Palette.px(28))
	init_l.add_theme_color_override("font_color", Palette.LIGHT_INK)
	init_l.text = str(int(combatant["initiative"]))
	col.add_child(init_l)

	var name_l := Label.new()
	name_l.name = "Name"
	name_l.mouse_filter = MOUSE_FILTER_IGNORE
	name_l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	name_l.text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
	name_l.clip_text = true
	name_l.uppercase = true
	name_l.add_theme_font_override("font", ChromeFonts.label(Palette.px(10), 0.1))
	name_l.add_theme_font_size_override("font_size", Palette.px(10))
	name_l.add_theme_color_override("font_color", INK)
	name_l.text = String(combatant["name"])
	col.add_child(name_l)

	var hp_back := ColorRect.new()
	hp_back.name = "HpBack"
	hp_back.color = Palette.TRACK
	hp_back.custom_minimum_size = Vector2(CARD_SIZE.x - 22.0, 4)
	hp_back.size_flags_horizontal = SIZE_SHRINK_CENTER
	hp_back.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_child(hp_back)

	var hp_fill := ColorRect.new()
	hp_fill.name = "HpFill"
	hp_fill.mouse_filter = MOUSE_FILTER_IGNORE
	hp_fill.set_anchors_and_offsets_preset(PRESET_LEFT_WIDE)
	hp_back.add_child(hp_fill)

	# The ember point under the active card on the hero's turn.
	var point := ChromeDiamond.new(Palette.px(10), Palette.EMBER)
	point.name = "Point"
	point.modulate.a = 0.0
	point.size_flags_horizontal = SIZE_SHRINK_CENTER
	chip.add_child(point)
	return chip


func _fill_chip(chip: Control, combatant: Dictionary, active_id: String, _closing: bool) -> void:
	var entity_id := String(combatant["entityId"])
	var body := Table.entity(entity_id)
	var down := not body.is_empty() and int(body["hp"]) <= 0
	var is_up := entity_id == active_id
	var yours := bool(combatant.get("isPlayerControlled", false))
	if not body.is_empty():
		yours = bool(body["isPlayerControlled"])
	var card := chip.get_node_or_null("Card") as PanelContainer
	if card != null:
		card.add_theme_stylebox_override("panel", _chip_style(is_up, yours, down))
	var name_l: Label = chip.find_child("Name", true, false)
	if name_l != null:
		name_l.text = String(combatant["name"])
		var tint := Palette.ACTIVE if is_up and yours else INK
		name_l.add_theme_color_override("font_color", Palette.MUTED if down else tint)
	var init_l: Label = chip.find_child("Initiative", true, false)
	if init_l != null:
		init_l.text = str(int(combatant["initiative"]))
		var big := Palette.GOLD if is_up and yours else Palette.LIGHT_INK
		init_l.add_theme_color_override("font_color", Palette.MUTED if down else big)
	var point := chip.get_node_or_null("Point") as Control
	if point != null:
		point.modulate.a = 1.0 if is_up and yours and not down else 0.0
	chip.set_meta("resting", 0.3 if down else (1.0 if is_up else 0.62))
	chip.set_meta("down", down)

	var fill: ColorRect = chip.find_child("HpFill", true, false)
	var back: ColorRect = chip.find_child("HpBack", true, false)
	if fill != null and back != null:
		var hp := int(body.get("hp", 1))
		var max_hp := int(body.get("maxHp", 1))
		var fraction := hp_fraction(hp, max_hp)
		fill.color = allegiance_color(yours)
		fill.anchor_right = fraction
		fill.offset_right = 0.0
		back.visible = not down


func _paint() -> void:
	var beat = Table.combat_beat
	if beat == null:
		return
	var now := Time.get_ticks_msec()
	var bar_t: float
	var chrome_t: float
	var opened := int(beat["opened_at"])
	if beat["closing_at"] != null:
		bar_t = 1.0 - arrival(now, int(beat["closing_at"]), 0, Table.COMBAT_CLOSE_MS)
		chrome_t = 1.0
	else:
		bar_t = arrival(now, opened, BAR_IN_DELAY_MS, BAR_IN_MS)
		chrome_t = arrival(now, opened, CHROME_DELAY_MS, CHROME_IN_MS)

	modulate.a = bar_t
	_round_col.modulate.a = chrome_t
	_word.modulate.a = 0.0 if beat["closing_at"] != null else word_presence(now, opened)
	_controls.modulate.a = chrome_t
	var verbs := _verbs_host()
	if verbs != self:
		verbs.modulate.a = bar_t

	var i := 0
	for combatant in beat["view"].get("order", []):
		var chip := _track.get_node_or_null("Chip_%s" % String(combatant["entityId"])) as Control
		if chip != null:
			var land := 1.0 if beat["closing_at"] != null \
				else arrival(now, opened, chip_delay(i), CHIP_IN_MS)
			chip.modulate.a = land * float(chip.get_meta("resting", 1.0))
		i += 1


## The verbs the server offers this turn, as strings. Empty when the view carries none.
func offered_verbs(combat: Dictionary) -> Array[String]:
	var out: Array[String] = []
	for verb in combat.get("actions", []):
		out.append(String(verb))
	return out


func _light(btn: Button, on: bool) -> void:
	btn.modulate.a = 1.0 if on else 0.32
	btn.disabled = not on or Table.awaiting_dm


func _mark_armed(btn: Button, armed: bool) -> void:
	btn.add_theme_color_override("font_color", Palette.ACTIVE if armed else INK)
	if btn.has_meta("verb"):
		btn.set_meta("armed", armed)
		var tint := Palette.ACTIVE if armed else Palette.LIGHT_INK
		btn.add_theme_color_override("icon_normal_color", tint)
		btn.add_theme_color_override("icon_disabled_color", tint)
		btn.add_theme_stylebox_override("normal",
			_slot_style(Palette.ACTIVE if armed else Palette.DIM_GOLD))


## The active creature, when it is the player's and the bar is free to act for it.
func _actor_id() -> String:
	if Table.awaiting_dm:
		return ""
	var beat = Table.combat_beat
	if beat == null or beat["closing_at"] != null:
		return ""
	var active := Table.entity(String(beat["view"].get("activeId", "")))
	if active.is_empty() or not bool(active.get("isPlayerControlled", false)):
		return ""
	return String(active["id"])


func _offered(verb: String) -> bool:
	var beat = Table.combat_beat
	return beat != null and offered_verbs(beat["view"]).has(verb)


func _send_verb(verb: String) -> void:
	var actor := _actor_id()
	if actor.is_empty() or not _offered(verb):
		return
	match verb:
		"DASH":
			Net.dash(actor)
		"DISENGAGE":
			Net.disengage(actor)
		"DODGE":
			Net.dodge(actor)
		"STAND":
			Net.stand(actor)
		"POTION":
			Net.use_item(actor, "potion")
		"ESCAPE":
			Net.escape(actor)
		"RELEASE":
			Net.release(actor)
		"SECOND_WIND":
			Net.second_wind(actor)
		"ACTION_SURGE":
			Net.action_surge(actor)
		"STEADY_AIM":
			Net.steady_aim(actor)
		"CUNNING_DASH":
			Net.cunning_action(actor, "DASH")
		"CUNNING_DISENGAGE":
			Net.cunning_action(actor, "DISENGAGE")
		"TURN_UNDEAD":
			Net.turn_undead(actor)
		"PRESERVE_LIFE":
			Net.preserve_life(actor)


func _build_tabs() -> void:
	_tabs = HBoxContainer.new()
	_tabs.name = "Tabs"
	_tabs.mouse_filter = MOUSE_FILTER_IGNORE
	_tabs.add_theme_constant_override("separation", Palette.px(14))
	_controls.add_child(_tabs)
	for tab in ActionTabs.SHOWN:
		var btn := Button.new()
		btn.name = "Tab_%d" % tab
		btn.text = ActionTabs.title(tab, "")
		btn.flat = true
		btn.focus_mode = Control.FOCUS_NONE
		btn.mouse_filter = MOUSE_FILTER_STOP
		btn.add_theme_font_override("font", ChromeFonts.label(Palette.px(10), 0.2))
		btn.add_theme_font_size_override("font_size", Palette.px(10))
		var empty := StyleBoxEmpty.new()
		for state in ["normal", "hover", "pressed", "disabled", "focus"]:
			btn.add_theme_stylebox_override(state, empty)
		btn.pressed.connect(select_tab.bind(tab))
		_tabs.add_child(btn)
		var grid := GridContainer.new()
		grid.name = "Slots_%d" % tab
		grid.columns = SLOT_COLUMNS
		grid.mouse_filter = MOUSE_FILTER_IGNORE
		grid.add_theme_constant_override("h_separation", Palette.px(5))
		grid.add_theme_constant_override("v_separation", Palette.px(5))
		_controls.add_child(grid)
		_grids[tab] = grid


func _grid(tab: int) -> GridContainer:
	return _grids[tab]


## A slot in its tab's grid (spec §6.7): the verb's icon, the hotkey in the corner, a diamond for
## a bonus action and the uses left. The caption is the hover line, with what it costs.
func _slot(node_name: String, caption: String, verb: String) -> Button:
	var side := Palette.px(42)
	var btn := Button.new()
	btn.name = node_name
	btn.focus_mode = Control.FOCUS_NONE
	btn.mouse_filter = MOUSE_FILTER_STOP
	btn.custom_minimum_size = Vector2(side, side)
	btn.icon = ActionTabs.ICONS.get(verb)
	btn.icon_alignment = HORIZONTAL_ALIGNMENT_CENTER
	btn.expand_icon = true
	btn.set_meta("verb", verb)
	btn.set_meta("caption", caption)
	btn.tooltip_text = "%s\n%s" % [caption, ActionTabs.cost_of(verb)]
	for state in ["normal", "pressed", "disabled"]:
		btn.add_theme_stylebox_override(state, _slot_style(Palette.DIM_GOLD))
	btn.add_theme_stylebox_override("hover", _slot_style(Palette.GOLD))
	for state in ["icon_normal_color", "icon_pressed_color", "icon_disabled_color"]:
		btn.add_theme_color_override(state, Palette.LIGHT_INK)
	btn.add_theme_color_override("icon_hover_color", Palette.ACTIVE)

	var key := Label.new()
	key.name = "Key"
	key.mouse_filter = MOUSE_FILTER_IGNORE
	key.position = Vector2(6, 3)
	key.add_theme_font_override("font", ChromeFonts.label(Palette.px(9), 0.0))
	key.add_theme_font_size_override("font_size", Palette.px(9))
	key.add_theme_color_override("font_color", Palette.MUTED)
	btn.add_child(key)
	if ActionTabs.BONUS.has(verb):
		var diamond := ChromeDiamond.new(Palette.px(7), Palette.ACTIVE)
		diamond.name = "Bonus"
		diamond.position = Vector2(side - Palette.px(7) - 4, 4)
		btn.add_child(diamond)
	var uses := Label.new()
	uses.name = "Uses"
	uses.mouse_filter = MOUSE_FILTER_IGNORE
	uses.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	uses.size = Vector2(side - 6, Palette.px(13))
	uses.position = Vector2(0, side - Palette.px(13) - 2)
	uses.add_theme_font_override("font", ChromeFonts.ui(700))
	uses.add_theme_font_size_override("font_size", Palette.px(10))
	uses.add_theme_color_override("font_color", Palette.LIGHT_INK)
	uses.visible = false
	btn.add_child(uses)

	_grid(ActionTabs.tab_of(verb)).add_child(btn)
	return btn


func _slot_sends(node_name: String, caption: String, verb: String) -> Button:
	var btn := _slot(node_name, caption, verb)
	btn.pressed.connect(func() -> void: _send_verb(verb))
	return btn


func _slot_style(border: Color) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Palette.SLOT_BOTTOM
	style.border_color = border
	style.set_border_width_all(1)
	style.set_corner_radius_all(3)
	style.set_content_margin_all(Palette.px(9))
	return style


## The uses left on a slot ("2"), or "" when it shows none.
static func slot_uses(btn: Button) -> String:
	var uses := btn.get_node_or_null("Uses") as Label
	return uses.text if uses != null and uses.visible else ""


func _set_uses(btn: Button, uses: String) -> void:
	var label := btn.get_node("Uses") as Label
	label.text = uses
	label.visible = uses != ""


## Show [param tab]'s grid. A tab with nothing in it cannot be chosen.
func select_tab(tab: int) -> void:
	_tab = tab
	_layout_slots()


func current_tab() -> int:
	return _tab


## How many slots of [param tab] are showing.
func shown_in(tab: int) -> int:
	var n := 0
	for child in _grid(tab).get_children():
		if child is Button and child.visible:
			n += 1
	return n


## Files the slots: one grid shows, its tab strip lit; empty wells pad it to twenty; the first row
## carries the hotkeys 1 to 0. A tab whose slots are all hidden leaves the strip.
func _layout_slots() -> void:
	if _grids.is_empty():
		return
	if _tab != ActionTabs.Tab.COMMON and shown_in(_tab) == 0:
		_tab = ActionTabs.Tab.COMMON
	var hero := _hero_kind()
	for tab in ActionTabs.SHOWN:
		var grid := _grid(tab)
		grid.visible = tab == _tab
		var strip := _tabs.get_node("Tab_%d" % tab) as Button
		strip.text = ActionTabs.title(tab, hero)
		strip.visible = tab == ActionTabs.Tab.COMMON or shown_in(tab) > 0
		var lit := Palette.ACTIVE if tab == _tab else Palette.MUTED
		for state in ["font_color", "font_pressed_color", "font_disabled_color"]:
			strip.add_theme_color_override(state, lit)
		strip.add_theme_color_override("font_hover_color", Palette.ACTIVE)
		var index := 0
		var wells := SLOT_COUNT - shown_in(tab)
		for child in grid.get_children():
			if child is Button:
				if child.visible:
					(child.get_node("Key") as Label).text = ActionTabs.hotkey(index)
					index += 1
			else:
				child.visible = wells > 0
				if wells > 0:
					wells -= 1


func _hero_kind() -> String:
	var beat = Table.combat_beat
	if beat == null:
		return ""
	var active := Table.entity(String(beat["view"].get("activeId", "")))
	if not active.is_empty() and bool(active.get("isPlayerControlled", false)):
		return String(active.get("kind", ""))
	for member in Table.scene.get("entities", []):
		if bool(member.get("isPlayerControlled", false)):
			return String(member.get("kind", ""))
	return ""


## The slot a hotkey names in the grid that is showing: "1" is the first, "0" the tenth.
func slot_for_key(key: String) -> Button:
	if _grids.is_empty() or key.length() != 1 or not key.is_valid_int():
		return null
	var want := (int(key) + 9) % 10
	var index := 0
	for child in _grid(_tab).get_children():
		if child is Button and child.visible:
			if index == want:
				return child
			index += 1
	return null


func _unhandled_key_input(event: InputEvent) -> void:
	var key := event as InputEventKey
	if key == null or not key.pressed or key.echo or not visible:
		return
	var verbs := _verbs_host()
	if not verbs.visible:
		return
	var btn := slot_for_key(char(key.unicode)) if key.unicode > 0 else null
	if btn != null and not btn.disabled:
		btn.pressed.emit()
		get_viewport().set_input_as_handled()


## Class features (M5 phase 3a). A counted one shows while the hero has it, lit when offered and
## carrying its count; the rest show only when offered, which is only for a hero who has them.
func _show_features(combat: Dictionary, offered: Array[String]) -> void:
	var uses: Dictionary = combat.get("featureUses", {})
	_counted(_second_wind, "SECOND WIND", "SECOND_WIND", uses, offered)
	_counted(_surge, "ACTION SURGE", "ACTION_SURGE", uses, offered)
	for pair in [[_steady_aim, "STEADY_AIM"], [_cunning_dash, "CUNNING_DASH"],
			[_cunning_disengage, "CUNNING_DISENGAGE"]]:
		var btn: Button = pair[0]
		btn.visible = offered.has(pair[1])
		_light(btn, offered.has(pair[1]))


func _counted(btn: Button, text: String, verb: String, uses: Dictionary,
		offered: Array[String]) -> void:
	btn.visible = uses.has(verb)
	_set_uses(btn, str(int(uses[verb])) if btn.visible else "")
	btn.tooltip_text = "%s ×%d\n%s" % [text, int(uses.get(verb, 0)), ActionTabs.cost_of(verb)]
	_light(btn, offered.has(verb))


## The prompt shows while a reaction waits on the player, on anyone's turn.
func _show_prompt() -> void:
	var prompt := Table.reaction
	_prompt.visible = not prompt.is_empty()
	if prompt.is_empty():
		return
	var attacker := Table.entity(String(prompt.get("attackerId", "")))
	var who := String(attacker.get("name", "It")) if not attacker.is_empty() else "It"
	_prompt_text.text = "%s HITS · %d — SHIELD (+5 AC) TURNS IT?" % [who.to_upper(),
		int(prompt.get("attackTotal", 0))]


## Cast (M5 phase 3b): shown for a caster, lit when a spell is on offer. Channel Divinity's two
## show while the cleric has uses left in the pool, lit only when they would do something.
func _show_spells(combat: Dictionary, offered: Array[String]) -> void:
	var slots: Dictionary = combat.get("spellSlots", {})
	var options: Array = combat.get("spells", [])
	_cast.visible = not slots.is_empty() or not options.is_empty()
	_light(_cast, offered.has("CAST"))
	_cast.tooltip_text = "CAST" + slot_caption(slots) + "\n" + ActionTabs.cost_of("CAST")
	var left_slots := 0
	for level in slots:
		left_slots += int(slots[level])
	_set_uses(_cast, str(left_slots) if not slots.is_empty() else "")
	if not offered.has("CAST"):
		_spells_open = false
	_mark_armed(_cast, _spells_open or Table.shove_mode.begins_with("CAST:")
		or Table.shove_mode.begins_with("AREA:"))
	_spell_row.visible = _spells_open
	_fill_spells(options)
	var uses: Dictionary = combat.get("featureUses", {})
	var divinity := uses.has("CHANNEL_DIVINITY")
	var left := int(uses.get("CHANNEL_DIVINITY", 0))
	for pair in [[_turn_undead, "TURN UNDEAD", "TURN_UNDEAD"],
			[_preserve_life, "PRESERVE LIFE", "PRESERVE_LIFE"]]:
		var btn: Button = pair[0]
		btn.visible = divinity
		_set_uses(btn, str(left) if divinity else "")
		btn.tooltip_text = "%s ×%d\n%s" % [pair[1], left, ActionTabs.cost_of(pair[2])]
		_light(btn, offered.has(pair[2]))


## " · 1st ×3 2nd ×2" for the slots left, or "" for a caster with none to show.
static func slot_caption(slots: Dictionary) -> String:
	var levels := slots.keys()
	levels.sort_custom(func(a, b) -> bool: return int(a) < int(b))
	var parts: Array[String] = []
	for level in levels:
		parts.append("%s ×%d" % [ordinal(int(level)), int(slots[level])])
	return "" if parts.is_empty() else " · " + " ".join(parts)


static func ordinal(n: int) -> String:
	match n:
		1:
			return "1st"
		2:
			return "2nd"
		3:
			return "3rd"
	return "%dth" % n


## "FIRE BOLT", "HEALING WORD · BONUS", "MAGIC MISSILE · 1st".
static func spell_caption(option: Dictionary) -> String:
	var words := String(option.get("spell", "")).replace("_", " ")
	var level := int(option.get("slotLevel", 0))
	return words + ("" if level == 0 else " · " + ordinal(level))


func _fill_spells(options: Array) -> void:
	var wanted: Array[String] = []
	for option in options:
		var spell := String(option.get("spell", ""))
		wanted.append("Spell_" + spell)
		var btn := _spell_row.get_node_or_null("Spell_" + spell) as Button
		if btn == null:
			btn = _verb("Spell_" + spell, "")
			btn.add_theme_font_size_override("font_size", 10)
			btn.pressed.connect(_choose_spell.bind(spell))
			_spell_row.add_child(btn)
		btn.text = spell_caption(option)
		_light(btn, _spells_open)
		_mark_armed(btn, Table.shove_mode == "CAST:" + spell or Table.shove_mode == "AREA:" + spell)
	for child in _spell_row.get_children():
		if not wanted.has(String(child.name)):
			_spell_row.remove_child(child)
			child.queue_free()


func _toggle_spells() -> void:
	if _actor_id().is_empty() or not _offered("CAST"):
		return
	_spells_open = not _spells_open
	if not _spells_open:
		Table.disarm_shove()
	_redraw()


## Picking a spell: an area spell asks where it can go and arms the board; a spell with one
## creature it can reach goes at once; with more, the next click on one of them sends it.
func _choose_spell(spell: String) -> void:
	var actor := _actor_id()
	if actor.is_empty() or not _offered("CAST"):
		return
	var option := {}
	for candidate in Table.combat_beat["view"].get("spells", []):
		if String(candidate.get("spell", "")) == spell:
			option = candidate
	if option.is_empty():
		return
	if bool(option.get("area", false)):
		if Table.shove_mode == "AREA:" + spell:
			Table.disarm_shove()
			return
		Table.arm_shove("AREA:" + spell)
		Net.request_footprints(actor, spell)
		return
	var targets: Array = option.get("targets", [])
	if targets.size() == 1:
		_spells_open = false
		Table.disarm_shove()
		Net.cast(actor, spell, String(targets[0]))
		_redraw()
		return
	Table.arm_shove("" if Table.shove_mode == "CAST:" + spell else "CAST:" + spell)


func _toggle_shove() -> void:
	if _actor_id().is_empty() or not _offered("SHOVE"):
		return
	_shove_open = not _shove_open
	if not _shove_open:
		Table.disarm_shove()
	_redraw()


## With one foe the way fits, the choice is the shove. Otherwise it arms the board.
func _choose_shove(way: String) -> void:
	var actor := _actor_id()
	if actor.is_empty() or not _offered("SHOVE"):
		return
	var view: Dictionary = Table.combat_beat["view"]
	var candidates: Array = view.get("pushTargets", []) if way == "PUSH" \
		else view.get("legalTargets", [])
	if candidates.is_empty():
		return
	if candidates.size() == 1:
		_shove_open = false
		Table.disarm_shove()
		Net.shove(actor, String(candidates[0]), way)
		_redraw()
		return
	Table.arm_shove(way)


## One foe in reach: the grapple goes. More: it arms the board, as a shove does.
func _choose_grapple() -> void:
	var actor := _actor_id()
	if actor.is_empty() or not _offered("GRAPPLE"):
		return
	var candidates: Array = Table.combat_beat["view"].get("legalTargets", [])
	if candidates.is_empty():
		return
	_shove_open = false
	if candidates.size() == 1:
		Table.disarm_shove()
		Net.grapple(actor, String(candidates[0]))
		_redraw()
		return
	Table.arm_shove("" if Table.shove_mode == "GRAPPLE" else "GRAPPLE")


## Shoot: with one foe in range and in sight, the shot goes; with more, the next click on one
## of them does. Aimed through the same arming as Shove and Grapple.
func _choose_shoot() -> void:
	var actor := _actor_id()
	if actor.is_empty() or not _offered("SHOOT"):
		return
	var candidates: Array = Table.combat_beat["view"].get("rangedTargets", [])
	if candidates.is_empty():
		return
	_shove_open = false
	if candidates.size() == 1:
		Table.disarm_shove()
		Net.shoot(actor, String(candidates[0]))
		_redraw()
		return
	Table.arm_shove("" if Table.shove_mode == "SHOOT" else "SHOOT")


func _end_turn() -> void:
	if Table.awaiting_dm:
		return
	var beat = Table.combat_beat
	if beat == null or beat["closing_at"] != null:
		return
	Net.end_turn(String(beat["view"]["activeId"]))
