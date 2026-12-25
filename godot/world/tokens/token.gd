class_name Token
extends Node3D

## A KayKit figure on a base, addressed by the entity's id. The server already decided
## the square; this node only shows it.

const IMPACT_SECONDS := 0.22
const DRAIN_SECONDS := 0.34
const BAR_WIDTH := 0.72
const BAR_HEIGHT := 0.085
const CROSSFADE_SECONDS := 0.2
# At 30 ft, three footfalls per second walking and 4.5 running.
const WALK_STEP := 1.0 / 3.0
const RUN_STEP := 0.5
const RUN_SPEED := 2.25
const TURN_SPEED := 5.0 * PI
## Knocked down (M5 phase 1): the figure tips onto its back. A tilt, not a clip — the kit has no
## lying-down loop, and a dead figure already owns Death_A. Short of flat so it does not sink.
const PRONE_TILT := 1.35
const PRONE_SECONDS := 0.25
# Just enough to read the figure in the dark between braziers. 0.22 was a floodlight.
const SELF_LIT := 0.05
## Same layer World.PARTY_RENDER_LAYER uses. Party VisualInstance3Ds sit here so the
## carried torch lights them without they themselves shadowing it.
const PARTY_RENDER_LAYER := 2
const TORCH_LIT := "res://world/kits/kaykit_dungeon/torch_lit.gltf"
const TORCH_OUT := "res://world/kits/kaykit_dungeon/torch.gltf"
## What ALERT brings in carries its own light (emberdelve-ujz): a small warm pool on the token,
## well inside a room's own light, so a torch moving through a dark room reads as the site awake
## without floodlighting it. Hostile only; the party's light is World's PartyLight.
const CARRIED_LIGHT_RANGE := 2.6
const CARRIED_LIGHT_ENERGY := 0.9
const CARRIED_LIGHT_COLOR := Color(1.0, 0.62, 0.3)

## Fitted world heights. One square is one unit. The public brute shares
## the warrior mesh but keeps the golem's stature on the board.
const PARTY_HEIGHT := 1.0
const GOLEM_HEIGHT := 1.35
const MODELS := {
	"fighter": {
		"path": "res://world/kits/characters/kaykit_adventurers/Knight.glb",
		"height": PARTY_HEIGHT,
	},
	# The tinted Knight is the free fallback; the KayKit Rogue is in OPTIONAL_MODELS.
	"rogue": {
		"path": "res://world/kits/characters/kaykit_adventurers/Knight.glb",
		"height": PARTY_HEIGHT,
		"tint": Color(0.55, 0.62, 0.78),
	},
	# The casters' free fallback, the tinted Knight: warm white for the cleric, violet for the
	# wizard. Isolde and Corwin are in OPTIONAL_MODELS.
	"cleric": {
		"path": "res://world/kits/characters/kaykit_adventurers/Knight.glb",
		"height": PARTY_HEIGHT,
		"tint": Color(0.92, 0.86, 0.66),
	},
	"wizard": {
		"path": "res://world/kits/characters/kaykit_adventurers/Knight.glb",
		"height": PARTY_HEIGHT,
		"tint": Color(0.62, 0.5, 0.82),
	},
	"skeleton": {
		"path": "res://world/kits/characters/kaykit_skeletons/Skeleton_Warrior.glb",
		"height": 0.85,
	},
	"brute": {
		"path": "res://world/kits/characters/kaykit_skeletons/Skeleton_Warrior.glb",
		"height": GOLEM_HEIGHT,
	},
	# The M5 roster on its own figures (PR 11): the humanoids are fitted to Rig_Medium and play
	# the shared clips; the beasts carry their own clips at the scale they were made at.
	"ghoul": {"path": "res://dev/ghoul_v2/Ghoul_v2.glb", "height": 1.0},
	"zombie": {"path": "res://dev/zombie_v2/Zombie_v2.glb", "height": 0.85},
	"goblin": {"path": "res://dev/goblin_v2/Goblin_v2.glb", "height": 0.65},
	# Free stand-ins for the two premium KayKit orcs (OPTIONAL_MODELS) in a plain clone.
	"hobgoblin": {
		"path": "res://world/kits/characters/kaykit_skeletons/Skeleton_Warrior.glb",
		"height": 0.9,
		"tint": Color(0.82, 0.52, 0.4),
	},
	"ogre": {
		"path": "res://world/kits/characters/kaykit_skeletons/Skeleton_Warrior.glb",
		"height": 1.25,
		"tint": Color(0.7, 0.6, 0.45),
	},
	"rat": {"path": "res://dev/rat_v2/Rat_v2.glb", "height": 0.475},
	"wolf": {"path": "res://dev/wolf_v2/Wolf_v2.glb", "height": 0.625},
	"bat": {"path": "res://dev/bat_v1/Bat_v1.glb", "height": 0.6},
	# The ooze's shell is the "Gel" surface, drawn with GEL_SHADER (see _gel).
	"ooze": {"path": "res://dev/ooze_v1/Ooze_v1.glb", "height": 0.9125},
	"spider": {"path": "res://dev/spider_v1/Widow_v1.glb", "height": 0.6},
	"owlbear": {"path": "res://dev/owlbear_v2/Owlbear_refined.glb", "height": 1.25},
}

