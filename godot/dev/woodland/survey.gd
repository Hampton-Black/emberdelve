extends Control

## The regional sheet draws the dated survey and the party's observations. It has
## no pathfinder. Selecting a road asks Java for the exact course and its price.
signal preview(road: String, cell: int)
signal travel(road: String, cell: int)
signal pin(cell: int)

const Waypoint := preload("res://dev/woodland/waypoint.gd")
const INK := Color("102124")
const GOLD := Color("ebc686")
const CREAM := Color("fff0c8")
const MINT := Color("86efdc")
const FOG := preload("res://dev/woodland/survey_fog.gdshader")
# An orthographic view 60 degrees above the ground. One scale drives the
# physical camera, projected ink, fog texture and picking.
const NORTH_SCALE := 0.8660254
const HEIGHT_SCALE := 0.5
const GROUND := 2.0
var _terrain
var _fog := TextureRect.new()
var _ui
var _panel := PanelContainer.new()
var _options := VBoxContainer.new()
var _detail := Label.new()
var go := Button.new()
var cancel := Button.new()
var retrace := Button.new()
var zoom_button := Button.new()
var cover_button := Button.new()
var buttons := {}
var selection := ""
var destination := -1
var _map_position := Vector2.ZERO
var _zoom := 1.0
var _pan := Vector2.ZERO
var _scale := 1.0
var _down := Vector2.INF
var _last := Vector2.ZERO
var _hover := ""
var _text := ChromeFonts.ui(700)
var _title := ChromeFonts.label(28,0.05)


func setup(hud) -> void:
	_ui = hud
	hide()
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_STOP
	_fog.show_behind_parent = true
	_fog.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_fog.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_fog.texture_filter = CanvasItem.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS
	var clouds := ShaderMaterial.new()
	clouds.shader = FOG
	_fog.material = clouds
	add_child(_fog)
	_fog.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(_panel)
	_panel.position = Vector2(26,142)
	_panel.custom_minimum_size.x = 390
	var panel_style: StyleBoxFlat = _ui._style(Color("142626fa"),Color("967e57"))
	if Table.expedition:
		_panel.position = Vector2(38, 158)
		panel_style = _ui._style(Palette.fade(Palette.LEATHER, 0.96), Palette.DIM_GOLD)
	panel_style.set_content_margin_all(24)
	_panel.add_theme_stylebox_override("panel",panel_style)
	var col := VBoxContainer.new()
	_panel.add_child(col)
	col.add_theme_constant_override("separation",12)
	var header := Label.new()
	col.add_child(_ui._label(header,26,_title,GOLD))
	header.text = "THE OLD SURVEY"
	var note := Label.new()
	col.add_child(_ui._label(note,20,ChromeFonts.ui(500),Color("dae3d6")))
	note.text = "Roads charted before the flood.\nConditions may have changed."
	col.add_child(HSeparator.new())
	col.add_child(_options)
	_options.add_theme_constant_override("separation",7)
	col.add_child(_ui._button(retrace,"Retrace to pin",_choose.bind("RETRACE")))
	col.add_child(HSeparator.new())
	col.add_child(_ui._label(_detail,21,_text,CREAM))
	_detail.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_detail.custom_minimum_size = Vector2(322,62)
	_detail.size.x = 322
	var row := HBoxContainer.new()
	col.add_child(row)
	row.add_child(_ui._button(go,"Start walk",_start))
	go.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	row.add_child(_ui._button(cancel,"Cancel",_clear))
	col.add_child(HSeparator.new())
	col.add_child(_ui._button(zoom_button,"Zoom to party",_toggle_scale))
	col.add_child(_ui._button(cover_button,"Show grey terrain",_toggle_cover))
	# Only the grey trial needs a button to compare the two appearances.
	cover_button.visible = "--grey" in OS.get_cmdline_user_args()
	_set_grey(cover_button.visible)
	_clear()


func _toggle_cover() -> void:
	_set_grey(not _fog.material.get_shader_parameter("grey"))


