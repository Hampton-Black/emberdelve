class_name Room
extends Node3D

## Floor, walls, and the wall-torch lights, for one room — the room the party is standing in or
## any other room on the board. World owns the whole set and rebuilds it only when `roomId`
## changes (invariant #4); this node reads nothing from Table, so both go through one build path.
## Stone choices depend only on the room's fixed features, so they survive a crossing.

## Measured 2026-08-22 on the imported KayKit wall.gltf (kit units, before `1 / module`):
## AABB size (4.000, 4.000, 1.000). One square is the wall's width. Do not replace this
## with a guessed literal downstream — `scale = 1 / module`. Small floor tiles are a
## 2-unit half-cell in the pack; they fill a square from their own XY, not from this number.
const KAYKIT_MODULE := 4.0
const WALL_UNIT := 1.0
const WALL_DEPTH := 1.0 / KAYKIT_MODULE
const MAX_TORCH_LIGHTS := 10
const WALL_TORCH_Y := 0.42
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

## The exit's own segment. KayKit's `wall_doorway` is a wall with a banded wooden door already
## hung in it, which is why the DOOR prop draws nothing: the door is the wall here, and a prop
## on top of it was a second door with a second ring handle. It is also what makes the click
## target and the thing you can see one object rather than two.
const WALL_DOORWAY := "kaykit_dungeon/wall_doorway"

const Appearances := preload("res://world/appearances.gd")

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
	_clear(_ensure_group("Textiles"))
	_clear(_ensure_group("Walls"))
	_clear(_ensure_group("Torches"))
	var size := Vector2i(int(view.get("width", 0)), int(view.get("height", 0)))
	if size.x <= 0 or size.y <= 0:
		return
	var feature := _feature(view)
	_build_floor(view, size, feature)
	_build_rug(view, size, feature)
	_build_walls(view, size, feature, party_is_here)
	if level != Level.BLACK:
		_build_wall_torches(size, String(view.get("lighting", "TORCHLIT")), level == Level.LIT)
	if level == Level.BLACK:
		_darken(self)


## Snap wall torches to a lighting preset without tearing down floor and walls.
##
## ALERT moving a room's fires must not go through {@code build}: World only rebuilds on a
## roomId change, so the combat pull-back can play. Two calls, the same ones
## {@code light_shots.gd} already drives: clear Torches, then _build_wall_torches.
func rebuild_fires(view: Dictionary, current_room_id: String) -> void:
	var level := level_for(view, current_room_id)
	_clear(_ensure_group("Torches"))
	if level == Level.BLACK:
		return
	var size := Vector2i(int(view.get("width", 0)), int(view.get("height", 0)))
	if size.x <= 0 or size.y <= 0:
		return
	_build_wall_torches(size, String(view.get("lighting", "TORCHLIT")), level == Level.LIT)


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
		"wall": ["SOUTH", "EAST", "NORTH", "WEST"][angle / 90]}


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


