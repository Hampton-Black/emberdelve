extends RefCounted

## Parts of the regional walk that have been discovered. Each building faces
## its own clear approach. Java supplies the landing in front of the door.
const OAK := "774625"
const IRON := "403d39"
const BRASS := "dda954"
const LINEN := "f9dfae"
const TEAL := "276c68"


static func build(g, root: Node3D, key: String, view: Dictionary) -> void:
	if view.fronts.has(key):
		var front: Dictionary = view.fronts[key]
		root.position = g.point(int(front.origin))
		root.rotation.y = atan2(-front.dx,-front.dz)
		# An inspection target spans the building, including every sluice wheel.
		# Collision layer 4 is for picking only. Movement still comes from Java.
		var body := StaticBody3D.new()
		body.collision_layer = 4
		body.collision_mask = 0
		body.set_meta("landmark",key)
		root.add_child(body)
		var bounds := CollisionShape3D.new()
		var shape := BoxShape3D.new()
		var height := 9.0 if key=="ABBEY" else 3.8
		shape.size = Vector3(2*front.halfWidth+1,height,front.depth)
		bounds.shape = shape
		body.add_child(bounds)
		bounds.position = Vector3(0,height*0.5,(1.0-front.depth)*0.5)
		match key:
			"DAM": _dam(g,root,int(front.halfWidth))
			"ABBEY": _abbey(g,root)
			"MINE": _mine(g,root)
		return
	if view.traces.has(key):
		_trace(g,root,view.traces[key])
		return
	match key:
		"NOTE":
			g._box(root,Vector3(0,0.84,0),Vector3(0.17,2.18,0.19),OAK)
			g._box(root,Vector3(0,1.33,0),Vector3(1.05,0.87,0.19),"885631")
			for side in [-1,1]:
				g._box(root,Vector3(0,1.34,0.11*side),Vector3(0.64,0.75,0.035),LINEN)
				for j in 3:
					g._box(root,Vector3(0,1.52-j*0.12,0.135*side),Vector3(0.44-0.05*j,0.025,0.02),IRON)
			g._box(root,Vector3(0,1.92,0),Vector3(0.24,0.16,0.25),TEAL)
		"BUNDLE":
			root.rotation.y = g._road_yaw
			for side in [-1,1]:
				var sheet = g._box(root,Vector3(0.48*side,1.23,-0.78),Vector3(1.54,0.08,1.76),"a3492c")
				sheet.rotation.z = -side*0.89
				g._box(root,Vector3(0,0.84,-0.78+0.79*side),Vector3(0.1,2.19,0.1),OAK)
			g._prop(root,"Crate",Vector3(0,-0.1,0.18),0.79)
			var pack := Node3D.new()
			pack.name = "Oilcloth"
			root.add_child(pack)
			g._box(pack,Vector3(0,0.88,0.37),Vector3(1.07,0.5,0.61),TEAL)
			for side in [-1,1]:
				g._box(pack,Vector3(0.31*side,0.88,0.37),Vector3(0.09,0.54,0.64),LINEN)
			_lantern(g,root,Vector3(0,1.44,0.21))
		"CHART","SHIFT","LEDGER":
			var paper := key != "SHIFT"
			g._prop(root,"Crate" if key=="LEDGER" else "Bricks",Vector3(0,-0.12,0),0.79)
			g._box(root,Vector3(0,0.4,0),Vector3(1,0.86,0.85),"877157")
			g._box(root,Vector3(0,0.87,0),Vector3(1.13,0.16,0.91),OAK if paper else IRON)
			for side in [-1,1]:
				g._box(root,Vector3(0.248*side,0.976,0),Vector3(0.46,0.06,0.69),LINEN if paper else "514f48")
				for j in 3:
					g._box(root,Vector3(0.25*side,1.013,-0.15+j*0.135),Vector3(0.29,0.018,0.026),OAK if paper else LINEN)
			if key=="LEDGER":
				for j in 4:
					g._box(root,Vector3(0.75,0.12+j*0.11,0),Vector3(0.31,0.12,0.6),"bfc9ce",-0.15*j)
		"GAUGE","BELLS":
			var gauge := key=="GAUGE"
			g._box(root,Vector3(0,0.84,0),Vector3(0.43,2.44,0.4),"756455" if gauge else "91887a")
			g._box(root,Vector3(0,2.08,0),Vector3(0.62,0.17,0.56),BRASS)
			if gauge:
				for j in 9:
					g._box(root,Vector3(0,0.26+j*0.19,0),Vector3(0.49,0.054,0.46),BRASS if j==5 else LINEN)
			else:
				g._box(root,Vector3(0.38,1.82,0),Vector3(1.17,0.15,0.15),OAK)
				g._rock(root,Vector3(0.72,1.45,0),Vector3(0.23,0.34,0.23),BRASS)
				g._box(root,Vector3(0.72,1.25,0),Vector3(0.57,0.09,0.46),BRASS)
		"STEPS":
			for k in 4:
				g._box(root,Vector3(0,k*0.14-0.22,0.6-k*0.46),Vector3(1.87,0.62,0.46),"ac9c7a")
				for edge in [-1,1]:
					g._box(root,Vector3(edge*0.69,k*0.14+0.1,0.6-k*0.46),Vector3(0.07,0.02,0.45),IRON)
			for side in [-1,1]:
				for j in 3:
					g._box(root,Vector3(0.69*side,0.048,1.15+j*0.62),Vector3(0.09,0.07,0.54),"9a7955")
		"DOOR":
			root.scale = Vector3(0.61,0.48,0.61)
			g._box(root,Vector3(0,0.07,0),Vector3(2.38,0.28,2.8),"424c49")
			for i in 6:
				g._box(root,Vector3(-0.85+i*0.34,0.23,0),Vector3(0.32,0.14,2.24),"615849")
			for side in [-1,1]:
				for j in 4:
					g._box(root,Vector3(side*1.14,0.25,j*0.7-1.06),Vector3(0.35,0.66,0.66),"928970")
				g._box(root,Vector3(0,0.37,side*0.82),Vector3(2.24,0.12,0.16),IRON)
			g._box(root,Vector3(0,0.51,0),Vector3(2.8,0.21,0.22),BRASS)
			_ring(root,Vector3(0,0.62,-0.23),0.19)
		"IVY":
			for j in 7:
				g._prop(root,"Bush_1x1",Vector3(-0.85+(j%3)*0.8,j*0.18,-0.32),0.84)
		"PRINTS","RUTS":
			if key=="PRINTS":
				_trace(g,root,"BOOTS")
			else:
				for side in [-1,1]:
					g._box(root,Vector3(0.53*side,0.035,0),Vector3(0.15,0.065,3.6),"795531")
					g._rock(root,Vector3(0.78*side,0.1,0.4*side),Vector3(0.22,0.16,0.2),"5f9296")
		_:
			g._landmark(root,key)