const CLIPS := {
	"idle": {
		"path": "res://world/kits/characters/kaykit_animations/Rig_Medium_General.glb",
		"clip": "Idle_A", "loop": true,
	},
	"walk": {
		"path": "res://world/kits/characters/kaykit_animations/Rig_Medium_MovementBasic.glb",
		"clip": "Walking_A", "loop": true,
	},
	"run": {
		"path": "res://world/kits/characters/kaykit_animations/Rig_Medium_MovementBasic.glb",
		"clip": "Running_A", "loop": true,
	},
	"attack-melee-right": {
		"path": "res://world/kits/characters/kaykit_animations/Rig_Medium_CombatMelee.glb",
		"clip": "Melee_1H_Attack_Chop", "loop": false, "contact": 20.0 / 30.0,
	},
	"die": {
		"path": "res://world/kits/characters/kaykit_animations/Rig_Medium_General.glb",
		"clip": "Death_A", "loop": false,
	},
}

## Opt in by kind. A bare handslot alone does not distinguish claws from a built-in sword.
const CLAW_KINDS := ["ghoul", "zombie"]
const SWIPE_PATH := "res://world/animations/Claw_Swipe.glb"
const RIGHT_ATTACK := "attack-melee-right"
const LEFT_ATTACK := "attack-melee-left"


## Each figure shuffles its own pairs. At most two consecutive swipes use the same hand.
class SwipeOrder:
	var _remaining := ""

	func next() -> String:
		if not _remaining.is_empty():
			var second := _remaining
			_remaining = ""
			return second
		var left_first := randf() < 0.5
		_remaining = RIGHT_ATTACK if left_first else LEFT_ATTACK
		return LEFT_ATTACK if left_first else RIGHT_ATTACK


## The same game clips for a figure on KayKit's Rig_Large (broad bodies: the owlbear). Rig_Large
## has the bone names of Rig_Medium at other proportions, so its clips are its own; a figure
## is on it when its armature node is named Rig_Large.
const LARGE_CLIPS := {
	"idle": {
		"path": "res://premium/runtime/characters/kaykit_animations/Rig_Large_General.glb",
		"clip": "Idle_A", "loop": true,
	},
	"walk": {
		"path": "res://premium/runtime/characters/kaykit_animations/Rig_Large_MovementBasic.glb",
		"clip": "Walking_A", "loop": true,
	},
	"run": {
		"path": "res://premium/runtime/characters/kaykit_animations/Rig_Large_MovementBasic.glb",
		"clip": "Running_A", "loop": true,
	},
	"attack-melee-right": {
		"path": "res://premium/runtime/characters/kaykit_animations/Rig_Large_CombatMelee.glb",
		"clip": "Melee_1H_Slash", "loop": false, "contact": 0.58,
	},
	"die": {
		"path": "res://premium/runtime/characters/kaykit_animations/Rig_Large_General.glb",
		"clip": "Death_A", "loop": false,
	},
}

## What a kind holds in its weapon hand, hung on handslot.r. KayKit weapons share the
## characters' scale, so they hang at 1:1 and the figure's height fit carries them.
## A kind not listed is bare-handed.
const WEAPONS := {
	"fighter": "res://premium/runtime/studies/champion_fighter_v1/gear/axe_A.gltf",
	"goblin": "res://premium/runtime/kaykit_weapons/dagger_A.gltf",
	"hobgoblin": "res://premium/runtime/characters/kaykit_orc_raider/Orc_Axe.glb",
	"ogre": "res://premium/runtime/characters/kaykit_orc_brute/Orc_Axe_Large.gltf",
	"brute": "res://premium/runtime/characters/kaykit_skeletons/Skeleton_Golem_Axe.gltf",
	"rogue": "res://premium/runtime/characters/kaykit_adventurers/dagger.gltf",
	"wizard": "res://premium/runtime/characters/kaykit_adventurers/staff.gltf",
	"cleric": "res://premium/runtime/characters/kaykit_cleric/Cleric_Mace.gltf",
}

## The public MODELS entries (including M5's tinted stand-ins) remain usable in a
## plain clone. Resolve optional resources at runtime, including exported packs.
const PREMIUM := "res://premium/runtime/characters/"
const CHAMPION := "res://premium/runtime/studies/champion_fighter_v2/Champion_grip.glb"
const CORWIN := "res://premium/runtime/studies/wizard_evoker_v1/Corwin.glb"
const ISOLDE := "res://premium/runtime/studies/cleric_life_v1/Isolde.glb"
## Centres of the closed palms in the rest pose, right then left. Isolde's hands are smaller, so
## hers sit nearer the wrist.
const PALMS: Array[Vector3] = [Vector3(-0.835, 1.049, 0.01), Vector3(0.835, 1.055, 0.01)]
const SMALL_PALMS: Array[Vector3] = [Vector3(-0.798, 1.063, 0.009), Vector3(0.798, 1.068, 0.009)]
## The custom heroes: the skinned mesh with GripRight and GripLeft shapes, its palms, the world
## scale of the weapon in the right one, and the share of the wall offset _pose_weapon keeps at
## impact. The butt of the wizard's staff swings back past the elbow, into the wall without it.
const GRIP_HEROES := {
	CHAMPION: {"body": "Champion", "palms": PALMS, "weapon": 0.35, "wall": 0.0},
	CORWIN: {"body": "Corwin", "palms": PALMS, "weapon": 0.375, "wall": 0.2},
	ISOLDE: {"body": "Isolde", "palms": SMALL_PALMS, "weapon": 0.35, "wall": 0.0},
}
const CHAMPION_SHADER := preload("res://world/tokens/champion.gdshader")
const OPTIONAL_MODELS := {
	"fighter": {"path": CHAMPION, "height": PARTY_HEIGHT},
	"rogue": {"path": PREMIUM + "kaykit_adventurers/Rogue.glb", "height": PARTY_HEIGHT},
	"wizard": {"path": CORWIN, "height": PARTY_HEIGHT},
	"cleric": {"path": ISOLDE, "height": PARTY_HEIGHT},
	"hobgoblin": {"path": PREMIUM + "kaykit_orc_raider/OrcRaider.glb", "height": 0.9375},
	"ogre": {"path": PREMIUM + "kaykit_orc_brute/OrcBrute.glb", "height": 1.375},
	"brute": {"path": PREMIUM + "kaykit_skeletons/Skeleton_Golem.glb", "height": GOLEM_HEIGHT},
}
## Optional figures on KayKit's Rig_Large: they need LARGE_CLIPS as well as their mesh.
const LARGE_KINDS := ["ogre", "brute"]

