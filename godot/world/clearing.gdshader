shader_type spatial;

uniform vec2 extent;
varying vec2 point;

void vertex() {
	point = (MODEL_MATRIX * vec4(VERTEX, 1.)).xz;
}

float grain(vec2 cell) {
	vec3 p = fract(cell.xyx * vec3(.1031, .1030, .0973));
	p += dot(p, p.yzx + 33.33);
	return fract((p.x + p.y) * p.z);
}

float patch(vec2 p) {
	vec2 i = floor(p);
	vec2 f = smoothstep(vec2(0.), vec2(1.), fract(p));
	return mix(mix(grain(i), grain(i + vec2(1., 0.)), f.x),
		mix(grain(i + vec2(0., 1.)), grain(i + 1.), f.x), f.y);
}

void fragment() {
	vec2 inset = extent - abs(point);
	float edge = min(inset.x, inset.y);
	float moss = patch(point * 1.5) * .65 + patch(point * 4.0) * .35;
	float flecks = grain(floor(point * 19.));
	vec3 grass = mix(vec3(.044, .105, .061), vec3(.235, .312, .082), moss);
	vec3 soil = mix(vec3(.135, .083, .044), vec3(.366, .245, .121), moss);
	// A worn central patch breaks up before it reaches the thicket.
	float bare = 1. - smoothstep(.4, 1.35, length((point + vec2(sin(point.y), 0.)) / extent)
		+ .95 * (moss - .44));
	vec3 tint = mix(grass, soil, bare * smoothstep(.22, 1.7, edge));
	tint *= (.33 + .67 * smoothstep(-.25, 1.15, edge)) * (.88 + flecks * .2);
	vec2 grid = abs(fract(point + extent + .5) - .5);
	float line = 1. - smoothstep(.004, .018, min(grid.x, grid.y));
	float stitch = 1. - smoothstep(.045, .065, max(grid.x, grid.y));
	ALBEDO = mix(tint, vec3(.58, .55, .34), line * (.14 + stitch * .45) * step(0., edge));
	ROUGHNESS = 1.;
}
