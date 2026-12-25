extends Node3D

## The live region and the standalone walks render the same survey from Table.
const Terrain := preload("res://dev/woodland/landscape.gd")
const Hud := preload("res://dev/woodland/hud.gd")
const FIGURE := preload("res://world/tokens/token.tscn")
## Chrome supplies the expedition controls. Standalone walks keep their seed controls.
var hud: Hud:
	get:
		if hud == null:
			hud = Hud.new()
		return hud
var sheet := preload("res://dev/woodland/survey.gd").new()
var terrain: Terrain
var camera := Camera3D.new()
var hero: Token
var dots := MultiMeshInstance3D.new()
var yaw := 0.0
var pitch := 42.0
var distance := 16.0
var overview := false
var orbiting := false
var hovered := -1
var _pointing := false
var marker := ""
var serial := 0
var pending := false
var panorama := false
var _pullback_done := false
var _framing: Tween
var _lens: Tween
var _before_view := Vector3.ZERO
var _following := false
var _shot := ""
var environment := Environment.new()
var sun := DirectionalLight3D.new()


func _ready() -> void:
	for arg in OS.get_cmdline_user_args():
		if hud.allow_rebuild and arg.begins_with("--shot="):
			_shot = arg.trim_prefix("--shot=")
	var sky := WorldEnvironment.new()
	sky.environment = environment
	var env := environment
	env.background_mode = Environment.BG_COLOR
	env.background_color = Color("1f323b")
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color = Color("d1deeb")
	env.ambient_light_energy = 0.48
	env.tonemap_mode = Environment.TONE_MAPPER_ACES
	env.tonemap_exposure = 0.83
	env.fog_enabled = true
	env.fog_light_color = Color("98bcc5")
	env.fog_density = 0.002
	env.fog_sky_affect = 0.1
	add_child(sky)
	sun.rotation_degrees = Vector3(-43, -39, 0)
	sun.shadow_enabled = true
	sun.directional_shadow_max_distance = 78.0
	sun.light_color = Color("ffe3b9")
	sun.light_energy = 1.32
	add_child(sun)
	camera.fov = 38
	camera.far = 600
	add_child(camera)
	add_child(hud)
	hud.add_child(sheet)
	hud.move_child(sheet,0)
	sheet.setup(hud)
	sheet.preview.connect(_plan)
	sheet.travel.connect(_depart)
	sheet.pin.connect(func(i): _send("waypoint",i))
	hud.overview.connect(_toggle_map)
	hud.stop.connect(_stop)
	hud.rebuild.connect(_reset)
	hud.switch_walk.connect(_switch_walk)
	hud.take_view.connect(_panorama)
	hud.inspect.connect(_pick_landmark)
	hud.take_bundle.connect(func(): _send("takeBundle"))
	hud.point_at.connect(_point_at)
	Net.error.connect(func(e):
		pending = false
		if not Table.expedition or Table.on_foot:
			hud.show_note("On the road", e)
			hud.hint.text = "")
	Net.disconnected.connect(func(e): hud.show_note("Disconnected",e))
	Table.woodland_changed.connect(_update)
	Table.woodland_preview.connect(_preview)
	Table.world_changed.connect(func(): _pointing = false)
	_make_dots()
	if hud.allow_rebuild and "--exercise" in OS.get_cmdline_user_args():
		if "--region" in OS.get_cmdline_user_args():
			add_child(preload("res://dev/woodland/region_exercise.gd").new())
		elif "--vale" in OS.get_cmdline_user_args():
			add_child(preload("res://dev/woodland/vale_exercise.gd").new())
		else:
			add_child(preload("res://dev/woodland/exercise.gd").new())
	if not Table.expedition and not Table.woodland.is_empty():
		_update(true)


func _make_dots() -> void:
	var mat := StandardMaterial3D.new()
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat.albedo_color = Color("ffdb78")
	var dot := CylinderMesh.new()
	dot.top_radius = 0.13
	dot.bottom_radius = 0.13
	dot.height = 0.075
	dot.material = mat
	dots.multimesh = MultiMesh.new()
	dots.multimesh.transform_format = MultiMesh.TRANSFORM_3D
	dots.multimesh.mesh = dot
	dots.multimesh.instance_count = 1024
	dots.multimesh.visible_instance_count = 0
	dots.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(dots)