const ALLY := Color(0.498039, 0.682353, 0.337255)
const FOE := Color(0.721569, 0.227451, 0.188235)

static var _library: AnimationLibrary
static var _claw_library: AnimationLibrary
static var _large_library: AnimationLibrary

var hp := 0
var max_hp := 1
var shown_hp := 0.0
var _drain_from := 0.0
var _drain_t := 1.0
var _drain_delay := 0.0
var _dying := 0.0
var _bar_wanted := false
var _hostile := true
var dead := false
var prone := false
var _player: AnimationPlayer
var _current := ""
var _swipes := SwipeOrder.new()
var _tween: Tween
var _walk_points: Array[Vector3] = []
var _walk_square := Vector2i.ZERO
var _combat_move := false
var _seconds_per_unit := 1.0
var _step_length := WALK_STEP
var _distance_to_step := 0.0
var _fill: MeshInstance3D
var _fill_mat: StandardMaterial3D
var _height := PARTY_HEIGHT
var _flight_lift := 0.0
var _strike_distance := 0.0
var _torch_attach: BoneAttachment3D
var _grip_body: MeshInstance3D
var _torch_palm := Vector3.ZERO
var _wall_share := 0.0
var _torch_out := false
var _carries_light := false
var _carried_light: OmniLight3D


func configure(entity: Dictionary) -> void:
	name = String(entity.get("id", name))
	hp = int(entity.get("hp", 0))
	max_hp = int(entity.get("maxHp", 1))
	shown_hp = float(hp)
	_hostile = not bool(entity.get("isPlayerControlled", false))
	_carries_light = _hostile and bool(entity.get("carriesLight", false))
	dead = hp <= 0
	_fill = get_node_or_null("Bar/Fill") as MeshInstance3D
	_ensure_bar_materials()
	_draw_bar()
	_mount_figure(String(entity.get("kind", "")))
	_play("idle")
	if dead:
		_drop(true)
	# Three-quarter view: facing the default camera corner, like a figure on a table.
	face_towards(1.0, 1.0)


## A point on the lower body for the camera, below the weapon and health bar.
func body_point() -> Vector3:
	# Keep the sightline low enough for the public bookcase to fade beside a tall figure.
	var rise := _height * (0.15 if prone else 0.35)
	return global_position + Vector3.UP * minf(rise, 0.25)


## Round the shoulders and crown. A box's upper corners steal clicks on a
## visible figure one diagonal behind, especially on short creatures.
func pick_distance(origin: Vector3, end: Vector3) -> float:
	var radius := clampf(_height * 0.32, 0.30, 0.4)
	var top := _height + _flight_lift - 0.04
	var inset := minf(radius, top * 0.5)
	var closest := Geometry3D.get_closest_points_between_segments(origin, end,
		global_position + Vector3.UP * inset, global_position + Vector3.UP * (top - inset))
	if closest[0].distance_squared_to(closest[1]) > radius * radius:
		return INF
	return origin.distance_to(closest[0])


## Only the path being drawn lives here. Table already holds the approved
## destination. Keep the stride phase on a redirect, even within one tile.
func walking() -> bool:
	return not _walk_points.is_empty()


func remaining_route() -> PackedVector3Array:
	var route := PackedVector3Array([position])
	route.append_array(_walk_points)
	return route


func walking_to(square: Vector2i) -> bool:
	return walking() and _walk_square == square and _combat_move == (Table.mode == "COMBAT")


func walk_to(square: Vector2i, walk: Dictionary) -> void:
	var world := _host_world()
	if world == null or dead or walking_to(square):
		return
	if _tween:
		_tween.kill()
		_tween = null
	var continuing := walking()
	_combat_move = Table.mode == "COMBAT"
	_walk_square = square
	_walk_points.clear()
	for bend in walk.get("via", []):
		_walk_points.append(world.grid_to_world(world.current_room_id(), int(bend.x), int(bend.y)))
	_walk_points.append(world.grid_to_world(world.current_room_id(), square.x, square.y))
	# Count grid steps along the supplied route. A diagonal is one step,
	# but takes its full physical distance to cover. Redirect from the figure.
	var steps := 0.0
	var previous := position
	for point in _walk_points:
		var offset := point - previous
		steps += maxf(absf(offset.x), absf(offset.z))
		previous = point
	var running := steps > 2.0001
	_seconds_per_unit = float(walk.secondsPerUnit) / (RUN_SPEED if running else 1.0)
	if _seconds_per_unit <= 0 or position.is_equal_approx(_walk_points.back()):
		position = _walk_points.back()
		stop_walk()
		return
	var stride := RUN_STEP if running else WALK_STEP
	_distance_to_step = _distance_to_step * stride / _step_length if continuing else 0.06
	_step_length = stride
	# Flying and crawling rigs keep their own locomotion at the new cadence.
	var clip := "run" if running and _player and _player.has_animation("run") else "walk"
	if _player and _player.has_animation(clip):
		var rate := _player.get_animation(clip).length / (2.0 * stride * _seconds_per_unit)
		if _current == clip:
			_player.play(clip, -1.0, rate)
		else:
			_play(clip, rate)


