# Standalone surroundings comparison. Launch with preview_backdrops.py.
extends SceneTree
const LOOKS={"ABYSS":1,"BURIED_CRYPT":2,"SUNKEN_VAULT":3}
const UP=Vector3.UP
const X=Vector3.RIGHT
const Z=Vector3.BACK
var table
var world
var rig
var layer
var rng=RandomNumberGenerator.new()
var st
var kind
var rects=[]
var seed_num
var mesh_shader
var palette
var water_y=-1.15
var shader_base="""
shader_type spatial;
render_mode unshaded,cull_disabled;
varying vec3 pt;
varying vec3 n;
uniform vec3 base : source_color;
uniform float style;
uniform vec4 floors[5];
uniform int count;
void vertex(){
 pt=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;
 n=normalize(MODEL_NORMAL_MATRIX*NORMAL);
}
float noise(vec2 p){
 vec2 i=floor(p),f=fract(p); f=f*f*(3.-2.*f);
 vec4 a=fract(sin(vec4(0.,1.,73.,74.)+dot(i,vec2(1.,73.)))*4368.54);
 return mix(mix(a.x,a.y,f.x),mix(a.z,a.w,f.x),f.y);
}
float fog(vec3 p) {
 float dist=100.;
 for(int i=0;i<count;i++) {
   vec2 v=max(vec2(0.),abs(p.xz-floors[i].xy)-floors[i].zw);
   dist=min(dist,length(v));
 }
 return 1.-smoothstep(0.,8.4,dist);
}
"""
var stone_shader=shader_base+"""
void fragment(){
 vec3 dir=normalize(vec3(-.52,.87,.25));
 float direct=max(dot(dir,n),0.);
 float level=.32+.38*max(n.y,0.)+.62*direct;
 float shade=1.+.13*noise(pt.xz*1.15+pt.y*.4);
 vec3 stone=pow(COLOR.rgb,vec3(2.2))*level*shade;
 if(style<1.5){
   float tint=smoothstep(.0,6.,-pt.y);
   stone=mix(stone,vec3(.007,.014,.047),tint*.76);
   stone+=vec3(.009,.024,.065)*exp(-.95*abs(pt.y+3.7))*(.6+noise(pt.xz*.22));
 }else if(style<2.5){
   stone*=.32*(.48+.52*smoothstep(-1.7,.55,pt.y));
   stone*=vec3(.88,.93,1.1);
   stone+=vec3(.003,.002,.004);
 }else{
   stone*=vec3(.31,.36,.47);
   stone+=vec3(.002,.025,.03)*exp(-3.9*abs(pt.y+1.15));
 }
 float distance_fade=fog(pt);
 float edge=smoothstep(.25,.79,length((SCREEN_UV-.5)*vec2(1.,1.05)));
 stone*=1.-.68*edge;
 ALBEDO=mix(vec3(.0013,.0016,.003),stone,distance_fade);
}
"""
var mist_shader=shader_base+"""
void fragment(){
 vec2 uv=pt.xz;
 float s=noise(uv*.19)+.34*noise(uv*.5)+.11*noise(uv*1.1);
 vec3 sky=vec3(.005,.009,.028)+vec3(.012,.023,.07)*s*s;
 if(style>1.5)sky=vec3(.015,.009,.006);
 ALBEDO=mix(vec3(.001,.001,.003),sky,fog(pt));
}
"""
var pool_shader=shader_base+"""
uniform sampler2D depthtex : hint_depth_texture,filter_nearest,repeat_disable;
uniform sampler2D screen : hint_screen_texture,repeat_disable,filter_linear_mipmap;
void fragment(){
 vec2 uv=pt.xz;
 vec2 h=uv;
 float longwave=noise(h*vec2(.56,1.3));
 float w=noise(h*vec2(2.1,15.0)+longwave*2.);
 float i=noise(h*vec2(.43,4.)+longwave*2.);
 float wave=(w*.6+i*.4);
 float depth=textureLod(depthtex,SCREEN_UV,0.).r;
 vec4 pp=INV_PROJECTION_MATRIX*vec4(SCREEN_UV*2.-1.,depth,1.);
 float gap=max(.0,VERTEX.z-pp.z/pp.w);
 vec3 under=textureLod(screen,SCREEN_UV+vec2(.007,.002)*(w-.5),1.2).rgb;
 float bright=smoothstep(.68,.91,wave);
 vec3 water=vec3(.002,.040,.055)+vec3(.003,.037,.041)*longwave;
 water+=vec3(.003,.027,.030)*wave+vec3(.085,.15,.15)*bright;
 water=mix(water,under*vec3(.45,.79,.88),.66*exp(-gap*.72));
 float fringe=1.-smoothstep(.03,.14,gap);
 float ripple=1.-smoothstep(.005,.044,abs(gap-.18-.12*w));
 water+=vec3(.035,.17,.155)*(fringe+ripple*.3);
 vec3 reflected=normalize(reflect(-VIEW,mat3(VIEW_MATRIX)*vec3(0.,1.,0.)));
 vec3 pt_view=VERTEX;
 for(int j=0;j<32;j++){
   pt_view+=reflected*.18;
   vec4 projected=PROJECTION_MATRIX*vec4(pt_view,1.);
   vec2 coord=projected.xy/projected.w*.5+.5+vec2(.004,.007)*(wave-.48);
   if(min(coord.x,coord.y)<.005 || max(coord.x,coord.y)>.995) break;
   float d=textureLod(depthtex,coord,0.).r;
   vec4 hit=INV_PROJECTION_MATRIX*vec4(coord*2.-1.,d,1.);
   float dif=hit.z/hit.w-pt_view.z;
   if(dif>0. && dif<.4) {
     vec3 mirror=textureLod(screen,coord,1.+float(j)*.07).rgb;
     water=mix(water,mirror*vec3(.53,.82,.85),.60*(1.-float(j)/32.));
     break;
   }
 }
 float edge=smoothstep(.23,.77,length((SCREEN_UV-.5)*vec2(1.,1.05)));
 ALBEDO=mix(vec3(.0013,.0016,.003),water*.57*(1.-.7*edge),fog(pt));
 ALPHA=1.;
}
"""
func shader(code):
	if not shaders.has(code):
		var created=Shader.new()
		created.code=code
		shaders[code]=created
	var sh=shaders[code]
	var mat=ShaderMaterial.new()
	mat.shader=sh
	var floors=PackedVector4Array()
	for r in rects:
		floors.append(Vector4(r.get_center().x,r.get_center().y,r.size.x*.5,r.size.y*.5))
	floors.resize(5)
	mat.set_shader_parameter("floors",floors)
	mat.set_shader_parameter("count",rects.size())
	mat.set_shader_parameter("style",float(kind))
	return mat