func _send(action: String, cell := -1, place := "", seed_value := 0, size := 0) -> void:
	if Table.woodland.is_empty() or (Table.expedition and not Table.on_foot):
		return
	if action in ["enter", "camp"]:
		if pending:
			return
		hud.hint.text = "Entering %s…" % Table.woodland.entrance.name if action == "enter" else "Making camp…"
	serial += 1
	if action not in ["preview","followPreview"]:
		pending = true
		hovered = -1
	var order := {"action":action,"id":serial,"actorId":Table.woodland.party[0].entityId,
		"cell":cell,"place":place}
	if Table.expedition:
		order.type = "travel"
	else:
		order.merge({"seed":seed_value,"width":size})
	Net.send(order)


func _reset(value: int, size: int) -> void:
	_send("reset",-1,"",value,size)


func _switch_walk() -> void:
	var land: Dictionary = Table.woodland.land
	_send("reset",-1,"RIVER" if land.stretch=="RIDGE" else "RIDGE",int(land.seed),int(land["size"]))


func _stop() -> void:
	_send("stop")


func camp() -> void:
	_send("camp")


func enter_site() -> void:
	_send("enter", -1, Table.woodland.entrance.id)


func _point_at(place: String) -> void:
	if terrain and Table.woodland.land.has("stretch"):
		terrain.highlight(marker,false)
		terrain.highlight(place,not overview)
	marker = place
	hovered = -1


func _pick_landmark(place: String) -> void:
	if overview or panorama:
		_send("waypoint",int(Table.woodland.view.markers[place]))
	elif place == "CREST" and Table.woodland.view.atCrest:
		_panorama()
	else:
		hud.message.hide()
		_send("walk",-1,place)


func _take_control() -> void:
	if _framing:
		_framing.kill()
		_framing = null


func turn(steps: int) -> void:
	if overview:
		return
	_take_control()
	yaw = roundf((yaw - PI / 4) / (PI / 2)) * PI / 2 + PI / 4 + steps * PI / 2


func _ease_to(framing: Vector3, seconds: float) -> void:
	_take_control()
	_framing = create_tween().set_parallel().set_trans(Tween.TRANS_SINE).set_ease(Tween.EASE_IN_OUT)
	_framing.tween_property(self,"yaw",yaw+angle_difference(yaw,framing.x),seconds)
	_framing.tween_property(self,"pitch",framing.y,seconds)
	_framing.tween_property(self,"distance",framing.z,seconds)


func _panorama() -> void:
	if overview or not (panorama or Table.woodland.view.atCrest):
		return
	panorama = not panorama
	if panorama:
		if not Table.woodland.view.route.is_empty():
			_stop()
		_before_view = Vector3(yaw,pitch,distance)
		_ease_to(Vector3(Table.woodland.land.lakeYaw,25,34),1.25)
		hud.message.hide()
	else:
		_ease_to(_before_view,0.55)
	if Table.woodland.land.has("chart"):
		if _lens:
			_lens.kill()
		_lens = create_tween().set_trans(Tween.TRANS_SINE)
		_lens.tween_property(camera,"fov",58.0 if panorama else 38.0,1.25 if panorama else 0.55)
	serial += 1
	hovered = -1
	_route([])
	hud.set_panorama(panorama)


func _plan(road: String,cell: int) -> void:
	_send("followPreview",cell,road)


func _depart(road: String,cell: int) -> void:
	_toggle_map()
	if panorama:
		_panorama()
	_send("follow",cell,road)


func _toggle_map() -> void:
	if not terrain:
		return
	overview = not overview
	if Table.woodland.land.has("stretch"):
		environment.background_color = Color("1f323b") if overview else Color("93b5bb")
	environment.fog_density = 0.0 if overview else 0.002
	hud.set_overview(overview)
	if Table.woodland.land.has("chart"):
		terrain.show_survey(overview)
		sheet.open_sheet(overview)
		hud.message.hide()
	if panorama and not overview:
		hud.set_panorama(true)
	serial += 1
	_point_at("")
	dots.visible = not overview
	if terrain:
		_route(Table.woodland.view.route)
		_frame()


