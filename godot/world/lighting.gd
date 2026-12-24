extends Node3D

## One editor-authored group per LightingPreset. Table picks which is visible.
## The room builds its own wall torches indoors. Clearings supply sun or moonlight.

func _ready() -> void:
	Table.scene_changed.connect(apply)
	apply()


func apply() -> void:
	var preset := String(Table.room().get("lighting", "TORCHLIT"))
	if preset.is_empty():
		preset = "TORCHLIT"
	for child in get_children():
		var on := child.name == preset
		child.visible = on
		_set_environment_active(child, on)


func _set_environment_active(group: Node, on: bool) -> void:
	var env_node := group.get_node_or_null("WorldEnvironment") as WorldEnvironment
	if env_node == null:
		return
	if not env_node.has_meta("authored"):
		env_node.set_meta("authored", env_node.environment)
	env_node.environment = env_node.get_meta("authored") if on else null
