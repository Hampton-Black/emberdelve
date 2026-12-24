extends Node

## ./gradlew clearing opens on the first hostile reaction. The normal combat
## controls own the fight. The survey trial takes over at the server's road cell.
func _ready() -> void:
	get_window().title = "Emberdelve · Cart road trial"
	Net.scene.connect(_open)
	Table.mode_changed.connect(_changed)
	Table.woodland_changed.connect(_returned)


func _open(_scene: Dictionary) -> void:
	# The trial is deliberately keyless. Leave the toast available for real errors.
	if $Chrome/Overlay/Toast.text == $Chrome/Overlay/Toast.NO_DM:
		$Chrome/Overlay/Toast.hide()
	if not Table.started:
		Table.set_started()
		Net.begin()
	for arg in OS.get_cmdline_user_args():
		if arg.begins_with("--shot="):
			await get_tree().create_timer(2.0).timeout
			while Table.actions_held():
				await get_tree().process_frame
			await RenderingServer.frame_post_draw
			var image := get_viewport().get_texture().get_image()
			var result := image.save_png(arg.trim_prefix("--shot="))
			get_tree().quit(result)


func _changed(mode: String) -> void:
	if mode != "EXPLORATION" or not Table.started:
		return
	await get_tree().create_timer(1.5).timeout
	for entity in Table.scene.entities:
		if entity.isPlayerControlled:
			Net.send({"action":"return", "actorId":entity.id})
			return


func _returned(full: bool) -> void:
	if not full or not $Chrome.visible:
		return
	$Chrome.hide()
	$Chrome.process_mode = Node.PROCESS_MODE_DISABLED
	if Table.woodland.has("ending"):
		var label := Label.new()
		label.text = "The party fell on the cart road."
		label.set_anchors_and_offsets_preset(Control.PRESET_CENTER)
		add_child(label)
	else:
		var walk := preload("res://dev/woodland/woodland.tscn").instantiate()
		walk.hud.allow_rebuild = false
		add_child(walk)