static func _lantern(g,root: Node3D,at: Vector3) -> void:
	var light = g._box(root,at,Vector3(0.22,0.34,0.22),"ffbd53")
	light.material_override.emission_enabled = true
	light.material_override.emission = Color("ffb350")
	light.material_override.emission_energy_multiplier = 2.4
	for j in [-1,1]:
		g._box(root,at+Vector3.UP*0.2*j,Vector3(0.32,0.075,0.32),IRON)
	var lamp := OmniLight3D.new()
	root.add_child(lamp)
	lamp.position = at
	lamp.light_color = Color("ffb85b")
	lamp.light_energy = 2.6
	lamp.omni_range = 3.1


static func _ring(root: Node3D,at: Vector3,radius: float) -> void:
	var wheel := MeshInstance3D.new()
	var hoop := TorusMesh.new()
	hoop.inner_radius = radius*0.73
	hoop.outer_radius = radius
	hoop.rings = 12
	hoop.ring_segments = 6
	wheel.mesh = hoop
	var metal := StandardMaterial3D.new()
	metal.albedo_color = Color(BRASS)
	wheel.material_override = metal
	root.add_child(wheel)
	wheel.position = at
	wheel.rotation.x = PI/2


static func _dam(g,root: Node3D,half_width: int) -> void:
	var span := half_width*2.0+1.0
	g._box(root,Vector3(0,0.04,-0.66),Vector3(span,6.0,1.46),"726f65")
	for i in range(-half_width,half_width+1):
		var tint: String = ["9e9684","857e72","999083"][absi(i)%3]
		g._box(root,Vector3(i,3.13,-0.55),Vector3(0.98,0.32,1.89),"cbb99a")
		if i%4==0:
			g._box(root,Vector3(i,0.65,-0.42),Vector3(0.92,6.67,1.81),tint)
			g._box(root,Vector3(i,4.12,-0.42),Vector3(1.04,0.32,1.94),"cbb99a")
		else:
			g._box(root,Vector3(i,3.61,-1.13),Vector3(0.99,0.7,0.45),tint)
			g._box(root,Vector3(i,0.15,0.11),Vector3(0.97,4.9,0.23),"654530")
			for h in [0.25,1.66,2.5]:
				g._box(root,Vector3(i,h,0.25),Vector3(1.0,0.14,0.12),IRON)
	for i in [-6,-2,2,6]:
		_ring(root,Vector3(i,1.64,0.4),0.55)
		for j in 3:
			g._box(root,Vector3(i,1.64,0.4),Vector3(0.09,1.04,0.08),BRASS).rotation.z = j*PI/3
	for side in [-1,1]:
		_lantern(g,root,Vector3(4*side,3.72,0.56))
	# Chalk tally beside the middle gate.
	for i in 3:
		g._box(root,Vector3(i*0.16-0.16,1.25,0.5),Vector3(0.048,0.32,0.025),LINEN).rotation.z = 0.17