func randf_in(a,b):return rng.randf_range(a,b)
func choose(a):return a[rng.randi()%a.size()]
func vary(c,v=.14):
	return Color(c)*randf_in(1.-v,1.+v)
func tri(a,b,c,col):
	var normal=(b-a).cross(c-a).normalized()
	if normal==Vector3.ZERO:return
	st.set_normal(normal)
	st.set_color(col)
	st.add_vertex(a)
	st.add_vertex(b)
	st.add_vertex(c)

func quad(a,b,c,d,col):
	tri(a,b,c,col)
	tri(a,c,d,col)

func block(p,d,col,angle_y=0.,lean=0.):
	var base=Basis(UP,angle_y)*Basis(Z,lean)
	var x=base.x*d.x*.5
	var y=base.y*d.y*.5
	var z=base.z*d.z*.5
	var a=p-x-z
	var b=p-x+z
	var c=p+x+z
	var e=p+x-z
	quad(a+y,b+y,c+y,e+y,col)
	quad(a-y,b-y,b+y,a+y,col)
	quad(b-y,c-y,c+y,b+y,col)
	quad(c-y,e-y,e+y,c+y,col)
	quad(e-y,a-y,a+y,e+y,col)
	quad(e-y,c-y,b-y,a-y,col)

# Hand-cut strata with an irregular bevel and a sloped crown.
func rock(p,r,h,col,sides=7,skew=.22,ratio=.86):
	var spin=randf_in(0,TAU)
	var low=[]
	var mid=[]
	var top=[]
	var slant=Vector3(randf_in(-.2,.2),0,randf_in(-.2,.2))*r
	var slope=randf_in(-.2,.2)
	var cap=min(h*.5,r*randf_in(.15,.55))
	for j in sides:
		var a=spin+TAU*(j+randf_in(-.12,.12))/sides
		var radial=Vector3(cos(a),0,sin(a))*r*randf_in(1.-skew,1.+skew)
		var grad=radial.x*slope
		low.append(p+radial*randf_in(.92,1.16)-UP*h)
		mid.append(p+radial+UP*(grad-cap*randf_in(.65,1.3)))
		top.append(p+slant+radial*ratio+UP*grad)
	for j in sides:
		var i=(j+1)%sides
		quad(low[j],mid[j],mid[i],low[i],col*randf_in(.78,1.05))
		quad(mid[j],top[j],top[i],mid[i],col*randf_in(.82,1.08))
		tri(p+slant,top[i],top[j],col)