## `openings` are exits, in the wire shape — {x, y, direction}. The segment an exit stands in
## becomes a doorway instead of a hashed face. Placement order is unchanged, because the hash
## that picks a face is the placement index: reordering this loop reshuffles every wall in the
## crypt for no reason.
##
## Two rooms joined by a door share the wall it is in: the server places them so the doors line
## up, which puts both perimeters on one plane. Drawing both is two walls fighting for one depth —
## it showed first as the crypt's north door growing a second ring handle, and then as the wall
## either side of it going to noise. So the plane is drawn once, and [b]`covered` says which
## segments this room gives up[/b]. It is `Rooms.coveredWalls()`, straight off the wire: the
## owner is whichever room is fewer doors from the entrance and omission is a 1D interval
## overlap, so a room keeps the part of its perimeter that overhangs the shared run. Nothing here
## re-derives any of that — the client is told, for the same reason it is told `blocked`
## (invariant #1), and it could not work it out anyway without knowing which room is the entrance.
##
## [b]The stone is the server's; the door is the party's.[/b] `hangs_doors` is set only for the
## room the party is standing in, and it is the one thing about this wall that moves with them.
## A door is one object that two rooms address by two ids, and the pointer only ever reaches the
## current room's walls (`World._target_under`) — so hanging it anywhere else is a door you can
## see and cannot open. A room that is not current draws nothing at its own exits and leaves the
## opening as an opening, which is also what the far side of a doorway should look like.
func _build_walls(view: Dictionary, size: Vector2i, feature: Dictionary, hangs_doors: bool) -> void:
	var openings: Array = view.get("exits", [])
	var covered: Array = view.get("coveredWalls", [])
	var wall_type: String = view.get("wallType", "STONE")
	var width := size.x
	var height := size.y
	var half_w := float(width) / 2.0
	var half_h := float(height) / 2.0
	# Every room stands where the world frame puts it, the current one included — it is only at
	# Vector3.ZERO when it happens to be the entrance.
	var origin := _origin()
	var placements: Array[Dictionary] = []
	for gx in width:
		var x := float(gx) - half_w + 0.5
		placements.append({"x": x + origin.x, "z": -half_h + origin.z, "ry": 0.0,
			"square": Vector2i(gx, height - 1), "dir": "NORTH"})
		placements.append({"x": x + origin.x, "z": half_h + origin.z, "ry": PI,
			"square": Vector2i(gx, 0), "dir": "SOUTH"})
	for gy in height:
		var z := -(float(gy) - half_h + 0.5)
		placements.append({"x": -half_w + origin.x, "z": z + origin.z, "ry": PI / 2.0,
			"square": Vector2i(0, gy), "dir": "WEST"})
		placements.append({"x": half_w + origin.x, "z": z + origin.z, "ry": -PI / 2.0,
			"square": Vector2i(width - 1, gy), "dir": "EAST"})

	var variants: Array = WALL_VARIANTS_CARVED if wall_type == "CARVED" else WALL_VARIANTS_STONE
	var total := _weight_total(variants)
	var holder: Node3D = _ensure_group("Walls")

	for i in placements.size():
		var placement: Dictionary = placements[i]
		# Asked before `covered`, and it has to be: a room's own exits stand in the run it gives
		# up — the gallery's whole south wall is covered, its doorway's square among them — so
		# testing the other way round loses the way home.
		var opening := _opening_at(openings, placement)
		if not opening.is_empty():
			if not hangs_doors:
				continue
			var doorway := _add_wall_segment(holder, {"path": WALL_DOORWAY}, placement)
			# What the pointer addresses. An Exit carries the id of the DOOR prop standing in
			# its square, so this id resolves through Table.exit_by_id exactly as a prop's does.
			doorway.set_meta("exit_id", String(opening.get("id", "")))
			continue
		if _is_covered(covered, placement):
			continue
		var hashed := hash32("%s:wall:%d" % [_room_id, i])
		if not _feature_wall(holder, placement, feature, openings):
			_add_wall_segment(holder, _pick(variants, hashed, total), placement)


## Use the centre of the run for inset shelves or votives and the shoulders for cloth.
## Always leave space for brackets, including after a lighting change.
func _feature_wall(holder: Node3D, placement: Dictionary, feature: Dictionary, exits: Array) -> bool:
	if feature.get("wall") != placement.dir:
		return false
	var at: Vector2i = placement.square
	var focus: Vector2i = feature.at
	var horizontal: bool = placement.dir in ["NORTH", "SOUTH"]
	var along := at.x if horizontal else at.y
	var offset := absi(along - (focus.x if horizontal else focus.y))
	if offset > 3:
		return false
	for spacing: int in TORCH_SPACING.values():
		if spacing > 0 and along % spacing == 0:
			return false
	for door in exits:
		if at.distance_squared_to(Vector2i(int(door.x), int(door.y))) <= 2:
			return false
	if offset <= 1:
		var store: bool = feature.kind == "store"
		var inset := "wall_inset_shelves_decoratedA" if store else "wall_inset_candles"
		var fallback := "kaykit_dungeon/wall_shelves" if store else "kaykit_dungeon/wall"
		_add_wall_segment(holder, {"path": Appearances.optional_mesh("dungeon/" + inset, fallback)}, placement)
		return true
	var pattern: String = {"store": "C_green", "shrine": "B_blue", "tomb": "A_red"}[feature.kind]
	var cloth := Appearances.optional_mesh("dungeon/banner_pattern" + pattern, "")
	if cloth.is_empty():
		return false
	var wall := _add_wall_segment(holder, {"path": "kaykit_dungeon/wall"}, placement)
	var banner := _instance_piece(cloth, {"prop": true})
	banner.position.z = 0.13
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