func stop_walk() -> void:
	_walk_points.clear()
	if not dead and _current in ["walk", "run"]:
		_play("idle")


func _advance_walk(delta: float) -> void:
	var remaining := delta / _seconds_per_unit
	while remaining > 0 and walking():
		var offset := _walk_points[0] - position
		var distance := offset.length()
		var travel := minf(remaining, distance)
		if distance > 0.0001:
			var pivot := get_node("Pivot") as Node3D
			var heading := atan2(offset.x, offset.z)
			pivot.rotation.y = rotate_toward(pivot.rotation.y, heading, TURN_SPEED * travel * _seconds_per_unit)
		position = position.move_toward(_walk_points.front(), travel)
		remaining -= travel
		_distance_to_step -= travel
		if _distance_to_step <= 0:
			Sfx.play("step", 0.42)
			_distance_to_step = _step_length - fposmod(-_distance_to_step, _step_length)
		if travel >= distance:
			position = _walk_points.pop_front()
	if not walking():
		stop_walk()


func slide_to(square: Vector2i) -> void:
	var world := _host_world()
	if world == null:
		return
	var to: Vector3 = world.grid_to_world(world.current_room_id(), square.x, square.y)
	var from := position
	if from.distance_squared_to(to) < 1e-6:
		return
	face_towards(to.x - from.x, to.z - from.z)
	var here: Vector2i = world.world_to_grid(from)
	var squares := maxi(absi(square.x - here.x), absi(square.y - here.y))
	_play("walk")
	if _tween:
		_tween.kill()
	_tween = create_tween()
	_tween.set_ease(Tween.EASE_OUT)
	_tween.set_trans(Tween.TRANS_CUBIC)
	_tween.tween_property(self, "position", to, Sfx.move_seconds(squares))
	_tween.finished.connect(func() -> void:
		if not dead:
			_play("idle"))


func swing(distance := 0.0) -> void:
	if _player == null or not _player.has_animation(RIGHT_ATTACK):
		return
	_strike_distance = distance
	var attack := _swipes.next() if _player.has_animation(LEFT_ATTACK) else RIGHT_ATTACK
	_player.stop()
	_player.play(attack, CROSSFADE_SECONDS * 0.25)
	_current = attack


## Move the equipped figure within its stance. The token, bar, light and
## server square stay put. Drive the pose from the clip so interruptions and
## manual playback also restore the stance.
func _pose_weapon(figure: Node3D, world: World, large: bool) -> void:
	# Allow for the inside face of the wall and the weapon in guard.
	var guard := 0.49 if large else 0.44
	var room := world.current_floor_rect().grow(-WallBay.DEPTH * 0.5 - guard)
	var at := Vector2(global_position.x, global_position.z)
	var shift := at.clamp(room.position, room.end) - at
	var pivot := figure.get_parent() as Node3D
	figure.position = pivot.global_basis.inverse() * Vector3(shift.x, 0.0, shift.y)
	figure.rotation.y = 0.0
	if _player.current_animation != RIGHT_ATTACK:
		return
	var t := _player.current_animation_position
	# The large rig finishes its slash on local -X. Turn back into the
	# room if the wall on that side would swallow the axe.
	if large and figure.position.x > 0.1:
		var turn := smoothstep(0.20, 0.32, t) * (1.0 - smoothstep(0.77, 0.86, t))
		figure.rotation.y = turn * deg_to_rad(62.0)
	# A distant attack uses the same clip without stepping off its square.
	if _strike_distance <= 0.0 or _strike_distance > sqrt(2.0) + 0.001:
		return
	# The slash reaches 1.2 units on its own. Turning into the chop brings
	# the axe onto the centre line at 0.59. Step the remaining distance.
	var weight := smoothstep(0.04, IMPACT_SECONDS, t) * (1.0 - smoothstep(IMPACT_SECONDS, 0.46, t))
	if large:
		figure.position.z += weight * maxf(0.0, _strike_distance - 1.2)
	else:
		# Keep the guard offset until the raised weapon swings forward.
		var extend := smoothstep(0.17, IMPACT_SECONDS, t) * (1.0 - smoothstep(IMPACT_SECONDS, 0.32, t))
		figure.position *= 1.0 - extend * (1.0 - _wall_share)
		figure.position.z += weight * clampf(_strike_distance - 0.59, 0.0, 0.77)
		figure.rotation.y = weight * deg_to_rad(23.0)


func set_hp(next_hp: int, next_max: int) -> void:
	if next_hp == hp and next_max == max_hp:
		return
	var hurt := next_hp < hp
	_drain_from = shown_hp
	_drain_t = 0.0
	_drain_delay = IMPACT_SECONDS if hurt else 0.0
	hp = next_hp
	max_hp = next_max
	if next_hp <= 0 and not dead:
		dead = true
		if walking():
			position = _walk_points.back()
			stop_walk()
		_dying = IMPACT_SECONDS if hurt else 0.0
		if _dying <= 0.0:
			_drop()
	elif next_hp > 0 and dead:
		dead = false
		_dying = 0.0
		if _carried_light:
			_carried_light.visible = true
		shown_hp = float(next_hp)
		_drain_t = 1.0
		_current = ""
		_play("idle")
		_draw_bar()
	_refresh_bar()