func beam(a,b,r,col,sides=6,ratio=1.):
	var ax=(b-a).normalized()
	var perp=ax.cross(Vector3(.24,.78,.45)).normalized()
	for j in sides:
		var u=perp.rotated(ax,TAU*j/sides)*r
		var v=perp.rotated(ax,TAU*(j+1)/sides)*r
		quad(a+u,a+v,b+v*ratio,b+u*ratio,col)
		tri(b,b+u*ratio,b+v*ratio,col)

func spawn():
	var n=MeshInstance3D.new()
	n.mesh=st.commit()
	n.material_override=mesh_shader
	n.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	layer.add_child(n)
func plane(level,code):
	var n=MeshInstance3D.new()
	n.mesh=PlaneMesh.new()
	n.mesh.size=Vector2(180.,180.)
	n.position.y=level
	n.material_override=shader(code)
	n.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	layer.add_child(n)

func clear_at(p,margin):
	var v=Vector2(p.x,p.z)
	for r in rects:
		if r.grow(margin).has_point(v):return false
	return true
func rim_dist(p):
	var v=Vector2(p.x,p.z)
	var d=100.
	for r in rects:d=min(d,(v-v.clamp(r.position,r.end)).length())
	return d

func pillar(p,h,r,col,tilt=0.):
	var axis=Vector3(tilt,1.,0).normalized()
	var a=p+UP*h
	beam(p,a,r,col,9,.93)
	for item in [[.04,1.24,.12],[.16,1.11,.09]]:
		var base=a-axis*item[0]
		beam(base,base-axis*item[2],r*item[1],col*1.18,9)
	if rng.randf()<.66:
		block(a+UP*.07,Vector3(r*2.45,.18,r*2.45),col*1.02,0,tilt)
		block(a+UP*.179,Vector3(r*2.16,.055,r*2.16),col*1.16,0,tilt)
func tufts(p,r,col):
	var tint=Color(col)
	for i in 8:
		var a=TAU*i/8
		var v=Vector3(cos(a),0,sin(a))
		var off=v.cross(UP)*r*.16
		var tip=p+v*randf_in(.4,1.)*r+UP*r*randf_in(.5,1.65)
		var joint=p.lerp(tip,.55)+UP*.09
		tri(p,joint+off,tip,tint)
		tri(tip,joint-off,p,tint*.63)

func ring(p,r,c):
	for j in 42:
		if rng.randf()<.29:continue
		var d=Vector3(cos(j*TAU/42),0,sin(j*TAU/42))
		var e=Vector3(cos((j+1)*TAU/42),0,sin((j+1)*TAU/42))
		var w=randf_in(.013,.032)
		quad(p+d*r,p+e*r,p+e*(r+w),p+d*(r+w),c)

