extends Node3D

## Offline socket check. Room owns all bay widths, corners, trim and door placement.
## Only this sample swaps the two full spans flanking the north door.
const ASHLAR := preload("res://world/kits/crypt/ashlar.glb")
const EDGE := preload("res://world/kits/crypt/edge.glb")
const BASALT := preload("res://world/kits/crypt/basalt.glb")
const SCREE := preload("res://world/kits/crypt/scree.glb")
const CONTENT := "res://../server/src/main/resources/content/rooms/crypt.json"
const SESSION := "res://../server/src/test/resources/sessions/tiled-entrance.jsonl"

var room := Room.new()
var north: float
var span: int
var door: WallBay
var pillar: MeshProp
var edges: Array[Node3D] = []
var replacements: Array[Node3D] = []


static func fixture(generated: bool) -> Dictionary:
	if not generated:
		return JSON.parse_string(FileAccess.get_file_as_string(ProjectSettings.globalize_path(CONTENT)))
	var file := FileAccess.open(ProjectSettings.globalize_path(SESSION), FileAccess.READ)
	file.get_line() # SessionStarted. Read the recorded SiteLaidOut, never reroll a room.
	return JSON.parse_string(file.get_line()).rooms[0]


func build(view: Dictionary) -> void:
	span = int(view.width)
	north = -0.5 * view.height
	add_child(room)
	room.build(view, view.roomId)
	room.get_node("Torches").hide()
	var bays := room.get_node("Walls").get_children()
	for bay: WallBay in bays:
		if is_equal_approx(bay.position.z, north) and bay.has_meta("exit_id"):
			door = bay
	# Keep the native frame, corners and short returns. Use the first full
	# solid on either side, even when a half-bay separates it from the frame.
	for side in [-1, 1]:
		var nearest: WallBay
		for bay: WallBay in bays:
			var dx: float = (bay.position.x - door.position.x) * side
			if not is_equal_approx(bay.position.z, north) or dx <= 0 or bay.width != 2.0:
				continue
			if bay.get_meta("wall_variant") == "frame":
				continue
			if nearest == null or dx < absf(nearest.position.x - door.position.x):
				nearest = bay
		if nearest != null:
			nearest.get_child(0).hide()
			var piece := ASHLAR.instantiate() as Node3D
			nearest.add_child(piece)
			replacements.append(piece)

	# A single exposed sample run, not a guess at the neighbouring room.
	for i in span:
		var edge := EDGE.instantiate() as Node3D
		edge.position = Vector3(i + 0.5 - span * 0.5, 0, north)
		add_child(edge)
		edges.append(edge)
		var rock := (SCREE if i % 3 == 1 else BASALT).instantiate() as Node3D
		rock.position = edge.position + Vector3(0, -0.42 - 0.08 * (i % 3), -0.18)
		rock.rotation.y = (i % 4) * PI / 2
		add_child(rock)
	for prop in view.props:
		if prop.get("appearance") == "pillar" and not prop.get("hidden", false):
			var size := Vector2i(span, int(view.height))
			pillar = PropPlace.into(self, prop, view.roomId, Grid.to_world(prop.x, prop.y, size))
			break
