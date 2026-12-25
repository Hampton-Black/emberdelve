extends Node

## ALL game state lives here (invariant #3). World, Chrome and SFX all subscribe. Nothing
## game-related may live in a Control's or a Node3D's locals — that is how the renderer ends up
## holding a different world from the one the transcript is describing.
##
## Ported from client/src/store.ts.
##
## Two rules that are not obvious and are load-bearing:
##
## [b]One signal per batch.[/b] The TypeScript is written in Zustand's immutable style, so a
## subscriber always sees one consistent picture. Godot's idiom is mutate-and-emit, and a signal
## per field would have the world rebuilding halfway through a batch that has moved a token but
## not yet changed its hit points. Apply the whole list, then emit once.
##
## [b]Every creature is addressed by its actorId from the wire[/b] (invariant #2). Never a
## literal "fighter", never "the first entity" — the party becomes a list of real people at the
## multiplayer milestone.

signal scene_changed()
signal mode_changed(mode: String)
signal entity_added(entity: Dictionary)
signal travel_started(entity_id: String, to: Vector2i, walk: Dictionary)
signal entity_moved(entity_id: String, from: Vector2i, to: Vector2i)
signal prop_revealed(prop: Dictionary)
signal prop_removed(prop_id: String)
signal marker_placed(marker: Dictionary)
signal entity_died(entity_id: String)
signal room_lighting_changed(room_id: String)
signal leave_confirm_changed()
## DESCEND AGAIN landed: the scene that follows is a different site, even where its room ids
## repeat — a generated site's ids are its roles (`entrance`, `depth-2`), so the party arrives
## back in a room called `entrance` that is not the one it left.
signal site_reset()

# Both the standalone walks and an expedition use the same surface and survey.
signal woodland_changed(rebuilt: bool)
signal woodland_preview(preview: Dictionary)
signal world_changed()
var woodland: Dictionary = {}
var expedition := false
var on_foot := false
const CrossingMetrics := preload("res://autoload/crossing_metrics.gd")
var crossing_metrics: CrossingMetrics


func _destination(where: String, has_cue := true) -> void:
	if crossing_metrics == null:
		return
	if not crossing_metrics.destination.is_empty():
		# A subsequent unsolicited board (e.g. victory in the clearing) has no door click.
		crossing_metrics = null
		return
	crossing_metrics.received(where, has_cue)


func _region_title() -> void:
	reset()
	expedition = true
	site_reset.emit()
	world_changed.emit()
	scene_changed.emit()


func _region_over(report: Dictionary) -> void:
	_destination("ending", false)
	# Damage, the fall and the end of initiative all precede the report.
	_waiting_for_scene = false
	Clock.mark(func():
		expedition = true
		if not started:
			started = true
			started_changed.emit()
		scene.ending = report
		_dismiss_leave_confirm()
		scene_changed.emit()
		if crossing_metrics != null:
			crossing_metrics.mark("ready"))


func _woodland_message(data: Dictionary) -> void:
	if data.has("label"):
		woodland_preview.emit(data)
		return
	if data.has("members"):
		if not on_foot:
			_destination("vale", data.get("newCue", false))
		elif crossing_metrics != null and data.get("newCue", false):
			crossing_metrics.listening = false
		if data.get("newCue", false):
			_finish_journey_cue()
			data.erase("newCue")
		if not data.has("land") and in_clearing():
			_leave_clearing(_arrive_on_foot.bind(data))
		elif not data.has("land") and not on_foot and Clock.has_pending_effects():
			Clock.mark(_arrive_on_foot.bind(data))
		else:
			_arrive_on_foot(data)
		return
	if data.has("land"):
		woodland = data
	else:
		woodland.view = data
	woodland_changed.emit(data.has("land"))


func _arrive_on_foot(data: Dictionary) -> void:
	var rebuilt: bool = data.has("land") and (woodland.is_empty() or woodland.land.seed != data.land.seed)
	if rebuilt:
		woodland = data
	else:
		woodland.merge(data, true)
	var crossing := not on_foot
	expedition = true
	on_foot = true
	if not started:
		started = true # A new client attached to a running game.
		started_changed.emit()
	if crossing:
		scene = {}
		mode = "EXPLORATION"
		combat_beat = null
		_crossing = false
		_waiting_for_scene = false
		_held_combat = {}
		stay()
		world_changed.emit()
		scene_changed.emit()
	woodland_changed.emit(rebuilt)
	if crossing and crossing_metrics != null:
		crossing_metrics.mark("ready")

var connected := false
var demo_mode := false
var dm_configured := false
var scene: Dictionary = {}
var mode := "EXPLORATION"

## Whether the player has started the session. Gates a real event: until someone has clicked,
## the server has not been asked to narrate the opening.
var started := false

