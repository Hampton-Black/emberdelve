class_name Room
extends Node3D

## Floor, walls, and the wall-torch lights, for one room — the room the party is standing in or
## any other room on the board. World owns the whole set and rebuilds it only when `roomId`
## changes (invariant #4); this node reads nothing from Table, so both go through one build path.
## Stone choices depend only on the room's fixed features, so they survive a crossing.

## Measured 2026-08-22 on the imported KayKit wall.gltf in kit units.
## AABB size (4.000, 4.000, 1.000). A full wall spans two squares.
## Floor tiles keep their one-square footprint.
const KAYKIT_MODULE := 4.0
const WALL_UNIT := 1.0
const WALL_DEPTH := WallBay.DEPTH
const WALL_ANGLES := {"NORTH": 0.0, "SOUTH": PI, "WEST": PI / 2, "EAST": -PI / 2}
const MAX_TORCH_LIGHTS := 10
const WALL_TORCH_Y := 0.72
const TORCH_HEIGHT := 0.65
const TORCH_FOOTPRINT := 0.4
## Godot energy, not Three.js candela. Retuned so the fires light the perimeter and the
## middle of a generated room is still a dark floor, not a sunlit one.
const TORCH_ENERGY := 3.2
const TORCH_RANGE := 7.0
const TORCH_INSET := WALL_DEPTH * 0.5
## Near-black with a cold cast, for a room nobody has walked into yet. Not pure black: a
## silhouette says "stone, further in"; a void says the renderer has fallen over.
const UNLIT_TINT := Color(0.043, 0.043, 0.055)
const EMBER := Color(1.0, 0.6039216, 0.2392157)
const FLAME_CORE := Color(1.0, 0.8313726, 0.5372549)
## BRAZIERLIT is zero on purpose: the room's fires stand on its floor as props, and a wall full of
## torches is what made a carried light pointless. See `LightingPreset`.
## DARK hangs DIM's brackets and never lights them. Played 2026-12-13: a dead torch, or a chapel
## whose notes say its sconces are cold, must show cold sconces — not burning ones, and not bare
## walls that make the narrator's sconces a lie.
const TORCH_SPACING := {
	"TORCHLIT": 3,
	"BRAZIERLIT": 0,
	"DIM": 5,
	"DARK": 5,
}
const UNLIT_PRESETS := ["DARK"]

## STONE is mostly a plain slab, with wear as the rare hole. CARVED spends its weight on
## cracked, broken, windowed and gated faces — the reason wallType is finally read.
const WALL_VARIANTS_STONE: Array[Dictionary] = [
	{"path": "kaykit_dungeon/wall", "weight": 24},
	{"path": "kaykit_dungeon/wall_broken", "weight": 3},
	{"path": "kaykit_dungeon/wall_cracked", "weight": 3},
]

## Nothing in here has a passage through it, deliberately. A hole in the wall is a way out;
## the exits list says where the ways out are, and a hashed one somewhere else is a door that
## goes nowhere. That rules out `wall_gated` and `wall_doorway`, and also
## `wall_archedwindow_open` — it is called a window but it is a shoulder-height arch reaching
## the floor, and it reads as a doorway. `wall_window_open` stays: a small barred opening high
## on the wall is a window, and a window is allowed to lead nowhere.
const WALL_VARIANTS_CARVED: Array[Dictionary] = [
	{"path": "kaykit_dungeon/wall", "weight": 10},
	{"path": "kaykit_dungeon/wall_cracked", "weight": 8},
	{"path": "kaykit_dungeon/wall_broken", "weight": 5},
	{"path": "kaykit_dungeon/wall_window_open", "weight": 5},
]

const WALL_DOORWAY := "kaykit_dungeon/wall_doorway"

const Appearances := preload("res://world/appearances.gd")
const Clearing := preload("res://world/clearing.gd")
const WhiteMarks := preload("res://world/white_marks.gd")

## All floor variants share the two-unit flag and its walking plane.
## The top of decoration (candles, stones) is not the top of the paving.
const FLAG := "kaykit_dungeon/floor_tile_small"
const FLAG_SURFACE := 0.05
## Approximate length of perimeter per patch. A damaged floor still has an intact centre.
const RUN_PER_PATCH := {"TILED": 24, "STONE": 12, "CRACKED_STONE": 7}

## How much of a room is drawn.
##
## Not the LightingPreset, which is a fact about the room itself — how many torches are on its
## walls. This is how much of it the player is allowed to see from where they are standing, and
## it is the only thing that decides how a room is built.
enum Level {
	BLACK,  ## never entered: geometry, painted near-black and unshaded
	DIM,  ## visited and left behind: real surfaces and torch models, but no lights
	LIT,  ## the room the party is standing in: torches burning
}

var _room_id := ""
var _clearing: Clearing
var _packed: Dictionary = {}


