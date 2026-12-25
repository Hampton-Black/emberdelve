extends CanvasLayer

## The frame around the room. Owns no game facts (invariant #3) — World, Chrome and SFX all
## subscribe to Table.
##
## Sfx is an autoload, not a child. The lid is hung off a hostile arriving, which in M0 is the
## only way anything appears. If a second spawn point is ever added, that becomes a property of
## the prop instead.


var _orbiting := false
var _pointer: Variant = null
var _fade: Tween


func _ready() -> void:
	process_priority = -2 # Measure the HUD before CameraRig projects this frame.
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
	%WorldView.mouse_exited.connect(_leave_world)
	get_window().focus_exited.connect(_leave_world)
	for panel in [%JournalPanel, %ReactionPanel, %CheckOverlay, $Overlay/Ending, $Overlay/Title]:
		panel.visibility_changed.connect(_leave_world)
	Table.site_reset.connect(_leave_world)
	Table.world_changed.connect(_switch_world)
	if Table.expedition:
		_switch_world()
		if not Table.woodland.is_empty():
			$RegionView/SubViewport/Vale._update(true)
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world != null:
		world.rig.view_changed.connect(_refresh_hover)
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


## One viewport per world. Neither the camera nor the survey is recreated at a door.
func _switch_world() -> void:
	_leave_world()
	if not $RegionView/SubViewport.has_node("Vale"):
		var vale := preload("res://dev/woodland/woodland.tscn").instantiate()
		vale.name = "Vale"
		var travel := preload("res://chrome/travel_hud.gd").new()
		travel.camp.connect(vale.camp)
		travel.enter_site.connect(vale.enter_site)
		travel.quiet.journal_requested.connect(%JournalPanel.toggle)
		travel.quiet.rotate_requested.connect(vale.turn)
		travel.add_child(%Scrims.duplicate())
		vale.hud = travel
		$RegionView/SubViewport.add_child(vale)
	if _fade:
		_fade.kill()
	$Frame.process_mode = Node.PROCESS_MODE_DISABLED
	$RegionView.process_mode = Node.PROCESS_MODE_DISABLED
	if not Table.started:
		$Fade.hide()
		$Frame.hide()
		$RegionView.hide()
		return
	$Fade.show()
	$Fade.modulate.a = 0.0
	_fade = create_tween()
	_fade.tween_property($Fade, "modulate:a", 1.0, 0.16)
	_fade.tween_callback(_reveal_world)
	_fade.tween_property($Fade, "modulate:a", 0.0, 0.24)
	_fade.tween_callback($Fade.hide)


func _reveal_world() -> void:
	$Frame.visible = not Table.on_foot
	$RegionView.visible = Table.on_foot
	var active: Control = $RegionView if Table.on_foot else $Frame
	active.process_mode = Node.PROCESS_MODE_INHERIT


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
	_measure_control()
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


## Observe the first usable frame. A scene can already exist behind the fade, a
## reaction can precede the hero's turn, and walking can precede the last sentence.
func _measure_control() -> void:
	var sample := Table.crossing_metrics
	if sample == null or not sample.control.is_empty() or not sample.times.has("ready"):
		return
	if $Fade.visible or $Overlay/Title.visible or %JournalPanel.visible or %CheckOverlay.visible:
		return
	if $Overlay/Ending.visible:
		sample.first_control("ending")
	elif %ReactionPanel.visible:
		sample.mark("reaction")
	elif Table.on_foot:
		if $RegionView.visible and $RegionView.can_process() and not $RegionView/SubViewport/Vale.pending:
			sample.first_control("walk")
	elif $Frame.visible and $Frame.can_process():
		if Table.can_walk():
			sample.first_control("walk")
		elif Table.mode == "COMBAT" and not Table.actions_held() and Table.scene.get("combat") is Dictionary:
			var active := Table.entity(String(Table.scene.combat.get("activeId", "")))
			if active.get("isPlayerControlled", false):
				sample.first_control("turn")


func _modal() -> bool:
	return Table.on_foot or $Fade.visible or %JournalPanel.visible or %ReactionPanel.visible \
			or %CheckOverlay.visible or $Overlay/Ending.visible


func _leave_world() -> void:
	_orbiting = false
	_pointer = null
	var world := get_node_or_null("%WorldView/SubViewport/World") as World
	if world:
		world.clear_hover()


func _refresh_hover() -> void:
	if _pointer != null and not _orbiting and not _modal():
		var world := %WorldView.get_node("SubViewport/World") as World
		world.handle_pointer(_pointer, false)


func _input(event: InputEvent) -> void:
	# The release may land on a panel instead of WorldView.
	if _orbiting and event is InputEventMouseButton \
			and event.button_index == MOUSE_BUTTON_RIGHT and not event.pressed:
		_orbiting = false


func _rotate_view(steps: int) -> void:
	if _modal():
		return
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world == null or world.rig == null:
		return
	world.rig.rotate_by(steps)


func _on_world_gui_input(event: InputEvent) -> void:
	var world := %WorldView.get_node("SubViewport/World") as World
	if _modal() or world == null:
		return
	if event is InputEventMagnifyGesture:
		world.rig.zoom_by(log(event.factor) / log(1.085))
		return
	if event is InputEventPanGesture:
		world.rig.zoom_by(-event.delta.y * 0.3)
		return
	if not event is InputEventMouse:
		return
	# WorldView already gives us local pixels. Never convert them twice.
	_pointer = event.position
	if event is InputEventMouseMotion:
		if _orbiting and event.button_mask & MOUSE_BUTTON_MASK_RIGHT:
			world.rig.orbit(event.relative)
		else:
			_orbiting = false
			_refresh_hover()
	elif event is InputEventMouseButton:
		match event.button_index:
			MOUSE_BUTTON_RIGHT:
				_orbiting = event.pressed and Table.mode != "COMBAT"
				if _orbiting:
					world.clear_hover()
				else:
					_refresh_hover()
			MOUSE_BUTTON_WHEEL_UP, MOUSE_BUTTON_WHEEL_DOWN:
				if event.pressed:
					var direction := 1 if event.button_index == MOUSE_BUTTON_WHEEL_UP else -1
					world.rig.zoom_by(direction * maxf(0.1, event.factor))
			MOUSE_BUTTON_LEFT:
				if not _orbiting and not (event.button_mask & MOUSE_BUTTON_MASK_RIGHT):
					world.handle_pointer(event.position, event.pressed)


func _unhandled_input(event: InputEvent) -> void:
	# Q/E live on the window viewport so the LineEdit can keep them when it has focus.
	# The camera itself sits inside a SubViewport and would otherwise never see a key.
	if not event is InputEventKey or _modal() or get_viewport().gui_get_focus_owner() is LineEdit:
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