## Pending way-out confirm, or {}. Spec §4d: only the site's way out asks.
## { "exit_id": String, "holding": bool }
var leave_confirm: Dictionary = {}
## A Shove the player has picked a way for and not yet aimed: "KNOCK_DOWN", "PUSH", or "" when
## none (M5 spec §15c P1-Q5). The player's half-made choice, not the fight's state: the server
## still decides whether the shove happens. Any update to the fight clears it, because whatever
## the player was aiming at may have moved, fallen or gone.
var shove_mode := ""
signal shove_changed()
## The aims an armed area spell (`shove_mode` "AREA:<SPELL>") can take, as the server sent them.
var footprints: Array = []
## A reaction prompt waiting on the player (M5 phase 3b: Shield), or `{}`.
var reaction: Dictionary = {}
var _pending_attack_id := ""
signal reaction_changed()

## Set while a restart is in flight, so the fresh scene the server sends back is recognised as
## the end of this session rather than the middle of one.
var _restarting := false


## Set by a door click and cleared when its arrival has been spoken. A crossing into a fight
## arrives as a scene already in combat; while this is set, that combat is held back here so
## the room is narrated as exploration first, and the fight opens with its ceremony after the
## narrator's last word (emberdelve-hwn). Holds `{"mode", "combat"}` while it waits, else `{}`.
var _crossing := false
var _held_combat: Dictionary = {}
var _waiting_for_scene := false
var _resolving := false
var _scene_serial := 0


## Whether a crossing's fight is waiting for the narrator to finish the room. The board takes no
## clicks meanwhile: the server is already in combat, and a move made now would be a combat move
## the player cannot see the rules of.
func combat_held() -> bool:
	return not _held_combat.is_empty()


func expect_restart() -> void:
	_restarting = true


func _ready() -> void:
	Net.crossing_requested.connect(func(start_us: int, kind: String) -> void:
		crossing_metrics = CrossingMetrics.new(start_us, kind))
	Net.woodland.connect(_woodland_message)
	Net.region_title.connect(_region_title)
	Net.region_over.connect(_region_over)
	Clock.motion_finished.connect(func() -> void: scene_changed.emit())
	Net.hello.connect(func(demo: bool, _voice: bool, has_dm: bool) -> void:
		demo_mode = demo
		dm_configured = has_dm)
	Net.scene.connect(_receive_scene)
	Net.diffs.connect(apply_diffs)
	Net.narration.connect(func(segment: Dictionary, journal_only: bool) -> void:
		append_narration(segment, false, journal_only))
	Net.journey.connect(_journey)
	Net.narration_end.connect(end_narration)
	Net.roll.connect(add_roll)
	Net.save_group.connect(_on_save_group)
	Net.reaction_result.connect(_on_reaction_result)
	Net.error.connect(set_error)
	Net.footprints.connect(_on_footprints)
	Net.reaction_prompt.connect(_on_reaction_prompt)
	Net.connected.connect(func() -> void: connected = true)
	Net.disconnected.connect(func(_reason: String) -> void:
		crossing_metrics = null
		connected = false)


func reset(continuing: bool = false) -> void:
	crossing_metrics = null
	_scene_serial += 1
	_restarting = false
	woodland = {}
	expedition = false
	on_foot = false
	scene = {}
	mode = "EXPLORATION"
	started = continuing
	leave_confirm = {}
	leave_confirm_changed.emit()
	shove_mode = ""
	footprints = []
	reaction = {}
	_pending_attack_id = ""
	_crossing = false
	_waiting_for_scene = false
	_resolving = false
	_held_combat = {}
	_reset_talk()


const SILENT_VICTORY_MS := 2000


func in_clearing() -> bool:
	return room().get("floorType") == "GRASS"


## The last die, death and short verdict belong to the old board. Even when the
## voice is already speaking and no more diffs are pending, queue the crossing.
## With the voice off, give the player a moment to read the line.
func _leave_clearing(arrive: Callable) -> void:
	if not Clock.is_enabled():
		Clock.hold(SILENT_VICTORY_MS, func() -> void: pass)
	Clock.mark(arrive)


func _receive_scene(state: Dictionary) -> void:
	_destination(String(state.get("roomId", "room")))
	# Capture the boundary on the wire even when an animated strike delays set_scene.
	_scene_serial += 1
	if on_foot:
		_finish_journey_cue()
	if expedition and in_clearing():
		_leave_clearing(set_scene.bind(state))
	elif expedition and on_foot and Clock.has_pending_effects():
		Clock.mark(set_scene.bind(state))
	else:
		set_scene(state)


