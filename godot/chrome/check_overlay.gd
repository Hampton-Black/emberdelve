extends Control

## The check overlay (spec §6.4, chrome spec §8.3): a skill check or a save takes the screen. The
## scene dims, and one filigree panel names who is rolling, for what, and the difficulty class
## before the die moves; then the die lands, the sum is built term by term, and the verdict reads.
## When the narration starts (Table.dice_dismiss_at) the panel rises toward the top and dissolves.
##
## Attacks never come here: they are the chin's (chrome spec §8.1). Every number is Tumble's
## reading of the server's roll, and the timing is the tray's: this script holds no clock of its
## own and changes nothing in Clock. It auto-throws; the click and its capped wait are later work.

const PANEL_WIDTH := 560
## Where the panel's top settles as it leaves, at the 1600 board width.
const RISE_TOP := 64

var _dim: ColorRect
var _panel: FiligreePanel
var _lead: Label
var _roller: Label
var _label: Label
var _dc_word: Label
var _dc: Label
var _names: HBoxContainer
var _stage: Control
var _hint: Label
var _terms: HBoxContainer
var _outcome: Label
var _tray: Control
var _showing_at := -1
var _columns := 1


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	_build()
	Table.roll_thrown.connect(_on_thrown)
	visible = false
	set_process(Table.active_roll != null)


func _on_thrown(_result: Dictionary) -> void:
	set_process(true)
	_process(0.0)


## The tray that draws the die, hung in the panel's stage.
func tray() -> Control:
	return _tray


func _build() -> void:
	_dim = ColorRect.new()
	_dim.name = "Dim"
	_dim.color = Palette.OVERLAY_DIM
	_dim.mouse_filter = MOUSE_FILTER_IGNORE
	_dim.set_anchors_and_offsets_preset(PRESET_FULL_RECT)
	add_child(_dim)

	_panel = FiligreePanel.new()
	_panel.name = "Panel"
	_panel.mouse_filter = MOUSE_FILTER_IGNORE
	_panel.custom_minimum_size = Vector2(Palette.px(PANEL_WIDTH), 0)
	add_child(_panel)
	var col := VBoxContainer.new()
	col.name = "Col"
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.alignment = BoxContainer.ALIGNMENT_CENTER
	col.add_theme_constant_override("separation", Palette.px(6))
	_panel.add_child(col)

	_lead = _text("Lead", ChromeFonts.narration(), Palette.px(14), Palette.MUTED)
	_lead.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_lead.custom_minimum_size.x = Palette.px(PANEL_WIDTH - 80)
	col.add_child(_lead)
	_roller = _text("Roller", ChromeFonts.label(Palette.px(11), 0.22), Palette.px(11),
		Palette.PLAYER_VOICE)
	col.add_child(_roller)
	_label = _text("Label", ChromeFonts.label(Palette.px(30), 0.14), Palette.px(30),
		Palette.LIGHT_INK)
	col.add_child(_label)
	_dc_word = _text("DcWord", ChromeFonts.label(Palette.px(10), 0.3), Palette.px(10),
		Palette.LABEL)
	_dc_word.text = "DIFFICULTY CLASS"
	col.add_child(_dc_word)
	_dc = _text("Dc", ChromeFonts.label(Palette.px(60), 0.0), Palette.px(60), Palette.ACTIVE)
	col.add_child(_dc)

	_names = HBoxContainer.new()
	_names.name = "Savers"
	_names.alignment = BoxContainer.ALIGNMENT_CENTER
	_names.mouse_filter = MOUSE_FILTER_IGNORE
	_names.add_theme_constant_override("separation", 0)
	col.add_child(_names)

	_stage = Control.new()
	_stage.name = "Stage"
	_stage.mouse_filter = MOUSE_FILTER_IGNORE
	_stage.custom_minimum_size = Vector2(Palette.px(150), Palette.px(150))
	_stage.size_flags_horizontal = SIZE_SHRINK_CENTER
	_stage.draw.connect(_draw_ring)
	col.add_child(_stage)
	# The die is the scene's %DiceTray, kept a child of this node and laid over the stage, so the
	# one tray that throws checks stays where the chrome's unique names expect it.
	_tray = get_node_or_null("DiceTray") as Control
	if _tray == null:
		var tray_script: GDScript = load("res://chrome/dice_tray.gd")
		_tray = tray_script.new()
		_tray.name = "DiceTray"
		_tray.set("captions", false)
		_tray.set("except", PackedStringArray(["ATTACK"]))
		add_child(_tray)
	move_child(_tray, -1)

	_hint = _text("Hint", ChromeFonts.ui(500), Palette.px(12), Palette.MUTED)
	_hint.text = "Throwing…"
	col.add_child(_hint)

	_terms = HBoxContainer.new()
	_terms.name = "Terms"
	_terms.mouse_filter = MOUSE_FILTER_IGNORE
	_terms.alignment = BoxContainer.ALIGNMENT_CENTER
	_terms.add_theme_constant_override("separation", Palette.px(14))
	col.add_child(_terms)

	_outcome = _text("Outcome", ChromeFonts.label(Palette.px(26), 0.2), Palette.px(26),
		Palette.SUCCESS)
	col.add_child(_outcome)


