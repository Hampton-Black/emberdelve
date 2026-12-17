extends CanvasLayer

## The frame around the room. Owns no game facts (invariant #3) — World, Chrome and SFX all
## subscribe to Table.
##
## Sfx is an autoload, not a child. The lid is hung off a hostile arriving, which in M0 is the
## only way anything appears. If a second spawn point is ever added, that becomes a property of
## the prop instead.


func _ready() -> void:
	Table.entity_moved.connect(func(_id, from, to) -> void:
		Sfx.footsteps(maxi(absi(to.x - from.x), absi(to.y - from.y))))
	Table.prop_revealed.connect(func(_p) -> void: Sfx.revealed())
	# The lid is hung off a hostile arriving, which in M0 is the only way anything appears.
	# If a second spawn point is ever added, this becomes a property of the prop instead.
	Table.entity_added.connect(func(e) -> void:
		if not e["isPlayerControlled"]:
			Sfx.lid_opens())
	# Initiative is rolled as a batch and never reaches the tray, so the sting is the only thing
	# announcing the fight until the bar arrives behind it.
	Table.combat_opened.connect(func(count: int) -> void:
		Sfx.combat_begins()
		Sfx.initiative_set(count))
	Table.strike.connect(func(_a, _t, hit: bool, _at) -> void: Sfx.swing(hit))
	Table.entity_died.connect(func(_id) -> void: Sfx.fell())

	# A server that is not up is a developer's loop, not a dead end — it is a Gradle process in
	# a terminal that gets restarted a dozen times an evening. The banner clears itself when
	# health comes back. Godot never starts a server and never kills one.
	Net.connected.connect(func() -> void: $Overlay/Banner.visible = false)
	Net.disconnected.connect(func(_reason: String) -> void:
		$Overlay/Banner.text = "Start the DM:  cd server && ./gradlew run"
		$Overlay/Banner.visible = true)
	$Overlay/Banner.text = "Start the DM:  cd server && ./gradlew run"
	$Overlay/Banner.visible = not Table.connected
	# The title is a veil over the room, not over the table (spec §6.9): what it covers is the
	# crypt, so the narration column, the lintel, the party and the debug bar wait under it.
	# Alpha, not `visible`, because each of those already decides its own visibility.
	$Overlay/Title.visibility_changed.connect(_under_the_title)
	_under_the_title()
	# World sits in a SubViewport. Clicks hit this Control. Viewport.gui_input
	# already made `event.position` local to WorldView — which is SubViewport
	# pixels while stretch is on, whether or not the playfield fills the window.
	%WorldView.gui_input.connect(_on_world_gui_input)
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world != null and world.has_signal("door_hovered"):
		world.door_hovered.connect(func(id: String, at: Vector2) -> void: %DoorTag.show_for(id, at))
	if world != null and world.has_signal("target_hovered"):
		world.target_hovered.connect(func(id: String, at: Vector2) -> void:
			%TargetPlate.show_for(id, at))
	# The quiet bar's camera buttons are the same turn Q and E make; the journal button is L.
	%QuietBar.rotate_requested.connect(_rotate_view)
	%QuietBar.journal_requested.connect(func() -> void: %JournalPanel.toggle())
	# One input box, two places: words over the room while exploring, a boxed line in the chin
	# while fighting. Moving the node keeps its text and focus rules in one script.
	Table.combat_changed.connect(_place_input)
	Table.scene_changed.connect(_place_input)
	Table.started_changed.connect(_place_input)
	_place_input()


## The chin is the combat dress; the veil holds the input the rest of the time.
func _place_input() -> void:
	var fighting: bool = Table.combat_beat != null and not Table.scene.is_empty()
	%Chin.visible = fighting
	%Scrims.modulate.a = 0.55 if fighting else 1.0
	var home: Node = %Chin.get_node("Row/Log/VBox") if fighting else %InputRow
	var input: LineEdit = %InputBox
	if input.get_parent() != home:
		input.get_parent().remove_child(input)
		home.add_child(input)
		# A moved node loses its owner, and with it the %InputBox name everything else uses.
		input.owner = self
	input.dress(not fighting)
	# Artboard 7: the party frame tucks into the top-left corner when the fight is on.
	var badge: Control = %PartyBadge
	badge.dress(fighting)
	badge.position = Vector2(Palette.px(20), Palette.px(94)) if fighting else Vector2(38, 180)


## The viewport stays full size. The camera eases to this destination with the
## combat flip, so the same local pixel is used for projecting and picking.
func _process(_delta: float) -> void:
	var world := %WorldView.get_node("SubViewport/World") as World
	if world == null or world.rig == null:
		return
	var free := Rect2(Vector2.ZERO, %WorldView.size)
	if Table.mode == "COMBAT" and %Chin.visible:
		var top: float = %CombatChips.get_node("Plate").get_global_rect().end.y
		var bottom := minf(%Chin.global_position.y, $Frame/ActionBar.global_position.y)
		var origin: Vector2 = %WorldView.global_position
		if bottom - top > 48.0:
			free = Rect2(0, top - origin.y, free.size.x, bottom - top).grow(-14.0)
	world.rig.usable_rect = free


func _rotate_view(steps: int) -> void:
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world == null or world.rig == null:
		return
	world.rig.rotate_by(steps)


func _on_world_gui_input(event: InputEvent) -> void:
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world == null or not world.has_method("handle_pointer"):
		return
	if not (event is InputEventMouse):
		return
	# Already Control-local. Do not run viewport_from_window here.
	var viewport_pos: Vector2 = (event as InputEventMouse).position
	if event is InputEventMouseMotion:
		world.handle_pointer(viewport_pos, false)
		return
	if event is InputEventMouseButton:
		var button := event as InputEventMouseButton
		if button.button_index == MOUSE_BUTTON_LEFT:
			world.handle_pointer(viewport_pos, button.pressed)


func _unhandled_input(event: InputEvent) -> void:
	# Q/E live on the window viewport so the LineEdit can keep them when it has focus.
	# The camera itself sits inside a SubViewport and would otherwise never see a key.
	if not (event is InputEventKey):
		return
	var key := event as InputEventKey
	if not key.pressed or key.echo:
		return
	if key.keycode != KEY_Q and key.keycode != KEY_E:
		return
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world == null or world.rig == null:
		return
	world.rig.handle_rotate_keys(key)
	get_viewport().set_input_as_handled()


## The HUD that waits while the title is up.
const UNDER_TITLE := ["Frame/Lintel", "Frame/PartyBadge", "Frame/Veil", "Overlay/DebugBar"]


func _under_the_title() -> void:
	var up: bool = $Overlay/Title.visible
	for path in UNDER_TITLE:
		var node := get_node_or_null(path) as CanvasItem
		if node != null:
			node.modulate.a = 0.0 if up else 1.0