func _set_grey(grey: bool) -> void:
	_fog.material.set_shader_parameter("grey",grey)
	cover_button.text = "Show fog" if grey else "Show grey terrain"


func rebuild(terrain) -> void:
	_terrain = terrain
	var land: Dictionary = Table.woodland.land
	_fog.texture = _survey_mask(land)
	_fog.material.set_shader_parameter("sight",terrain.sight)
	_fog.material.set_shader_parameter("hex_width",float(land["size"]))
	for button in buttons.values():
		_options.remove_child(button)
		button.queue_free()
	buttons.clear()
	_pan = Vector2.ZERO
	_zoom = 1.0
	zoom_button.text = "Zoom to party"
	for road in Table.woodland.land.chart.roads:
		var button := Button.new()
		_options.add_child(_ui._button(button,road.name,_choose.bind(road.id)))
		button.alignment = HORIZONTAL_ALIGNMENT_LEFT
		button.toggle_mode = true
		button.add_theme_stylebox_override("pressed",_ui._style(Color("526048"),GOLD))
		button.add_theme_color_override("font_pressed_color",CREAM)
		buttons[road.id] = button
	_clear()
	_panel.reset_size()
	_panel.reset_size.call_deferred()


func open_sheet(on: bool) -> void:
	visible = on
	_down = Vector2.INF
	_hover = ""
	_clear()
	if on:
		refresh()
		_panel.reset_size.call_deferred()


func refresh() -> void:
	if not visible:
		return
	var view: Dictionary = Table.woodland.view
	retrace.disabled = view.waypoint<0
	if selection=="RETRACE" and destination!=int(view.waypoint):
		_clear()
	if not selection.is_empty():
		preview.emit(selection,destination)
	queue_redraw()


func _choose(road: String) -> void:
	_clear()
	selection = road
	if road=="RETRACE":
		destination = int(Table.woodland.view.waypoint)
	else:
		buttons[road].button_pressed = true
	_detail.text = "Tracing the route…"
	cancel.disabled = false
	preview.emit(selection,destination)


func report(result: Dictionary) -> void:
	if not visible or selection.is_empty():
		return
	Table.woodland.plan = result
	go.disabled = result.route.is_empty()
	_detail.text = result.label
	if not go.disabled:
		_detail.text += "\n%d steps    ·    %.2f watches" % [result.route.size(),result.cost/(2.0*Table.woodland.land["size"])]
	queue_redraw()


func _start() -> void:
	if not selection.is_empty() and not go.disabled:
		travel.emit(selection,destination)


func _clear() -> void:
	selection = ""
	destination = -1
	go.disabled = true
	cancel.disabled = true
	Table.woodland.erase("plan")
	_detail.text = "Choose a road to preview\nor mark a spot to retrace."
	for button in buttons.values():
		button.button_pressed = false
	queue_redraw()


# Bake only public survey coverage. The live sight texture supplies discoveries.
func _survey_mask(land: Dictionary) -> ImageTexture:
	var w := int(land.width)
	var n := int(land["size"])
	var image := Image.create(w,int(land.rows),false,Image.FORMAT_RGBA8)
	for district in land.chart.districts:
		var centre := int(district.centre)
		var c := Vector2i(centre%w,floori(float(centre)/w))
		# Woods and high ground still give a rough silhouette. The old valley
		# floor and river course have changed since this survey was drawn.
		var coverage := 0.0
		match district.terrain:
			"WOODS","HILLS": coverage = 0.88
			"GRASS","RIVER": coverage = 0.45
		var tint := Color(1.0,coverage,0.0)
		var radius := floori(n/sqrt(3.0))
		for dz in range(-radius,radius+1):
			var dx := mini(floori(n*0.5),floori(n+1-abs(dz)*sqrt(3.0)))
			image.fill_rect(Rect2i(c.x-dx,c.y+dz,dx*2+1,1),tint)
	for road in land.chart.roads:
		for cell in road.cells:
			var i := int(cell)
			for z in range(-4,5):
				for x in range(-4,5):
					var at := i+x+z*w
					if at<0 or at>=land.ground.length() or land.ground[at]=="-":
						continue
					var y := floori(float(at)/w)
					var tint := image.get_pixel(at%w,y)
					tint.b = 1
					image.set_pixel(at%w,y,tint)
	image.generate_mipmaps()
	return ImageTexture.create_from_image(image)


