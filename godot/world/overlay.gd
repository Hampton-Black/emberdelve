class_name BoardOverlay
extends Node3D

## Legal-move and target highlights, hover, and click routing.
##
## Every branch of [method intent] tests membership in a list that arrived over
## the wire. There is no distance check, no speed arithmetic and no reach rule
## anywhere in this file — asking whether the square is in `legalMoves` is the
## entire client-side movement rule (invariant #1).

const OVERLAY_Y := 0.03
const MOVE_TINT := Color8(0x5c, 0x86, 0xc4)
const TARGET_TINT := Color8(0xc0, 0x45, 0x3c)
const HOVER_TINT := Color8(0xe8, 0xdc, 0xc0)

## A door, and a square with something solid on it.
##
## Both are cool on purpose. The first try at the exit marker was amber, Color8(0xd8, 0x9a, 0x4a)
## — which is (0.85, 0.60, 0.29), and a torchlit floor in this room renders at about
## (0.85, 0.60, 0.35). An unshaded quad at 60% alpha over a ground it already matches is an
## invisible quad; it was not that the colour was wrong, it was that there was no colour
## difference to see. Anything that has to read against these floors has to leave the warm end.
##
## Teal for the way out, red for the way blocked, and the two never appear at once: the hover is
## one square and one intent. TARGET_TINT is also red, but it belongs to combat, where this
## marker never runs — see [method intent].
##
## The blocked marker is a floor quad and stays under whatever is standing on it, so on a big
## prop it is a red edge around the base rather than a red slab. Drawing it over the top with
## `no_depth_test` was tried and rejected: it reads as paint on the object instead of a mark on
## the square, and the square is what the click was about.
const EXIT_TINT := Color8(0x3c, 0xd2, 0xc8)
const PROP_TINT := Color8(0x9c, 0x6b, 0xd4)
const BLOCKED_TINT := Color8(0xe0, 0x3b, 0x30)

## A legal square whose path leaves a foe's reach, so walking there costs an opportunity attack
## (M5 spec §15c P1-Q4). The server says which squares; the client only paints them. Magenta,
## not amber: it has to leave the warm end to read against a torchlit floor, and it must not be
## mistaken for the blue of a safe move or the red of a target.
const PROVOKE_TINT := Color8(0xd4, 0x4c, 0xa8)
## What an area spell would cover: fire-orange, apart from the red of a target.
const AREA_TINT := Color8(0xf0, 0x8a, 0x2c)
## An aim square is drawn smaller than a move, so the footprint over it reads as the bigger thing.
const AIM_SIZE := 0.5

const MOVE_SIZE := 0.86
const HOVER_SIZE := 0.92

var _move_mat: StandardMaterial3D
var _provoke_mat: StandardMaterial3D
var _target_mat: StandardMaterial3D
var _hover_mat: StandardMaterial3D
var _exit_mat: StandardMaterial3D
var _prop_mat: StandardMaterial3D
var _blocked_mat: StandardMaterial3D
var _live_door_mat: StandardMaterial3D
var _area_mat: StandardMaterial3D
## Which room's doors are lit as live, or "" when none are. Doors stay clickable while the DM
## speaks on arrival (spec §8d) and a click drops the rest of the speech, but nothing on the board
## said so: playtest 2026-12-13 read the arrival narration as a lock. The doors say so now.
var _live_doors_for := ""


## Refreshed by the World, not by Table.scene_changed directly — emberdelve-clw. As the World's
## child this node is ready first and so would hear scene_changed first, painting legalMoves
## through whichever room the World had not yet let go of. A crossing that starts a fight is
## exactly that Scene. The World calls [method refresh] once it has taken the new room.
func _ready() -> void:
	_ensure()
	if _host() == null:
		Table.scene_changed.connect(refresh)
	# Arming a shot swaps the marked foes from reach to range; nothing about the room changes.
	Table.shove_changed.connect(refresh)
	refresh()


