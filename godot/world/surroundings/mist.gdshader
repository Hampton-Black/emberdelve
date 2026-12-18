shader_type spatial;
render_mode unshaded, cull_disabled;

#include "res://world/surroundings/distance.gdshaderinc"

void fragment() {
	vec2 uv = pt.xz;
	float s = noise(uv * .19) + .34 * noise(uv * .5) + .11 * noise(uv * 1.1);
	vec3 sky = vec3(.005, .009, .028) + vec3(.012, .023, .07) * s * s;
	if (style > 1.5) {
		sky = vec3(.015, .009, .006);
	}
	ALBEDO = fade(sky * .60);
}