func _display_scale() -> float:
	return minf((size.x-585)/_terrain.width,(size.y-215)/(_terrain.rows*NORTH_SCALE))*_zoom


func frame(camera: Camera3D) -> void:
	var span := Vector2(_terrain.width,_terrain.rows*NORTH_SCALE)
	var scale_now := _display_scale()
	var origin := _centre()+_pan-span*scale_now*0.5
	if _scale!=scale_now or _map_position!=origin:
		_scale = scale_now
		_map_position = origin
		var start := (origin-Vector2(1,NORTH_SCALE)*0.5*_scale)/size
		var extent := span*_scale/size
		_fog.material.set_shader_parameter("map_rect",Vector4(start.x,start.y,extent.x,extent.y))
		queue_redraw()
	var target := (size*0.5-origin)/_scale
	var focus := Vector3(target.x,GROUND,target.y/NORTH_SCALE)
	camera.set_orthogonal(size.y/_scale,0.1,span.x*2.0)
	camera.position = focus + Vector3(0,NORTH_SCALE,HEIGHT_SCALE)*span.x
	camera.look_at(focus)


# Reported roads and unvisited pins lie on the survey plane. Only observations
# supply a surface height, so a pin cannot probe unseen riverbeds or passes.
func _rise(cell: int) -> float:
	if not _terrain.observed(cell):
		return 0.0
	return (maxf(0,_terrain.heights[cell])-GROUND)*HEIGHT_SCALE


func point(cell: int) -> Vector2:
	var width: int = _terrain.width
	var z := floori(float(cell)/width)
	return _map_position + Vector2(cell%width,z*NORTH_SCALE-_rise(cell))*_scale


func _cell(pos: Vector2) -> int:
	var p := (pos-_map_position)/_scale
	var x := roundi(p.x)
	var z := roundi(p.y/NORTH_SCALE)
	var land: Dictionary = Table.woodland.land
	var best := -1
	var error := INF
	# A hillside can move the closest projected row by a few squares.
	for row in range(maxi(0,z-6),mini(int(land.rows),z+7)):
		if x<0 or x>=land.width:
			return -1
		var cell := row*int(land.width)+x
		var delta := absf(row*NORTH_SCALE-_rise(cell)-p.y)
		if delta<error:
			best = cell
			error = delta
	return -1 if best<0 or error>1.0 or land.ground[best]=="-" else best


func _landmark(pos: Vector2) -> String:
	var named: Dictionary = Table.woodland.land.chart.sites.duplicate()
	named.merge(Table.woodland.view.markers)
	var best := 14.0
	var nearest := ""
	for place in named:
		var d := pos.distance_to(point(int(named[place])))
		if d<best and (Table.woodland.land.chart.sites.has(place) or d<7.0):
			best = d
			nearest = place
	return nearest


func _toggle_scale() -> void:
	if _zoom>1.001 or not _pan.is_zero_approx():
		_pan = Vector2.ZERO
		_zoom = 1.0
	else:
		_zoom = 3.6
		_pan = (_centre()-point(int(Table.woodland.view.at)))*_zoom
	_sync_zoom()


func _sync_zoom() -> void:
	# Keep part of the region in reach, with a single click back to the whole Vale.
	var limit := Vector2(_terrain.width,_terrain.rows*NORTH_SCALE)*_display_scale()*0.5
	_pan = _pan.clamp(-limit,limit)
	zoom_button.text = "Zoom to party" if _zoom<=1.001 and _pan.is_zero_approx() else "Show whole Vale"
	queue_redraw()