func _text(node_name: String, font: Font, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	return l


## The sum, a term at a time, each with what it is under it: the die, the bonus, the total
## against the difficulty. A bonus of nothing is left out rather than written as "+ 0".
static func terms(result: Dictionary) -> Array:
	var request: Dictionary = result["request"]
	var faces: Array = result["faces"]
	var out: Array = [{"value": str(int(faces[0])) if not faces.is_empty() else "?",
		"caption": "the die"}]
	var modifier := int(request["modifier"])
	if modifier != 0:
		out.append({"sign": "−" if modifier < 0 else "+", "value": str(absi(modifier)),
			"caption": bonus_caption(request)})
	var against := "" if request["dc"] == null else "vs %d" % int(request["dc"])
	out.append({"sign": "=", "value": str(int(result["total"])), "caption": against})
	return out


const ABILITY_WORD := {
	"STR": "strength", "DEX": "dexterity", "CON": "constitution",
	"INT": "intelligence", "WIS": "wisdom", "CHA": "charisma",
}


## What the bonus is for: the skill's name, else the ability's (chrome spec §10 until
## RollResult.modifierBreakdown says more).
static func bonus_caption(request: Dictionary) -> String:
	if request.get("skill") != null:
		return String(request["skill"]).replace("_", " ").to_lower()
	if request.get("ability") != null:
		return String(ABILITY_WORD.get(String(request["ability"]), String(request["ability"])))
	return "bonus"


## The narration's last sentence, which the check is the question of.
static func lead_line(transcript: Array) -> String:
	for i in range(transcript.size() - 1, -1, -1):
		var entry: Dictionary = transcript[i]
		if entry.get("kind") == "prose" and entry.get("speakerId") == "narrator":
			var text := String(entry.get("text", "")).strip_edges()
			var stops := RegEx.create_from_string("[^.!?…]+[.!?…]+[\"”’]?")
			var found := stops.search_all(text)
			return found[found.size() - 1].get_string().strip_edges() if not found.is_empty() \
				else text
	return ""


func _process(_delta: float) -> void:
	var roll = Table.active_roll
	if roll == null or not _tray.throws(roll["result"]):
		visible = false
		_showing_at = -1
		set_process(false)
		return
	var result: Dictionary = roll["result"]
	var started_at := int(roll["started_at"])
	if started_at != _showing_at:
		_showing_at = started_at
		_fill(result)
	var elapsed := Time.get_ticks_msec() - started_at
	var dismiss: int = _tray.dismiss_ms(result, started_at)
	var visual := Tumble.sample(result, elapsed, dismiss)
	if visual["finished"] and elapsed > 0:
		visible = false
		return
	visible = true
	var opacity: float = visual["opacity"]
	var reveal: float = visual["reveal"]
	_dim.modulate.a = opacity
	_panel.modulate.a = opacity
	_hint.visible = reveal <= 0.0
	_terms.visible = reveal > 0.0
	_outcome.visible = reveal > 0.0 and _columns == 1
	_terms.modulate.a = reveal
	_outcome.modulate.a = reveal
	_place(elapsed, dismiss)
	_stage.queue_redraw()


## Centred while the die decides; once the narration starts, it rises toward the top as it fades.
func _place(elapsed: int, dismiss: int) -> void:
	_panel.size = _panel.get_combined_minimum_size()
	var centred := (size - _panel.size) * 0.5
	var rise := 0.0
	if elapsed > dismiss:
		rise = clampf((elapsed - dismiss) / float(Tumble.FADE_OUT_MS), 0.0, 1.0)
	var top := lerpf(centred.y, float(Palette.px(RISE_TOP)), rise * (2.0 - rise))
	_panel.position = Vector2(centred.x, top)
	# The die over the stage: centred across the overlay, as the stage is, and at its height.
	var side := Vector2(Palette.px(150), Palette.px(150)) - Vector2.ONE * Palette.px(48)
	var stage_y: float = _panel.position.y + _stage.position.y + (_stage.get_parent() as Control).position.y
	if _columns > 1:
		side.x = _stage.custom_minimum_size.x
	_tray.size = side
	_tray.position = Vector2((size.x - side.x) * 0.5, stage_y + Palette.px(24))
	_tray.modulate.a = 1.0


func _fill(result: Dictionary) -> void:
	var request: Dictionary = result["request"]
	var actor := Table.entity(String(request["actorId"]))
	var ours := Tumble.players_side(actor)
	_lead.text = lead_line(Table.transcript)
	_lead.visible = _lead.text != ""
	_roller.text = String(actor.get("name", "")).to_upper()
	_roller.visible = _roller.text != ""
	_roller.add_theme_color_override("font_color",
		Palette.PLAYER_VOICE if ours else Palette.HOSTILE_VOICE)
	var caption := Tumble.caption(result, ours)
	_label.text = String(caption["label"]).replace("_", " ")
	var has_dc: bool = request["dc"] != null
	_dc_word.visible = has_dc
	_dc.visible = has_dc
	_dc.text = str(int(request["dc"])) if has_dc else ""
	_outcome.text = String(caption["outcome"])
	var good := String(caption["tone"]) in ["good", "crit"]
	_outcome.add_theme_color_override("font_color", Palette.SUCCESS if good else Palette.FAILURE)
	for child in _terms.get_children() + _names.get_children():
		child.queue_free()
	var group: Array = Table.active_roll.get("group", [])
	_columns = maxi(1, group.size())
	_names.visible = _columns > 1
	_stage.custom_minimum_size.x = _columns * Palette.px(150)
	_terms.add_theme_constant_override("separation", 0 if _columns > 1 else Palette.px(14))
	if _columns > 1:
		_roller.visible = false
		for save in group:
			_add_save(save)
		return
	for term in terms(result):
		if term.has("sign"):
			var sign_l := _text("Sign", ChromeFonts.label(Palette.px(24), 0.0), Palette.px(24),
				Palette.MUTED)
			sign_l.text = String(term["sign"])
			sign_l.size_flags_vertical = SIZE_SHRINK_BEGIN
			_terms.add_child(sign_l)
		var cell := VBoxContainer.new()
		cell.mouse_filter = MOUSE_FILTER_IGNORE
		cell.add_theme_constant_override("separation", 0)
		var value := _text("Value", ChromeFonts.label(Palette.px(28), 0.0), Palette.px(28),
			Palette.LIGHT_INK)
		value.text = String(term["value"])
		cell.add_child(value)
		var under := _text("Caption", ChromeFonts.narration(), Palette.px(12), Palette.MUTED)
		under.text = String(term["caption"])
		cell.add_child(under)
		_terms.add_child(cell)


func _add_save(save: Dictionary) -> void:
	var actor := Table.entity(save.request.actorId)
	var ours := Tumble.players_side(actor)
	var cap := Tumble.caption(save, ours)
	var cell := VBoxContainer.new()
	cell.custom_minimum_size.x = Palette.px(150)
	cell.mouse_filter = MOUSE_FILTER_IGNORE
	var who := _text("Actor", ChromeFonts.ui(500), Palette.px(15),
		Palette.PLAYER_VOICE if ours else Palette.HOSTILE_VOICE)
	who.text = actor.get("name", save.request.actorId)
	who.text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
	who.custom_minimum_size.x = cell.custom_minimum_size.x
	_names.add_child(who)
	var total := _text("Total", ChromeFonts.ui(500), Palette.px(16), Palette.LIGHT_INK)
	total.text = cap.arithmetic
	cell.add_child(total)
	var verdict := _text("Verdict", ChromeFonts.label(Palette.px(16), 0.1), Palette.px(16),
		Tumble.TONE_COLOR[cap.tone])
	verdict.text = cap.outcome
	cell.add_child(verdict)
	_terms.add_child(cell)


## The ember ring the die sits in. It is full: the overlay throws itself, so nothing drains yet.
func _draw_ring() -> void:
	var width := _stage.size.x / _columns
	var r := minf(width, _stage.size.y) * 0.5 - 2.0
	for i in _columns:
		_ring(Vector2(width * (i + 0.5), _stage.size.y * 0.5), r)


func _ring(c: Vector2, r: float) -> void:
	_stage.draw_circle(c, r, Palette.fade(Palette.GROUND, 0.7))
	_stage.draw_arc(c, r, 0.0, TAU, 96, Palette.fade(Palette.EMBER, 0.85), 2.0, true)
	_stage.draw_arc(c, r - 6.0, 0.0, TAU, 96, Palette.fade(Palette.DIM_GOLD, 0.5), 1.0, true)
