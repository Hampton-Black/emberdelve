extends Node

## One connection for the whole game. The server is authoritative (invariant #1) — everything
## arriving here is applied as told, never recomputed.
##
## Does not apply diffs, speak, or draw. It turns bytes into signals and back.
##
## WebSocketPeer has no signals of its own, so it is polled from _process. That is the Godot
## idiom and it is also what keeps the 100ms click-to-move budget: a click sends on the same
## frame it was made.

signal hello(demo_mode: bool, voice: bool, dm: bool)
signal scene(state: Dictionary)
signal diffs(list: Array)
signal narration(segment: Dictionary, journal_only: bool)
signal journey(segment: Dictionary, journal_only: bool)
signal narration_end()
signal crossing_requested(start_us: int, kind: String)
signal roll(result: Dictionary)
signal save_group(results: Array)
signal reaction_result(prompt_id: String, result: Dictionary)
signal error(message: String)
## Where a picked area spell can be aimed (M5 phase 3b): `{aim: {x, y}, squares: [{x, y}]}` each.
signal footprints(spell: String, list: Array)
## A reaction the hero can spend now; the enemy turn is held until it is answered.
signal reaction_prompt(prompt: Dictionary)
signal connected()
signal woodland(message: Dictionary)
signal region_title()
signal region_over(report: Dictionary)
signal disconnected(reason: String)

const RECONNECT_DELAY_SECONDS := 1.0
## The largest message the client will take. WebSocketPeer's default is 64 KiB, and Shatter's
## footprints (every square in 60 ft, each with its sphere) passed it in a big room: the socket
## closed with 1009 and the client reconnected, which looked like the spell doing nothing.
const INBOUND_BUFFER_BYTES := 4 * 1024 * 1024

var _socket := WebSocketPeer.new()
var _state := WebSocketPeer.STATE_CLOSED
var _retry_at := 0.0
var _want_connection := false


func _ready() -> void:
	# A test run must never reach a real server. Autoloads are ready before any test script
	# runs, so this cannot be a flag a test sets — it has to be read off the command line.
	# A test that wants the socket calls open() itself.
	if started_for_tests():
		return
	open()


## True when this process was started to run the suite. GUT is launched as
## `-s addons/gut/gut_cmdln.gd`, and the engine leaves that path on the command line.
static func started_for_tests() -> bool:
	for arg in OS.get_cmdline_args():
		if arg.ends_with("gut_cmdln.gd"):
			return true
	return false


func open() -> void:
	_want_connection = true
	_retry_at = 0.0


func close() -> void:
	_want_connection = false
	if _socket.get_ready_state() == WebSocketPeer.STATE_OPEN:
		_socket.close()
		_socket.poll()


func _process(_delta: float) -> void:
	if not _want_connection:
		return

	if _state == WebSocketPeer.STATE_CLOSED:
		# The server is a terminal process that gets restarted a dozen times an evening. Quietly
		# reattaching is the loop a developer actually lives in; a modal that has to be dismissed
		# every time is not.
		var now := Time.get_ticks_msec() / 1000.0
		if now < _retry_at:
			return
		_retry_at = now + RECONNECT_DELAY_SECONDS
		_socket.inbound_buffer_size = INBOUND_BUFFER_BYTES
		var err := _socket.connect_to_url(Link.ws_url())
		if err != OK:
			return

	_socket.poll()
	var next := _socket.get_ready_state()

	if next != _state:
		if next == WebSocketPeer.STATE_OPEN:
			connected.emit()
		elif next == WebSocketPeer.STATE_CLOSED and _state != WebSocketPeer.STATE_CLOSED:
			var reason := _socket.get_close_reason()
			push_warning("[net] socket closed: %d %s" % [_socket.get_close_code(), reason])
			disconnected.emit(reason)
		_state = next

	while _socket.get_ready_state() == WebSocketPeer.STATE_OPEN \
			and _socket.get_available_packet_count() > 0:
		receive(_socket.get_packet().get_string_from_utf8())


