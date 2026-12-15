extends Control

## The click that starts the session.
##
## The opening is asked for by the client, not pushed on connect: a socket opening is not a
## player arriving. In the browser this click also unlocked audio; Godot has no such gate, but
## the click stays the trigger for two other reasons. The server's opening is guarded
## once-per-session and only `begin` asks past the guard, and restart clears that guard — so
## the title is also how the second session gets narrated.
##
## The room is already built underneath this by the time it is shown. Connecting at boot rather
## than at the click is what lets the crypt exist before anyone speaks.


## The level 3 pregens (M5 phases 3a and 3b), as content ids and the words on their buttons. Picking one
## is the click that starts the session; a click anywhere else starts it as the fighter.
const PREGENS := [
	["fighter", "FIGHTER", "Champion · chain mail, longsword"],
	["rogue", "ROGUE", "Thief · leather, shortsword, shortbow"],
	["cleric", "CLERIC", "Life · chain shirt, mace, holy symbol"],
	["wizard", "WIZARD", "Evoker · robe, dagger, spellbook"],
]


func _ready() -> void:
	_build_picker()
	Table.started_changed.connect(func() -> void: visible = not Table.started)
	# Table mirrors `connected` but has no signal of its own; Net is what actually flips.
	Net.connected.connect(_refresh)
	Net.disconnected.connect(func(_reason: String) -> void: _refresh())
	gui_input.connect(_on_click)
	visible = not Table.started
	_refresh()


func _refresh() -> void:
	# The TS button is `disabled={!connected}` and the browser dims it. There is no button
	# here — the whole overlay is the click — so the title itself goes dim until the socket is up.
	modulate.a = 1.0 if Table.connected else 0.45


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


func _build_picker() -> void:
	var plate := get_node_or_null("Plate") as Control
	if plate == null or plate.get_node_or_null("Pregens") != null:
		return
	var row := HBoxContainer.new()
	row.name = "Pregens"
	row.alignment = BoxContainer.ALIGNMENT_CENTER
	row.add_theme_constant_override("separation", 14)
	plate.add_child(row)
	plate.move_child(row, mini(2, plate.get_child_count() - 1))
	for pregen in PREGENS:
		var button := Button.new()
		button.name = "Pregen_%s" % pregen[0]
		button.text = "%s\n%s" % [pregen[1], pregen[2]]
		button.focus_mode = Control.FOCUS_NONE
		button.custom_minimum_size = Vector2(200, 52)
		button.add_theme_font_size_override("font_size", 12)
		button.pressed.connect(_begin.bind(String(pregen[0])))
		row.add_child(button)