## Mode rides with the scene rather than being left to the diff that changed it: a client that
## connects mid-fight gets one message, and it has to be the whole truth.
func set_scene(state: Dictionary) -> void:
	_waiting_for_scene = false
	var from_road := on_foot
	if from_road:
		on_foot = false
		_crossing = true
		awaiting_dm = true
		site_reset.emit()
	elif _restarting:
		# Extraction opens the next site directly. A fresh session waits for a title click.
		reset(int(state.get("delveNumber", 1)) > 1)
		site_reset.emit()
	elif mode != "COMBAT" and in_clearing():
		# Two fights during one camp can open consecutive boards called "clearing".
		# A finished board's tokens and dimensions belong only to that fight.
		_crossing = true
		awaiting_dm = true
		_paragraph_open = false
		site_reset.emit()
	var arriving_combat = state.get("combat", null)
	if _crossing and arriving_combat != null and (mode != "COMBAT" or combat_held()):
		_held_combat = {"mode": String(state.get("mode", "COMBAT")), "combat": arriving_combat,
				"held_since_ms": Time.get_ticks_msec()}
		state["mode"] = "EXPLORATION"
		state["combat"] = null
	scene = state
	mode = String(state.get("mode", "EXPLORATION"))
	_dismiss_leave_confirm()
	_adopt_combat_from_scene()   # Task 8
	if from_road:
		world_changed.emit()
	scene_changed.emit()
	mode_changed.emit(mode)
	if crossing_metrics != null:
		crossing_metrics.mark("ready")


func entity(id: String) -> Dictionary:
	for e in scene.get("entities", []):
		if e["id"] == id:
			return e
	return {}


## Its armour class now, as the server says it is (emberdelve-chr.3). In a fight the combat
## view's `armour` is the live number, because Shield and corrosion move it between scenes;
## outside one the entity's own `ac` is. 0 when the server has said neither.
func ac_of(id: String) -> int:
	var view = scene.get("combat", null)
	if view is Dictionary and view.get("armour", {}).has(id):
		return int(view["armour"][id])
	return int(entity(id).get("ac", 0))


## The room the party is standing in, in the RoomView shape — width, height, floorType,
## wallType, lighting, props, exits, origin, visited. {} before the first scene arrives.
func room() -> Dictionary:
	return room_by_id(String(scene.get("roomId", "")))


## Any room the server has ever mentioned — visited, or glimpsed through a current exit
## (spec §8b) — in the same RoomView shape as `room()`. {} for a room the client has not been
## told about; there is nothing to draw for it.
func room_by_id(room_id: String) -> Dictionary:
	for r in scene.get("rooms", []):
		if String(r.get("roomId", "")) == room_id:
			return r
	return {}


func prop(id: String) -> Dictionary:
	for p in room().get("props", []):
		if p["id"] == id:
			return p
	return {}


func marker(id: String) -> Dictionary:
	for m in scene.get("markers", []):
		if String(m.get("id", "")) == id:
			return m
	return {}


## Whether the server has told us this square is solid.
##
## A lookup, never a rule. The set arrives in the scene (SceneState.blocked) because the client
## owns no movement rule — invariant #1 — and it cannot be read off `props` either: an alcove is
## a prop you can walk into. Absent from the set is not a promise the move is legal; a creature
## may be standing there, and a hidden solid prop is deliberately not advertised.
func is_blocked(square: Vector2i) -> bool:
	for cell in scene.get("blocked", []):
		if int(cell.get("x", -1)) == square.x and int(cell.get("y", -1)) == square.y:
			return true
	return false


## The exit with this id, or {} if there is none. Mirrors dm.model.Exit.
##
## By id and not by square: an Exit carries the id of the DOOR prop standing in it, so the
## renderer, the DM and this lookup all address one thing. Clicking the floor square a door
## happens to stand on is a move, and reads like one.
func exit_by_id(exit_id: String) -> Dictionary:
	for e in room().get("exits", []):
		if String(e.get("id", "")) == exit_id:
			return e
	return {}


## Queued with the narration, in arrival order, and released when the voice reaches it.
##
## A hit point bar that empties while the attack die is still in the air has answered the
## question the die was asking — and one that empties twenty seconds before the narrator says
## the blow was struck is worse still. Both are the same bug: the world moving on a different
## clock from the voice describing it.
##
## The one exception is a confirmed party walk on an already settled exploration board.
## A typed move_entity arrives during resolution and stays in order with its turn.
func apply_diffs(list: Array) -> void:
	if list.size() == 1 and list[0].kind == "EntityMoved" and list[0].get("walk") is Dictionary \
			and entity(list[0].entityId).get("isPlayerControlled", false) and can_walk():
		_apply_now(list)
		return
	Clock.mark(func() -> void: _apply_now(list))