func chain(start,end):
	var prev=start
	var lateral=(end-start).cross(UP).normalized()
	for j in 21:
		var u=(j+1)/21.
		var to=start.lerp(end,u)-UP*(sin(PI*u)*.92)
		var v=(to-prev).normalized()
		var side=lateral if j%2 else lateral.cross(v)
		var before=(prev+to)*.5+v*.158
		for k in 6:
			var a=(k+1)*TAU/6
			var after=(prev+to)*.5+v*.158*cos(a)+side*.072*sin(a)
			beam(before,after,.023,Color("706777"),4)
			before=after
		prev=to

func foundation(p,normal,tan_v,index):
	var a=atan2(-tan_v.z,tan_v.x)
	var accent=[null,"474359","685346","476369"][kind]
	var brick=Color(accent)
	var courses=5 if kind==1 else 3
	for row in courses:
		var size=randf_in(.46,.58)
		var h=-.25-.48*row
		var q=p+UP*h+normal*randf_in(.0,.07)
		block(q,Vector3(.99,.47,size),vary(brick)*(.84-row*.11),a)
		if row==0:
			block(q+UP*.075,Vector3(.99,.09,.65),vary(brick)*1.07,a)
	if kind==1:
		if index%4==1:
			for j in 5:
				block(p+normal*.28-UP*(j*.55+.36),Vector3(.66-j*.04,.53,.62),vary(brick)*(.91-j*.13),a)
			block(p+normal*.29-UP*.275,Vector3(.84,.23,.78),brick*1.21,a)
		var s=p+normal*randf_in(.25,.52)-UP*randf_in(.85,2.1)
		rock(s,randf_in(.55,.95),randf_in(4.,8.),vary(choose(palette)),6,.16,.76)
		if index%8==2 and clear_at(p+normal*3.8,.9):
			var t=p+normal*4.6+tan_v*randf_in(-1,1)-UP*randf_in(1.4,3.3)
			pillar(t-UP*6.,6.,.51,brick*1.12)
			var anchor=p+normal*.44-UP*.24
			block(anchor,Vector3(.42,.38,.41),brick,a)
			chain(anchor+normal*.16,t-normal*.46)
	elif kind==2:
		var s=p+normal*.68
		rock(s-UP*randf_in(.14,.68),randf_in(.54,1.08),1.85,vary(choose(palette)))
		if rng.randf()<.34:
			for i in 3:
				var g=s+tan_v*randf_in(-.48,.48)+normal*randf_in(.07,.41)
				block(g-UP*.19,Vector3(randf_in(.32,.58),.24,.30),vary("89715c"),randf_in(0,TAU),randf_in(-.55,.55))
			tufts(s-UP*.18,.25,"635831")
		if index%6==0:
			var start=p+normal*1.2-UP*.10
			for j in 4:
				var here=start+tan_v*randf_in(-.48,.48)
				var side=randf_in(-1.1,1.1)
				for k in 7:
					var to=here+normal*randf_in(.18,.54)+tan_v*(side*.55+randf_in(-.13,.13))-UP*randf_in(-.09,.16)
					if not clear_at(to,.45):break
					beam(here,to,.12-k*.014,Color("48332b"),6,.84)
					if k%2==1:beam(here,here+tan_v*.32+normal*.14-UP*.24,.065,Color("392924"),5,.1)
					here=to
		if index%8==4:
			var c=p+normal*3.92-UP*.02
			if clear_at(c,1.4):
				tomb(c,a+randf_in(-.32,.32))
		if index%7==2:
			var t=s+normal*1.66
			if clear_at(t,.8):
				for k in 5:
					var b=t+tan_v*(k-2)*.66
					if not clear_at(b,.55):continue
					var layers=int(4.5-abs(k-2))
					for row in layers:
						block(b+UP*(-.69+row*.32),Vector3(.64,.30,.58),vary("827465"),a,randf_in(-.04,.04))
	elif kind==3:
		if index%3==0:
			block(p+normal*.25-UP*.86,Vector3(.58,1.4,.63),brick*.74,a)
			block(p+normal*.25-UP*.32,Vector3(.75,.15,.75),brick*1.1,a)
			block(p+normal*.25-UP*1.04,Vector3(.69,.22,.69),brick*.9,a)
		if index%6==0:
			var t=p+normal*.66-UP*1.12
			ring(t,.52,Color("57a9ae"))
			for j in 3:
				rock(t+tan_v*randf_in(-.6,.6)+normal*rng.randf()*.25,randf_in(.14,.4),.83,vary("436059"))
			tufts(t,.48,"63836a")

