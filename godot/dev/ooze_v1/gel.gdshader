shader_type spatial;
render_mode cull_back, depth_draw_always;
uniform sampler2D background : hint_screen_texture, repeat_disable, filter_linear_mipmap;
uniform sampler2D scene_depth : hint_depth_texture, repeat_disable, filter_nearest;

void fragment() {
	// Reconstruct the changing slope when the body stretches or goes flat.
	vec3 facet = normalize(cross(dFdy(VERTEX), dFdx(VERTEX)));
	facet *= sign(dot(facet, VIEW));
	float bend = 1.0 - clamp(dot(facet, NORMAL), 0.0, 1.0);
	NORMAL = normalize(mix(NORMAL, facet, 0.31 + 0.69 * smoothstep(0.028, 0.20, bend)));
	float edge = pow(1.0 - clamp(dot(NORMAL, VIEW), 0.0, 1.0), 2.2);
	vec3 body = mix(vec3(0.105, 0.158, 0.193), vec3(0.31, 0.44, 0.49), edge);
	vec2 offset = NORMAL.xy * 0.011 * (1.0 - edge);
	vec2 sample_uv = SCREEN_UV - offset;
	float depth = texture(scene_depth, sample_uv).r;
	vec4 behind = INV_PROJECTION_MATRIX * vec4(sample_uv * 2.0 - 1.0, depth, 1.0);
	float thickness = max(0.0, VERTEX.z - behind.z / behind.w);
	float density = mix(0.30, 0.81, smoothstep(0.04, 0.53, thickness));
	density = mix(density, 0.98, edge);
	vec3 below = textureLod(background, sample_uv, min(1.6, thickness * 2.5)).rgb;
	EMISSION = below * (1.0 - density);
	ALBEDO = density * body;
	ROUGHNESS = 0.285;
	SPECULAR = 0.36;
}