## How much of this room the player is allowed to see, from where they are standing.
##
## The one policy. Everything about drawing a room keys off the answer, so making visited rooms
## as bright as the one you are in is the single `Level.DIM` below — that is the agreed fallback
## if DIM reads wrong in play, and it is meant to stay one line.
static func level_for(view: Dictionary, current_room_id: String) -> Level:
	if String(view.get("roomId", "")) == current_room_id:
		return Level.LIT
	return Level.DIM if bool(view.get("visited", false)) else Level.BLACK


## Unsigned FNV-1a. Same numbers as `hash32` in `client/src/scene/assets.ts`.
static func hash32(text: String) -> int:
	var h: int = 2166136261
	for i in text.length():
		h ^= text.unicode_at(i)
		h = (h * 16777619) & 0xFFFFFFFF
	return h


## Lay out one room, in a RoomView from the wire, for a party standing in `current_room_id`.
##
## The room id rather than the level, because two different questions are asked of it and only
## one of them is about light. `level_for` answers how much of this room may be seen; whether it
## hangs the doors in its own exits is just whether the party is here. Welding the second to
## `Level.LIT` would make the agreed DIM-reads-wrong fallback — one line in `level_for` — quietly
## hang a second door on every shared plane, which is the two-ring-handles regression again.
##
## The only build path there is, for the room the party is standing in and for every room it
## can see. World drives it — this node reads nothing from Table, so the same code draws a room
## whether or not it is the current one. Two paths would mean the shared-wall rule implemented
## twice, and that rule is decided by distance from the entrance rather than by where the party
## happens to be standing.
##
## What each level costs, and why:
##
## [b]LIT[/b] is the room the party is in — torches with fires in them. [b]DIM[/b] is a room they
## have stood in and left: its own surfaces and the brackets still on the walls, but no
## OmniLight3D and no flame, which is what keeps MAX_TORCH_LIGHTS a per-room budget however far
## the dungeon runs. [b]BLACK[/b] is a room only ever seen through a doorway — geometry, painted
## out. Nothing stands on its floor either, but that is `RoomView` withholding an unvisited room's
## props and `World._rebuild_props` declining to draw them; no room node has ever drawn a prop.
func build(view: Dictionary, current_room_id: String) -> void:
	_room_id = String(view.get("roomId", ""))
	var level := level_for(view, current_room_id)
	var party_is_here := _room_id == current_room_id
	_clear(_ensure_group("Floor"))
	_clearing = null
	_clear(_ensure_group("Textiles"))
	_clear(_ensure_group("Walls"))
	_clear(_ensure_group("Corners"))
	_clear(_ensure_group("Torches"))
	var size := Vector2i(int(view.get("width", 0)), int(view.get("height", 0)))
	if size.x <= 0 or size.y <= 0:
		return
	if view.get("floorType") == "GRASS":
		_clearing = Clearing.new()
		$Floor.add_child(_clearing)
		_clearing.build(size, view.get("lighting") == "MOONLIT")
		return
	var feature := _feature(view)
	_build_floor(view, size, feature)
	_build_rug(view, size, feature)
	_build_walls(view, size, feature, party_is_here)
	if level != Level.BLACK:
		# The paving belongs to this side of the doorway, even as the door changes hands.
		for prop in view.get("props", []):
			if prop.get("whiteMarks", false) and prop.get("type") == "DOOR":
				var marks := WhiteMarks.paint(false, party_is_here)
				marks.position = _to_world(_room_id, int(prop.x), int(prop.y), size)
				marks.rotation.y = deg_to_rad(float(prop.rotation))
				$Floor.add_child(marks)
		_build_wall_torches(size, view, level == Level.LIT)
	if level == Level.BLACK:
		_darken(self)


## Snap wall torches to a lighting preset without tearing down floor and walls.
##
## ALERT moving a room's fires must not go through {@code build}: World only rebuilds on a
## roomId change, so the combat pull-back can play. Two calls, the same ones
## {@code light_shots.gd} already drives: clear Torches, then _build_wall_torches.
func rebuild_fires(view: Dictionary, current_room_id: String) -> void:
	if _clearing:
		return
	var level := level_for(view, current_room_id)
	_clear(_ensure_group("Torches"))
	if level == Level.BLACK:
		return
	var size := Vector2i(int(view.get("width", 0)), int(view.get("height", 0)))
	if size.x <= 0 or size.y <= 0:
		return
	_build_wall_torches(size, view, level == Level.LIT)


## Paint every surface in an unvisited room near-black and unshaded.
##
## Withholding the torches is not enough on its own: the WorldEnvironment's ambient still lifts
## the kit textures far enough to read, and a neighbour you can see the flagstones of is a second
## lit room rather than somewhere you have not been. Unshaded also keeps the current room's
## torches from spilling across the threshold, which would light the far room by degrees as the
## party walked up to the door.
func _darken(root: Node) -> void:
	var dark := StandardMaterial3D.new()
	dark.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	dark.albedo_color = UNLIT_TINT
	for mesh in _meshes(root):
		mesh.material_override = dark
		mesh.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF


