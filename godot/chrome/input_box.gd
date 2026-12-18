extends LineEdit

## Enter sends. Locked while the DM has the floor — a second turn typed underneath the first is
## a state the server has to drop as a collision.

const FLOOR_HELD := "Wait for the DM…"
const OPEN_VEIL := "What do you do?"
## In a fight the chin's input invites the odd thing (spec §6.7): the verbs cover the rest.
const OPEN_CHIN := "Talk, taunt, try something odd…"
## The enemy's round is not the party's to talk through (artboard 8).
const THEIR_ROUND := "Wait for your turn…"

var _veil := true

## The hero speaking: the party member the server says is player-controlled, by id, never
## assumed to be alone and never assumed to be the fighter (M5 phase 3a: the hero is picked).
func _actor_id() -> String:
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			return String(e["id"])
	return "fighter"


func _ready() -> void:
	dress(true)
	text_submitted.connect(_send)
	Table.transcript_changed.connect(_relock)
	Table.started_changed.connect(_relock)
	Table.scene_changed.connect(_relock)
	Table.combat_changed.connect(_relock)
	Net.connected.connect(_relock)
	Net.disconnected.connect(func(_reason: String) -> void: _relock())
	_relock()


func _send(typed: String) -> void:
	var line := typed.strip_edges()
	if line.is_empty() or not Table.connected or Table.actions_held() or their_round():
		return
	clear()
	# Local echo first, so the keypress is acknowledged inside 100ms with no model in the path.
	Table.say_as_player(line)
	Net.free_text(_actor_id(), line)


## A fight is on and the creature acting is not the party's.
static func their_round() -> bool:
	var beat = Table.combat_beat
	if beat == null or beat["closing_at"] != null:
		return false
	var active := Table.entity(String(beat["view"].get("activeId", "")))
	return not active.is_empty() and not bool(active.get("isPlayerControlled", false))


func _relock() -> void:
	var over := Table.scene.get("ending") is Dictionary
	var theirs := their_round()
	visible = not over
	editable = Table.connected and Table.started and not Table.actions_held() and not over \
		and not theirs
	if Table.awaiting_dm:
		placeholder_text = FLOOR_HELD
	elif theirs:
		placeholder_text = THEIR_ROUND
	else:
		placeholder_text = OPEN_VEIL if _veil else OPEN_CHIN
	# Locked, the row stays in view at 55%: the player can see where the floor will come back.
	modulate.a = 0.55 if (Table.actions_held() or theirs) and not over else 1.0


## The two dresses (spec §6.2, §6.4). Veiled, the input is only words over the room: no box, the
## player's own voice in Alegreya, an ember caret. In the chin it is boxed, as it was.
func dress(veil: bool) -> void:
	_veil = veil
	_relock()
	add_theme_font_override("font", ChromeFonts.voice() if veil else ChromeFonts.ui())
	add_theme_font_size_override("font_size", Palette.px(21) if veil else Palette.px(13))
	add_theme_color_override("font_color", Palette.LIGHT_INK)
	add_theme_color_override("font_placeholder_color", Palette.fade(Palette.MUTED, 0.7))
	add_theme_color_override("caret_color", Palette.EMBER)
	add_theme_constant_override("caret_width", 2)
	if veil:
		var bare := StyleBoxEmpty.new()
		bare.content_margin_top = Palette.px(4)
		bare.content_margin_bottom = Palette.px(4)
		for state in ["normal", "focus", "read_only"]:
			add_theme_stylebox_override(state, bare)
		return
	var box := StyleBoxFlat.new()
	box.bg_color = Palette.fade(Palette.GROUND, 0.7)
	box.border_color = Palette.fade(Palette.GOLD, 0.35)
	box.set_border_width_all(1)
	box.set_corner_radius_all(3)
	box.set_content_margin_all(Palette.px(8))
	var focused := box.duplicate() as StyleBoxFlat
	focused.border_color = Palette.fade(Palette.GOLD, 0.7)
	add_theme_stylebox_override("normal", box)
	add_theme_stylebox_override("read_only", box)
	add_theme_stylebox_override("focus", focused)
