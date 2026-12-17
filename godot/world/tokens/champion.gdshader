shader_type spatial;

uniform sampler2D paint : source_color, filter_linear;
uniform float self_lit;

void fragment() {
	ALBEDO = texture(paint, UV).rgb;
	EMISSION = ALBEDO * self_lit;
}

void light() {
	// The party light is only 0.15 units above the crown. Compress each
	// channel before applying the paint so the silver streak stays distinct.
	vec3 incident = LIGHT_COLOR * (ATTENUATION / PI);
	vec3 softened = incident / (1.0 + incident / 1.65);
	// Wrap some of the overhead light around the brow and face.
	float facing = dot(NORMAL, LIGHT);
	float diffuse = mix(max(facing, 0.0), 0.5 + 0.5 * facing, 0.68);
	DIFFUSE_LIGHT += softened * diffuse;
}
