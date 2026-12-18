varying vec3 pt;
varying vec3 n;
const vec3 HAZE = vec3(0.0006, 0.0007, 0.001);
uniform float brightness = 0.5;
uniform float style;
uniform vec4 floors[5];
uniform int count;
uniform int active_floor = -1;

void vertex() {
	pt = (MODEL_MATRIX * vec4(VERTEX, 1.)).xyz;
	n = normalize(MODEL_NORMAL_MATRIX * NORMAL);
}

float noise(vec2 p) {
	vec2 i = floor(p);
	vec2 f = fract(p);
	f = f * f * (3. - 2. * f);
	vec4 a = fract(sin(vec4(0., 1., 73., 74.) + dot(i, vec2(1., 73.))) * 4368.54);
	return mix(mix(a.x, a.y, f.x), mix(a.z, a.w, f.x), f.y);
}

// No light nodes. Reduce even reflected highlights around other rooms,
// whether visited or black. Every surface reaches the same haze at 8 units.
vec3 fade(vec3 colour) {
	float here = 100.;
	float others = 100.;
	for (int i = 0; i < count; i++) {
		vec2 delta = abs(pt.xz - floors[i].xy) - floors[i].zw;
		float d = length(max(vec2(0.), delta));
		if (i == active_floor) {
			here = d;
		} else {
			others = min(others, d);
		}
	}
	float falloff = 1. - smoothstep(0., 8., min(here, others));
	float exposure = mix(.075, 1., smoothstep(-.5, 3., others - here));
	vec3 muted = min(colour, vec3(.058, .065, .085));
	return mix(HAZE, muted * exposure, falloff) * brightness;
}