func die() -> void:
	if dead and _dying <= 0.0 and _current == "die":
		return
	if hp > 0:
		set_hp(0, max_hp)
		return
	if not dead:
		dead = true
		_dying = IMPACT_SECONDS
		if _dying <= 0.0:
			_drop()


## What a fight's effects hold, by holder: the kinds that are conditions, in arrival order and
## without repeats. Dodging and disengaged are things a creature did, not things done to it.
static func conditions_by_holder(combat) -> Dictionary:
	var out := {}
	if not (combat is Dictionary):
		return out
	for effect in combat.get("effects", []):
		var kind := String(effect.get("kind", ""))
		# Things a creature does, not conditions on it (EffectKind.isCondition).
		if kind.is_empty() or kind in ["DODGING", "DISENGAGED", "AIMING", "STEADIED", "VEXING"]:
			continue
		var holder := String(effect.get("holderId", ""))
		var mine: Array = out.get(holder, [])
		if not mine.has(kind):
			mine.append(kind)
		out[holder] = mine
	return out


## The words over a token's bar: "paralyzed · prone". Empty when it holds nothing.
static func condition_caption(kinds: Array) -> String:
	var words: Array[String] = []
	for kind in kinds:
		words.append(String(kind).to_lower())
	return " · ".join(words)


## The conditions that hold a creature still: the figure freezes where it stands.
const HELD := ["PARALYZED", "RESTRAINED", "UNCONSCIOUS"]

var conditions: Array = []


## The server's conditions, shown: a caption over the bar, and a held pose for the ones that
## lock a creature in place. A dead creature shows none of it.
func set_conditions(kinds: Array) -> void:
	conditions = kinds.duplicate()
	var caption := condition_caption(kinds) if not dead else ""
	var label := get_node_or_null("Conditions") as Label3D
	if label == null and not caption.is_empty():
		label = Label3D.new()
		label.name = "Conditions"
		label.billboard = BaseMaterial3D.BILLBOARD_ENABLED
		label.no_depth_test = true
		label.render_priority = 11
		label.pixel_size = 0.004
		label.font_size = 28
		label.outline_size = 6
		label.modulate = Color("f0d67a")
		add_child(label)
	if label != null:
		label.text = caption
		label.position.y = _height + _flight_lift + 0.5
		label.visible = not caption.is_empty()
	var held := false
	for kind in kinds:
		if HELD.has(kind):
			held = true
	if _player != null and not dead:
		_player.speed_scale = 0.0 if held else 1.0


## The server's PRONE effect, shown. Nothing here decides who is down (invariant #1).
func set_prone(down: bool) -> void:
	if down == prone:
		return
	prone = down
	# The figure, not the pivot: the base stays flat on its square.
	var figure := get_node_or_null("Pivot/Figure") as Node3D
	if figure == null:
		return
	var tilt := create_tween()
	tilt.set_ease(Tween.EASE_OUT)
	tilt.set_trans(Tween.TRANS_CUBIC)
	tilt.tween_property(figure, "rotation:x", -PRONE_TILT if down else 0.0, PRONE_SECONDS)


func set_bar_visible(in_combat: bool) -> void:
	_bar_wanted = in_combat
	_refresh_bar()


func face_towards(dx: float, dz: float) -> void:
	if is_zero_approx(dx) and is_zero_approx(dz):
		return
	var pivot := get_node_or_null("Pivot") as Node3D
	if pivot:
		pivot.rotation.y = atan2(dx, dz)


func _process(delta: float) -> void:
	if walking():
		_advance_walk(delta)
	if _dying > 0.0:
		_dying -= delta
		if _dying <= 0.0:
			_drop()
	if _drain_delay > 0.0:
		_drain_delay -= delta
	elif _drain_t < 1.0:
		_drain_t = minf(_drain_t + delta / DRAIN_SECONDS, 1.0)
		var eased := 1.0 - pow(1.0 - _drain_t, 3.0)
		shown_hp = _drain_from + (float(hp) - _drain_from) * eased
		_draw_bar()
	var bar := get_node_or_null("Bar") as Node3D
	var cam := get_viewport().get_camera_3d() if get_viewport() else null
	if bar and cam:
		bar.global_basis = Basis(cam.global_basis)


func _on_animation_finished(anim_name: StringName) -> void:
	if not dead and String(anim_name).get_file() in [RIGHT_ATTACK, LEFT_ATTACK]:
		_current = ""
		_play("idle")


func _play(clip: String, rate := 1.0) -> void:
	if _player == null or not _player.has_animation(clip):
		return
	if _current == clip:
		return
	if _grip_body:
		var skel := _grip_body.get_parent()
		_grip_body.set("blend_shapes/GripRight", float(clip != "die" and skel.has_node("Weapon/Mesh")))
		_grip_body.set("blend_shapes/GripLeft", float(clip != "die" and skel.has_node("CarriedTorch/Mesh")))
	_player.play(clip, CROSSFADE_SECONDS, rate)
	_current = clip


