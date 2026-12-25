@tool
extends RefCounted

## The same two brush strokes on the flagstone and the rounded lid of the kit chest.
## A surface detail only. The door and the chest keep their usual pick volumes.
static func paint(lid := false, here := true) -> MeshInstance3D:
	var white := StandardMaterial3D.new()
	white.albedo_color = Color("fff8e7")
	white.roughness = 1.0
	white.cull_mode = BaseMaterial3D.CULL_DISABLED
	# Keep the pale pigment legible on an unlit threshold without casting light.
	white.emission_enabled = true
	white.emission = Color("fff8e7")
	white.emission_energy_multiplier = 0.21 if here else 0.015

	var mesh := ImmediateMesh.new()
	for side in [-1, 1]:
		mesh.surface_begin(Mesh.PRIMITIVE_TRIANGLE_STRIP, white)
		# Vary the pressure of the brush and stagger the ends.
		for sample: Vector2 in [Vector2(-1, 0.27), Vector2(-0.93, 0.86), Vector2(-0.62, 0.76),
				Vector2(-0.45, 1), Vector2(-0.39, 0.82), Vector2(0, 0.95), Vector2(0.45, 0.89),
				Vector2(0.72, 0.62), Vector2(0.79, 0.78), Vector2(1, 0.17)]:
			var t: float = sample.x + side * 0.06
			for edge in [-1, 1]:
				var x: float = side * 0.155 + t * 0.12 + edge * 0.07 * sample.y
				var point := Vector3(x, 0.009, t * 0.30)
				if lid:
					# Follow the flat crown and sloped shoulders between the iron bands.
					var z: float = t * 0.175
					var y := 0.603 - maxf(0.0, absf(z) - 0.075) * 0.68
					point = Vector3(x * 0.54, y, z - 0.014)
				mesh.surface_set_normal(Vector3.UP)
				mesh.surface_add_vertex(point)
		mesh.surface_end()
	var paint_mesh := MeshInstance3D.new()
	paint_mesh.name = "WhiteMarks"
	paint_mesh.mesh = mesh
	paint_mesh.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	return paint_mesh