func _apply_now(list: Array) -> void:
	if scene.is_empty():
		return

	# Which side of a mode flip this batch crossed, decided in the loop and acted on after it:
	# the ceremony needs the CombatView, and that arrives in the CombatChanged diff sitting
	# behind the ModeChanged one.
	var opened := false
	var closed := false
	var announcements: Array[Callable] = []
	var walks: Array[Callable] = []

	for diff in list:
		match String(diff["kind"]):
			"EntityAdded":
				var added: Dictionary = diff["entity"]
				var existing := entity(String(added["id"]))
				if existing.is_empty():
					scene["entities"].append(added)
					announcements.append(func() -> void: entity_added.emit(added))
				else:
					# Idempotent by id. A replaced skeleton is a debug respawn, not a lid coming
					# off a second time.
					scene["entities"][_index_of_entity(String(added["id"]))] = added
					announcements.append(func() -> void: scene_changed.emit())

			"EntityRemoved":
				var at := _index_of_entity(String(diff["entityId"]))
				if at >= 0:
					scene["entities"].remove_at(at)

			"EntityMoved":
				var moving := entity(String(diff["entityId"]))
				if not moving.is_empty():
					var from := Vector2i(int(diff["fromX"]), int(diff["fromY"]))
					var to := Vector2i(int(diff["x"]), int(diff["y"]))
					moving["x"] = to.x
					moving["y"] = to.y
					var who := String(diff["entityId"])
					var walk = diff.get("walk")
					if walk is Dictionary:
						walks.append(func() -> void: travel_started.emit(who, to, walk))
					else:
						announcements.append(func() -> void: entity_moved.emit(who, from, to))

			"StatChanged":
				if String(diff["stat"]) == "hp":
					var hurt := entity(String(diff["entityId"]))
					if not hurt.is_empty():
						hurt["hp"] = int(diff["to"])
						if int(diff["to"]) <= 0 and int(diff["from"]) > 0:
							var who := String(diff["entityId"])
							announcements.append(func() -> void: entity_died.emit(who))

			"ModeChanged":
				var next := String(diff["mode"])
				if combat_held():
					_held_combat["mode"] = next
					continue
				if mode != next:
					opened = next == "COMBAT"
					closed = next == "EXPLORATION"
				mode = next

			"PropRevealed":
				var revealed: Dictionary = diff["prop"]
				var at_prop := _index_of_prop(String(revealed["id"]))
				if at_prop >= 0:
					room()["props"][at_prop] = revealed
				else:
					room()["props"].append(revealed)
					announcements.append(func() -> void: prop_revealed.emit(revealed))

			"CombatChanged":
				# Replaced wholesale, never merged. The server sends the entire legal picture
				# each time precisely so the client has no chance to hold a half-updated one.
				if combat_held():
					_held_combat["combat"] = diff["combat"]
					continue
				scene["combat"] = diff["combat"]
				announcements.append(disarm_shove)

			"RoomLightingChanged":
				var lit_id := String(diff["roomId"])
				var preset := String(diff["lighting"])
				for room_view in scene.get("rooms", []):
					if String(room_view.get("roomId", "")) == lit_id:
						room_view["lighting"] = preset
						break
				announcements.append(func() -> void: room_lighting_changed.emit(lit_id))

			"ConsumablesChanged":
				scene["potions"] = int(diff["potions"])
				scene["torches"] = int(diff["torches"])
				scene["rope"] = int(diff["rope"])
				scene["canSpendTorch"] = bool(diff["canSpendTorch"])

			"CanRestChanged":
				scene["canRest"] = bool(diff["canRest"])

			"PartyLightChanged":
				scene["partyLight"] = String(diff["partyLight"])

			"PropRemoved":
				var gone_id := String(diff["propId"])
				var gone_at := _index_of_prop(gone_id)
				if gone_at >= 0:
					room()["props"].remove_at(gone_at)
				if diff.has("blocked"):
					scene["blocked"] = diff["blocked"]
				if diff.has("loot"):
					scene["loot"] = int(diff["loot"])
				scene["holdingObjective"] = bool(diff.get("holdingObjective",
						scene.get("holdingObjective", false)))
				announcements.append(func() -> void: prop_removed.emit(gone_id))

			"DelveEnded":
				scene["ending"] = diff["ending"]
				_dismiss_leave_confirm()

			"MarkerPlaced":
				var placed: Dictionary = diff["marker"]
				var markers: Array = scene.get("markers", []).duplicate()
				var at_marker := _index_of_marker(String(placed.get("id", "")))
				if at_marker >= 0:
					markers[at_marker] = placed
				else:
					markers.append(placed)
				scene["markers"] = markers
				announcements.append(func() -> void: marker_placed.emit(placed))

	_settle_combat(opened, closed)   # Task 8
	# All facts have landed. Start the continuous walk before the general
	# redraw can mistake its destination for a position correction.
	for walk in walks:
		walk.call()
	scene_changed.emit()
	if opened or closed:
		mode_changed.emit(mode)
	for announce in announcements:
		announce.call()