## Turn one raw frame into a signal. Public so tests can push fixtures without a server.
func receive(raw: String) -> void:
	var parsed = JSON.parse_string(raw)
	if typeof(parsed) != TYPE_DICTIONARY:
		push_error("[net] unparseable server message: " + raw)
		return
	dispatch(parsed)


func dispatch(message: Dictionary) -> void:
	match String(message.get("type", "")):
		"regionTitle":
			region_title.emit()
		"regionOver":
			region_over.emit(message)
		"woodland":
			woodland.emit(message.data)
		"hello":
			# `get` with a default, because the field is additive and an older server predates
			# it. Never `if message.dm:` — that is also false for an explicit false.
			hello.emit(
				bool(message.get("demoMode", false)),
				bool(message.get("voice", false)),
				bool(message.get("dm", false)))
		"scene":
			scene.emit(message["scene"])
		"diffs":
			# One signal per batch. Table applies the whole list, then emits once.
			diffs.emit(message["diffs"])
		"narration":
			narration.emit(message["segment"], bool(message.get("journalOnly", false)))
		"journey":
			journey.emit(message["segment"], message["journalOnly"])
		"narrationEnd":
			narration_end.emit()
		"roll":
			roll.emit(message["result"])
		"error":
			error.emit(String(message.get("message", "")))
		"footprints":
			footprints.emit(String(message.get("spell", "")), message.get("footprints", []))
		"saveGroup":
			save_group.emit(message["results"])
		"reactionResult":
			reaction_result.emit(message["promptId"], message["result"])
		"reactionPrompt":
			reaction_prompt.emit(message)
		_:
			# A message type this client does not know is not a crash. The server and the two
			# clients drift by exactly one field at a time during the bridge.
			pass


## Every payload handed to [method send], oldest first. Chrome tests watch this
## because send() itself is silent when the socket is closed and a different
## silent when it is open — neither is a thing the overlay should have to know.
var outbound: Array[Dictionary] = []


func send(message: Dictionary) -> void:
	# A typed action only becomes a crossing if a destination actually comes back.
	var kind := String(message.get("type", ""))
	if kind in ["enterExit", "freeText"] or (kind == "travel" and message.get("action") == "enter"):
		message = message.duplicate()
		message.crossingId = Time.get_ticks_usec()
		crossing_requested.emit(message.crossingId, "enter" if kind == "travel" else kind)
	outbound.append(message)
	if _socket.get_ready_state() != WebSocketPeer.STATE_OPEN:
		push_warning("[net] dropped message, socket not open: " + str(message))
		return
	_socket.send_text(JSON.stringify(message))


# ---- The client messages, named rather than spelled out at every call site.

## [param pregen] is the hero picked on the title screen, a content id; empty keeps the server's.
func begin(pregen: String = "") -> void:
	var message := {"type": "begin"}
	if not pregen.is_empty():
		message["pregen"] = pregen
	send(message)

func restart() -> void:
	send({"type": "restart"})

func free_text(actor_id: String, text: String) -> void:
	send({"type": "freeText", "actorId": actor_id, "text": text})

func move_to(actor_id: String, x: int, y: int, displayed: Variant = null) -> void:
	var request := {"type": "moveTo", "actorId": actor_id, "x": x, "y": y}
	if displayed is Vector2i:
		request["displayed"] = {"x": displayed.x, "y": displayed.y}
	send(request)

func enter_exit(exit_id: String) -> void:
	send({"type": "enterExit", "exitId": exit_id})

func attack(actor_id: String, target_id: String) -> void:
	send({"type": "attack", "actorId": actor_id, "targetId": target_id})

func end_turn(actor_id: String) -> void:
	send({"type": "endTurn", "actorId": actor_id})