func _drop(seek_end := false) -> void:
	_dying = 0.0
	# A creature that died held still still falls: the death clip plays at full speed.
	if _player:
		_player.speed_scale = 1.0
	var label := get_node_or_null("Conditions") as Label3D
	if label:
		label.visible = false
	# A dropped torch gutters out with the one carrying it; the room's dark comes back.
	if _carried_light:
		_carried_light.visible = false
	_current = ""
	_play("die")
	if seek_end and _player and _player.has_animation("die"):
		var anim: Animation = _player.get_animation("die")
		_player.seek(anim.length)
	_refresh_bar()


static func has_large_clips() -> bool:
	for spec in LARGE_CLIPS.values():
		if not ResourceLoader.exists(spec.path):
			return false
	return true


static func model_spec(kind: String) -> Dictionary:
	if OPTIONAL_MODELS.has(kind):
		var spec: Dictionary = OPTIONAL_MODELS[kind]
		if ResourceLoader.exists(spec.path) and (kind not in LARGE_KINDS or has_large_clips()):
			return spec
		var fallback := "skeleton" if kind in ["hobgoblin", "ogre", "brute"] else "fighter"
		return MODELS.get(kind, MODELS[fallback])
	return MODELS.get(kind, {})


func _mount_figure(kind: String) -> void:
	var figure := get_node_or_null("Pivot/Figure") as Node3D
	if figure == null:
		return
	var spec := model_spec(kind)
	_height = float(spec.get("height", 1.15))
	# The bat flies above its fitted rest bounds. Leave room for the upstroke.
	_flight_lift = 0.55 if kind == "bat" else 0.0
	var bar := get_node_or_null("Bar") as Node3D
	if bar:
		bar.position.y = _height + _flight_lift + 0.3
	if _carries_light:
		_mount_carried_light()
	if spec.is_empty() or not ResourceLoader.exists(String(spec["path"])):
		_placeholder(figure)
		return
	var packed: PackedScene = load(String(spec["path"]))
	if packed == null:
		_placeholder(figure)
		return
	var model: Node3D = packed.instantiate() as Node3D
	if model == null:
		_placeholder(figure)
		return
	figure.add_child(model)
	_fit(model, _height)
	if GRIP_HEROES.has(spec.path):
		_wall_share = GRIP_HEROES[spec.path].wall
		_torch_palm = GRIP_HEROES[spec.path].palms[1]
		_grip_body = model.find_child(GRIP_HEROES[spec.path].body, true, false) as MeshInstance3D
	_self_lit(model)
	if spec.has("tint"):
		_tint(model, spec["tint"])
	if kind == "ooze":
		_gel(model)
	if not _hostile:
		_mount_carried_torch(model)
		_mark_party_layer(self)
	elif _carries_light:
		_mount_hostile_torch(model)
	_player = _bind_clips(model, kind)
	var equipment := mount_weapon(model, kind)
	if equipment:
		_mark_party_layer(equipment)
		var world := _host_world()
		if world != null:
			_player.mixer_applied.connect(_pose_weapon.bind(figure, world, kind in LARGE_KINDS))


## The game clips a figure brings itself, named as the game names them. A creature off the
## KayKit rigs (the wolf) ships its clips in its own GLB. Loop idle and locomotion.
const OWN_LOOPING := ["idle", "walk", "run"]


func _bind_clips(model: Node3D, kind: String) -> AnimationPlayer:
	var own := model.find_child("AnimationPlayer", true, false) as AnimationPlayer
	if own and own.has_animation("idle"):
		for clip in own.get_animation_list():
			own.get_animation(clip).loop_mode = (
					Animation.LOOP_LINEAR if clip in OWN_LOOPING else Animation.LOOP_NONE)
		if not own.animation_finished.is_connected(_on_animation_finished):
			own.animation_finished.connect(_on_animation_finished)
		return own
	var player := AnimationPlayer.new()
	player.name = "AnimationPlayer"
	model.add_child(player)
	player.root_node = NodePath("..")
	var large := model.find_child("Rig_Large", true, false) != null
	player.add_animation_library("", _clip_library(large, kind))
	if not player.animation_finished.is_connected(_on_animation_finished):
		player.animation_finished.connect(_on_animation_finished)
	return player


static func _clip_library(large := false, kind := "") -> AnimationLibrary:
	if large:
		if _large_library == null:
			_large_library = _build_library(LARGE_CLIPS)
		return _large_library
	if kind in CLAW_KINDS:
		if _claw_library == null:
			var clips := CLIPS.duplicate()
			clips[RIGHT_ATTACK] = {"path": SWIPE_PATH, "clip": "Claw_Swipe", "loop": false}
			clips[LEFT_ATTACK] = {"path": SWIPE_PATH, "clip": "Claw_Swipe_Left", "loop": false}
			_claw_library = _build_library(clips)
		return _claw_library
	if _library == null:
		_library = _build_library(CLIPS)
	return _library


static func _build_library(clips: Dictionary) -> AnimationLibrary:
	var library := AnimationLibrary.new()
	for game_name in clips:
		var spec: Dictionary = clips[game_name]
		var anim := _steal(String(spec["path"]), String(spec["clip"]))
		if anim == null:
			continue
		if spec.has("contact"):
			_time_strike(anim, spec.contact)
		anim.loop_mode = Animation.LOOP_LINEAR if bool(spec["loop"]) else Animation.LOOP_NONE
		library.add_animation(String(game_name), anim)
	return library


## Compress the wind-up of the copied KayKit clips to meet the existing
## sound and HP cue. Let the heavier slash take longer to settle.
static func _time_strike(anim: Animation, contact: float) -> void:
	for track in anim.get_track_count():
		for key in anim.track_get_key_count(track):
			var t := anim.track_get_key_time(track, key)
			var at := t * IMPACT_SECONDS / contact if t <= contact else IMPACT_SECONDS + (t - contact) * 0.65
			anim.track_set_key_time(track, key, at)
	anim.length = IMPACT_SECONDS + (anim.length - contact) * 0.65