## Start patches at the perimeter. Favour the stone beneath visible rubble, then pillar
## bases and work surfaces. Revealing secrets and taking treasure leave these anchors intact.
static func _wear(view: Dictionary, size: Vector2i) -> Dictionary:
	var clear := {}
	for door in view.get("exits", []):
		var at := Vector2i(int(door.x), int(door.y))
		for dx in range(-1, 2):
			for dy in range(-1, 2):
				clear[at + Vector2i(dx, dy)] = true
	var anchors := {}
	for prop in view.get("props", []):
		if prop.get("type") in ["RUBBLE", "PILLAR", "FURNITURE"] and not prop.get("hidden", false):
			anchors[Vector2i(int(prop.x), int(prop.y))] = 2 if prop.type == "RUBBLE" else 1

	var bounds := Rect2i(Vector2i.ZERO, size)
	var scores := {}
	var key := "%s:wear:%dx%d:" % [view.get("roomId", ""), size.x, size.y]
	for y in size.y:
		for x in size.x:
			var at := Vector2i(x, y)
			if at in clear or bounds.grow(-1).has_point(at):
				continue
			var priority := 0
			for anchor: Vector2i in anchors:
				if at.distance_squared_to(anchor) <= 1:
					priority = maxi(priority, anchors[anchor])
			scores[at] = (priority << 32) + hash32(key + str(at))

	var candidates := scores.keys()
	candidates.sort_custom(func(a, b): return scores[a] > scores[b])
	var run := int(RUN_PER_PATCH.get(view.get("floorType"), RUN_PER_PATCH.STONE))
	var remaining := ceili(2.0 * (size.x + size.y) / run)
	var worn := {}
	for at: Vector2i in candidates:
		if at in worn:
			continue
		var patch := [at]
		for step in [Vector2i.UP, Vector2i.DOWN, Vector2i.LEFT, Vector2i.RIGHT]:
			var neighbour: Vector2i = at + step
			if bounds.has_point(neighbour) and neighbour not in clear:
				patch.append(neighbour)
		if patch.size() < 2:
			continue
		for square in patch:
			worn[square] = true
		remaining -= 1
		if remaining == 0:
			break
	return worn


## Set the long stone lid inside a narrow band of darker flags. Only the visible
## sarcophagus fixes the pattern, so picking up a chest cannot change the paving.
static func _tomb_border(view: Dictionary, size: Vector2i) -> Dictionary:
	var border := {}
	for prop in view.get("props", []):
		if prop.get("type") != "SARCOPHAGUS" or prop.get("hidden", false):
			continue
		var centre := Vector2i(int(prop.x), int(prop.y))
		var extent := Vector2i(1, 2) if int(prop.get("rotation", 0)) % 180 == 0 else Vector2i(2, 1)
		var band := Rect2i(centre - extent, extent * 2 + Vector2i.ONE)
		if not Rect2i(Vector2i.ZERO, size).grow(-1).encloses(band):
			continue
		for y in range(band.position.y, band.end.y):
			for x in range(band.position.x, band.end.x):
				if not band.grow(-1).has_point(Vector2i(x, y)):
					border[Vector2i(x, y)] = true
	return border


## The same permanent landmark anchors the flooring and the stretch of wall behind it.
## Rotation is the wall at a furnishing's back. A tomb faces the entry instead.
static func _feature(view: Dictionary) -> Dictionary:
	var selected := {}
	var best := 0
	var kind := ""
	for p in view.get("props", []):
		if p.get("hidden", false) or not p.get("actions", []).is_empty():
			continue
		var rank: int
		var candidate: String
		if p.get("type") == "SARCOPHAGUS":
			candidate = "tomb"
			rank = 4
		elif p.get("appearance") in ["shrine", "shrine_candles"]:
			candidate = "shrine"
			rank = 3
		elif p.get("appearance") in ["table_small", "table_big", "chair", "bookcase"]:
			candidate = "store"
			rank = 1 if p.appearance == "bookcase" else 2
		else:
			continue
		if rank < best:
			continue
		if rank == best and String(p.get("id", "")) >= String(selected.get("id", "")):
			continue
		best = rank
		selected = p
		kind = candidate
	if selected.is_empty():
		return {}
	var angle := posmod(int(selected.get("rotation", 0)) + (180 if kind == "tomb" else 0), 360)
	return {"kind": kind,
		"at": Vector2i(int(selected.x), int(selected.y)),
		"wall": ["SOUTH", "EAST", "NORTH", "WEST"][floori(angle / 90.0)]}


static func _near_exit(patch: Rect2i, view: Dictionary) -> bool:
	for door in view.get("exits", []):
		if patch.grow(1).has_point(Vector2i(int(door.x), int(door.y))):
			return true
	return false


