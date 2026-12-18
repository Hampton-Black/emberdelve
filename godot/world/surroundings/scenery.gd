extends RefCounted

## Low-poly dressing from the matched art study. Each batch is a single
## unlit surface. Positions are absolute so removing one cell never shifts
## the texture, angle or silhouette of a neighbour.
const UP := Vector3.UP
const Z := Vector3.BACK
const WATER := -1.15
const SLATE := ["343347", "3c3b59", "4d4d67", "2e2a44", "454054"]
const EARTH := ["534138", "654b3d", "755039", "644836", "52443c", "695242"]
var rng := RandomNumberGenerator.new()
var st := SurfaceTool.new()
var empty := true


func _init() -> void:
	st.begin(Mesh.PRIMITIVE_TRIANGLES)


func finish() -> ArrayMesh:
	return st.commit() if not empty else null


## Atmosphere below the floor plane. The maximum horizontal reach of a
## formation is 1.5 units, including its irregular crown.
func scatter(cell: Vector2i, look: String) -> void:
	rng.seed = hash([look, cell, "crypt"])
	var p := Vector3(cell.x, 0, cell.y)
	match look:
		"ABYSS":
			if rng.randf() < .24:
				var t := p - UP * rng.randf_range(2.4, 6.7)
				rock(t, randf_in(.48, 1.04), 6., vary(choose(SLATE)), 6, .15, .66)
				rock(t + Vector3.RIGHT * .47 - UP * .7, .54, 6., vary(choose(SLATE)), 5)
			if rng.randf() < .45:
				rock(p - UP * randf_in(.55, 5.), randf_in(.009, .029), .035, Color("7794db"), 5)
		"BURIED_CRYPT":
			var mound := sin(p.x * .62) * .26 + cos(p.z * .84) * .18
			var t := p + UP * (mound + rng.randf_range(-1.08, -.81))
			rock(t, randf_in(.86, 1.1), 2.8, vary(choose(EARTH)), 7, .14, .82)
			if rng.randf() < .32:
				for i in 5:
					var v := t + Vector3(randf_in(-.43, .43), .11, randf_in(-.46, .46))
					rock(v, randf_in(.06, .25), .39, vary(choose(EARTH)), 6)
				tufts(t, .2, "706238")
		"SUNKEN_VAULT":
			var t := p + UP * (WATER + .012)
			if rng.randf() < .42:
				rock(t - UP * randf_in(.32, 1.63), randf_in(.4, .93), 2.6, vary("34686c"))
			if rng.randf() < .10:
				ring(t, randf_in(.14, .56), Color("488d95"))


## A hanging chain, roots or a submerged footing for selected exposed
## spans. The caller reserves the whole strip, including the far anchor.
func feature(key: Vector3i, look: String, normal: Vector3) -> void:
	rng.seed = hash([look, key, "feature"])
	var p := Vector3(key.x * .5, 0, key.y * .5)
	var tangent := normal.cross(UP)
	var angle := atan2(-tangent.z, tangent.x)
	match look:
		"ABYSS":
			var anchor := p + normal * .44 - UP * .33
			var end := p + normal * 4.6 - UP * rng.randf_range(1.4, 3.3)
			block(anchor, Vector3(.42, .38, .41), Color("474359"), angle)
			pillar(end - UP * 6., 6., .51, Color("514f6a"))
			chain(anchor + normal * .16, end - normal * .46)
		"BURIED_CRYPT":
			for i in 4:
				var here := p + normal * .43 + tangent * rng.randf_range(-.42, .42) - UP * .32
				var side := rng.randf_range(-.22, .22)
				for k in 7:
					var to := (
						here
						+ normal * rng.randf_range(.18, .42)
						+ tangent * side
						- UP * rng.randf_range(.01, .11)
					)
					beam(here, to, .12 - k * .014, Color("644737"), 6, .84)
					if k % 2 == 1:
						beam(
							here,
							here + tangent * .32 + normal * .14 - UP * .24,
							.065,
							Color("493126"),
							5,
							.1
						)
					here = to
			var base := p + normal * 3.7
			for k in 5:
				var b := base + tangent * (k - 2) * .66
				var layers := 5 - absi(k - 2)
				for row in layers:
					block(
						b + UP * (-.69 + row * .32),
						Vector3(.64, .30, .58),
						vary("827465"),
						angle,
						randf_in(-.04, .04)
					)
		"SUNKEN_VAULT":
			var t := p + normal * rng.randf_range(2.3, 4.5) + UP * (WATER + .012)
			var radius := rng.randf_range(.34, .55)
			block(t - UP * .32, Vector3(2.9 * radius, .78, 2.9 * radius), vary("3c5e68"))
			pillar(t - UP * .24, randf_in(1.45, 2.5), radius, vary("5a797b"))
			for i in 3:
				rock(
					t + Vector3(randf_in(-.4, .4), randf_in(-.1, .26), randf_in(-.4, .4)),
					radius * .78,
					.9,
					vary("425961")
				)
			for i in 2:
				ring(t, radius * 1.75 + i * .25, Color("58b2b8") * (1. - .2 * i))


