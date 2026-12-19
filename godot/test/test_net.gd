extends GutTest

var seen: Array[Dictionary]


func before_each() -> void:
	seen = []
	Net.scene.connect(func(s): seen.append({"kind": "scene", "value": s}))
	Net.diffs.connect(func(d): seen.append({"kind": "diffs", "value": d}))
	Net.roll.connect(func(r): seen.append({"kind": "roll", "value": r}))
	Net.narration.connect(func(s): seen.append({"kind": "narration", "value": s}))
	Net.narration_end.connect(func(): seen.append({"kind": "narrationEnd", "value": null}))
	Net.error.connect(func(m): seen.append({"kind": "error", "value": m}))
	Net.hello.connect(func(d, v, x): seen.append({"kind": "hello",
		"value": {"demoMode": d, "voice": v, "dm": x}}))


func after_each() -> void:
	for connection in [Net.scene, Net.diffs, Net.roll, Net.narration, Net.narration_end,
			Net.error, Net.hello]:
		for c in connection.get_connections():
			connection.disconnect(c["callable"])


func test_hello_carries_all_three_flags() -> void:
	Net.dispatch({"type": "hello", "demoMode": true, "voice": false, "dm": true})
	assert_eq(seen[0]["kind"], "hello")
	assert_eq(seen[0]["value"]["dm"], true)
	assert_eq(seen[0]["value"]["voice"], false)


func test_an_old_server_without_the_dm_field_is_read_as_no_dm() -> void:
	Net.dispatch({"type": "hello", "demoMode": false, "voice": false})
	assert_eq(seen[0]["value"]["dm"], false)


func test_a_scene_arrives_whole() -> void:
	Net.dispatch({"type": "scene", "scene": {"roomId": "crypt", "width": 12}})
	assert_eq(seen[0]["kind"], "scene")
	assert_eq(seen[0]["value"]["roomId"], "crypt")


func test_diffs_arrive_as_one_batch() -> void:
	Net.dispatch({"type": "diffs", "diffs": [
		{"kind": "EntityMoved", "entityId": "skeleton"},
		{"kind": "StatChanged", "entityId": "fighter"},
	]})
	assert_eq(seen.size(), 1, "one signal per batch, never one per diff")
	assert_eq(seen[0]["value"].size(), 2)


func test_narration_end_has_no_payload() -> void:
	Net.dispatch({"type": "narrationEnd"})
	assert_eq(seen[0]["kind"], "narrationEnd")


func test_a_roll_keeps_its_faces_as_a_list() -> void:
	# Invariant #5. Never collapsed to a total before the tray.
	Net.dispatch({"type": "roll", "result": {"faces": [18, 4], "total": 23}})
	assert_eq(seen[0]["value"]["faces"], [18, 4])


func test_an_unknown_message_type_is_ignored_not_fatal() -> void:
	Net.dispatch({"type": "somethingFromTheFuture"})
	assert_eq(seen, [])


func test_unparseable_json_is_ignored_not_fatal() -> void:
	Net.receive("{ this is not json")
	assert_eq(seen, [])
	# The parse error and push_error are intentional (M0: log and surface); do not "fix" them away.
	assert_engine_error("error != Error::OK")
	assert_push_error("unparseable server message")


## Shatter's footprints in a big room run past WebSocketPeer's 64 KiB default; a smaller
## buffer closes the socket with 1009 and the spell silently does nothing (2026-12-16).
func test_the_socket_takes_a_message_larger_than_the_engine_default() -> void:
	assert_gte(Net.INBOUND_BUFFER_BYTES, 1024 * 1024)


## A redirect mid-walk names the square the figure is drawn on, which the server uses only to
## start the new walk's animation from there. A move from rest carries no hint.
func test_a_move_carries_the_drawn_square_only_when_given() -> void:
	Net.outbound.clear()
	Net.move_to("fighter", 7, 4, Vector2i(3, 2))
	Net.move_to("fighter", 7, 4)
	assert_eq(Net.outbound.size(), 2)
	if Net.outbound.size() < 2:
		return
	var redirect: Dictionary = Net.outbound[0]
	assert_eq(redirect["type"], "moveTo")
	assert_eq(int(redirect["x"]), 7)
	assert_eq(int(redirect["y"]), 4)
	assert_eq(int(redirect["displayed"]["x"]), 3)
	assert_eq(int(redirect["displayed"]["y"]), 2)
	assert_false(Net.outbound[1].has("displayed"), "no hint without a walk under way")
	Net.outbound.clear()