## A short run of boards under a store, with the grain parallel to the wall.
## Try a narrower patch beside a door. Never follow a removable container.
static func _boards(feature: Dictionary, view: Dictionary, size: Vector2i) -> Rect2i:
	if feature.get("kind") != "store":
		return Rect2i()
	var at: Vector2i = feature.at
	for radius in [2, 1]:
		var patch: Rect2i
		if feature.wall in ["NORTH", "SOUTH"]:
			var y := size.y - 3 if feature.wall == "NORTH" else 0
			patch = Rect2i(at.x - radius, y, 2 * radius + 1, 3)
		else:
			var x := size.x - 3 if feature.wall == "EAST" else 0
			patch = Rect2i(x, at.y - radius, 3, 2 * radius + 1)
		if patch.has_point(at) and not _near_exit(patch, view):
			return patch.intersection(Rect2i(Vector2i.ZERO, size))
	return Rect2i()


## A three-by-two textile lies just above stone and below the combat overlay.
func _build_rug(view: Dictionary, size: Vector2i, feature: Dictionary) -> void:
	if feature.get("kind") != "shrine":
		return
	var path := Appearances.optional_mesh("furniture/rug_rectangle_stripes_B", "")
	if path.is_empty():
		return
	var inward: Vector2i = {"NORTH": Vector2i.UP, "SOUTH": Vector2i.DOWN,
		"EAST": Vector2i.LEFT, "WEST": Vector2i.RIGHT}[feature.wall]
	var first: Vector2i = feature.at + inward
	var side := Vector2i(inward.y, inward.x).abs()
	var patch := Rect2i(first.min(first + inward) - side, Vector2i.ONE + inward.abs() + 2 * side)
	if not Rect2i(Vector2i.ZERO, size).encloses(patch) or _near_exit(patch, view):
		return
	var rug := _instance_piece(path, {"prop": true})
	rug.scale = Vector3(0.96, 0.04, 0.96)
	rug.rotation.y = PI / 2.0 if inward.x != 0 else 0.0
	var last := first + inward
	rug.position = _to_world(_room_id, first.x, first.y, size).lerp(
		_to_world(_room_id, last.x, last.y, size), 0.5)
	_ensure_group("Textiles").add_child(rug)


func _build_floor(view: Dictionary, size: Vector2i, feature: Dictionary) -> void:
	var boards := _boards(feature, view, size)
	var grain := PI / 2.0 if feature.get("wall") in ["EAST", "WEST"] else 0.0
	var overgrown: bool = feature.get("kind") in ["store", "shrine"]
	var border := _tomb_border(view, size)
	var slate := {}
	var worn := _wear(view, size)
	var interior := Rect2i(Vector2i.ZERO, size).grow(-1)
	var holder: Node3D = _ensure_group("Floor")

	for gy in size.y:
		for gx in size.x:
			var hashed := hash32("%s:floor:%d,%d" % [_room_id, gx, gy])
			var path := FLAG
			var at := Vector2i(gx, gy)
			var turn := float((hashed >> 16) % 4) * (PI / 2.0)
			if boards.has_point(at):
				var dark := not boards.grow(-1).has_point(at)
				var plank := "floor_wood_small_dark" if dark else "floor_wood_small"
				path = Appearances.optional_mesh("dungeon/" + plank, FLAG)
				turn = grain
			elif at in worn:
				var variant := "A" if (hashed & 256) == 0 else "B"
				path += "_broken_" + variant
				if overgrown and not interior.has_point(at):
					path = Appearances.optional_mesh("dungeon/floor_tile_small_weeds_" + variant, path)
			var tile := _instance_piece(path, {"fill_square": true})
			# The weeds rise above the slab. Keep their tips below the move overlay.
			if "_weeds_" in path:
				tile.scale.y = 0.16
			if at in border or (boards.has_point(at) and path == FLAG):
				_set_slate(tile, slate)
			tile.set_meta("floor_variant", path)
			tile.name = "floor_%s" % path.get_file()
			tile.rotation.y = turn
			tile.position = _to_world(_room_id, gx, gy, size) - Vector3.UP * FLAG_SURFACE * tile.scale.y
			holder.add_child(tile)


## Override the instance only. The imported material is shared with ordinary paving.
func _set_slate(tile: Node3D, slate: Dictionary) -> void:
	for mesh in _meshes(tile):
		for i in _surface_count(mesh):
			var original := mesh.get_active_material(i) as BaseMaterial3D
			if original == null:
				continue
			if not slate.has(original):
				var stone := original.duplicate() as BaseMaterial3D
				stone.albedo_color *= Color(0.67, 0.71, 0.78)
				slate[original] = stone
			mesh.set_surface_override_material(i, slate[original])


static func _edge_square(side: String, size: Vector2i, i: int) -> Vector2i:
	if side in ["NORTH", "SOUTH"]:
		return Vector2i(i, size.y - 1 if side == "NORTH" else 0)
	return Vector2i(size.x - 1 if side == "EAST" else 0, i)