func _index_of_entity(id: String) -> int:
	var entities: Array = scene.get("entities", [])
	for i in entities.size():
		if entities[i]["id"] == id:
			return i
	return -1


func _index_of_prop(id: String) -> int:
	var props: Array = room().get("props", [])
	for i in props.size():
		if props[i]["id"] == id:
			return i
	return -1


func _index_of_marker(id: String) -> int:
	var markers: Array = scene.get("markers", [])
	for i in markers.size():
		if String(markers[i].get("id", "")) == id:
			return i
	return -1


# ---- The transcript, the rolls, and the fight

const CEREMONY_MS := 1200
## How long the last fight's chrome takes to dissolve. The beat is dropped once it has, and that
## drop — not the mode flipping back — is what lets the exploration chrome return.
const COMBAT_CLOSE_MS := 400

signal transcript_changed()
signal roll_thrown(result: Dictionary)
signal roll_cleared()
signal strike(actor_id: String, target_id: String, connected: bool, at: int)
signal combat_changed()
signal combat_opened(order_size: int)
signal errored(message: String)
signal started_changed()
## One line as it reaches the record: { "speakerId", "text", "spoken", "dropped" }. The
## transcript joins a speaker's sentences into a paragraph; the subtitles want the sentence.
## "spoken" says the voice is about to say it; "dropped" that a new turn cut it from the voice.
signal line_said(line: Dictionary)

## Prose and rolls in one list, so the log preserves the order things actually happened in —
## the dice, then the narration that commits to them. Each entry is either
## { "kind": "prose", "speakerId": String, "text": String } or
## { "kind": "roll", "result": Dictionary }.
var transcript: Array[Dictionary] = []
var rolls: Array[Dictionary] = []

## True while the DM is mid-turn. Drives the thinking indicator and the input lockout.
var awaiting_dm := false

## The roll the tray is currently throwing, and when it arrived. Null when nothing is in flight.
var active_roll = null
## When the tray began fading, in Time.get_ticks_msec() terms. Null while it is still held.
var dice_dismiss_at = null

## The fight's chrome, or the last fight's while it fades. Separate from scene.combat because
## the chrome outlives the fight by design: the bar has to still have names and initiative
## totals to draw while it is dissolving, and by then the server has said the fight is over.
## { "view": Dictionary, "opened_at": int, "closing_at": int or null }
var combat_beat = null

## Whether the next line from the same speaker extends the last paragraph. Open from a turn's
## first line until the turn ends or a new one begins. Kept apart from awaiting_dm on purpose:
## a door click takes the floor before its arrival lands, and the floor is not the paragraph.
var _paragraph_open := false

var error_message := ""


func actions_held() -> bool:
	return awaiting_dm or Clock.in_motion()


## Openings and click arrivals are prose only once the server has sent the scene.
## A typed action can still move someone or start a fight in its reconcile pass.
func can_walk() -> bool:
	return mode == "EXPLORATION" and not on_foot and not scene.is_empty() and not in_clearing() \
		and not _waiting_for_scene and not _resolving and not _restarting \
		and not combat_held() and reaction.is_empty() and not scene.get("ending") is Dictionary \
		and not Clock.has_pending_effects()


func _reset_talk() -> void:
	transcript = []
	rolls = []
	awaiting_dm = started
	active_roll = null
	dice_dismiss_at = null
	combat_beat = null
	_paragraph_open = false
	error_message = ""
	Clock.silence_now()
	transcript_changed.emit()
	started_changed.emit()


## One way while a session runs. A dropped socket reconnects to a session already under way; it
## does not put the title back up, and the server will not narrate the opening twice.
##
## The DM has the floor from this moment, not from the moment its first token lands. Those are
## about 700ms apart, and in that window the debug bar was live and the input box was open —
## long enough to start a fight underneath the opening narration.
func set_started() -> void:
	started = true
	awaiting_dm = true
	started_changed.emit()


## A watch owns a paragraph, never the action bar or a combat hand-off.
func _journey(segment: Dictionary, journal_only: bool) -> void:
	append_narration(segment, true, journal_only)


func _finish_journey_cue() -> void:
	Clock.skip_journey()
	Clock.mark(func(): _paragraph_open = false, false)


