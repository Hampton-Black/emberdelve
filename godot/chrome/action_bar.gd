@tool
extends FiligreePanel

## The action bar (spec §6.7), bottom centre in a fight. A header with the hero's name, hit points
## and armour class; an economy column with the action, bonus and reaction pips and the feet left
## to move; then the verbs (%CombatVerbs, which combat_bar.gd builds and lights) and End Turn
## (%EndTurnHost, where combat_bar.gd hangs it).
##
## Every number is the server's. The economy is the active combatant's (CombatView), so on the
## enemy's turn the pips read spent, the move line waits for the new turn, and the verbs give way
## to the enemy-round plate (artboard 8, emberdelve-chr.11). The bar's walk is "Move · 15 / 30 ft": the feet left over the most
## feet seen this turn, because speed is not on the wire and a Dash raises it mid-turn.

const Bar := preload("res://chrome/combat_bar.gd")
const FEET_PER_SQUARE := 5

var _most := 0
var _most_key := ""
var _name: Label
var _hp: Label
var _ac: Label
var _pips := {}
var _move: Label
var _move_fill: ColorRect
var _enemy: VBoxContainer

const ENEMY_ROUND := "THE ENEMY ROUND"
const RETURN_LINE := "Your actions return on your turn"


## "Move · 15 / 30 ft". [param most] is the most squares seen this turn; it never reads below
## what is left.
static func move_line(squares: int, most: int) -> String:
	return "Move · %d / %d ft" % [squares * FEET_PER_SQUARE,
		maxi(most, squares) * FEET_PER_SQUARE]


## Which pips are there to spend, from CombatView. On a turn that is not the party's, nothing is:
## the view speaks for the active combatant, and the hero's reaction is not on the wire then.
static func pips(combat: Dictionary, yours: bool) -> Dictionary:
	if not yours:
		return {"action": false, "bonus": false, "reaction": false}
	return {
		"action": bool(combat.get("actionAvailable", false)),
		"bonus": bool(combat.get("bonusActionAvailable", false)),
		"reaction": bool(combat.get("reactionAvailable", false)),
	}


func _ready() -> void:
	if Engine.is_editor_hint():
		return
	mouse_filter = MOUSE_FILTER_STOP
	_build()
	Table.combat_changed.connect(_refresh)
	Table.scene_changed.connect(_refresh)
	Table.reaction_changed.connect(_refresh)
	_refresh()