## Pack in grid order along each plane. Covered squares separate runs. Reserve
## the whole surround first, allowing half-bay returns on either side.
func _build_walls(view: Dictionary, size: Vector2i, feature: Dictionary, hangs_doors: bool) -> void:
	var exits: Array = view.get("exits", [])
	var covered: Array = view.get("coveredWalls", [])
	var variants := WALL_VARIANTS_CARVED if view.get("wallType") == "CARVED" else WALL_VARIANTS_STONE
	var holder := _ensure_group("Walls")
	var origin := _origin()
	var corners := _ensure_group("Corners")
	var ends := {}
	for side in WALL_ANGLES:
		var horizontal: bool = side in ["NORTH", "SOUTH"]
		var length := size.x if horizontal else size.y
		var start := _edge_square(side, size, 0)
		var angle: float = WALL_ANGLES[side]
		var inward := Vector3.BACK.rotated(Vector3.UP, angle)
		var anchor := Grid.to_world(start.x, start.y, size, origin) - inward * 0.5
		var axis := Vector3.RIGHT if horizontal else Vector3.FORWARD
		var run: Array[Dictionary] = []
		for i in length:
			var cell := {"dir": side, "square": _edge_square(side, size, i), "ry": angle,
				"at": anchor + axis * i, "index": i}
			cell.exit = _opening_at(exits, cell)
			cell.covered = _is_covered(covered, cell)
			run.append(cell)

		# Only fill a corner where this room owns both meeting ends.
		for i in [0, length - 1]:
			if run[i].covered or not run[i].exit.is_empty():
				continue
			var point: Vector3 = (anchor + axis * (i + (-0.5 if i == 0 else 0.5))).snappedf(0.5)
			if ends.has(point):
				_corner(corners, point)
			ends[point] = true
		var cursor := 0.0
		for i in length:
			var cell := run[i]
			if cell.exit.is_empty() and not cell.covered:
				continue
			var framed: bool = not cell.covered and i > 0 and i + 1 < length \
				and _solid(run[i - 1]) and _solid(run[i + 1])
			var extra := 0.5 if framed else 0.0
			_stone(holder, run, axis, cursor, i - extra, variants, feature, exits)
			if not cell.exit.is_empty():
				_door(holder, cell, framed, hangs_doors)
			cursor = i + 1.0 + extra
		_stone(holder, run, axis, cursor, length, variants, feature, exits)


func _corner(holder: Node3D, point: Vector3) -> void:
	var pier := _bay(holder, {"at": point, "ry": 0.0}, 0.62, "corner")
	pier.corner = true
	var post := _masonry(pier, "kaykit_dungeon/wall")
	post.scale.z = pier.width
	post.scale.y = (WallBay.HEIGHT + 0.1) / KAYKIT_MODULE
	pier.cap()


static func _solid(cell: Dictionary) -> bool:
	return not cell.covered and cell.exit.is_empty()


func _stone(holder: Node3D, run: Array[Dictionary], axis: Vector3, start: float, end: float,
		variants: Array[Dictionary], feature: Dictionary, exits: Array) -> void:
	while start < end:
		var width := minf(2.0, end - start)
		var mid := start + width * 0.5
		var cell := run[floori(mid)].duplicate()
		cell.at += axis * (mid - cell.index - 0.5)
		var hashed := hash32("%s:wall:%s:%s" % [_room_id, cell.dir, start])
		var path := "kaykit_dungeon/wall"
		if width == 2.0:
			path = _pick(variants, hashed, _weight_total(variants)).path
		var bay := _bay(holder, cell, width, path)
		if width < 2.0 or not _feature_wall(bay, cell, feature, exits):
			_masonry(bay, path)
		bay.cap()
		start += width


func _bay(holder: Node3D, cell: Dictionary, width: float, path: String) -> WallBay:
	var bay := WallBay.new()
	bay.set_meta("wall_variant", path)
	bay.name = "wall_" + path.get_file()
	bay.position = cell.at
	bay.rotation.y = cell.ry
	bay.width = width
	holder.add_child(bay)
	return bay


func _masonry(bay: WallBay, path: String) -> Node3D:
	var piece := _instance_piece(path, {"prop": true})
	piece.scale = Vector3(bay.width, WallBay.HEIGHT, WallBay.HEIGHT) / KAYKIT_MODULE
	bay.set_meta("wall_variant", path)
	bay.add_child(piece)
	return piece