## What clicking this pick would do, or `{}` if it would do nothing.
##
## Actor is `combat.activeId` in a fight, or the first living player-controlled
## entity out of one. Never a hardcoded creature id.
func intent(entity_id: String, square: Variant = null, target_id: String = "") -> Dictionary:
	var scene := Table.scene
	if scene.is_empty():
		return {}
	var combat = scene.get("combat", null)
	var in_fight := combat != null and typeof(combat) == TYPE_DICTIONARY
	if in_fight:
		if Table.actions_held():
			return {}
		var actor := Table.entity(String(combat.get("activeId", "")))
		# The skeleton's turn is not the player's to click through.
		if actor.is_empty() or not bool(actor.get("isPlayerControlled", false)):
			return {}
		# An armed area spell: the click is an aim square, whatever stands on it.
		if Table.shove_mode.begins_with("AREA:"):
			if _footprint_at(square).is_empty():
				return {}
			return {
				"kind": "area",
				"actor_id": String(actor["id"]),
				"spell": Table.shove_mode.substr(5),
				"square": square,
			}
		# An armed single-target spell: the next click on someone it can reach casts it.
		if Table.shove_mode.begins_with("CAST:"):
			var spell := Table.shove_mode.substr(5)
			if entity_id.is_empty() or not _spell_targets(combat, spell).has(entity_id):
				return {}
			return {
				"kind": "cast",
				"actor_id": String(actor["id"]),
				"spell": spell,
				"target_id": entity_id,
				"square": square,
			}
		# An armed Shove turns the next click on a foe into the shove, not a swing.
		if not entity_id.is_empty() and not Table.shove_mode.is_empty():
			if not _in_shove_targets(combat, entity_id, Table.shove_mode):
				return {}
			return {
				"kind": "shove",
				"actor_id": String(actor["id"]),
				"target_id": entity_id,
				"mode": Table.shove_mode,
				"square": square,
			}
		if not entity_id.is_empty() and _in_targets(combat, entity_id):
			return {
				"kind": "attack",
				"actor_id": String(actor["id"]),
				"target_id": entity_id,
				"square": square,
			}
		if _in_moves(combat, square):
			return {
				"kind": "move",
				"actor_id": String(actor["id"]),
				"square": square,
			}
		return {}

	# Floors and doors stay live during speech once the room's rules have settled.
	if not Table.can_walk():
		return {}

	# A door is a decision, not a move that happens to end somewhere, so it is the door you
	# click and not the square it stands in. The combat branch above has already returned, so
	# this is only ever reachable out of combat — which matches the server, where crossExit
	# refuses while a fight is running.
	var door := _exit_intent(target_id)
	if not door.is_empty():
		return door

	var prop := _prop_intent(target_id)
	if not prop.is_empty():
		return {} if Table.actions_held() else prop

	var marker := _marker_intent(target_id)
	if not marker.is_empty():
		return {} if Table.actions_held() else marker

	# Out of combat there is no turn and nothing to spend, so anywhere on the
	# floor will do. The server still refuses squares with something solid on them.
	var player := _first_player(scene)
	if player.is_empty() or not (square is Vector2i):
		return {}
	if int(player.get("hp", 0)) <= 0:
		return {}
	var at: Vector2i = square
	if at.x == int(player["x"]) and at.y == int(player["y"]):
		return {}

	# A creature is not a floor tile. Out of a fight there is nothing to do to one with a click
	# (talking is typed), and sending the move only bought a refusal toast: playtest 2026-12-13
	# clicked a wandering skeleton three times and got "Someone is standing at 1,12" three times.
	if _creature_at(scene, target_id, at):
		return {}

	# A square the server has already said is solid. Still a move, and still sent: the refusal
	# and its message belong to the server (invariant #1), and hearing it is the point. What
	# this adds is saying so a moment earlier, on the square itself.
	if Table.is_blocked(at):
		return {"kind": "blocked", "actor_id": String(player["id"]), "square": at}

	return {"kind": "move", "actor_id": String(player["id"]), "square": at}


## Whether the pick is a living creature other than the party: by its id, or by its square.
func _creature_at(scene: Dictionary, target_id: String, at: Vector2i) -> bool:
	for entity in scene.get("entities", []):
		if bool(entity.get("isPlayerControlled", false)) or int(entity.get("hp", 0)) <= 0:
			continue
		if String(entity.get("id", "")) == target_id:
			return true
		if int(entity.get("x", -1)) == at.x and int(entity.get("y", -1)) == at.y \
				and String(entity.get("roomId", Table.scene.get("roomId", ""))) \
				== String(Table.scene.get("roomId", "")):
			return true
	return false