func randf_in(a, b):
	return rng.randf_range(a, b)


func choose(a):
	return a[rng.randi() % a.size()]


func vary(c, v = .14):
	return Color(c) * randf_in(1. - v, 1. + v)


func tri(a, b, c, col):
	var normal = (b - a).cross(c - a).normalized()
	if normal == Vector3.ZERO:
		return
	empty = false
	st.set_normal(normal)
	st.set_color(col)
	st.add_vertex(a)
	st.add_vertex(b)
	st.add_vertex(c)


func quad(a, b, c, d, col):
	tri(a, b, c, col)
	tri(a, c, d, col)


func block(p, d, col, angle_y = 0., lean = 0.):
	var base = Basis(UP, angle_y) * Basis(Z, lean)
	var x = base.x * d.x * .5
	var y = base.y * d.y * .5
	var z = base.z * d.z * .5
	var a = p - x - z
	var b = p - x + z
	var c = p + x + z
	var e = p + x - z
	quad(a + y, b + y, c + y, e + y, col)
	quad(a - y, b - y, b + y, a + y, col)
	quad(b - y, c - y, c + y, b + y, col)
	quad(c - y, e - y, e + y, c + y, col)
	quad(e - y, a - y, a + y, e + y, col)
	quad(e - y, c - y, b - y, a - y, col)


# Hand-cut strata with an irregular bevel and a sloped crown.
func rock(p, r, h, col, sides = 7, skew = .22, ratio = .86):
	var spin = randf_in(0, TAU)
	var low = []
	var mid = []
	var top = []
	var slant = Vector3(randf_in(-.2, .2), 0, randf_in(-.2, .2)) * r
	var slope = randf_in(-.2, .2)
	var cap = min(h * .5, r * randf_in(.15, .55))
	for j in sides:
		var a = spin + TAU * (j + randf_in(-.12, .12)) / sides
		var radial = Vector3(cos(a), 0, sin(a)) * r * randf_in(1. - skew, 1. + skew)
		var grad = radial.x * slope
		low.append(p + radial * randf_in(.92, 1.16) - UP * h)
		mid.append(p + radial + UP * (grad - cap * randf_in(.65, 1.3)))
		top.append(p + slant + radial * ratio + UP * grad)
	for j in sides:
		var i = (j + 1) % sides
		quad(low[j], mid[j], mid[i], low[i], col * randf_in(.78, 1.05))
		quad(mid[j], top[j], top[i], mid[i], col * randf_in(.82, 1.08))
		tri(p + slant, top[i], top[j], col)


func beam(a, b, r, col, sides = 6, ratio = 1.):
	var ax = (b - a).normalized()
	var perp = ax.cross(Vector3(.24, .78, .45)).normalized()
	for j in sides:
		var u = perp.rotated(ax, TAU * j / sides) * r
		var v = perp.rotated(ax, TAU * (j + 1) / sides) * r
		quad(a + u, a + v, b + v * ratio, b + u * ratio, col)
		tri(b, b + u * ratio, b + v * ratio, col)


func pillar(p, h, r, col):
	var axis = UP
	var a = p + UP * h
	beam(p, a, r, col, 9, .93)
	for item in [[.04, 1.24, .12], [.16, 1.11, .09]]:
		var base = a - axis * item[0]
		beam(base, base - axis * item[2], r * item[1], col * 1.18, 9)
	if rng.randf() < .66:
		block(a + UP * .07, Vector3(r * 2.45, .18, r * 2.45), col * 1.02)
		block(a + UP * .179, Vector3(r * 2.16, .055, r * 2.16), col * 1.16)


func tufts(p, r, col):
	var tint = Color(col)
	for i in 8:
		var a = TAU * i / 8
		var v = Vector3(cos(a), 0, sin(a))
		var off = v.cross(UP) * r * .16
		var tip = p + v * randf_in(.4, 1.) * r + UP * r * randf_in(.5, 1.65)
		var joint = p.lerp(tip, .55) + UP * .09
		tri(p, joint + off, tip, tint)
		tri(tip, joint - off, p, tint * .63)


func ring(p, r, c):
	for j in 42:
		if rng.randf() < .29:
			continue
		var d = Vector3(cos(j * TAU / 42), 0, sin(j * TAU / 42))
		var e = Vector3(cos((j + 1) * TAU / 42), 0, sin((j + 1) * TAU / 42))
		var w = randf_in(.013, .032)
		quad(p + d * r, p + e * r, p + e * (r + w), p + d * (r + w), c)


func chain(start, end):
	var prev = start
	var lateral = (end - start).cross(UP).normalized()
	for j in 21:
		var u = (j + 1) / 21.
		var to = start.lerp(end, u) - UP * (sin(PI * u) * .92)
		var v = (to - prev).normalized()
		var side = lateral if j % 2 else lateral.cross(v)
		var before = (prev + to) * .5 + v * .158
		for k in 6:
			var a = (k + 1) * TAU / 6
			var after = (prev + to) * .5 + v * .158 * cos(a) + side * .072 * sin(a)
			beam(before, after, .023, Color("706777"), 4)
			before = after
		prev = to