## Split the kit model at its hinge. The server's stone owner keeps the frame.
## The active room alone hangs the leaf, even on a completely covered run.
func _door(holder: Node3D, cell: Dictionary, framed: bool, hangs_doors: bool) -> void:
	if cell.covered and not hangs_doors:
		return
	var model := _instance_piece(WALL_DOORWAY, {"prop": true})
	model.scale = Vector3.ONE * (WallBay.HEIGHT / KAYKIT_MODULE)
	var leaf := model.find_child("wall_doorway_door", true, false) as Node3D
	leaf.owner = null
	leaf.get_parent().remove_child(leaf)
	if hangs_doors:
		var door := _bay(holder, cell, 1.0, WALL_DOORWAY)
		leaf.transform = model.transform * leaf.transform
		door.add_child(leaf)
		door.hang_door(String(cell.exit.get("id", "")))
	else:
		leaf.free()
	if framed:
		var frame := _bay(holder, cell, 2.0, "frame")
		frame.add_child(model)
		frame.cap()
		return
	model.free()
	if not cell.covered:
		# Adjacent exits share a jamb line. Span just the leaf with a lintel.
		var frame := _bay(holder, cell, 1.0, "frame")
		var lintel := _masonry(frame, "kaykit_dungeon/wall")
		lintel.position.y = WallBay.LEAF_HEIGHT
		lintel.scale.y = (WallBay.HEIGHT - WallBay.LEAF_HEIGHT) / KAYKIT_MODULE
		frame.set_meta("wall_variant", "frame")
		frame.cap()


## Use the centre of the run for inset shelves or votives and the shoulders for cloth.
## Brackets skip these bays even after a lighting change.
func _feature_wall(bay: WallBay, placement: Dictionary, feature: Dictionary, exits: Array) -> bool:
	if feature.get("wall") != placement.dir:
		return false
	var at: Vector2i = placement.square
	var focus: Vector2i = feature.at
	var horizontal: bool = placement.dir in ["NORTH", "SOUTH"]
	var along := at.x if horizontal else at.y
	var offset := absi(along - (focus.x if horizontal else focus.y))
	if offset > 3:
		return false
	for door in exits:
		if at.distance_squared_to(Vector2i(int(door.x), int(door.y))) <= 2:
			return false
	if offset <= 1:
		var store: bool = feature.kind == "store"
		var inset := "wall_inset_shelves_decoratedA" if store else "wall_inset_candles"
		var fallback := "kaykit_dungeon/wall_shelves" if store else "kaykit_dungeon/wall"
		_masonry(bay, Appearances.optional_mesh("dungeon/" + inset, fallback))
		return true
	var pattern: String = {"store": "C_green", "shrine": "B_blue", "tomb": "A_red"}[feature.kind]
	var cloth := Appearances.optional_mesh("dungeon/banner_pattern" + pattern, "")
	if cloth.is_empty():
		return false
	var wall := _masonry(bay, "kaykit_dungeon/wall")
	var banner := _instance_piece(cloth, {"prop": true})
	banner.position.z = 0.13
	bay.set_meta("cloth", true)
	wall.add_child(banner)
	return true


## Whether a room nearer the entrance already draws this exact segment.
##
## The one square, named by the same {x, y, direction} pair the renderer keys a placement on —
## not the run it is in. A whole-run omission is what lost the two crypt segments that overhang
## the gallery, and a hole in a wall is a way out.
static func _is_covered(covered: Array, placement: Dictionary) -> bool:
	var square: Vector2i = placement["square"]
	for segment in covered:
		if typeof(segment) != TYPE_DICTIONARY:
			continue
		if String(segment.get("direction", "")) != String(placement["dir"]):
			continue
		if Vector2i(int(segment.get("x", -1)), int(segment.get("y", -1))) == square:
			return true
	return false


static func _opening_at(openings: Array, placement: Dictionary) -> Dictionary:
	for exit_dict in openings:
		if typeof(exit_dict) != TYPE_DICTIONARY:
			continue
		if String(exit_dict.get("direction", "")) != String(placement["dir"]):
			continue
		if Vector2i(int(exit_dict.get("x", -1)), int(exit_dict.get("y", -1))) == placement["square"]:
			return exit_dict
	return {}


## Brackets on the walls, and fires in them only if this is the room the party is in.
##
## `lighting` is the room's own LightingPreset and decides how many brackets there are; `burning`
## is the render level and decides whether any of them is a light. A room you have left keeps its
## torches and loses its fires, so MAX_TORCH_LIGHTS stays a budget one room spends, not a number
## every room on screen shares.
func _build_wall_torches(size: Vector2i, view: Dictionary, burning: bool) -> void:
	var lighting := String(view.get("lighting", "TORCHLIT"))
	var spacing: int = int(TORCH_SPACING.get(lighting, 0))
	if spacing <= 0:
		return
	# Group by wall so regular spacing cannot put every lit bracket on
	# one side of an alternating north/south list.
	var origin := _origin()
	var clear: Array[Dictionary] = []
	for side in WALL_ANGLES:
		var horizontal: bool = side in ["NORTH", "SOUTH"]
		var length := size.x if horizontal else size.y
		var angle: float = WALL_ANGLES[side]
		var inward := Vector3.BACK.rotated(Vector3.UP, angle)
		for i in range(0, length, spacing):
			var at := _edge_square(side, size, i)
			var face := Grid.to_world(at.x, at.y, size, origin) - inward * (0.5 - TORCH_INSET)
			if _bracket_fits(face, at, view.get("exits", [])):
				clear.append({"x": face.x, "z": face.z, "ry": angle})

	if lighting in UNLIT_PRESETS:
		burning = false
	var holder: Node3D = _ensure_group("Torches")
	# Spread the existing light budget around the perimeter including both
	# axes. A cut hides only the visible fixture, never the light.
	for i in clear.size():
		var lit := burning and (clear.size() <= MAX_TORCH_LIGHTS \
			or (i * MAX_TORCH_LIGHTS) % clear.size() < MAX_TORCH_LIGHTS)
		holder.add_child(_make_wall_torch(clear[i], lit))