## The door you clicked, or {} if the pick was not a door.
##
## Split out of [method intent] because it runs before the square branch and before the player
## is looked up: a door is a decision about the room, not something the fighter does to a floor
## tile. An {@code Exit} and its {@code DOOR} prop share an id on purpose (dm.model.Exit), which
## is the whole of the lookup.
func _exit_intent(target_id: String) -> Dictionary:
	if target_id.is_empty():
		return {}
	var exit := Table.exit_by_id(target_id)
	if exit.is_empty():
		return {}
	return {
		"kind": "exit",
		"exit_id": String(exit.get("id", "")),
		"square": Vector2i(int(exit.get("x", 0)), int(exit.get("y", 0))),
	}


## A prop with a server-offered action, or {} if the pick was scenery.
func _prop_intent(target_id: String) -> Dictionary:
	if target_id.is_empty():
		return {}
	var prop := Table.prop(target_id)
	if prop.is_empty():
		return {}
	var actions: Variant = prop.get("actions", [])
	if actions.is_empty():
		return {}
	return {
		"kind": "prop",
		"prop_id": target_id,
		"action": String(actions[0]),
		"square": Vector2i(int(prop.get("x", 0)), int(prop.get("y", 0))),
	}


## A DM-placed glyph. It has an action (inspect), so it is a pick target. 7m6.
func _marker_intent(target_id: String) -> Dictionary:
	if target_id.is_empty():
		return {}
	var marker := Table.marker(target_id)
	if marker.is_empty():
		return {}
	return {
		"kind": "marker",
		"marker_id": target_id,
		"action": "inspect",
		"square": Vector2i(int(marker.get("x", 0)), int(marker.get("y", 0))),
	}


## Sent, never applied locally. The token does not budge until the server says
## it moved (invariant #1). The swing is Table.strike, not this path.
func commit(action: Dictionary) -> void:
	if action.is_empty():
		return
	var kind := String(action.get("kind", ""))
	if Table.mode == "EXPLORATION" and not Table.can_walk():
		return
	var exploring := Table.mode == "EXPLORATION" and kind in ["move", "blocked", "exit"]
	if Table.actions_held() and not exploring:
		return
	match kind:
		"move", "blocked":
			var at: Vector2i = action["square"]
			var actor := String(action["actor_id"])
			var world := _host()
			Net.move_to(actor, at.x, at.y, world.walking_square(actor) if world else null)
		"attack":
			Net.attack(String(action["actor_id"]), String(action["target_id"]))
		"shove":
			# A grapple is aimed exactly as a shove is, so it rides the same arming.
			if String(action["mode"]) == "GRAPPLE":
				Net.grapple(String(action["actor_id"]), String(action["target_id"]))
			elif String(action["mode"]) == "SHOOT":
				Net.shoot(String(action["actor_id"]), String(action["target_id"]))
			else:
				Net.shove(String(action["actor_id"]), String(action["target_id"]),
					String(action["mode"]))
			Table.disarm_shove()
		"cast":
			Net.cast(String(action["actor_id"]), String(action["spell"]),
				String(action["target_id"]))
			Table.disarm_shove()
		"area":
			var aim: Vector2i = action["square"]
			Net.cast_area(String(action["actor_id"]), String(action["spell"]), aim.x, aim.y)
			Table.disarm_shove()
		"exit":
			Table.cross_exit(String(action["exit_id"]))
		"prop":
			Net.use_prop(String(action["prop_id"]), String(action["action"]))
		"marker":
			Table.inspect_marker(String(action["marker_id"]))


## `kind` is the intent the hover is previewing, so a door does not look like a floor tile you
## are about to walk to. Defaulted, because a caller that has no intent to show still wants the
## square lit.
func set_hover(square: Variant = null, kind: String = "") -> void:
	_ensure()
	var hover := $Hover as MeshInstance3D
	_show_footprint(square if kind == "area" else null)
	if not (square is Vector2i):
		hover.visible = false
		return
	var world := _host()
	if world == null:
		hover.visible = false
		return
	var at: Vector2i = square
	var pos: Vector3 = world.grid_to_world(world.current_room_id(), at.x, at.y)
	hover.position = Vector3(pos.x, OVERLAY_Y + 0.004, pos.z)
	match kind:
		"exit":
			hover.material_override = _exit_mat
		"prop":
			hover.material_override = _prop_mat
		"marker":
			hover.material_override = _prop_mat
		"blocked":
			hover.material_override = _blocked_mat
		"area":
			hover.material_override = _area_mat
		_:
			hover.material_override = _hover_mat
	hover.visible = true


