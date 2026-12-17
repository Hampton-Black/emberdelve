shader_type spatial;
render_mode depth_prepass_alpha;

uniform sampler2D albedo_texture : source_color, filter_linear, hint_default_white;
uniform vec4 tint : source_color = vec4(1.0);
uniform float roughness = 1.0;
uniform float ground_y;
uniform float fade;
varying float height;

void vertex() {
	height = (MODEL_MATRIX * vec4(VERTEX, 1.0)).y - ground_y;
}

void fragment() {
	ALBEDO = texture(albedo_texture, UV).rgb * tint.rgb;
	ROUGHNESS = roughness;
	ALPHA = IN_SHADOW_PASS ? 1.0 : 1.0 - fade * smoothstep(0.23, 0.48, height);
}
