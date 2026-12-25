extends PanelContainer

## The quiet bar, top right, in every mode but the check overlay and the ending (spec §6.1).
## System verbs, a divider, then the camera: Q, the compass, E. Grey, not gold, and at 55% until
## the pointer or the focus is on it, because it is the part of the chrome that is not the game.
##
## It replaces exploration_bar.gd and keeps its node names (Potion, Torch, Rest). Nothing here
## decides legality: the counts and `canSpendTorch` / `canRest` are the server's, the server
## refuses anyway, and a grey button carries the reason the server's own fields give.
##
## The potion stays here with its count (emberdelve-8kf: no second inventory UI). In combat it
## is the bonus action on the action bar, so here it is disabled. Inspect, Inventory and Map
## have no feature behind them yet and ship hidden (§6.1). Travel has a separate survey action,
## read-only supplies and its own Camp action. Space must still stop the walk after a click.

signal rotate_requested(steps: int)
signal journal_requested()

const REST_OPACITY := 0.55
const ICONS := {
	"Inspect": preload("res://chrome/icons/search.svg"),
	"Potion": preload("res://chrome/icons/flask-conical.svg"),
	"Torch": preload("res://chrome/icons/torch.svg"),
	"Inventory": preload("res://chrome/icons/backpack.svg"),
	"Journal": preload("res://chrome/icons/book-open.svg"),
	"Map": preload("res://chrome/icons/map.svg"),
	"Rest": preload("res://chrome/icons/moon.svg"),
	"RotateLeft": preload("res://chrome/icons/rotate-ccw.svg"),
	"Compass": preload("res://chrome/icons/compass.svg"),
	"RotateRight": preload("res://chrome/icons/rotate-cw.svg"),
}
## Hidden until a feature stands behind them (spec §6.1).
const HIDDEN := ["Inspect", "Inventory", "Map"]

const NOT_IN_COMBAT := "Not during combat"
const NOT_WITH_HOSTILE := "Not while a hostile is in the room"
const DM_HAS_FLOOR := "The DM has the floor"
const NONE_LEFT := "None left"
const NO_TORCH_NEEDED := "Your light does not need a torch yet"
const CHOOSING_DOOR := "Answer the door first"

var travelling := false
var _buttons := {}
var _badges := {}
var _hovered := false


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_PASS
	add_theme_stylebox_override("panel", _pill())
	_build()
	mouse_entered.connect(func() -> void: _set_hovered(true))
	mouse_exited.connect(func() -> void: _set_hovered(get_global_rect().has_point(
		get_global_mouse_position())))
	if travelling:
		Table.woodland_changed.connect(_travel_counts.unbind(1))
		_travel_counts()
		_set_hovered(false)
		return
	Table.scene_changed.connect(_refresh)
	Table.started_changed.connect(_refresh)
	Table.combat_changed.connect(_refresh)
	Table.transcript_changed.connect(_refresh)
	Table.leave_confirm_changed.connect(_refresh)
	Table.roll_cleared.connect(_refresh)
	Table.roll_thrown.connect(func(_r: Dictionary) -> void: _refresh())
	Table.errored.connect(func(_m: String) -> void: _refresh())
	_refresh()


func _pill() -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Palette.QUIET_BACK
	style.set_corner_radius_all(Palette.px(30))
	style.content_margin_left = Palette.px(8)
	style.content_margin_right = Palette.px(8)
	style.content_margin_top = Palette.px(5)
	style.content_margin_bottom = Palette.px(5)
	return style