func _update(rebuilt: bool) -> void:
	pending = false
	hovered = -1
	var data: Dictionary = Table.woodland
	if rebuilt:
		_take_control()
		if overview:
			overview = false
			sheet.hide()
			dots.show()
			environment.fog_density = 0.002
			hud.set_overview(false)
		if _lens:
			_lens.kill()
		camera.fov = 38
		_pullback_done = false
		panorama = false
		if data.land.has("stretch"):
			yaw = data.land.heading
			pitch = 25 if data.land.stretch == "RIVER" else 42
			distance = 35 if data.land.stretch == "RIVER" else 16
			environment.background_color = Color("93b5bb") if not overview else Color("1f323b")
			hud.set_panorama(false)
		hud.compass.reveal()
		marker = ""
		if terrain:
			terrain.queue_free()
			hero.queue_free()
		terrain = Terrain.new()
		add_child(terrain)
		terrain.build(data.land)
		if data.land.has("chart"):
			get_window().title = "Emberdelve · The Drowned Vale · The missing expedition"
			terrain.show_survey(overview)
			sheet.rebuild(terrain)
		hero = FIGURE.instantiate()
		add_child(hero)
		if data.has("members"):
			hero.configure(data.members[0])
		else:
			hero.configure(data.get("hero", {"id":data.party[0].entityId,"kind":"fighter","isPlayerControlled":true,
				"hp":28,"maxHp":28}))
		hero.face_towards(-sin(yaw),-cos(yaw))
		if not _shot.is_empty() and not "--exercise" in OS.get_cmdline_user_args():
			_capture()
	var view: Dictionary = data.view
	if rebuilt:
		hero.position = terrain.point(int(view.at))
		hud.waypoint.pulse(Vector3.INF)
	elif view.reachedWaypoint >= 0:
		hud.waypoint.pulse(terrain.point(int(view.reachedWaypoint)))
	if view.route.is_empty():
		hero._play("idle")
		hud.hint.text = ""
	if not _pullback_done and view.markers.has("CREST"):
		_pullback_done = true
		if not overview and not orbiting:
			_ease_to(Vector3(yaw,minf(pitch,28),maxf(distance,24)),1.8)
	terrain.update_sight(view)
	hud.update_view(rebuilt)
	if sheet.visible:
		sheet.refresh()
	_route(view.route)
	_frame()


func _capture() -> void:
	await get_tree().create_timer(1.6).timeout
	get_viewport().get_texture().get_image().save_png(_shot)
	_toggle_map()
	await get_tree().create_timer(0.4).timeout
	get_viewport().get_texture().get_image().save_png(_shot.get_basename()+"-map.png")
	get_tree().quit()


func _frame() -> void:
	var focus := hero.position + Vector3.UP*0.7
	terrain.leaves.set_shader_parameter("focus",focus)
	var angle := deg_to_rad(pitch)
	var offset := Vector3(sin(yaw)*cos(angle),sin(angle),cos(yaw)*cos(angle))
	var span := float(terrain.rows)
	terrain.horizon.visible = not overview
	if overview and not sheet.visible:
		focus = Vector3(terrain.width*0.5,0,terrain.rows*0.5)
		offset = Vector3(0,0.98,0.2)
		span = maxf(span,terrain.width/get_viewport().get_visible_rect().size.aspect())
	if sheet.visible:
		sun.directional_shadow_max_distance = terrain.width*1.5
		sheet.frame(camera)
	else:
		if camera.projection==Camera3D.PROJECTION_ORTHOGONAL:
			sun.directional_shadow_max_distance = 78.0
			camera.set_perspective(camera.fov,0.05,600)
		camera.position = focus + offset * (span*1.78 if overview else distance)
		camera.look_at(focus)
	if Table.woodland.land.has("stretch"):
		terrain.frame_tower(camera.position,hero.position,overview)
	hud.position_pins(camera,terrain.shown,hero.position,overview,marker)
	var mark := int(Table.woodland.view.waypoint)
	var target := terrain.point(mark) if mark >= 0 else Vector3.INF
	hud.compass.frame(yaw,hero.position,target,overview)
	if sheet.visible:
		hud.waypoint.hide()
		return
	hud.waypoint.frame(camera,target,Table.woodland.view.waypointNearby,overview or panorama)


func _cell(mouse: Vector2) -> int:
	var start := camera.project_ray_origin(mouse)
	var end := start + camera.project_ray_normal(mouse)*600
	var mask := 3 if panorama else 1
	var hit := get_world_3d().direct_space_state.intersect_ray(PhysicsRayQueryParameters3D.create(start,end,mask))
	if hit.is_empty():
		return -1
	var point: Vector3 = hit.position
	var i := roundi(point.z)*terrain.width+roundi(point.x)
	return i if i>=0 and i<terrain.heights.size() and Table.woodland.land.ground[i]!="-" else -1


func _building(mouse: Vector2) -> String:
	if overview or panorama or Table.woodland.view.fronts.is_empty():
		return ""
	var start := camera.project_ray_origin(mouse)
	var end := start + camera.project_ray_normal(mouse)*600
	var hit := get_world_3d().direct_space_state.intersect_ray(PhysicsRayQueryParameters3D.create(start,end,5))
	if hit.is_empty() or not hit.collider.has_meta("landmark"):
		return ""
	var key: String = hit.collider.get_meta("landmark")
	return key if key in Table.woodland.view.nearby else ""


