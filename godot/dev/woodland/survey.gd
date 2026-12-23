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
const PALETTE := {"p":"d9b878","g":"749869","b":"688859","w":"3d889c","T":"385e4b",
	"r":"8e8977","^":"96876f","s":"d9bc8a","t":"b5a16d"}
var _ui
var _panel := PanelContainer.new()
var _options := VBoxContainer.new()
var _detail := Label.new()
var go := Button.new()
var cancel := Button.new()
var retrace := Button.new()
var buttons := {}
var selection := ""
var destination := -1
var _map_position := Vector2.ZERO
var _zoom := 1.0
var _pan := Vector2.ZERO
var _scale := 1.0
var _down := Vector2.INF
var _last := Vector2.ZERO
var _observations: ImageTexture
var _hover := ""
var _text := ChromeFonts.ui(700)
var _title := ChromeFonts.label(28,0.05)


func setup(hud) -> void:
	_ui = hud
	hide()
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_STOP
	add_child(_panel)
	_panel.position = Vector2(26,142)
	_panel.custom_minimum_size.x = 390
	var panel_style: StyleBoxFlat = _ui._style(Color("142626fa"),Color("967e57"))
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
	_clear()


func rebuild() -> void:
	for button in buttons.values():
		_options.remove_child(button)
		button.queue_free()
	buttons.clear()
	_pan = Vector2.ZERO
	_zoom = 1.0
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
	var land: Dictionary = Table.woodland.land
	retrace.disabled = view.waypoint<0
	if selection=="RETRACE" and destination!=int(view.waypoint):
		_clear()
	if not selection.is_empty():
		preview.emit(selection,destination)
	var sheet := Image.create(int(land.width),int(land.rows),false,Image.FORMAT_RGBA8)
	var inks := {}
	for code in PALETTE:
		inks[code] = Color(PALETTE[code])
	var width := int(land.width)
	for j in range(0,view.explored.size(),2):
		for i in range(int(view.explored[j]),int(view.explored[j+1])):
			sheet.set_pixel(i%width,floori(float(i)/width),inks[land.ground[i]])
	for i in view.passage + view.stones + view.planks:
		sheet.set_pixel(int(i)%width,floori(float(i)/width),CREAM)
	_observations = ImageTexture.create_from_image(sheet)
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


func point(cell: int) -> Vector2:
	var width := int(Table.woodland.land.width)
	return _map_position + Vector2(cell%width,floori(float(cell)/width))*_scale


func _cell(pos: Vector2) -> int:
	var p := (pos-_map_position)/_scale
	var land: Dictionary = Table.woodland.land
	var x := roundi(p.x)
	var z := roundi(p.y)
	if x<0 or z<0 or x>=land.width or z>=land.rows:
		return -1
	var cell := z*int(land.width)+x
	return -1 if land.ground[cell]=="-" else cell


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


func _gui_input(event: InputEvent) -> void:
	if event is InputEventMouseMotion:
		if _down.is_finite() and event.button_mask & MOUSE_BUTTON_MASK_LEFT:
			_pan += event.position-_last
			_last = event.position
			queue_redraw()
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
			queue_redraw()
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
	var span := Vector2(land.width,land.rows)
	_scale = minf((size.x-570)/span.x,(size.y-240)/span.y)*_zoom
	_map_position = _centre()+_pan-span*_scale*0.5
	draw_rect(Rect2(Vector2.ZERO,size),INK)
	for i in range(20,int(size.x),48):
		draw_line(Vector2(i,0),Vector2(i,size.y),Color("bfd4ad08"))
	for j in range(20,int(size.y),48):
		draw_line(Vector2(0,j),Vector2(size.x,j),Color("bfd4ad08"))
	var radius: float = chart["size"]*_scale/sqrt(3.0)
	for d in chart.districts:
		_district(d,point(int(d.centre)),radius)
	_trace(chart.river,Color("72afb8"),maxf(3.5,0.06*radius))
	for road in chart.roads:
		_trace(road.cells,Color("dcbc80"),2.8)
		if road.through:
			var end := point(int(road.cells.back()))
			var dir := end.direction_to(point(int(road.cells[-8])))*-1
			draw_line(end,end+dir*21,GOLD,3,true)
			for turn in [-0.52,0.52]:
				draw_line(end+dir*21,end+dir*21-dir.rotated(turn)*11,GOLD,3,true)
	# Observed ground replaces the survey, including roads now under the reservoir.
	if _observations:
		draw_texture_rect(_observations,Rect2(_map_position-Vector2.ONE*_scale*0.5,span*_scale),false)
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
	for place in chart.sites:
		var c := point(int(chart.sites[place]))
		draw_circle(c,14.0,INK,true,-1,true)
		draw_arc(c,13.0,0,TAU,40,GOLD,2,true)
		draw_colored_polygon(PackedVector2Array([c+Vector2(-6,5),c+Vector2(0,-7),c+Vector2(6,5)]),CREAM)
		_caption(c,"Drowned Abbey" if place=="ABBEY" else "Abandoned Mine")
	if view.markers.has(_hover) and not chart.sites.has(_hover):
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