func _process(_delta: float) -> void:
	_sync_live_doors()


## Lights every door of the current room, faintly, while the DM is speaking out of a fight —
## the moments a door is the one thing a click can still do.
func _sync_live_doors() -> void:
	var want := ""
	var combat = Table.scene.get("combat", null)
	var in_fight := combat != null and typeof(combat) == TYPE_DICTIONARY
	var world := _host()
	if Table.awaiting_dm and not in_fight and world != null:
		want = world.current_room_id()
	if want == _live_doors_for:
		return
	_ensure()
	_live_doors_for = want
	var holder := $LiveDoors as Node3D
	_clear(holder)
	if want.is_empty():
		return
	for exit in Table.room().get("exits", []):
		_add_quad(holder, world.grid_to_world(want, int(exit.get("x", 0)), int(exit.get("y", 0))),
			_live_door_mat, MOVE_SIZE)


## Whether the doors are lit as live right now. For tests.
func live_door_count() -> int:
	var holder := get_node_or_null("LiveDoors")
	return 0 if holder == null else holder.get_child_count()


func refresh() -> void:
	_ensure()
	_clear($Moves)
	_clear($Targets)
	var combat = Table.scene.get("combat", null)
	if Clock.in_motion() or not _is_player_turn(combat):
		return
	var world := _host()
	if world == null:
		return
	# An armed area spell shows only where it can be aimed; the hover shows what each covers.
	if Table.shove_mode.begins_with("AREA:"):
		for footprint in Table.footprints:
			var aim: Dictionary = footprint.get("aim", {})
			_add_quad($Targets, world.grid_to_world(world.current_room_id(), int(aim.get("x", 0)),
				int(aim.get("y", 0))), _target_mat, AIM_SIZE)
		return
	for cell in combat.get("legalMoves", []):
		var at := Vector2i(int(cell["x"]), int(cell["y"]))
		var mat := _provoke_mat if _in_list(combat.get("provokingMoves", []), at) else _move_mat
		_add_quad($Moves, world.grid_to_world(world.current_room_id(), at.x, at.y), mat, MOVE_SIZE)
	# An armed SHOOT marks who the bow can reach; otherwise the melee targets.
	var marked: Array = combat.get("rangedTargets", []) if Table.shove_mode == "SHOOT" \
		else combat.get("legalTargets", [])
	if Table.shove_mode.begins_with("CAST:"):
		marked = _spell_targets(combat, Table.shove_mode.substr(5))
	for id in marked:
		var entity := Table.entity(String(id))
		if entity.is_empty():
			continue
		_add_quad(
			$Targets,
			world.grid_to_world(world.current_room_id(), int(entity["x"]), int(entity["y"])),
			_target_mat,
			MOVE_SIZE,
		)


func _is_player_turn(combat: Variant) -> bool:
	if combat == null or typeof(combat) != TYPE_DICTIONARY:
		return false
	var actor := Table.entity(String(combat.get("activeId", "")))
	return not actor.is_empty() and bool(actor.get("isPlayerControlled", false))


func _in_targets(combat: Dictionary, entity_id: String) -> bool:
	for id in combat.get("legalTargets", []):
		if String(id) == entity_id:
			return true
	return false


## The foes an armed shove can be aimed at: any legal target to knock down, and only those the
## server lists in `pushTargets` to push, because a push needs a free square behind the foe.
func _in_shove_targets(combat: Dictionary, entity_id: String, way: String) -> bool:
	# A shot is aimed by the same arming, at whoever is in range and in sight.
	if way == "SHOOT":
		for id in combat.get("rangedTargets", []):
			if String(id) == entity_id:
				return true
		return false
	if not _in_targets(combat, entity_id):
		return false
	if way != "PUSH":
		return true
	for id in combat.get("pushTargets", []):
		if String(id) == entity_id:
			return true
	return false


## Who [param spell] can be cast at now, from the options the server ships.
func _spell_targets(combat: Dictionary, spell: String) -> Array[String]:
	var out: Array[String] = []
	for option in combat.get("spells", []):
		if String(option.get("spell", "")) == spell:
			for id in option.get("targets", []):
				out.append(String(id))
	return out