func _route(cells: Array) -> void:
	dots.multimesh.visible_instance_count = mini(dots.multimesh.instance_count,cells.size())
	for j in dots.multimesh.visible_instance_count:
		var pos := terrain.point(int(cells[j])) + Vector3.UP*0.1
		pos.y = maxf(pos.y,0.10)
		dots.multimesh.set_instance_transform(j,Transform3D(Basis.IDENTITY,pos))


func _preview(data: Dictionary) -> void:
	if int(data.id) != serial:
		return
	if sheet.visible:
		sheet.report(data)
		return
	if overview or panorama:
		return
	_route(Table.woodland.view.route if data.route.is_empty() else data.route)
	hud.hint.text = data.label
	if data.cost:
		hud.hint.text += "    ·    %.2f watches" % (data.cost/(Table.woodland.land["size"]*2.0))


func _physics_process(_delta: float) -> void:
	if not terrain or overview or panorama or orbiting or pending or Table.woodland.is_empty():
		return
	# A fresh viewport has a default mouse position, even on a keyboard-only start.
	if Table.expedition and not _pointing:
		return
	var cell := -1
	if not get_viewport().gui_get_hovered_control():
		var mouse := get_viewport().get_mouse_position()
		var building := _building(mouse)
		if marker!=building:
			_point_at(building)
		if marker.is_empty():
			cell = _cell(mouse)
	if not marker.is_empty():
		cell = int(Table.woodland.view.markers.get(marker,-1))
	_hover(cell,Input.is_key_pressed(KEY_SHIFT))


func _hover(cell: int, shift: bool) -> void:
	var follow: bool = shift and marker.is_empty() and Table.woodland.land.has("stretch")
	if hovered == cell and _following == follow:
		return
	_following = follow
	hovered = cell
	if cell>=0:
		_send("followPreview" if follow else "preview",cell,marker)
	else:
		serial += 1
		_route(Table.woodland.view.route)
		hud.hint.text = ""


func _process(delta: float) -> void:
	if not terrain or Table.woodland.is_empty():
		return
	var view: Dictionary = Table.woodland.view
	if not pending and view.route.is_empty():
		hero.position = hero.position.move_toward(terrain.point(int(view.at)),delta*6.0)
	elif not pending:
		var a := terrain.point(int(view.at))
		var b := terrain.point(int(view.route[0]))
		hero.position = hero.position.move_toward(b,delta*3.75)
		hero.face_towards(b.x-a.x,b.z-a.z)
		hero._play("run",1.5)
		if hero.position.is_equal_approx(b):
			_send("advance",int(view.route[0]))
	_frame()


func _input(event: InputEvent) -> void:
	if event is InputEventMouseMotion:
		_pointing = true
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_RIGHT and not event.pressed:
		orbiting = false


func _unhandled_input(event: InputEvent) -> void:
	if not terrain:
		return
	if event is InputEventMouseMotion and orbiting and not overview:
		_take_control()
		yaw -= event.relative.x*0.006
		pitch = clampf(pitch+event.relative.y*0.18,25,58)
	if event is InputEventMouseButton and event.pressed:
		match event.button_index:
			MOUSE_BUTTON_LEFT:
				if hud.seed_input:
					hud.seed_input.release_focus()
				var building := _building(event.position)
				if not building.is_empty():
					_pick_landmark(building)
					return
				var cell := _cell(event.position)
				if cell < 0 and overview:
					# A ray exactly on a shared vertex can miss both floor triangles.
					cell = _cell(event.position + Vector2(0.1,0.1))
				if cell>=0:
					hud.message.hide()
					if overview or panorama:
						_send("waypoint",cell)
					else:
						var follow: bool = event.shift_pressed and Table.woodland.land.has("stretch")
						_send("follow" if follow else "walk",cell)
			MOUSE_BUTTON_RIGHT:
				if overview:
					_send("waypoint",-1)
				else:
					_take_control()
					orbiting = true
			MOUSE_BUTTON_WHEEL_UP:
				_take_control()
				distance = maxf(8,distance-2)
			MOUSE_BUTTON_WHEEL_DOWN:
				_take_control()
				distance = minf(36,distance+2)
	if event is InputEventKey and event.pressed and not event.echo:
		match event.keycode:
			KEY_ESCAPE when panorama and not overview:
				_panorama()
			KEY_SPACE, KEY_ESCAPE:
				_stop()
			KEY_Q, KEY_E:
				turn(1 if event.keycode == KEY_E else -1)
			KEY_F:
				_panorama()
			KEY_C:
				hud.toggle_compass()
			KEY_M:
				_toggle_map()