func tomb(p,a):
	var b=Basis(UP,a)
	var stone=Color("867563")
	block(p-UP*.56,Vector3(1.15,1.13,2.3),stone*.74,a)
	block(p,Vector3(1.33,.21,2.55),stone,a)
	block(p+UP*.15,Vector3(1.14,.1,2.3),stone*1.03,a)
	block(p+UP*.208,Vector3(.89,.035,2.05),stone*.72,a)
	block(p+UP*.247,Vector3(.16,.08,1.57),stone*1.06,a)
	block(p+UP*.25-b.z*.37,Vector3(.73,.088,.155),stone*1.06,a)
	for v in [1,-1]:
		rock(p+b.x*.52+b.z*v*.96+UP*.21,.27,.58,vary("5a603d"))
		tufts(p+b.x*.54+b.z*v*.99+UP*.25,.26,"7b7247")
func ruins():
	var limits=rects[0]
	for r in rects: limits=limits.merge(r)
	for x in range(floori(limits.position.x)-9,ceili(limits.end.x)+10):
		for z in range(floori(limits.position.y)-9,ceili(limits.end.y)+10):
			rng.seed=hash([seed_num,kind,x,z])
			var q=Vector3(x+randf_in(-.35,.35),0,z+randf_in(-.35,.35))
			var d=rim_dist(q)
			if d<1.32 or d>8.4:continue
			if kind==1:
				if rng.randf()<.19:
					var t=q-UP*randf_in(3.5,7.4)
					var r=randf_in(.4,1.1)
					rock(t,r,6.,vary(choose(palette)),6,.2,.66)
					rock(t+X*(r*.55)-UP*.7,r*.68,6.,vary(choose(palette)),5)
				if rng.randf()<.45:
					var t=q-UP*randf_in(.55,5.)
					rock(t,randf_in(.008,.028),.035,Color(choose(["b18ccc","58a5ec","77acff"])),5)
			elif kind==2:
				var mound=sin(x*.62+seed_num%9999)*.40+cos(z*.84)*.32
				var t=q+UP*(mound+randf_in(-.77,-.45))
				rock(t,randf_in(1.,1.5),2.8,vary(choose(palette)),7,.21,.78)
				if rng.randf()<.32:
					for i in 5:
						var v=t+Vector3(randf_in(-.43,.43),.04,randf_in(-.46,.46))
						rock(v+UP*randf_in(.04,.23),randf_in(.06,.25),.39,vary(choose(["665348","65503a","927a61","8f6e4d"])),6)
					if rng.randf()<.33:tufts(t+UP*.09,randf_in(.22,.48),"706238")
				if d>1.8 and rng.randf()<.021:
					var dir=Vector3(cos(x),0,sin(x))
					var b=t-dir*.96
					beam(b,t+dir*1.2+UP*.22,.34,vary("8c7863"),9)
					beam(b,b+dir*.15+UP*.01,.47,vary("928470"),9)
			elif kind==3:
				var t=q+UP*(water_y+.012)
				if rng.randf()<.42:
					rock(t-UP*randf_in(.32,1.63),randf_in(.4,.93),2.6,vary("34686c"))
				if rng.randf()<.065 and d>1.95:
					var r=randf_in(.29,.61)
					var h=randf_in(.1,1.16)
					block(t-UP*.32,Vector3(2.9*r,.78,2.9*r),vary("3c5e68"))
					pillar(t-UP*.24,h+.24,r,vary("5a797b"))
					for i in 3:
						rock(t+Vector3(randf_in(-.4,.4),randf_in(-.1,.26),randf_in(-.4,.4)),r*.78,.9,vary("425961"))
					for i in 2:ring(t,r*1.75+i*.25,Color("58b2b8")*(1.-.2*i))
				elif rng.randf()<.072:ring(t,randf_in(.14,.4),Color("488d95"))

