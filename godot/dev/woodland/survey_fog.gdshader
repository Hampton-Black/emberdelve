shader_type canvas_item;
render_mode unshaded;

// The surface texture carries the public outline (R), the local survey (G)
// and ribbons along the reported roads (B). Sight comes from the live terrain.
uniform sampler2D sight : filter_linear_mipmap, repeat_disable;
uniform sampler2D landscape : hint_screen_texture, filter_linear, repeat_disable;
uniform bool grey = false;
uniform float hex_width;
uniform vec4 map_rect;

float hash21(vec2 p) {
	vec3 v = fract(p.xyx * vec3(0.1031,0.1030,0.0973));
	v += dot(v, v.yzx+33.33);
	return fract((v.x+v.y)*v.z);
}

float noise(vec2 p) {
	vec2 i = floor(p);
	vec2 t = fract(p);
	t = t*t*(3.0-2.0*t);
	return mix(mix(hash21(i),hash21(i+vec2(1,0)),t.x),
		mix(hash21(i+vec2(0,1)),hash21(i+vec2(1,1)),t.x),t.y);
}

float cloud(vec2 p) {
	mat2 turn = mat2(vec2(1.73,1.12),vec2(-1.12,1.73));
	float result = 0.0;
	float weight = 0.52;
	for (int i=0; i<5; i++) {
		result += weight * noise(p);
		p = turn * p + 7.8;
		weight *= 0.5;
	}
	return result;
}

// Coordinates stay in hex widths as the camera pans and zooms. Two currents
// bend the edges of the banks. Higher wisps drift across them more slowly.
vec3 mist(vec2 p) {
	vec2 wind = vec2(-0.023,0.009)*TIME;
	vec2 current = vec2(noise(p*0.88+wind),noise(p*0.93-wind+23.6))-0.5;
	vec2 q = p*1.85+wind+current*0.68;
	vec2 curl = vec2(noise(q+wind*0.35),noise(q.yx-wind*0.55+8.5))-0.5;
	vec2 folds = q+curl*0.41;
	float bank = cloud(folds);
	// Light from the upper left picks out the folds above a darker layer.
	float light = bank-cloud(folds-vec2(0.085,0.13));
	float veil = cloud(p*4.3+current*1.9+curl*1.7+wind*0.55);
	float wisps = 1.0-smoothstep(0.0,0.26,abs(veil-0.62));
	float depth = smoothstep(0.06,0.94,mix(bank,veil,0.31)+0.22*light);
	vec3 fog = mix(vec3(0.16,0.265,0.31),vec3(0.49,0.615,0.645),depth);
	return fog + vec3(0.99,1.0,0.97)*(0.14*light+0.064*wisps);
}

void fragment() {
	vec2 uv = (UV - map_rect.xy) / map_rect.zw;
	float lod = log2(hex_width/96.0);
	vec3 backdrop = mix(vec3(0.07,0.13,0.15), vec3(0.18,0.27,0.28), 1.0-length(UV-0.5));
	float edge = smoothstep(0.10,0.88,textureLod(TEXTURE,uv,0.4).r);
	edge *= 1.0-step(0.5,max(abs(uv.x-0.5),abs(uv.y-0.5)));
	// A soft shadow around the entire playable footprint also clips the lower
	// detail mesh at the rim. The fog has no knowledge of internal hex edges.
	vec2 below = uv-vec2(0.0,0.016);
	float shadow = textureLod(TEXTURE,below,lod+4.0).r;
	shadow *= 1.0-smoothstep(0.49,0.525,max(abs(below.x-0.5),abs(below.y-0.5)));
	vec4 colour = vec4(backdrop * (1.0-0.65*shadow),1.0);
	// Terrain is already masked for undiscovered details. The ink, labels
	// and waypoint are drawn after this pass.
	vec3 ground = textureLod(landscape,SCREEN_UV,0.0).rgb;
	if (edge>0.0 && grey) {
		float local = textureLod(TEXTURE,uv,lod+4.6).g;
		float report = textureLod(TEXTURE,uv,lod+3.7).b;
		float cover = max(local,report*0.6);
		float seen = smoothstep(0.025,0.52,textureLod(sight,uv,1.35).r);
		// Keep the land sharp. Distant silhouettes have less contrast than
		// the area covered by the survey, even at the same zoom.
		float light = dot(ground,vec3(0.37,0.53,0.10));
		float value = (light-0.59)*mix(0.44,0.98,cover)+0.35+0.14*cover;
		vec3 stone = vec3(0.93,1.0,1.05)*clamp(value,0.13,0.59);
		colour = mix(colour,vec4(mix(stone,ground,seen),1.0),edge);
	} else if (edge>0.0) {
		vec2 p = uv / (TEXTURE_PIXEL_SIZE * hex_width);
		// Keep the boundary still. Only a survey or a sighting can thin the fog.
		vec3 chart = textureLod(TEXTURE,uv,lod+4.7).rgb;
		float local = smoothstep(0.03,0.93,chart.g);
		float road = smoothstep(0.02,0.55,textureLod(TEXTURE,uv,lod+3.7).b);
		float nearby = smoothstep(0.01,0.38,textureLod(sight,uv,lod+4.3).r);
		float seen = smoothstep(0.035,0.52,textureLod(sight,uv,1.55).r);
		float cover = max(nearby,max(local*0.84,road*0.36));
		vec3 clouds = mist(p)*(0.62+0.38*smoothstep(0.08,0.94,chart.r));
		// Leave a little green in the trees as they recede into the mist.
		float value = dot(ground,vec3(0.30,0.57,0.13));
		vec3 faded = mix(vec3(value)*vec3(0.88,0.97,1.0),ground,0.68);
		vec3 terrain = mix(clouds,faded,cover*0.81);
		float clear = seen*0.7 + 0.3*smoothstep(0.04,0.52,textureLod(sight,uv,lod+3.36).r);
		colour = mix(colour,vec4(mix(terrain,ground,clear),1.0),edge);
	}
	COLOR = colour;
}