func _bracket_fits(face: Vector3, at: Vector2i, exits: Array) -> bool:
	for exit in exits:
		if at == Vector2i(int(exit.x), int(exit.y)):
			return false
	for bay: WallBay in $Walls.get_children():
		if face.distance_to(bay.position) >= 1.1:
			continue
		var path := String(bay.get_meta("wall_variant"))
		if "inset" in path or "shelves" in path or "window" in path or bay.has_meta("cloth"):
			return false
	return true


## Keep light sources fixed when the visible bracket goes down with the wall.
## WallBay.cut uses ratios, so a perspective ray needs no normalization.
## Look from each wall plane to the eye, or along the parallel combat rays.
func set_wall_view(floor_rect: Rect2, eye: Vector3, perspective := false) -> void:
	if _clearing:
		_clearing.set_view(floor_rect, eye, perspective)
		return
	for bay: WallBay in $Walls.get_children():
		bay.set_view(floor_rect, eye - bay.position if perspective else eye)
	for pier: WallBay in $Corners.get_children():
		pier.set_view(floor_rect, eye - pier.position if perspective else eye)
	for torch: Node3D in $Torches.get_children():
		var plane := torch.position - torch.basis.z * TORCH_INSET
		plane.y = 0.0
		var ray := eye - plane if perspective else eye
		var amount := WallBay.cut(plane, absf(torch.basis.x.x) > 0.5, 1.0, floor_rect, ray)
		var fixture := torch.get_node("Fixture") as Node3D
		fixture.scale = Vector3.ONE * maxf(0.001, 1.0 - amount)
		fixture.position.y = -WALL_TORCH_Y * amount
		fixture.visible = amount < 1.0


func _make_wall_torch(mount: Dictionary, lit: bool) -> Node3D:
	var torch := Node3D.new()
	torch.name = "torch"
	torch.position = Vector3(float(mount["x"]), WALL_TORCH_Y, float(mount["z"]))
	torch.rotation.y = float(mount["ry"])
	var model := _instance_piece("kaykit_dungeon/torch_mounted", {"prop": true})
	_fit_mounted(model, TORCH_HEIGHT, TORCH_FOOTPRINT)
	var fixture := Node3D.new()
	fixture.name = "Fixture"
	torch.add_child(fixture)
	fixture.add_child(model)
	if not lit:
		return torch
	var flame := MeshInstance3D.new()
	var ball := SphereMesh.new()
	ball.radius = 0.075
	ball.height = 0.15
	ball.radial_segments = 8
	ball.rings = 6
	flame.mesh = ball
	var glow := StandardMaterial3D.new()
	glow.albedo_color = FLAME_CORE
	glow.emission_enabled = true
	glow.emission = FLAME_CORE
	glow.emission_energy_multiplier = 1.1
	glow.roughness = 1.0
	flame.material_override = glow
	flame.position.y = TORCH_HEIGHT * 0.94
	flame.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	fixture.add_child(flame)
	var light := OmniLight3D.new()
	light.name = "flame"
	light.light_color = EMBER
	light.light_energy = TORCH_ENERGY
	light.omni_range = TORCH_RANGE
	light.omni_attenuation = 2.0
	light.shadow_enabled = false
	light.position = Vector3(0, TORCH_HEIGHT, 0.23)
	torch.add_child(light)
	return torch


func _instance_piece(path: String, opts: Dictionary) -> Node3D:
	var piece := Node3D.new()
	piece.name = path.get_file()
	var packed := _load_packed(path)
	if packed == null:
		return piece
	var model: Node = packed.instantiate()
	if model is Node3D:
		_bake_into(piece, model as Node3D)
	else:
		piece.add_child(model)
	if bool(opts.get("fill_square", false)):
		_fill_square(piece)
	elif not bool(opts.get("prop", false)):
		piece.scale = Vector3.ONE * (1.0 / KAYKIT_MODULE)
	_shadows(piece)
	_filter_albedo(piece)
	return piece


func _bake_into(host: Node3D, model: Node3D) -> void:
	# Keep the imported root's transform (glTF often parks scale there) by reparenting
	# children onto a wrapper that we then scale as a module.
	host.add_child(model)


func _fill_square(piece: Node3D) -> void:
	piece.scale = Vector3.ONE
	var box := _aabb_of(piece)
	var span := maxf(box.size.x, box.size.z)
	piece.scale = Vector3.ONE * (WALL_UNIT / maxf(span, 1e-6))


