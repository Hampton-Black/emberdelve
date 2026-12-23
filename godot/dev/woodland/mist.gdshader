shader_type spatial;
render_mode cull_disabled;

// The server supplies explored and current sight. Soft edges only affect presentation.
uniform sampler2D sight : filter_linear_mipmap, repeat_disable;
uniform vec2 extent;
uniform vec3 focus;
uniform bool foliage = false;
uniform bool fade_tree = false;
uniform bool river = false;
uniform vec4 lake = vec4(0.0);
varying vec3 world;
varying flat vec3 root;

void vertex() {
	world = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz;
	root = vec3(MODEL_MATRIX[3].x, INSTANCE_CUSTOM.r, MODEL_MATRIX[3].z);
}

void fragment() {
	vec2 uv = (world.xz + vec2(0.5)) / extent;
	float light = textureLod(sight, uv, 0.7).r;
	float veil = 1.0 - smoothstep(0.04, 0.93, light);
	vec3 tone = COLOR.rgb;
	if (river) {
		if (lake.w > 0.0) {
			// Fade the distant water into the mist beyond the playable shore.
			float reach = (dot(world.xz,lake.xy)-lake.z)/lake.w;
			veil = mix(veil,0.52+0.48*smoothstep(0.45,1.1,reach),smoothstep(0.31,0.49,reach));
		}
		float wave = sin(world.x*3.0+TIME*1.4+sin(world.z*21.0)) + cos(world.z*27.0+TIME);
		tone = mix(vec3(0.027,0.25,0.31), vec3(0.26,0.69,0.72), smoothstep(1.81,2.0,wave));
	} else if (foliage) {
		// Clear a sightline to the figure. The visibility texture never changes with the camera.
		vec3 ray = normalize(CAMERA_POSITION_WORLD-focus);
		vec3 p = world-focus;
		float along = dot(p,ray);
		float gap = length(p-ray*along);
		float coverage = along>0.0 && gap<1.75 ? 0.20+gap*gap*0.17 : 1.0;
		if (fade_tree) {
			// All tiers of a tree share the same footprint. Fade the whole crown together.
			vec2 axis = normalize(ray.xz);
			vec2 delta = root.xz-focus.xz;
			float depth = dot(delta,axis);
			float side = abs(dot(delta,vec2(axis.y,-axis.x)));
			float rise = focus.y-root.y+depth*ray.y/max(0.01,length(ray.xz));
			coverage = 0.10+0.9*max(smoothstep(1.45,2.65,side),smoothstep(4.7,6.1,rise));
			if (depth < 0.0 || length(ray.xz)<0.25) coverage = 1.0;
		}
		if (coverage<1.0 && fract(dot(floor(FRAGCOORD.xy),vec2(0.25,0.5)))>coverage) {
			discard;
		}
	} else {
		tone = mix(tone,vec3(0.225,0.191,0.143),smoothstep(0.12,0.34,1.0-COLOR.a));
	}
	float drift = sin(world.x*0.63 + TIME*0.2 + cos(world.z*0.43)) * 0.027;
	ALBEDO = mix(tone, vec3(0.072,0.128,0.145), veil*0.85);
	EMISSION = vec3(0.42,0.63,0.70)*veil*(0.20+drift);
	ROUGHNESS = river ? 0.32 : 0.96;
}