func decorate():
	layer=Node3D.new()
	world.add_child(layer)
	st=SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	mesh_shader=shader(stone_shader)
	palette=[[],["343347","3c3b59","4d4d67","2e2a44","454054"],["534138","654b3d","755039","644836","52443c","695242"],[]][kind]
	rng.seed=seed_num+kind*253
	for r in rects:
		var size=r.size
		for side in 4:
			var normal=[Z,X,-Z,-X][side]
			var tan_v=normal.cross(UP)
			var along=size.x if side%2==0 else size.y
			var out=size.y if side%2==0 else size.x
			var c=r.get_center()
			for i in int(along):
				var p=Vector3(c.x,0,c.y)+normal*(out*.5)+tan_v*(i+.5-along*.5)
				rng.seed=hash([seed_num,kind,p,normal])
				if clear_at(p+normal*.24,.0):foundation(p,normal,tan_v,i)
	ruins()
	spawn()
	plane([-1.,-9.,-2.25,-3.5][kind],mist_shader)
	if kind==3:plane(water_y,pool_shader)

var shaders={}
var frames={}
var selected=1
var controls
var buttons=[]
var wide
var new_site
var first=true
const NAMES=["Void","Abyss","Buried Crypt","Sunken Vault"]
class Switches extends CanvasLayer:
	var on_key:Callable
	func _input(ev):
		if not ev is InputEventKey or not ev.pressed or ev.echo:return
		if ev.ctrl_pressed or ev.meta_pressed or ev.alt_pressed:return
		if ev.keycode in [KEY_BRACKETLEFT,KEY_BRACKETRIGHT]:
			if get_viewport().gui_get_focus_owner() is LineEdit:return
			get_viewport().set_input_as_handled()
			on_key.call(1 if ev.keycode==KEY_BRACKETRIGHT else -1)

func _initialize():start.call_deferred()
func start():
	table=root.get_node("Table")
	var clock=root.get_node("Clock")
	clock.set_enabled(false)
	var net=root.get_node("Net")
	net.hello.connect(func(_demo,voice,dm):print("Server dm=",dm," voice=",voice," speech=",clock.is_enabled()))
	change_scene_to_file("res://chrome/chrome.tscn")
	await scene_changed
	world=current_scene.get_node("%WorldView/SubViewport/World")
	rig=world.rig
	seed_num=0
	make_bar()
	table.site_reset.connect(reset_art)
	table.scene_changed.connect(refresh)
	root.title="Emberdelve   ·   Surroundings preview"
	net.open()
	if "verify" in OS.get_cmdline_user_args():
		await verify(net)

func reset_art():
	first=true
	rects.clear()
	clear_art()

func clear_art():
	for child in frames.values():
		child.hide()
		child.queue_free()
	frames.clear()

func refresh():
	if table.scene.is_empty():return
	if first:
		first=false
		var theme=table.scene.get("backdrop","ABYSS")
		selected=LOOKS.get(theme,1)
		seed_num=hash([theme, table.room().width, table.room().height, table.room().exits])
		print("Site backdrop ",theme,"  selected ",NAMES[selected])
		rig._wanted_zoom=.70
		rig._zoom=.70
	var next=[]
	for r in table.scene.rooms:
		var dims=Vector2(r.width,r.height)
		next.append(Rect2(Vector2(r.originX,r.originZ)-dims*.5,dims))
	next.sort_custom(func(a,b):return a.position<b.position)
	if rects!=next:
		clear_art()
		rects=next
		choose_art(selected)
	print("Backdrop ",NAMES[selected]," in ",table.scene.roomId,"  ",rects,"  mode ",table.mode)