func _build() -> void:
	var row := HBoxContainer.new()
	row.name = "Row"
	row.mouse_filter = MOUSE_FILTER_PASS
	row.add_theme_constant_override("separation", Palette.px(4))
	add_child(row)

	for verb in ["Inspect", "Potion", "Torch", "Inventory", "Journal", "Map", "Rest"]:
		row.add_child(_circle(verb))
	if travelling:
		_buttons["Rest"].hide()
		for verb in ["Potion", "Torch"]:
			_buttons[verb].disabled = true
			_buttons[verb].add_theme_color_override("icon_disabled_color", Palette.QUIET)
	else:
		_buttons["Potion"].pressed.connect(func() -> void: _use("potion"))
		_buttons["Torch"].pressed.connect(func() -> void: _use("torch"))
		_buttons["Rest"].pressed.connect(_rest_pressed)
	_buttons["Journal"].pressed.connect(func() -> void: journal_requested.emit())
	_buttons["Journal"].tooltip_text = "Journal (L)"
	_buttons["Inspect"].tooltip_text = "Inspect"
	_buttons["Inventory"].tooltip_text = "Inventory"
	_buttons["Map"].tooltip_text = "Map"
	for verb in HIDDEN:
		_buttons[verb].visible = false

	var divider := ColorRect.new()
	divider.name = "Divider"
	divider.mouse_filter = MOUSE_FILTER_IGNORE
	divider.color = Palette.fade(Palette.QUIET, 0.3)
	divider.custom_minimum_size = Vector2(1, Palette.px(26))
	divider.size_flags_vertical = SIZE_SHRINK_CENTER
	row.add_child(divider)

	row.add_child(_circle("RotateLeft"))
	_buttons["RotateLeft"].tooltip_text = "Turn the view (Q)"
	_buttons["RotateLeft"].pressed.connect(func() -> void: rotate_requested.emit(-1))
	# The compass is decoration: it says which way is the room's north and does nothing.
	var compass := TextureRect.new()
	compass.name = "Compass"
	compass.texture = ICONS["Compass"]
	compass.mouse_filter = MOUSE_FILTER_IGNORE
	compass.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	compass.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	compass.custom_minimum_size = Vector2(Palette.px(22), Palette.px(22))
	compass.size_flags_vertical = SIZE_SHRINK_CENTER
	compass.modulate = Palette.QUIET
	row.add_child(compass)
	row.add_child(_circle("RotateRight"))
	_buttons["RotateRight"].tooltip_text = "Turn the view (E)"
	_buttons["RotateRight"].pressed.connect(func() -> void: rotate_requested.emit(1))


func _circle(verb: String) -> Button:
	var side := Palette.px(44)
	var btn := Button.new()
	btn.name = verb
	btn.icon = ICONS[verb]
	btn.expand_icon = true
	btn.icon_alignment = HORIZONTAL_ALIGNMENT_CENTER
	btn.focus_mode = Control.FOCUS_NONE if travelling else Control.FOCUS_ALL
	btn.mouse_filter = Control.MOUSE_FILTER_STOP
	btn.custom_minimum_size = Vector2(side, side)
	btn.add_theme_constant_override("icon_max_width", Palette.px(20))
	btn.add_theme_color_override("icon_normal_color", Palette.QUIET)
	btn.add_theme_color_override("icon_hover_color", Palette.LIGHT_INK)
	btn.add_theme_color_override("icon_pressed_color", Palette.LIGHT_INK)
	btn.add_theme_color_override("icon_focus_color", Palette.LIGHT_INK)
	btn.add_theme_color_override("icon_disabled_color", Palette.DISABLED)
	var flat := StyleBoxFlat.new()
	flat.bg_color = Palette.fade(Palette.QUIET_BACK, 0.0)
	flat.set_corner_radius_all(side >> 1)
	var hover := flat.duplicate() as StyleBoxFlat
	hover.bg_color = Palette.fade(Palette.QUIET, 0.12)
	var focus := StyleBoxFlat.new()
	focus.draw_center = false
	focus.border_color = Palette.fade(Palette.QUIET, 0.6)
	focus.set_border_width_all(1)
	focus.set_corner_radius_all(side >> 1)
	btn.add_theme_stylebox_override("normal", flat)
	btn.add_theme_stylebox_override("disabled", flat)
	btn.add_theme_stylebox_override("hover", hover)
	btn.add_theme_stylebox_override("pressed", hover)
	btn.add_theme_stylebox_override("focus", focus)
	btn.focus_entered.connect(func() -> void: _set_hovered(true))
	btn.focus_exited.connect(func() -> void: _set_hovered(false))
	btn.mouse_entered.connect(func() -> void: _set_hovered(true))
	_buttons[verb] = btn
	if verb == "Potion" or verb == "Torch":
		var badge := Label.new()
		badge.name = "Count"
		badge.mouse_filter = MOUSE_FILTER_IGNORE
		var count_size := Palette.px(14 if travelling else 10)
		badge.add_theme_font_override("font", ChromeFonts.label(count_size, 0.0))
		badge.add_theme_font_size_override("font_size", count_size)
		badge.add_theme_color_override("font_color", Palette.ACTIVE)
		badge.add_theme_color_override("font_shadow_color", Palette.SHADOW)
		badge.set_anchors_preset(PRESET_BOTTOM_RIGHT)
		badge.offset_left = -Palette.px(14)
		badge.offset_top = -Palette.px(16)
		badge.offset_right = -Palette.px(4)
		badge.offset_bottom = -Palette.px(2)
		badge.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
		btn.add_child(badge)
		_badges[verb] = badge
	return btn


