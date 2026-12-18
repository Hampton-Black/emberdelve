shader_type spatial;
render_mode unshaded, cull_disabled;

#include "res://world/surroundings/distance.gdshaderinc"

uniform bool kit = false;

void fragment() {
	vec3 dir = normalize(vec3(-.52, .87, .25));
	float direct = max(dot(dir, n), 0.);
	float level = .32 + .38 * max(n.y, 0.) + .62 * direct;
	float shade = 1. + .13 * noise(pt.xz * 1.15 + pt.y * .4);
	vec3 tint = style < 1.5 ? vec3(.25, .23, .32)
		: (style < 2.5 ? vec3(.36, .29, .24) : vec3(.24, .34, .38));
	vec3 stone = pow(kit ? tint : COLOR.rgb, vec3(2.2)) * level * shade;
	if (style < 1.5) {
		stone = mix(stone, vec3(.007, .014, .047), smoothstep(0., 6., -pt.y) * .76);
		stone += vec3(.009, .024, .065) * exp(-.95 * abs(pt.y + 3.7)) * (.6 + noise(pt.xz * .22));
	} else if (style < 2.5) {
		stone *= .32 * (.48 + .52 * smoothstep(-1.7, .55, pt.y));
		stone = stone * vec3(.88, .93, 1.1) + vec3(.003, .002, .004);
	} else {
		stone *= vec3(.31, .36, .47);
		stone += vec3(.002, .025, .03) * exp(-3.9 * abs(pt.y + 1.15));
	}
	float edge = smoothstep(.25, .79, length((SCREEN_UV - .5) * vec2(1., 1.05)));
	ALBEDO = fade(stone * (1. - .68 * edge));
}