## Narration arrives a sentence at a time. Consecutive sentences from the same speaker extend
## the current paragraph, so the transcript reads as prose rather than as a list of fragments.
##
## The transcript update is the queue's callback rather than something that happens now: the
## voice paces the text, so the player reads at the speed the DM is talking instead of racing
## twenty seconds ahead of it.
func append_narration(segment: Dictionary, journey := false, journal_only := false) -> void:
	var sample := crossing_metrics
	if sample != null and sample.listening and not journal_only and journey == (sample.destination == "vale"):
		sample.mark("first_narration")
	else:
		sample = null
	Clock.speak(segment, func() -> void:
		# The first word of narration is the tray's cue to leave.
		if active_roll != null and dice_dismiss_at == null:
			dismiss_dice()

		# The model's newlines are not paragraph breaks — emberdelve-7o6. Prose beside a
		# quotation arrives wrapped in them, and stored verbatim they rendered as blank lines
		# between every line of a parley. Breaks are decided below, by turn and by speaker.
		var text := _flatten(String(segment["text"]))
		if text.is_empty():
			return

		var last: Dictionary = transcript[-1] if not transcript.is_empty() else {}
		if _paragraph_open and last.get("kind", "") == "prose" \
				and last.get("speakerId", "") == segment["speakerId"]:
			last["text"] = _join_prose(String(last["text"]), text)
		else:
			transcript.append({"kind": "prose", "speakerId": String(segment["speakerId"]),
				"text": text})
			_paragraph_open = true
		if not journey:
			awaiting_dm = true
		if sample != null and not Clock.dropping():
			sample.revealed(Clock.is_enabled())
		transcript_changed.emit()
		line_said.emit({"speakerId": String(segment["speakerId"]), "text": text,
			"spoken": Clock.is_enabled() and not Clock.dropping(),
			"dropped": Clock.dropping()}), journey, journal_only)


## Behind the queue: clearing this early would end the thinking indicator while lines were still
## appearing, and break the paragraph merging above.
func end_narration() -> void:
	if crossing_metrics != null:
		# A road watch streams independently. Its NarrationEnd only closes the dungeon turn.
		if crossing_metrics.destination.is_empty() and crossing_metrics.request == "freeText":
			crossing_metrics = null
		elif crossing_metrics.destination != "vale":
			crossing_metrics.listening = false
			crossing_metrics.mark("narration_end")
	_resolving = false
	Clock.mark(_finish_narration.bind(_scene_serial), false)


func _finish_narration(serial: int) -> void:
	# The party can enter a clearing while the exit watch is still being spoken.
	# Only the clearing's own end can release that fight and send spoken.
	if serial != _scene_serial or _waiting_for_scene:
		return
	awaiting_dm = false
	_paragraph_open = false
	_crossing = false
	_release_held_combat()
	transcript_changed.emit()
	if not on_foot:
		Net.spoken()


## The threat has been heard. Measure the whole hold, including any words already in the
## queue, before the drums and initiative bar start.
func _release_held_combat() -> void:
	if not combat_held():
		return
	var held := _held_combat
	_held_combat = {}
	if held["combat"] == null or String(held["mode"]) != "COMBAT":
		return
	if crossing_metrics != null:
		crossing_metrics.mark("initiative")
	print("[combat] %s held %d ms before initiative" % [
			scene.get("roomId", ""), Time.get_ticks_msec() - int(held.held_since_ms)])
	scene["combat"] = held["combat"]
	mode = "COMBAT"
	_settle_combat(true, false)
	scene_changed.emit()
	mode_changed.emit(mode)


func say_as_player(text: String) -> void:
	# A new turn drops the rest of the last one, but lets the sentence in the air finish.
	Clock.silence()
	_paragraph_open = false
	transcript.append({"kind": "prose", "speakerId": "player", "text": text})
	_resolving = true
	awaiting_dm = true
	transcript_changed.emit()
	line_said.emit({"speakerId": "player", "text": text, "spoken": false, "dropped": false})


## Every exit commit goes through here. The arrival holds the exploration bar dead while doors
## stay live — spec §8d. A way-out click asks in the chin instead of sending; a typed use_exit
## does not come through this path.
func cross_exit(exit_id: String) -> void:
	var exit := exit_by_id(exit_id)
	if bool(exit.get("wayOut", false)):
		leave_confirm = {
			"exit_id": exit_id,
			"holding": bool(scene.get("holdingObjective", false)),
		}
		leave_confirm_changed.emit()
		return
	_send_cross(exit_id)


func confirm_leave() -> void:
	var id := String(leave_confirm.get("exit_id", ""))
	leave_confirm = {}
	leave_confirm_changed.emit()
	if id.is_empty():
		return
	_send_cross(id)


func stay() -> void:
	leave_confirm = {}
	leave_confirm_changed.emit()


func _dismiss_leave_confirm() -> void:
	if not (scene.get("ending") is Dictionary):
		return
	if leave_confirm.is_empty():
		return
	leave_confirm = {}
	leave_confirm_changed.emit()