func choose_art(id):
	selected=posmod(id,4)
	for k in frames:frames[k].visible=(k==selected)
	if selected!=0 and not frames.has(selected) and not rects.is_empty():
		kind=selected
		var t=Time.get_ticks_msec()
		decorate()
		frames[selected]=layer
		st=null
		print("Built ",NAMES[selected]," in ",Time.get_ticks_msec()-t,"ms")
	for k in buttons.size():
		buttons[k].set_pressed_no_signal(k==selected)
	root.title="Emberdelve   ·   "+NAMES[selected]+"   ·   [  ]  Change backdrop"

func make_button(row,title):
	var b=Button.new()
	b.text=title
	b.focus_mode=Control.FOCUS_NONE
	b.mouse_default_cursor_shape=Control.CURSOR_POINTING_HAND
	b.add_theme_font_override("font",load("res://chrome/fonts/AlegreyaSans-Medium.ttf"))
	b.add_theme_font_size_override("font_size",17)
	b.add_theme_color_override("font_color",Color("e0d6c8"))
	b.add_theme_color_override("font_pressed_color",Color("201309"))
	b.add_theme_color_override("font_hover_pressed_color",Color("201309"))
	for state in ["normal","hover","pressed","hover_pressed"]:
		var box=StyleBoxFlat.new()
		box.bg_color=Color("e5bc7e") if state.contains("pressed") else (Color("423326") if state=="hover" else Color("16151aef"))
		box.set_corner_radius_all(4)
		box.content_margin_left=10
		box.content_margin_right=10
		box.content_margin_top=5
		box.content_margin_bottom=5
		b.add_theme_stylebox_override(state,box)
	row.add_child(b)
	return b

func make_bar():
	controls=Switches.new()
	controls.layer=60
	controls.on_key=func(step):choose_art(selected+step)
	root.add_child(controls)
	var row=HBoxContainer.new()
	row.add_theme_constant_override("separation",3)
	controls.add_child(row)
	row.set_anchors_and_offsets_preset(Control.PRESET_TOP_RIGHT)
	row.grow_horizontal=Control.GROW_DIRECTION_BEGIN
	row.offset_right=-34
	row.offset_top=109
	for i in [1,2,3,0]:
		var b=make_button(row,NAMES[i])
		b.toggle_mode=true
		b.pressed.connect(choose_art.bind(i))
		buttons.append(b)
	buttons.push_front(buttons.pop_back())
	wide=make_button(row,"Wide")
	wide.toggle_mode=true
	wide.pressed.connect(func():rig._wanted_zoom=.70 if rig._wanted_zoom>=1. else 1.25)
	new_site=make_button(row,"New delve")
	var dialog=ConfirmationDialog.new()
	dialog.title="Explore a new delve"
	dialog.dialog_text="End this run and generate five new rooms?"
	dialog.ok_button_text="New delve"
	controls.add_child(dialog)
	new_site.pressed.connect(func():dialog.popup_centered())
	dialog.confirmed.connect(func():
		if not table.started or table.awaiting_dm:return
		table.expect_restart()
		root.get_node("Net").restart())
	process_frame.connect(func():
		if not is_instance_valid(rig):return
		wide.set_pressed_no_signal(rig._wanted_zoom<1.)
		wide.disabled=table.mode=="COMBAT"
		new_site.disabled=table.awaiting_dm or table.mode=="COMBAT"
		controls.visible=table.started and not table.scene.get("ending") is Dictionary
		row.offset_top=110 if table.mode!="COMBAT" else 96)

func verify(net):
	for stop in 4:
		await net.scene
		for frame in 6:await RenderingServer.frame_post_draw
		if not LOOKS.has(table.scene.get("backdrop","")) or selected!=LOOKS[table.scene.backdrop] or not frames[selected].visible:
			quit(2)
			return
		if stop==3:break
		choose_art(0)
		table.expect_restart()
		net.restart()
	print("PASS site choice")
	quit()