## The footprint aimed at [param square], or `{}` when it is not an aim.
func _footprint_at(square: Variant) -> Dictionary:
	if not (square is Vector2i):
		return {}
	var at: Vector2i = square
	for footprint in Table.footprints:
		var aim: Dictionary = footprint.get("aim", {})
		if int(aim.get("x", -1)) == at.x and int(aim.get("y", -1)) == at.y:
			return footprint
	return {}


## Lights the squares the hovered aim would cover; none when not hovering an aim.
func _show_footprint(square: Variant) -> void:
	var holder := $Footprint as Node3D
	_clear(holder)
	var footprint := _footprint_at(square)
	var world := _host()
	if footprint.is_empty() or world == null:
		return
	for cell in footprint.get("squares", []):
		_add_quad(holder, world.grid_to_world(world.current_room_id(), int(cell["x"]),
			int(cell["y"])), _area_mat, MOVE_SIZE)


## How many squares the hovered footprint lights. For tests.
func footprint_count() -> int:
	var holder := get_node_or_null("Footprint")
	return 0 if holder == null else holder.get_child_count()


func _in_list(cells: Array, at: Vector2i) -> bool:
	for cell in cells:
		if int(cell["x"]) == at.x and int(cell["y"]) == at.y:
			return true
	return false


func _in_moves(combat: Dictionary, square: Variant) -> bool:
	if not (square is Vector2i):
		return false
	var at: Vector2i = square
	for cell in combat.get("legalMoves", []):
		if int(cell["x"]) == at.x and int(cell["y"]) == at.y:
			return true
	return false


func _first_player(scene: Dictionary) -> Dictionary:
	for entity in scene.get("entities", []):
		if bool(entity.get("isPlayerControlled", false)):
			return entity
	return {}


func _host() -> World:
	return get_parent() as World


func _ensure() -> void:
	if _move_mat == null:
		_move_mat = _tint_material(MOVE_TINT, 0.3)
		_provoke_mat = _tint_material(PROVOKE_TINT, 0.42)
		_target_mat = _tint_material(TARGET_TINT, 0.42)
		_hover_mat = _tint_material(HOVER_TINT, 0.5)
		_exit_mat = _tint_material(EXIT_TINT, 0.7)
		_prop_mat = _tint_material(PROP_TINT, 0.7)
		_blocked_mat = _tint_material(BLOCKED_TINT, 0.7)
		_live_door_mat = _tint_material(EXIT_TINT, 0.4)
		_area_mat = _tint_material(AREA_TINT, 0.5)
	if get_node_or_null("Moves") == null:
		var moves := Node3D.new()
		moves.name = "Moves"
		add_child(moves)
	if get_node_or_null("Targets") == null:
		var targets := Node3D.new()
		targets.name = "Targets"
		add_child(targets)
	if get_node_or_null("Footprint") == null:
		var footprint := Node3D.new()
		footprint.name = "Footprint"
		add_child(footprint)
	if get_node_or_null("LiveDoors") == null:
		var live := Node3D.new()
		live.name = "LiveDoors"
		add_child(live)
	if get_node_or_null("Hover") == null:
		var hover := _make_quad(_hover_mat, HOVER_SIZE)
		hover.name = "Hover"
		hover.visible = false
		add_child(hover)


func _add_quad(holder: Node3D, world_pos: Vector3, material: Material, size: float) -> void:
	var quad := _make_quad(material, size)
	quad.position = Vector3(world_pos.x, OVERLAY_Y, world_pos.z)
	holder.add_child(quad)


func _make_quad(material: Material, size: float) -> MeshInstance3D:
	var mesh := QuadMesh.new()
	mesh.size = Vector2(size, size)
	var inst := MeshInstance3D.new()
	inst.mesh = mesh
	inst.material_override = material
	inst.rotation_degrees = Vector3(-90.0, 0.0, 0.0)
	inst.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	inst.gi_mode = GeometryInstance3D.GI_MODE_DISABLED
	return inst


func _tint_material(color: Color, opacity: float) -> StandardMaterial3D:
	var mat := StandardMaterial3D.new()
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	mat.albedo_color = Color(color.r, color.g, color.b, opacity)
	mat.depth_draw_mode = BaseMaterial3D.DEPTH_DRAW_DISABLED
	mat.cull_mode = BaseMaterial3D.CULL_DISABLED
	return mat


func _clear(holder: Node) -> void:
	if holder == null:
		return
	for child in holder.get_children():
		holder.remove_child(child)
		child.free()