func _send_cross(exit_id: String) -> void:
	Clock.silence()
	# The arrival is a new room, not more of the last turn — emberdelve-2ks. This click takes
	# the floor before the arrival lands, which is what used to join the two.
	_paragraph_open = false
	awaiting_dm = true
	_crossing = true
	_waiting_for_scene = true
	transcript_changed.emit()
	Net.enter_exit(exit_id)


## A click on a glyph. Same family as useProp; starts a turn so the DM hears which
## fact the player pointed at.
func inspect_marker(marker_id: String) -> void:
	Clock.silence()
	_paragraph_open = false
	awaiting_dm = true
	transcript_changed.emit()
	Net.use_prop(marker_id, "inspect")


## Every roll reaches the log; only dramatic ones get thrown.
##
## Queued like everything else, so "the dice decide, then the DM speaks" is true by construction
## rather than by luck. A dramatic roll holds the queue for as long as it is in the air, which
## is what stops narration that commits to a result from arriving ahead of the die showing it.
func add_roll(result: Dictionary) -> void:
	var dramatic := Tumble.is_dramatic(result)
	var request: Dictionary = result["request"]

	# Holding the whole queue rather than the swing alone is what keeps the order true: the hit
	# point bar, the damage line and the blow are all consequences of this roll, and none of
	# them may arrive before the player has read what the roll said.
	var beat := Tumble.IMPACT_BEAT_MS if request["purpose"] == "ATTACK" else 0
	var airtime := (Tumble.reveal_at(result["faces"].size()) + beat) if dramatic else 0

	if dramatic:
		Clock.hold(airtime, func() -> void:
			rolls.append(result)
			_throw(result))
		Clock.mark(_settle_roll.bind(result))
	else:
		Clock.mark(func() -> void:
			rolls.append(result)
			_settle_roll(result))


func _throw(result: Dictionary, group: Array = []) -> void:
	active_roll = {"result": result, "started_at": Time.get_ticks_msec(), "group": group}
	dice_dismiss_at = null
	roll_thrown.emit(result)


## A group shares one animation and one gate. The log still has each saver's full roll.
func _on_save_group(results: Array) -> void:
	if results.is_empty():
		return
	# A save with advantage has a second die. Use the last landing for the shared reveal.
	var longest: Dictionary = results[0]
	for result in results:
		if result.faces.size() > longest.faces.size():
			longest = result
	Clock.hold(Tumble.reveal_at(longest.faces.size()), func() -> void:
		rolls.append_array(results)
		_throw(longest, results))
	# Leave the verdicts up for a beat before any follow-up save takes the tray.
	Clock.hold(Tumble.IMPACT_BEAT_MS, func() -> void:
		for result in results:
			transcript.append({"kind": "roll", "result": result})
		transcript_changed.emit())


## Only a final verdict reaches the log, strike animation and sound.
func _settle_roll(result: Dictionary) -> void:
	transcript.append({"kind": "roll", "result": result})
	transcript_changed.emit()
	var request: Dictionary = result["request"]
	if request["purpose"] == "ATTACK" and request["targetId"] != null:
		var hit: bool = result["outcome"] == "HIT" or result["outcome"] == "CRIT"
		strike.emit(String(request["actorId"]), String(request["targetId"]), hit,
			Time.get_ticks_msec())
		if dice_dismiss_at == null:
			dismiss_dice()


func clear_dice() -> void:
	active_roll = null
	roll_cleared.emit()


func dismiss_dice() -> void:
	dice_dismiss_at = Time.get_ticks_msec()


## Errors bypass the queue: a stuck turn must never be hidden behind a die or a sentence.
func set_error(message: String) -> void:
	crossing_metrics = null
	# An error is the one case worth cutting mid-word for.
	Clock.silence_now()
	error_message = message
	_resolving = false
	_waiting_for_scene = false
	awaiting_dm = false
	errored.emit(message)


## A socket that drops and reconnects during a fight rejoins one already in progress. Backdated
## past the ceremony so the drums do not announce something that happened minutes ago.
func _adopt_combat_from_scene() -> void:
	var view = scene.get("combat", null)
	if view == null:
		combat_beat = null
		return
	combat_beat = {"view": view, "opened_at": Time.get_ticks_msec() - CEREMONY_MS,
		"closing_at": null}
	combat_changed.emit()