func _fit_mounted(piece: Node3D, height: float, footprint: float) -> void:
	# Bracket stays on z = 0 (the wall face). Centering xz would bury half the torch.
	piece.scale = Vector3.ONE
	piece.position = Vector3.ZERO
	var box := _aabb_of(piece)
	var s := minf(height / maxf(box.size.y, 1e-6),
		footprint / maxf(maxf(box.size.x, box.size.z), 1e-6))
	piece.scale = Vector3.ONE * s
	piece.position = Vector3(
		-(box.position.x + box.size.x * 0.5) * s,
		-box.position.y * s,
		-box.position.z * s,
	)


func _surface_count(mesh: MeshInstance3D) -> int:
	if mesh.mesh:
		return mesh.mesh.get_surface_count()
	return mesh.get_surface_override_material_count()


func _meshes(root: Node) -> Array[MeshInstance3D]:
	var found: Array[MeshInstance3D] = []
	var stack: Array[Node] = [root]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		if node is MeshInstance3D:
			found.append(node as MeshInstance3D)
		for child in node.get_children():
			stack.append(child)
	return found


func _shadows(root: Node) -> void:
	for mesh in _meshes(root):
		mesh.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON
		mesh.gi_mode = GeometryInstance3D.GI_MODE_DISABLED


func _filter_albedo(root: Node) -> void:
	for mesh in _meshes(root):
		for i in _surface_count(mesh):
			var mat := mesh.get_active_material(i)
			if mat is BaseMaterial3D:
				(mat as BaseMaterial3D).texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR


func _aabb_of(root: Node3D) -> AABB:
	var boxes: Array[AABB] = []
	_collect_aabb(root, Transform3D.IDENTITY, boxes)
	if boxes.is_empty():
		return AABB()
	var acc := boxes[0]
	for i in range(1, boxes.size()):
		acc = acc.merge(boxes[i])
	return acc


func _collect_aabb(node: Node, parent_xf: Transform3D, boxes: Array[AABB]) -> void:
	var xf := parent_xf
	if node is Node3D:
		xf = parent_xf * (node as Node3D).transform
	if node is VisualInstance3D:
		boxes.append(xf * (node as VisualInstance3D).get_aabb())
	for child in node.get_children():
		_collect_aabb(child, xf, boxes)


func _load_packed(path: String) -> PackedScene:
	if _packed.has(path):
		return _packed[path]
	var res := _res_path(path)
	var scene: PackedScene = null
	if ResourceLoader.exists(res):
		scene = load(res) as PackedScene
	_packed[path] = scene
	return scene


func _res_path(path: String) -> String:
	if path.begins_with("premium/"):
		return Appearances.premium_path(path.trim_prefix("premium/"))
	if path.begins_with("kaykit_dungeon/"):
		return "res://world/kits/kaykit_dungeon/%s.gltf" % path.trim_prefix("kaykit_dungeon/")
	if path.begins_with("kaykit_halloween/"):
		return "res://world/kits/kaykit_halloween/%s.gltf" % path.trim_prefix("kaykit_halloween/")
	if path.begins_with("props/ruins/"):
		return "res://world/kits/ruins/%s.glb" % path.substr("props/ruins/".length())
	if path.begins_with("props/dungeon/"):
		return "res://world/kits/dungeon_props/%s.glb" % path.substr("props/dungeon/".length())
	return ""


func _pick(variants: Array, hashed: int, total: int) -> Dictionary:
	var roll: int = hashed % total
	for variant in variants:
		roll -= int(variant["weight"])
		if roll < 0:
			return variant
	return variants[0]


func _weight_total(variants: Array) -> int:
	var total := 0
	for variant in variants:
		total += int(variant["weight"])
	return total


func _ensure_group(group_name: String) -> Node3D:
	var node := get_node_or_null(group_name) as Node3D
	if node == null:
		node = Node3D.new()
		node.name = group_name
		add_child(node)
	return node


func _host_world() -> World:
	var node: Node = get_parent()
	while node:
		if node is World:
			return node as World
		node = node.get_parent()
	return null


## Where this room sits in the world frame, which World was told by the server.
##
## Vector3.ZERO only for the entrance. A Room node's own transform stays at the identity and its
## pieces are placed in world space, so a room that has not been registered draws on top of the
## entrance rather than at NaN.
func _origin() -> Vector3:
	var world := _host_world()
	return Vector3.ZERO if world == null else world.room_origin(_room_id)


func _to_world(room_id: String, gx: int, gy: int, size: Vector2i) -> Vector3:
	var world := _host_world()
	# grid_to_world already carries the registered origin, so nothing here moves the node too.
	if world != null:
		return world.grid_to_world(room_id, gx, gy)
	return Grid.to_world(gx, gy, size, _origin())


func _clear(node: Node) -> void:
	if node == null:
		return
	for child in node.get_children():
		node.remove_child(child)
		child.free()