func _gui_input(event: InputEvent) -> void:
	if event is InputEventMouseMotion:
		if _down.is_finite() and event.button_mask & MOUSE_BUTTON_MASK_LEFT:
			_pan += event.position-_last
			_last = event.position
			_sync_zoom()
		var p := _landmark(event.position)
		if _hover!=p:
			_hover = p
			queue_redraw()
	elif event is InputEventMouseButton:
		if event.pressed and event.button_index in [MOUSE_BUTTON_WHEEL_UP,MOUSE_BUTTON_WHEEL_DOWN]:
			var ratio := clampf(_zoom*(1.28 if event.button_index==MOUSE_BUTTON_WHEEL_UP else 1.0/1.28),1,9)/_zoom
			_pan += (event.position-_centre()-_pan)*(1.0-ratio)
			_zoom *= ratio
			if _zoom<=1.001:
				_pan = Vector2.ZERO
			_sync_zoom()
		elif event.button_index==MOUSE_BUTTON_RIGHT and event.pressed:
			pin.emit(-1)
		elif event.button_index==MOUSE_BUTTON_LEFT:
			if event.pressed:
				_down = event.position
				_last = event.position
			else:
				if _down.distance_to(event.position)<5:
					var cell := _cell(event.position)
					var p := _landmark(event.position)
					if not p.is_empty():
						cell = int(Table.woodland.view.markers.get(p,Table.woodland.land.chart.sites.get(p,cell)))
					if cell>=0:
						pin.emit(cell)
				_down = Vector2.INF


func _centre() -> Vector2:
	return Vector2(size.x*0.58,size.y*0.51)


func _draw() -> void:
	if Table.woodland.is_empty() or not visible:
		return
	var land: Dictionary = Table.woodland.land
	var view: Dictionary = Table.woodland.view
	var chart: Dictionary = land.chart
	var radius: float = chart["size"]*_scale/sqrt(3.0)
	_ink(chart.river,Color("8ad2df"),true)
	for road in chart.roads:
		_ink(road.cells,GOLD,false)
		if road.through:
			var end := point(int(road.cells.back()))
			var dir := end.direction_to(point(int(road.cells[-8])))*-1
			draw_line(end,end+dir*21,GOLD,3,true)
			for turn in [-0.52,0.52]:
				draw_line(end+dir*21,end+dir*21-dir.rotated(turn)*11,GOLD,3,true)
	for i in view.passage:
		draw_circle(point(int(i)),maxf(1.5,_scale*0.55),CREAM)
	var course: Array = Table.woodland.get("plan",{}).get("route",view.route)
	if not course.is_empty():
		_trace([view.at]+course,Color("ffe27f"),5.3)
	for place in view.markers:
		var location := point(int(view.markers[place]))
		if not chart.sites.has(place):
			draw_circle(location,6.5,INK,true,-1,true)
			draw_circle(location,3.4,CREAM if _hover==place else GOLD,true,-1,true)
			if place=="BRIDGE":
				for dx in [-8,8]:
					draw_line(location-Vector2(dx,8),location+Vector2(dx,8),Color("fe9371"),3.5,true)
	var sites: Dictionary = chart.sites.duplicate()
	if view.markers.has("DOOR"):
		sites.DOOR = view.markers.DOOR
	for place in sites:
		var c := point(int(sites[place]))
		draw_circle(c,14.0,INK,true,-1,true)
		draw_arc(c,13.0,0,TAU,40,GOLD,2,true)
		if place=="DOOR" and place not in view.read:
			draw_rect(Rect2(c-Vector2(4,6),Vector2(8,12)),CREAM,false,2.0)
		else:
			draw_colored_polygon(PackedVector2Array([c+Vector2(-6,5),c+Vector2(0,-7),c+Vector2(6,5)]),CREAM)
		_caption(c,view.labels.get(place,"Drowned Abbey" if place=="ABBEY" else "Abandoned Mine"))
	if view.markers.has(_hover) and not sites.has(_hover):
		_caption(point(int(view.markers[_hover])),view.labels[_hover])
	var here := point(int(view.at))
	draw_circle(here,12,INK,true,-1,true)
	draw_arc(here,12,0,TAU,32,CREAM,2.5,true)
	draw_circle(here,6,Color("ffcb55"),true,-1,true)
	if view.waypoint>=0:
		Waypoint.diamond(self,point(int(view.waypoint)),17.0)
	_legend(radius)


