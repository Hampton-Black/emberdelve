extends GutTest

var seen: Array[Dictionary]
var socket: Node


func before_each() -> void:
	# Partial wire fixtures belong to this test. Leave the autoload's Table listeners intact.
	socket = autofree(preload("res://autoload/net.gd").new())
	seen = []
	socket.scene.connect(func(s): seen.append({"kind": "scene", "value": s}))
	socket.diffs.connect(func(d): seen.append({"kind": "diffs", "value": d}))
	socket.roll.connect(func(r): seen.append({"kind": "roll", "value": r}))
	socket.narration.connect(func(s, journal_only): seen.append({"kind": "narration",
		"value": s, "journal_only": journal_only}))
	socket.narration_end.connect(func(): seen.append({"kind": "narrationEnd", "value": null}))
	socket.error.connect(func(m): seen.append({"kind": "error", "value": m}))
	socket.hello.connect(func(d, v, x): seen.append({"kind": "hello",
		"value": {"demoMode": d, "voice": v, "dm": x}}))


func test_hello_carries_all_three_flags() -> void:
	socket.dispatch({"type": "hello", "demoMode": true, "voice": false, "dm": true})
	assert_eq(seen[0]["kind"], "hello")
	assert_eq(seen[0]["value"]["dm"], true)
	assert_eq(seen[0]["value"]["voice"], false)


func test_an_old_server_without_the_dm_field_is_read_as_no_dm() -> void:
	socket.dispatch({"type": "hello", "demoMode": false, "voice": false})
	assert_eq(seen[0]["value"]["dm"], false)


func test_a_scene_arrives_whole() -> void:
	socket.dispatch({"type": "scene", "scene": {"roomId": "crypt", "width": 12}})
	assert_eq(seen[0]["kind"], "scene")
	assert_eq(seen[0]["value"]["roomId"], "crypt")


func test_diffs_arrive_as_one_batch() -> void:
	socket.dispatch({"type": "diffs", "diffs": [
		{"kind": "EntityMoved", "entityId": "skeleton"},
		{"kind": "StatChanged", "entityId": "fighter"},
	]})
	assert_eq(seen.size(), 1, "one signal per batch, never one per diff")
	assert_eq(seen[0]["value"].size(), 2)


func test_narration_end_has_no_payload() -> void:
	socket.dispatch({"type": "narrationEnd"})
	assert_eq(seen[0]["kind"], "narrationEnd")


func test_a_roll_keeps_its_faces_as_a_list() -> void:
	# Invariant #5. Never collapsed to a total before the tray.
	socket.dispatch({"type": "roll", "result": {"faces": [18, 4], "total": 23}})
	assert_eq(seen[0]["value"]["faces"], [18, 4])


func test_an_unknown_message_type_is_ignored_not_fatal() -> void:
	socket.dispatch({"type": "somethingFromTheFuture"})
	assert_eq(seen, [])


func test_unparseable_json_is_ignored_not_fatal() -> void:
	socket.receive("{ this is not json")
	assert_eq(seen, [])
	# The parse error and push_error are intentional (M0: log and surface); do not "fix" them away.
	assert_engine_error("error != Error::OK")
	assert_push_error("unparseable server message")


## Shatter's footprints in a big room run past WebSocketPeer's 64 KiB default; a smaller
## buffer closes the socket with 1009 and the spell silently does nothing (2026-12-16).
func test_the_socket_takes_a_message_larger_than_the_engine_default() -> void:
	assert_gte(socket.INBOUND_BUFFER_BYTES, 1024 * 1024)