static func _steal(from_path: String, clip: String) -> Animation:
	if not ResourceLoader.exists(from_path):
		return null
	var packed: PackedScene = load(from_path)
	if packed == null:
		return null
	var root: Node = packed.instantiate()
	var player := root.find_child("AnimationPlayer", true, false) as AnimationPlayer
	var copy: Animation = null
	if player and player.has_animation(clip):
		copy = player.get_animation(clip).duplicate(true) as Animation
	root.free()
	return copy


func _fit(model: Node3D, height: float) -> void:
	model.scale = Vector3.ONE
	model.position = Vector3.ZERO
	var box := MeshProp.aabb_of(model)
	var s := height / maxf(box.size.y, 1e-6)
	model.scale = Vector3.ONE * s
	model.position.y = -box.position.y * s


const GEL_SHADER := "res://dev/ooze_v1/gel.gdshader"


## The ooze's shell reads the screen behind it, as in its art study. That pass casts no
## shadow, so a shadow-only copy of the skinned mesh casts the silhouette instead.
func _gel(model: Node3D) -> void:
	for mesh in model.find_children("*", "MeshInstance3D", true, false):
		var mi := mesh as MeshInstance3D
		var arrays := mi.mesh as ArrayMesh
		if arrays == null or arrays.surface_find_by_name("Gel") < 0:
			continue
		var gel := ShaderMaterial.new()
		gel.shader = load(GEL_SHADER)
		mi.set_surface_override_material(arrays.surface_find_by_name("Gel"), gel)
		var shadow := MeshInstance3D.new()
		shadow.mesh = mi.mesh
		shadow.skin = mi.skin
		shadow.skeleton = mi.skeleton
		shadow.material_override = StandardMaterial3D.new()
		shadow.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_SHADOWS_ONLY
		mi.get_parent().add_child(shadow)
		mi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF


## A placeholder told apart from the mesh it borrows: every surface's albedo multiplied by one
## colour. Runs after _self_lit, which has already given each surface its own material copy.
func _tint(root: Node, colour: Color) -> void:
	var stack: Array[Node] = [root]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		stack.append_array(node.get_children())
		var mesh := node as MeshInstance3D
		if mesh == null or mesh.mesh == null:
			continue
		for i in mesh.mesh.get_surface_count():
			var mat := mesh.get_surface_override_material(i) as BaseMaterial3D
			if mat:
				mat.albedo_color = mat.albedo_color * colour


func _self_lit(root: Node) -> void:
	var stack: Array[Node] = [root]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		for child in node.get_children():
			stack.append(child)
		if not (node is MeshInstance3D):
			continue
		var mesh := node as MeshInstance3D
		mesh.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON
		mesh.gi_mode = GeometryInstance3D.GI_MODE_DISABLED
		var count := mesh.mesh.get_surface_count() if mesh.mesh else 0
		for i in count:
			var src := mesh.get_active_material(i)
			if not (src is BaseMaterial3D):
				continue
			if mesh == _grip_body and not _hostile and src.albedo_texture:
				var champion := ShaderMaterial.new()
				champion.shader = CHAMPION_SHADER
				champion.set_shader_parameter("paint", src.albedo_texture)
				champion.set_shader_parameter("self_lit", SELF_LIT)
				mesh.set_surface_override_material(i, champion)
				continue
			var mat := (src as BaseMaterial3D).duplicate() as BaseMaterial3D
			mat.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR
			if _hostile:
				mat.emission_enabled = false
			else:
				mat.emission_enabled = true
				mat.emission = Color.WHITE
				mat.emission_energy_multiplier = SELF_LIT
				if mat.albedo_texture:
					mat.emission_texture = mat.albedo_texture
			mesh.set_surface_override_material(i, mat)


func _mount_carried_torch(model: Node3D) -> void:
	var skel := model.find_child("Skeleton3D", true, false) as Skeleton3D
	if skel == null or skel.find_bone("handslot.l") < 0:
		return
	var attach := BoneAttachment3D.new()
	attach.name = "CarriedTorch"
	attach.bone_name = "handslot.l"
	skel.add_child(attach)
	_torch_attach = attach
	sync_carried_torch(String(Table.scene.get("partyLight", "FULL")))


## Lit mesh while the pool burns; unlit at OUT. Never comes off. Spec §7a.
func sync_carried_torch(party_light: String) -> void:
	if _torch_attach == null:
		return
	var want_out := party_light == "OUT"
	if _torch_attach.get_child_count() > 0 and _torch_out == want_out:
		return
	_torch_out = want_out
	for child in _torch_attach.get_children():
		_torch_attach.remove_child(child)
		child.free()
	var path := TORCH_OUT if want_out else TORCH_LIT
	if not ResourceLoader.exists(path):
		return
	var packed: PackedScene = load(path)
	if packed == null:
		return
	var mesh_root := packed.instantiate() as Node3D
	if mesh_root == null:
		return
	mesh_root.name = "Mesh"
	# Dungeon kit is a 4-unit module; the Knight is already height-fitted. A handheld
	# stick, not a wall sconce.
	mesh_root.scale = Vector3.ONE * 0.35
	if _grip_body:
		var skel := _torch_attach.get_parent() as Skeleton3D
		var slot := skel.get_bone_global_rest(skel.find_bone("handslot.l"))
		mesh_root.position = slot.affine_inverse() * _torch_palm
	_torch_attach.add_child(mesh_root)
	_mark_party_layer(_torch_attach)