func _trace(cells: Array,colour: Color,weight: float) -> void:
	if cells.size()<2:
		return
	var points := PackedVector2Array()
	for index in cells:
		points.append(point(int(index)))
	draw_polyline(points,Color("151e20db"),weight+3.0,true)
	draw_polyline(points,colour,weight,true)


# Keep a single dash rhythm around bends, at every zoom. Observed water
# erases a surveyed road. The selected course is a separate server preview.
func _ink(cells: Array,tint: Color,river: bool) -> void:
	var reported := PackedVector2Array()
	var confirmed := PackedVector2Array()
	var last := point(int(cells.front()))
	var phase := 0.0
	for j in range(1,cells.size()):
		var cell := int(cells[j])
		var end := point(cell)
		var length := last.distance_to(end)
		if _terrain.observed(cell):
			if not river and (Table.woodland.land.ground[cell]!="w" or cell in Table.woodland.view.planks):
				confirmed.append(last)
				confirmed.append(end)
		elif length>0.0:
			var along := 0.0
			while along<length:
				var run := minf(length-along, (10.0 if phase<10 else 17.0)-phase)
				if phase<10:
					reported.append(last.lerp(end,along/length))
					reported.append(last.lerp(end,(along+run)/length))
				along += run
				phase = fposmod(phase+run,17.0)
		last = end
	for points in [reported,confirmed]:
		if points.size()>0:
			draw_multiline(points,Color("122222b0"),5.4,true)
			draw_multiline(points,tint,3.0,true)


func _caption(at: Vector2,s: String) -> void:
	var w := _text.get_string_size(s,HORIZONTAL_ALIGNMENT_LEFT,-1,22).x
	var corner := at+Vector2(-w*0.5,-25)
	if _panel.get_rect().has_point(at):
		return
	if _panel.get_rect().has_point(corner):
		corner.x = _panel.get_rect().end.x+12
	draw_rect(Rect2(corner-Vector2(9,23),Vector2(w+18,34)),Color("122527ed"))
	draw_string(_text,corner,s,HORIZONTAL_ALIGNMENT_LEFT,-1,22,CREAM)


func _legend(radius: float) -> void:
	var c := Vector2(size.x-137,188)
	draw_circle(c,50.0,Color("142525d6"),true,-1,true)
	draw_arc(c,43,0,TAU,60,Color("cba669a8"),1.8,true)
	for i in 4:
		var d := Vector2.UP.rotated(i*PI/2)
		draw_colored_polygon(PackedVector2Array([c+d*51,c+d.orthogonal()*7,c-d.orthogonal()*7]),GOLD if i==0 else Color("91aba1"))
	draw_string(_title,c+Vector2(-10,-61),"N",HORIZONTAL_ALIGNMENT_LEFT,-1,24,GOLD)
	var at := Vector2(size.x-240,size.y-266)
	draw_rect(Rect2(at-Vector2(33,29),Vector2(248,204)),Color("142525d6"))
	draw_circle(at,7,Color("ffcb55"))
	draw_dashed_line(at+Vector2(-15,34),at+Vector2(16,34),GOLD,3,7)
	draw_line(at+Vector2(-15,68),at+Vector2(16,68),GOLD,3,true)
	Waypoint.diamond(self,at+Vector2(0,102),9.0)
	for label in ["Party","Old survey","Explored road","Waypoint"]:
		draw_string(_text,at+Vector2(28,7),label,HORIZONTAL_ALIGNMENT_LEFT,-1,20,CREAM)
		at.y+=34
	var line := radius*sqrt(3.0)
	var miles := 6.0
	while line>200.0:
		line *= 0.5
		miles *= 0.5
	draw_line(at,at+Vector2.RIGHT*line,GOLD,2,true)
	draw_string(_text,at+Vector2(0,27),str(miles).trim_suffix(".0")+" miles",HORIZONTAL_ALIGNMENT_LEFT,-1,19,GOLD)
