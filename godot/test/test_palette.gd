extends GutTest

## The chrome's colours and faces come from one place (spec §5.1, §5.2, emberdelve-chr.1).


func test_spec_sizes_scale_from_1600_to_the_1920_base() -> void:
	assert_eq(Palette.px(10), 12)
	assert_eq(Palette.px(28), 34)


func test_hostiles_speak_in_violet() -> void:
	assert_eq(Palette.HOSTILE_VOICE, Color("c3b1dc"))


func test_the_faces_load() -> void:
	assert_not_null(ChromeFonts.label(14).base_font, "Cinzel")
	assert_not_null(ChromeFonts.narration().base_font, "Alegreya italic")
	assert_not_null(ChromeFonts.voice().base_font, "Alegreya")
	assert_not_null(ChromeFonts.ui(700), "Alegreya Sans bold")


func test_one_variation_is_shared_per_size() -> void:
	assert_same(ChromeFonts.label(14), ChromeFonts.label(14))


## No chrome script writes a hex of its own: a role is named in Palette or it is not drawn.
func test_no_colour_literals_outside_the_palette() -> void:
	var dir := DirAccess.open("res://chrome")
	var literal := RegEx.create_from_string("Color\\(\"[0-9a-fA-F]{6,8}\"\\)|Color\\([0-9.]+,")
	var offenders := PackedStringArray()
	for file in dir.get_files():
		if not file.ends_with(".gd") or file == "palette.gd":
			continue
		var source := FileAccess.get_file_as_string("res://chrome/" + file)
		if literal.search(source) != null:
			offenders.append(file)
	assert_eq(offenders, PackedStringArray(), "colour literals in %s" % ", ".join(offenders))