## The pool a patrol's torch throws. On the token, not the hand, so it survives a missing rig.
func _mount_carried_light() -> void:
	if _carried_light != null:
		return
	_carried_light = OmniLight3D.new()
	_carried_light.name = "CarriedLight"
	_carried_light.omni_range = CARRIED_LIGHT_RANGE
	_carried_light.light_energy = CARRIED_LIGHT_ENERGY
	_carried_light.light_color = CARRIED_LIGHT_COLOR
	_carried_light.omni_attenuation = 2.0
	_carried_light.shadow_enabled = false
	_carried_light.position = Vector3(0.0, _height * 0.9, 0.0)
	_carried_light.visible = not dead
	add_child(_carried_light)


## The lit torch mesh in a hostile's off hand. Same stick the party carries.
func _mount_hostile_torch(model: Node3D) -> void:
	var skel := model.find_child("Skeleton3D", true, false) as Skeleton3D
	if skel == null or skel.find_bone("handslot.l") < 0 or not ResourceLoader.exists(TORCH_LIT):
		return
	var attach := BoneAttachment3D.new()
	attach.name = "CarriedTorch"
	attach.bone_name = "handslot.l"
	skel.add_child(attach)
	var packed: PackedScene = load(TORCH_LIT)
	if packed == null:
		return
	var mesh_root := packed.instantiate() as Node3D
	if mesh_root == null:
		return
	mesh_root.name = "Mesh"
	mesh_root.scale = Vector3.ONE * 0.35
	attach.add_child(mesh_root)


static func mount_weapon(model: Node3D, kind: String) -> BoneAttachment3D:
	if kind == "fighter" and model.scene_file_path != CHAMPION:
		return null
	var path := String(WEAPONS.get(kind, ""))
	if path.is_empty() or not ResourceLoader.exists(path):
		return null
	var skel := model.find_child("Skeleton3D", true, false) as Skeleton3D
	if skel == null or skel.find_bone("handslot.r") < 0:
		return null
	var packed: PackedScene = load(path)
	if packed == null:
		return null
	var mesh_root := packed.instantiate() as Node3D
	if mesh_root == null:
		return null
	var attach := BoneAttachment3D.new()
	attach.name = "Weapon"
	attach.bone_name = "handslot.r"
	skel.add_child(attach)
	mesh_root.name = "Mesh"
	if GRIP_HEROES.has(model.scene_file_path):
		# Fit the weapon to the hero's closed palm at its in-game height.
		var slot := skel.get_bone_global_rest(skel.find_bone("handslot.r"))
		var grip: Dictionary = GRIP_HEROES[model.scene_file_path]
		mesh_root.position = slot.affine_inverse() * grip.palms[0]
		mesh_root.scale = Vector3.ONE * (grip.weapon / model.scale.x)
	elif kind == "hobgoblin":
		# Tip the wide axe head up around the grip so the chop clears the floor.
		mesh_root.rotate_z(deg_to_rad(14.0))
	attach.add_child(mesh_root)
	return attach


func _mark_party_layer(root: Node) -> void:
	if _hostile:
		return
	var stack: Array[Node] = [root]
	while not stack.is_empty():
		var node: Node = stack.pop_back()
		if node is VisualInstance3D:
			var vis := node as VisualInstance3D
			vis.set_layer_mask_value(1, false)
			vis.set_layer_mask_value(PARTY_RENDER_LAYER, true)
		for child in node.get_children():
			stack.append(child)


func _placeholder(figure: Node3D) -> void:
	var body := MeshInstance3D.new()
	var capsule := CapsuleMesh.new()
	capsule.radius = 0.22
	capsule.height = 0.72
	body.mesh = capsule
	body.position.y = 0.67
	var mat := StandardMaterial3D.new()
	mat.albedo_color = Color(0.541176, 0.541176, 0.541176)
	body.material_override = mat
	figure.add_child(body)


func _ensure_bar_materials() -> void:
	var backing := get_node_or_null("Bar/Backing") as MeshInstance3D
	if backing:
		var back := StandardMaterial3D.new()
		back.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		back.albedo_color = Color(0.078431, 0.07451, 0.101961, 0.85)
		back.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
		back.no_depth_test = true
		back.render_priority = 10
		backing.material_override = back
		backing.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	if _fill:
		_fill_mat = StandardMaterial3D.new()
		_fill_mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		_fill_mat.no_depth_test = true
		_fill_mat.render_priority = 10
		_fill.material_override = _fill_mat
		_fill.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF


func _refresh_bar() -> void:
	var bar := get_node_or_null("Bar") as Node3D
	if bar == null:
		return
	var down := dead and _dying <= 0.0
	bar.visible = not down and max_hp > 0 and (_bar_wanted or hp < max_hp)


func _draw_bar() -> void:
	if _fill == null or _fill_mat == null:
		return
	var fraction := clampf(shown_hp / float(maxi(max_hp, 1)), 0.0, 1.0)
	_fill.scale.x = fraction
	_fill.position.x = -(BAR_WIDTH / 2.0) * (1.0 - fraction)
	_fill_mat.albedo_color = FOE if _hostile else ALLY


func _host_world() -> World:
	var node: Node = get_parent()
	while node:
		if node is World:
			return node as World
		node = node.get_parent()
	return null