static func _mine(g,root: Node3D) -> void:
	g._box(root,Vector3(0,0.23,-1.21),Vector3(4.52,4.7,2.39),"41403d")
	g._box(root,Vector3(0,1.03,0.04),Vector3(2.08,2.73,0.23),"1c191c")
	for side in [-1,1]:
		for j in 3:
			g._rock(root,Vector3(side*1.7,0.44+j*0.84,-0.79),Vector3(0.97,1.68,1.34),["6d6251","847b67","615a4b"][j])
		g._box(root,Vector3(1.17*side,0.76,0.28),Vector3(0.42,3.89,0.42),OAK)
		g._box(root,Vector3(1.17*side,1.64,0.28),Vector3(0.45,0.23,0.47),LINEN)
	_lantern(g,root,Vector3(-1.2,2.28,0.69))
	g._box(root,Vector3(0,2.87,0.24),Vector3(3.4,0.45,0.5),OAK)
	g._rock(root,Vector3(0,3.23,-1.33),Vector3(2.0,1.02,1.3),"776e60")
	for j in 3:
		g._box(root,Vector3(0,0.44+j*0.55,0.31),Vector3(2.38,0.21,0.11),"93633d").rotation.z = 0.18*(-1 if j==1 else 1)


static func _abbey(g,root: Node3D) -> void:
	var tower := Node3D.new()
	root.add_child(tower)
	tower.position = Vector3(0,0,-1.48)
	g._landmark(tower,"ABBEY")
	g._box(root,Vector3(0,-1.26,-1.48),Vector3(3.54,2.43,3.25),"776c5e")
	g._box(root,Vector3(0,1.17,0.15),Vector3(1.27,2.33,0.12),"492f24")
	for side in [-1,1]:
		g._box(root,Vector3(side*1.28,1.05,0.13),Vector3(0.46,4.5,0.42),"998876")
		_lantern(g,root,Vector3(1.23*side,2.04,0.43))
	g._prop(root,"Candles_1",Vector3(-0.8,0.04,0.45),1.0)


static func _trace(g,root: Node3D,kind: String) -> void:
	if kind=="TEETH":
		# A fallen piece of the door frame, low enough to step over.
		g._box(root,Vector3(0,0.04,0),Vector3(1.45,0.21,0.47),OAK,0.12)
		for j in 6:
			g._box(root,Vector3(j*0.11-0.32,0.15,0),Vector3(0.054,0.038,0.41),LINEN,0.12)
		for side in [-1,1]:
			g._box(root,Vector3(0.7*side,0.05,0.31*side),Vector3(0.48,0.09,0.1),OAK,0.46*side)
		return
	for j in 5:
		var pos := Vector3(0.2*(-1 if j%2 else 1),0.054,j*0.4-0.8)
		if kind=="ROOST":
			for n in 3:
				g._rock(root,pos+Vector3(sin(j+n)*0.24,0,cos(n)*0.24),Vector3(0.055,0.07,0.052),"372821")
		elif kind=="PAWS":
			g._rock(root,pos,Vector3(0.118,0.045,0.098),"483423")
			for n in 4:
				g._rock(root,pos+Vector3(0.083*n-0.124,0,-0.14+absf(n-1.5)*0.03),Vector3(0.038,0.04,0.045),"483423")
		elif kind=="BONES":
			for n in 4:
				g._box(root,pos+Vector3(0.055*n,0,0),Vector3(0.026,0.046,0.25),LINEN)
		else:
			g._box(root,pos,Vector3(0.22,0.065,0.56 if kind=="DRAG" else 0.28),"533926")