func _add_wall_segment(holder: Node3D, variant: Dictionary, placement: Dictionary) -> Node3D:
	var piece := _instance_piece(String(variant["path"]), {})
	piece.set_meta("wall_variant", String(variant["path"]))
	piece.name = "wall_%s" % String(variant["path"]).get_file()
	piece.position = Vector3(float(placement["x"]), 0.0, float(placement["z"]))
	piece.rotation.y = float(placement["ry"])
	holder.add_child(piece)
	return piece


## Brackets on the walls, and fires in them only if this is the room the party is in.
##
## `lighting` is the room's own LightingPreset and decides how many brackets there are; `burning`
## is the render level and decides whether any of them is a light. A room you have left keeps its
## torches and loses its fires, so MAX_TORCH_LIGHTS stays a budget one room spends, not a number
## every room on screen shares.
func _build_wall_torches(size: Vector2i, lighting: String, burning: bool) -> void:
	var spacing: int = int(TORCH_SPACING.get(lighting, 0))
	if spacing <= 0:
		return
	var width := size.x
	var height := size.y
	var half_w := float(width) / 2.0
	var half_h := float(height) / 2.0
	var origin := _origin()
	var mounts: Array[Dictionary] = []
	for gx in width:
		if gx % spacing != 0:
			continue
		var x := float(gx) - half_w + 0.5 + origin.x
		mounts.append({"x": x, "z": -half_h + TORCH_INSET + origin.z, "ry": 0.0})
		mounts.append({"x": x, "z": half_h - TORCH_INSET + origin.z, "ry": PI})
	for gy in height:
		if gy % spacing != 0:
			continue
		var z := -(float(gy) - half_h + 0.5) + origin.z
		mounts.append({"x": -half_w + TORCH_INSET + origin.x, "z": z, "ry": PI / 2.0})
		mounts.append({"x": half_w - TORCH_INSET + origin.x, "z": z, "ry": -PI / 2.0})

	if lighting in UNLIT_PRESETS:
		burning = false
	var lights := 0
	var holder: Node3D = _ensure_group("Torches")
	for mount in mounts:
		var lit := burning and lights < MAX_TORCH_LIGHTS
		if lit:
			lights += 1
		holder.add_child(_make_wall_torch(mount, lit))


func _make_wall_torch(mount: Dictionary, lit: bool) -> Node3D:
	var torch := Node3D.new()
	torch.name = "torch"
	torch.position = Vector3(float(mount["x"]), WALL_TORCH_Y, float(mount["z"]))
	torch.rotation.y = float(mount["ry"])
	var model := _instance_piece("kaykit_dungeon/torch_mounted", {"prop": true})
	_fit_mounted(model, TORCH_HEIGHT, TORCH_FOOTPRINT)
	torch.add_child(model)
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
	torch.add_child(flame)
	var light := OmniLight3D.new()
	light.name = "flame"
	light.light_color = EMBER
	light.light_energy = TORCH_ENERGY
	light.omni_range = TORCH_RANGE
	light.omni_attenuation = 2.0
	light.shadow_enabled = false
	light.position.y = TORCH_HEIGHT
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