## M5 phase 1. The server decides whether each is legal now, exactly as for attack.
func dash(actor_id: String) -> void:
	send({"type": "dash", "actorId": actor_id})

func disengage(actor_id: String) -> void:
	send({"type": "disengage", "actorId": actor_id})

func dodge(actor_id: String) -> void:
	send({"type": "dodge", "actorId": actor_id})

## [param mode] is "KNOCK_DOWN" or "PUSH".
func shove(actor_id: String, target_id: String, mode: String) -> void:
	send({"type": "shove", "actorId": actor_id, "targetId": target_id, "mode": mode})

func stand(actor_id: String) -> void:
	send({"type": "stand", "actorId": actor_id})

## M5 phase 2. Grapple is aimed like a shove; escape and release name only the actor.
func grapple(actor_id: String, target_id: String) -> void:
	send({"type": "grapple", "actorId": actor_id, "targetId": target_id})

func escape(actor_id: String) -> void:
	send({"type": "escape", "actorId": actor_id})

func release(actor_id: String) -> void:
	send({"type": "release", "actorId": actor_id})

## A ranged attack at a creature in CombatView.rangedTargets (M5 phase 3a).
func shoot(actor_id: String, target_id: String) -> void:
	send({"type": "shoot", "actorId": actor_id, "targetId": target_id})

## M5 phase 3a: class features. The server decides whether each is open (CombatView.actions).
func second_wind(actor_id: String) -> void:
	send({"type": "secondWind", "actorId": actor_id})

func action_surge(actor_id: String) -> void:
	send({"type": "actionSurge", "actorId": actor_id})

func steady_aim(actor_id: String) -> void:
	send({"type": "steadyAim", "actorId": actor_id})

## [param action] is "DASH" or "DISENGAGE", taken as the bonus action.
func cunning_action(actor_id: String, action: String) -> void:
	send({"type": "cunningAction", "actorId": actor_id, "action": action})

## M5 phase 3b: spells. The server lists what can be cast at whom in CombatView.spells.
func cast(actor_id: String, spell: String, target_id: String) -> void:
	send({"type": "cast", "actorId": actor_id, "spell": spell, "targetId": target_id})

func cast_area(actor_id: String, spell: String, x: int, y: int) -> void:
	send({"type": "castArea", "actorId": actor_id, "spell": spell, "x": x, "y": y})

## Asks where an area spell can go; answered by [signal footprints]. Read-only on the server.
func request_footprints(actor_id: String, spell: String) -> void:
	send({"type": "footprints", "actorId": actor_id, "spell": spell})

func turn_undead(actor_id: String) -> void:
	send({"type": "turnUndead", "actorId": actor_id})

func preserve_life(actor_id: String) -> void:
	send({"type": "preserveLife", "actorId": actor_id})

## The answer to a reaction prompt: [param take] casts it, false lets the blow land.
func react(actor_id: String, prompt_id: String, take: bool) -> void:
	send({"type": "react", "actorId": actor_id, "promptId": prompt_id, "take": take})

## The reaction panel is on screen: the server's answer window starts now (emberdelve-3zf).
func reaction_shown(prompt_id: String) -> void:
	send({"type": "reactionShown", "promptId": prompt_id})

## The voice has reached the end of a DM turn. A fight that turn left on the enemy's initiative
## starts on this, not under the narration (emberdelve-hwn).
func spoken() -> void:
	send({"type": "spoken"})

func use_item(actor_id: String, item: String) -> void:
	send({"type": "useItem", "actorId": actor_id, "item": item})

func rest(actor_id: String) -> void:
	send({"type": "rest", "actorId": actor_id})

func use_prop(prop_id: String, action: String) -> void:
	send({"type": "useProp", "propId": prop_id, "action": action})

## The seven debug messages. They exist so the feel can be tuned with no model, no key and no
## latency in the path — see Task 13.
func debug(message: Dictionary) -> void:
	send(message)