func button(verb: String) -> Button:
	return _buttons.get(verb)


func count_text(verb: String) -> String:
	var badge: Label = _badges.get(verb)
	return badge.text if badge != null else ""


func is_lifted() -> bool:
	return is_equal_approx(modulate.a, 1.0)


func _set_hovered(on: bool) -> void:
	var focused := false
	for b in _buttons.values():
		focused = focused or (b as Control).has_focus()
	_hovered = on or focused
	modulate.a = 1.0 if _hovered else (0.9 if travelling else REST_OPACITY)


func _travel_counts() -> void:
	_badges["Potion"].text = str(int(Table.woodland.get("potions", 0)))
	_badges["Torch"].text = str(int(Table.woodland.get("torches", 0)))
	_buttons["Potion"].tooltip_text = "Potions carried · " + _badges["Potion"].text
	_buttons["Torch"].tooltip_text = "Torches carried · " + _badges["Torch"].text


func show_camera(show_turns: bool) -> void:
	# The Vale has a working compass beside the bar.
	$Row/Compass.visible = show_turns and not travelling
	for item in ["Divider", "RotateLeft", "RotateRight"]:
		$Row.get_node(item).visible = show_turns
	reset_size()


func _refresh() -> void:
	# Hidden over the check overlay and on the ending page (§4); everywhere else it stands.
	var checking: bool = Table.active_roll != null and Table.active_roll.result.request.purpose != "ATTACK"
	visible = not Table.scene.is_empty() and not checking \
			and not (Table.scene.get("ending") is Dictionary)
	modulate.a = 1.0 if _hovered else REST_OPACITY
	if not visible:
		return
	var potions := int(Table.scene.get("potions", 0))
	var torches := int(Table.scene.get("torches", 0))
	_badges["Potion"].text = str(potions)
	_badges["Torch"].text = str(torches)
	_close_or_open("Potion", _potion_reason(potions), "Potion (%d)" % potions)
	_close_or_open("Torch", _torch_reason(torches), "Torch (%d)" % torches)
	_close_or_open("Rest", _rest_reason(), "Rest")


## Why a verb is closed, or "" when it is open. The first reason that holds is the one shown.
func _common_reason() -> String:
	if Table.combat_beat != null:
		return NOT_IN_COMBAT
	if Table.awaiting_dm:
		return DM_HAS_FLOOR
	if not Table.leave_confirm.is_empty():
		return CHOOSING_DOOR
	return ""


func _potion_reason(potions: int) -> String:
	var common := _common_reason()
	if not common.is_empty():
		return common
	return NONE_LEFT if potions <= 0 else ""


func _torch_reason(torches: int) -> String:
	var common := _common_reason()
	if not common.is_empty():
		return common
	if torches <= 0:
		return NONE_LEFT
	return "" if bool(Table.scene.get("canSpendTorch", false)) else NO_TORCH_NEEDED


func _rest_reason() -> String:
	var common := _common_reason()
	if not common.is_empty():
		return common
	return "" if bool(Table.scene.get("canRest", false)) else NOT_WITH_HOSTILE


func _close_or_open(verb: String, reason: String, open_tip: String) -> void:
	var btn: Button = _buttons[verb]
	btn.disabled = not reason.is_empty()
	btn.tooltip_text = open_tip if reason.is_empty() else "%s: %s" % [open_tip, reason]
	var badge: Label = _badges.get(verb)
	if badge != null:
		badge.modulate = Palette.fade(Color.WHITE, 0.5) if btn.disabled else Color.WHITE


func _use(item: String) -> void:
	if Table.awaiting_dm:
		return
	var actor := _actor_id()
	if actor.is_empty():
		return
	Net.use_item(actor, item)


func _rest_pressed() -> void:
	if Table.awaiting_dm:
		return
	var actor := _actor_id()
	if actor.is_empty():
		return
	Net.rest(actor)


func _actor_id() -> String:
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			return String(e["id"])
	return "fighter"