## The combat chrome after a batch of diffs. Not pure, and deliberately so — this is the first
## point at which both facts the opening beat needs are known: that the mode flipped, and who is
## in the initiative order.
func _settle_combat(opened: bool, closed: bool) -> void:
	var now := Time.get_ticks_msec()
	var view = scene.get("combat", null)

	if opened and view != null:
		# Everything downstream waits behind the ceremony: the DM's first line about the fight,
		# the creature's opening move, and every consequence of it. The same gate the dice use,
		# for the same reason — a beat the narrator talks over is not a beat.
		Clock.hold(CEREMONY_MS, func() -> void: pass)
		combat_beat = {"view": view, "opened_at": now, "closing_at": null}
		combat_opened.emit(view["order"].size())
		combat_changed.emit()
		return

	if closed:
		# The retained view is the last live one. `view` is already null by now, and the bar has
		# to keep drawing names and totals all the way through its dissolve.
		if combat_beat != null and combat_beat["closing_at"] == null:
			combat_beat["closing_at"] = now
			combat_changed.emit()
			var closing: Dictionary = combat_beat
			get_tree().create_timer(COMBAT_CLOSE_MS / 1000.0).timeout.connect(
				func() -> void: _drop_closed_beat(closing))
		return

	if view == null:
		return

	# An ordinary update — the turn passing, movement spent, someone going down. The backdated
	# fallback covers a CombatChanged arriving without an opening, which is what a mid-fight
	# reconnect looks like if the scene has not landed yet.
	if combat_beat != null:
		combat_beat["view"] = view
	else:
		combat_beat = {"view": view, "opened_at": now - CEREMONY_MS, "closing_at": null}
	combat_changed.emit()


## Picks the way to shove; the next click on a foe the server lists sends it. `""` disarms.
func arm_shove(way: String) -> void:
	if shove_mode == way:
		return
	shove_mode = way
	footprints = []
	shove_changed.emit()


## Footprints answer the spell that is armed; a late answer for one since disarmed is dropped.
func _on_footprints(spell: String, list: Array) -> void:
	if shove_mode != "AREA:" + spell:
		return
	footprints = list
	shove_changed.emit()


## Throw the incoming die once. The player sees the offer after the die lands, and
## only the server's matching result releases the strike.
func _on_reaction_prompt(prompt: Dictionary) -> void:
	var attack: Dictionary = prompt["attack"]
	Clock.hold(Tumble.reveal_at(attack.faces.size()), func() -> void:
		_pending_attack_id = prompt["promptId"]
		_throw(attack))
	# The window is the server's from the moment the panel shows, not from the moment the offer
	# arrived: the offer waits here behind the voice, and a window counted from arrival ran out
	# before a long sentence did (playtest 2026-12-17, emberdelve-3zf). A turn interrupted under
	# it declines at once rather than leave the enemy waiting on a panel that will never show.
	Clock.mark(func() -> void:
		if Clock.dropping():
			Net.react(String(prompt["reactorId"]), String(prompt["promptId"]), false)
			return
		Net.reaction_shown(String(prompt["promptId"]))
		_show_reaction(prompt, int(prompt["timeoutMs"])))


func _show_reaction(prompt: Dictionary, remaining_ms: int) -> void:
	reaction = prompt.duplicate()
	reaction["timeoutMs"] = remaining_ms
	reaction_changed.emit()
	var id: String = prompt["promptId"]
	get_tree().create_timer(remaining_ms / 1000.0, true, false, true).timeout.connect(
		_close_reaction.bind(id))


func _close_reaction(id: String) -> void:
	if reaction.get("promptId") == id:
		reaction = {}
		reaction_changed.emit()


func _on_reaction_result(id: String, result: Dictionary) -> void:
	Clock.mark(func() -> void:
		if _pending_attack_id != id:
			return
		_pending_attack_id = ""
		_close_reaction(id)
		rolls.append(result)
		_settle_roll(result))


func answer_reaction(take: bool) -> void:
	if reaction.is_empty():
		return
	var id: String = reaction["promptId"]
	Net.react(reaction["reactorId"], id, take)
	_close_reaction(id)


func disarm_shove() -> void:
	arm_shove("")


## Only the beat that started dissolving. A fight opened inside the dissolve, a reconnect, or a
## reset has already replaced it, and dropping that one would hide a live fight.
func _drop_closed_beat(closing: Dictionary) -> void:
	if not is_same(combat_beat, closing):
		return
	combat_beat = null
	combat_changed.emit()


## One line of prose: every run of whitespace that holds a newline becomes a single space.
func _flatten(text: String) -> String:
	var breaks := RegEx.create_from_string("\\s*\\n\\s*")
	return breaks.sub(text, " ", true).strip_edges()


## Segments arrive pre-trimmed of nothing, so join with exactly one space.
func _join_prose(existing: String, addition: String) -> String:
	var left := existing.strip_edges(false, true)
	var right := addition.strip_edges(true, false)
	if left.is_empty():
		return right
	if right.is_empty():
		return left
	return "%s %s" % [left, right]