func _text(node_name: String, font: Font, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	return l


func _build() -> void:
	var header: HBoxContainer = get_node("Col/Header")
	header.add_theme_constant_override("separation", Palette.px(10))
	_name = _text("Name", ChromeFonts.label(Palette.px(13), 0.08), Palette.px(13), Palette.ACTIVE)
	_name.uppercase = true
	header.add_child(_name)
	_hp = _text("Hp", ChromeFonts.ui(500), Palette.px(12), Palette.YOURS)
	header.add_child(_hp)
	_ac = _text("Ac", ChromeFonts.ui(500), Palette.px(12), Palette.LIGHT_INK)
	header.add_child(_ac)

	var economy: VBoxContainer = get_node("Col/Row/Economy")
	economy.custom_minimum_size.x = Palette.px(112)
	economy.add_theme_constant_override("separation", Palette.px(6))
	for which in [["Action", EconomyPip.Kind.ACTION], ["Bonus", EconomyPip.Kind.BONUS],
			["Reaction", EconomyPip.Kind.REACTION]]:
		var row := HBoxContainer.new()
		row.name = String(which[0])
		row.mouse_filter = MOUSE_FILTER_IGNORE
		row.add_theme_constant_override("separation", Palette.px(8))
		var pip := EconomyPip.new(which[1], Palette.px(12))
		pip.name = "Pip"
		row.add_child(pip)
		row.add_child(_text("Label", ChromeFonts.ui(400), Palette.px(11), Palette.INK))
		(row.get_node("Label") as Label).text = String(which[0])
		economy.add_child(row)
		_pips[which[1]] = pip
	_move = _text("Move", ChromeFonts.ui(400), Palette.px(11), Palette.INK)
	economy.add_child(_move)
	var back := ColorRect.new()
	back.name = "MoveBar"
	back.color = Palette.TRACK
	back.custom_minimum_size = Vector2(Palette.px(100), 3)
	back.mouse_filter = MOUSE_FILTER_IGNORE
	economy.add_child(back)
	_move_fill = ColorRect.new()
	_move_fill.name = "Fill"
	_move_fill.color = Palette.GOLD
	_move_fill.mouse_filter = MOUSE_FILTER_IGNORE
	_move_fill.set_anchors_and_offsets_preset(PRESET_LEFT_WIDE)
	back.add_child(_move_fill)

	# Where the verbs were: a red diamond, the enemy's round, and when yours returns.
	_enemy = VBoxContainer.new()
	_enemy.name = "EnemyRound"
	_enemy.mouse_filter = MOUSE_FILTER_IGNORE
	_enemy.alignment = BoxContainer.ALIGNMENT_CENTER
	_enemy.size_flags_horizontal = SIZE_EXPAND_FILL
	_enemy.add_theme_constant_override("separation", Palette.px(6))
	_enemy.visible = false
	var line := HBoxContainer.new()
	line.name = "Line"
	line.mouse_filter = MOUSE_FILTER_IGNORE
	line.alignment = BoxContainer.ALIGNMENT_CENTER
	line.add_theme_constant_override("separation", Palette.px(10))
	line.add_child(ChromeDiamond.new(Palette.px(12), Palette.THEIRS))
	var title := _text("Title", ChromeFonts.label(Palette.px(16), 0.24), Palette.px(16),
		Palette.THEIRS_TEXT)
	title.text = ENEMY_ROUND
	line.add_child(title)
	_enemy.add_child(line)
	var sub := _text("Sub", ChromeFonts.narration(), Palette.px(13), Palette.MUTED)
	sub.text = RETURN_LINE
	sub.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_enemy.add_child(sub)
	var bar_row: Control = get_node("Col/Row")
	bar_row.add_child(_enemy)
	bar_row.move_child(_enemy, get_node("Col/Row/CombatVerbs").get_index() + 1)


func _hero() -> Dictionary:
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			return e
	return {}


func _refresh() -> void:
	var beat = Table.combat_beat
	var fighting: bool = beat != null and not Table.scene.is_empty() \
		and not (Table.scene.get("ending") is Dictionary)
	visible = fighting
	if not fighting:
		set_process(false)
		return
	var combat: Dictionary = beat["view"]
	var hero := _hero()
	_name.text = String(hero.get("name", ""))
	_hp.text = "HP %d/%d" % [int(hero.get("hp", 0)), int(hero.get("maxHp", 0))]
	_ac.text = "AC %d" % Table.ac_of(String(hero.get("id", "")))
	var active := Table.entity(String(combat.get("activeId", "")))
	var yours: bool = not active.is_empty() and bool(active["isPlayerControlled"]) \
		and beat["closing_at"] == null
	_enemy.visible = not yours and beat["closing_at"] == null
	var open := pips(combat, yours)
	_pips[EconomyPip.Kind.ACTION].spent = not open["action"]
	_pips[EconomyPip.Kind.BONUS].spent = not open["bonus"]
	_pips[EconomyPip.Kind.REACTION].spent = not open["reaction"]
	# The reaction pip glows only while a window is open (Table.reaction is the open offer).
	_pips[EconomyPip.Kind.REACTION].glow = not Table.reaction.is_empty()
	var squares := int(combat.get("movementRemaining", 0))
	var key := "%s/%s" % [str(combat.get("round", 0)), String(combat.get("activeId", ""))]
	if key != _most_key:
		_most_key = key
		_most = squares
	_most = maxi(_most, squares)
	if yours:
		_move.text = move_line(squares, _most)
		_move_fill.anchor_right = float(squares) / float(maxi(_most, 1))
	else:
		_move.text = "Move · new turn next"
		_move_fill.anchor_right = 0.0
	_move_fill.offset_right = 0.0
	set_process(true)


## Rises with the chin at CHROME_DELAY_MS (spec §6.6 step 4), timed from opened_at so a reconnect
## backdates past it.
func _process(_delta: float) -> void:
	var beat = Table.combat_beat
	if beat == null:
		set_process(false)
		return
	var now := Time.get_ticks_msec()
	var t: float
	if beat["closing_at"] != null:
		t = 1.0 - _arrival(now, int(beat["closing_at"]), 0, Table.COMBAT_CLOSE_MS)
	else:
		t = _arrival(now, int(beat["opened_at"]), Bar.CHROME_DELAY_MS, Bar.CHROME_IN_MS)
	modulate.a = t
	if t >= 1.0 and beat["closing_at"] == null:
		set_process(false)


## 0 to 1, as combat_bar.gd's arrival().
static func _arrival(now_ms: int, opened_at: int, delay_ms: int, duration_ms: int) -> float:
	var elapsed := now_ms - opened_at
	if elapsed <= delay_ms:
		return 0.0
	if elapsed >= delay_ms + duration_ms:
		return 1.0
	return float(elapsed - delay_ms) / float(maxi(duration_ms, 1))
