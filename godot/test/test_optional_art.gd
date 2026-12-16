extends GutTest

const LINEUP := preload("res://dev/hero_lineup.gd")
const EXPECTED := ["rogue", "wizard", "cleric", "hobgoblin", "ogre"]


func test_optional_figures_use_the_available_kit() -> void:
	var full := DirAccess.dir_exists_absolute("res://premium/runtime")
	if OS.get_environment("EMBERDELVE_REQUIRE_PREMIUM") == "1":
		assert_true(full, "The full build requires the private submodule")
	for kind in EXPECTED:
		var spec := Token.model_spec(kind)
		var fallback := "skeleton" if kind in ["hobgoblin", "ogre"] else "fighter"
		var expected: String = Token.OPTIONAL_MODELS[kind].path if full else Token.MODELS[fallback].path
		assert_eq(spec.path, expected, kind)
		assert_true(ResourceLoader.exists(spec.path), kind)
		if full:
			assert_false(spec.has("tint"), kind)
	assert_eq(Token.has_large_clips(), full)
	assert_eq(ResourceLoader.exists(LINEUP.HOODED), full)
	for kind in Token.WEAPONS:
		assert_eq(ResourceLoader.exists(Token.WEAPONS[kind]), full, kind)


func test_every_lineup_slot_has_a_body_and_motion() -> void:
	for kind in LINEUP.CAST:
		var path := LINEUP.model_path(kind)
		assert_true(ResourceLoader.exists(path), path)
		if not ResourceLoader.exists(path):
			continue
		var body := (load(path) as PackedScene).instantiate() as Node3D
		var token := Token.new()
		var player := token._bind_clips(body, kind)
		for clip in ["idle", "walk", "attack-melee-right", "die"]:
			assert_true(player.has_animation(clip), kind + " " + clip)
		var equipped := Token.mount_weapon(body, kind)
		var available := Token.WEAPONS.has(kind) and ResourceLoader.exists(Token.WEAPONS[kind])
		assert_eq(equipped != null, available, kind)
		body.free()
		token.free()
