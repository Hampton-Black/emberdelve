extends Node3D

## Dev-only: the cast side by side on the real Rig_Medium clips, to check a new
## KayKit figure binds before it gets a MODELS entry. Run this scene; with
## `-- --shot=<path>` it saves one frame there and quits; `--clip=` and `--seek=` pick the pose.

const CAST := [
	"res://world/kits/characters/kaykit_adventurers/Knight.glb",
	"res://world/kits/characters/kaykit_adventurers/Rogue.glb",
	"res://world/kits/characters/kaykit_adventurers/Rogue_Hooded.glb",
	"res://world/kits/characters/kaykit_adventurers/Mage.glb",
	"res://world/kits/characters/kaykit_cleric/Cleric.glb",
	"res://world/kits/characters/tripo_goblin/Goblin.glb",
	"res://world/kits/characters/tripo_zombie/Zombie.glb",
	"res://world/kits/characters/tripo_ghoul/Ghoul.glb",
	"res://world/kits/characters/tripo_owlbear/Owlbear.glb",
	"res://world/kits/characters/kaykit_orc_raider/OrcRaider.glb",
	"res://world/kits/characters/kaykit_orc_brute/OrcBrute.glb",
	"res://world/kits/characters/tripo_wolf/Wolf.glb",
	"res://world/kits/characters/tripo_rat/Rat.glb",
]

## The lineup selects each monster’s attack and equipment by kind
## without waiting on its MODELS entry (which the M5 branch owns).
const KIND := {
	"res://world/kits/characters/tripo_ghoul/Ghoul.glb": "ghoul",
	"res://world/kits/characters/tripo_zombie/Zombie.glb": "zombie",
	"res://world/kits/characters/tripo_goblin/Goblin.glb": "goblin",
	"res://world/kits/characters/kaykit_orc_raider/OrcRaider.glb": "hobgoblin",
	"res://world/kits/characters/kaykit_orc_brute/OrcBrute.glb": "ogre",
}
@export var clip := "walk"
@export var seek := 0.3
## Index into CAST to show alone, close up; -1 shows everyone.
@export var solo := -1


func _ready() -> void:
	for arg in OS.get_cmdline_user_args():
		if arg.begins_with("--clip="):
			clip = arg.trim_prefix("--clip=")
		if arg.begins_with("--solo="):
			solo = int(arg.trim_prefix("--solo="))
		if arg.begins_with("--seek="):
			seek = float(arg.trim_prefix("--seek="))
	var env := WorldEnvironment.new()
	env.environment = Environment.new()
	env.environment.background_mode = Environment.BG_COLOR
	env.environment.background_color = Color(0.16, 0.15, 0.14)
	env.environment.ambient_light_color = Color(0.6, 0.6, 0.6)
	env.environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	add_child(env)
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-45, 35, 0)
	add_child(sun)
	var cam := Camera3D.new()
	cam.position = Vector3(0, 0.5, 2.1)
	cam.rotation_degrees.x = -4
	add_child(cam)
	if solo >= 0:
		cam.position = Vector3(0.35, 0.5, 1.0)
		cam.rotation_degrees = Vector3(-6, 18, 0)
	for i in CAST.size():
		if solo >= 0 and i != solo:
			continue
		var model: Node3D = (load(CAST[i]) as PackedScene).instantiate()
		add_child(model)
		var box := MeshProp.aabb_of(model)
		# Long, low bodies (the four-legged ones) fit by length, so they stay in frame.
		var s := 0.8 / maxf(maxf(box.size.y, box.size.z * 0.6), 1e-6)
		model.scale = Vector3.ONE * s
		model.position = Vector3(0.0 if solo >= 0 else (i - (CAST.size() - 1) / 2.0) * 0.75, -box.position.y * s, 0)
		var player := model.find_child("AnimationPlayer", true, false) as AnimationPlayer
		if player == null or not player.has_animation("idle"):
			player = AnimationPlayer.new()
			model.add_child(player)
			player.root_node = NodePath("..")
			var large := model.find_child("Rig_Large", true, false) != null
			player.add_animation_library("", Token._clip_library(large, KIND.get(CAST[i], "")))
		player.play(clip)
		player.seek(seek, true)
		_hang_weapon(model, CAST[i])
		# A four-legged body turned three-quarters, so its legs read in a close-up.
		if solo >= 0 and box.size.z > box.size.y * 1.4:
			model.rotation_degrees.y = 55.0
	var shot := ""
	for arg in OS.get_cmdline_user_args():
		if arg.begins_with("--shot="):
			shot = arg.trim_prefix("--shot=")
	if shot != "":
		await get_tree().process_frame
		await get_tree().process_frame
		await get_tree().process_frame
		get_viewport().get_texture().get_image().save_png(shot)
		get_tree().quit()


## The weapon token.gd would hang on this mesh's kind.
func _hang_weapon(model: Node3D, path: String) -> void:
	var kind := String(KIND.get(path, ""))
	if Token.WEAPONS.has(kind):
		var skel := model.find_child("Skeleton3D", true, false) as Skeleton3D
		var attach := BoneAttachment3D.new()
		attach.bone_name = "handslot.r"
		skel.add_child(attach)
		attach.add_child((load(Token.WEAPONS[kind]) as PackedScene).instantiate())
		return