func _district(d: Dictionary,c: Vector2,r: float) -> void:
	var polygon := PackedVector2Array()
	for i in 6:
		polygon.append(c+Vector2.UP.rotated(i*PI/3)*r)
	var tint := Color("2b4143")
	if d.terrain!="":
		tint = Color("607462") if d.terrain!="WOODS" else Color("466459")
	draw_colored_polygon(polygon,tint)
	polygon.append(polygon[0])
	draw_polyline(polygon,Color("cfddbb28"),1.5,true)
	var faded := Color("b3bf9b70")
	if d.terrain=="":
		# Uncharted paper has the same stipple regardless of what lies underneath.
		for i in 5:
			var u := c+Vector2.UP.rotated(i*2.4)*r*sqrt(i)*0.32
			draw_line(u-Vector2(7,-4),u+Vector2(7,-4),Color("afbea217"),1.4,true)
	elif d.terrain=="HILLS":
		for i in [-1,0,1]:
			var a := c+Vector2(i*r*.21,(absf(i)*.12-.17)*r)
			draw_colored_polygon(PackedVector2Array([a+Vector2(-17,7),a+Vector2(0,-17),a+Vector2(18,7)]),Color("394f4a"))
			draw_polyline(PackedVector2Array([a+Vector2(-17,7),a+Vector2(0,-17),a+Vector2(18,7)]),Color("bdbe9c"),2,true)
			draw_line(a+Vector2(0,-15),a+Vector2(4,4),faded,2,true)
	elif d.terrain=="WOODS" or d.terrain=="GRASS":
		for i in (18 if d.terrain=="WOODS" else 5):
			var v := c+Vector2.UP.rotated(i*2.4)*r*sqrt(i+1)*.17
			draw_line(v,v+Vector2(0,12),Color("263d37"),2)
			for tier in 2:
				var y := v+Vector2(0,-5*tier)
				draw_colored_polygon(PackedVector2Array([y+Vector2(-8,7),y+Vector2(0,-6),y+Vector2(8,7)]),Color("2b5146"))
				draw_line(y+Vector2(-7,6),y+Vector2(0,-6),faded,1.5,true)


func _caption(at: Vector2,s: String) -> void:
	var w := _text.get_string_size(s,HORIZONTAL_ALIGNMENT_LEFT,-1,22).x
	var corner := at+Vector2(-w*0.5,-25)
	draw_rect(Rect2(corner-Vector2(9,23),Vector2(w+18,34)),Color("122527ed"))
	draw_string(_text,corner,s,HORIZONTAL_ALIGNMENT_LEFT,-1,22,CREAM)


func _legend(radius: float) -> void:
	var c := Vector2(size.x-137,188)
	draw_arc(c,43,0,TAU,60,Color("cba669a8"),1.8,true)
	for i in 4:
		var d := Vector2.UP.rotated(i*PI/2)
		draw_colored_polygon(PackedVector2Array([c+d*51,c+d.orthogonal()*7,c-d.orthogonal()*7]),GOLD if i==0 else Color("91aba1"))
	draw_string(_title,c+Vector2(-10,-61),"N",HORIZONTAL_ALIGNMENT_LEFT,-1,24,GOLD)
	var at := Vector2(size.x-257,size.y-284)
	for entry in [["Party",Color("ffcb55")],["Old road",GOLD],["Explored",Color("749869")],["Waypoint",MINT]]:
		draw_circle(at,5,entry[1])
		draw_string(_text,at+Vector2(20,7),entry[0],HORIZONTAL_ALIGNMENT_LEFT,-1,20,CREAM)
		at.y+=34
	var line := minf(170,radius*sqrt(3.0))
	draw_line(at,at+Vector2.RIGHT*line,GOLD,2,true)
	draw_string(_text,at+Vector2(0,27),"%.1f miles" % (line*6/(radius*sqrt(3.0))),HORIZONTAL_ALIGNMENT_LEFT,-1,19,GOLD)
