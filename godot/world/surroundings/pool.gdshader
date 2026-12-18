shader_type spatial;
render_mode unshaded, cull_disabled;

#include "res://world/surroundings/distance.gdshaderinc"

uniform sampler2D depthtex : hint_depth_texture, filter_nearest, repeat_disable;
uniform sampler2D screen : hint_screen_texture, repeat_disable, filter_linear_mipmap;

float view_depth(vec2 coord, mat4 inverse_projection) {
	float d = textureLod(depthtex, coord, 0.).r;
	vec4 hit = inverse_projection * vec4(coord * 2. - 1., d, 1.);
	return hit.z / hit.w;
}

void fragment() {
	float longwave = noise(pt.xz * vec2(.56, 1.3));
	float w = noise(pt.xz * vec2(2.1, 15.) + longwave * 2.);
	float ripple_noise = noise(pt.xz * vec2(.43, 4.) + longwave * 2.);
	float wave = .6 * w + .4 * ripple_noise;
	float gap = max(0., VERTEX.z - view_depth(SCREEN_UV, INV_PROJECTION_MATRIX));
	vec3 under = textureLod(screen, SCREEN_UV + vec2(.007, .002) * (w - .5), 1.2).rgb;
	float bright = smoothstep(.68, .91, wave);
	vec3 water = vec3(.002, .040, .055) + vec3(.003, .037, .041) * longwave;
	water += vec3(.003, .027, .030) * wave + vec3(.085, .15, .15) * bright;
	water = mix(water, under * vec3(.45, .79, .88), .66 * exp(-gap * .72));
	float fringe = 1. - smoothstep(.03, .14, gap);
	float ripple = 1. - smoothstep(.005, .044, abs(gap - .18 - .12 * w));
	water += vec3(.035, .17, .155) * (fringe + ripple * .3);

	// Only reflect what this viewport has drawn. At the screen edge or
	// beyond a short ray, keep the ripples instead of sampling offscreen.
	vec3 reflected = normalize(reflect(-VIEW, mat3(VIEW_MATRIX) * vec3(0., 1., 0.)));
	vec3 sample_pos = VERTEX;
	for (int j = 0; j < 32; j++) {
		sample_pos += reflected * .18;
		vec4 projected = PROJECTION_MATRIX * vec4(sample_pos, 1.);
		if (projected.w <= 0.) break;
		vec2 coord = projected.xy / projected.w * .5 + .5 + vec2(.004, .007) * (wave - .48);
		if (min(coord.x, coord.y) < .005 || max(coord.x, coord.y) > .995) break;
		float diff = view_depth(coord, INV_PROJECTION_MATRIX) - sample_pos.z;
		if (diff > 0. && diff < .4) {
			vec3 mirror = textureLod(screen, coord, 1. + float(j) * .07).rgb;
			water = mix(water, mirror * vec3(.53, .82, .85), .60 * (1. - float(j) / 32.));
			break;
		}
	}
	float edge = smoothstep(.23, .77, length((SCREEN_UV - .5) * vec2(1., 1.05)));
	ALBEDO = fade(water * .57 * (1. - .7 * edge));
	ALPHA = 1.;
}
