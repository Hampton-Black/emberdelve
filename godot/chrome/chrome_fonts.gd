class_name ChromeFonts
extends RefCounted

## The chrome's three faces (spec §5.2), all OFL, under godot/chrome/fonts/ with their licences.
##
## Cinzel 700 for names, labels and numbers; Alegreya italic for narration and Alegreya roman for
## what the player says; Alegreya Sans for everything else. Weights come from the variable fonts
## through FontVariation, and tracking from spacing_glyph, so no weight is a separate file the
## variable font already holds. Built once and shared: a FontVariation per label would rebuild
## the glyph cache per label.

const CINZEL := preload("res://chrome/fonts/Cinzel-Variable.ttf")
const ALEGREYA := preload("res://chrome/fonts/Alegreya-Variable.ttf")
const ALEGREYA_ITALIC := preload("res://chrome/fonts/Alegreya-Italic-Variable.ttf")
const SANS := preload("res://chrome/fonts/AlegreyaSans-Regular.ttf")
const SANS_MEDIUM := preload("res://chrome/fonts/AlegreyaSans-Medium.ttf")
const SANS_BOLD := preload("res://chrome/fonts/AlegreyaSans-Bold.ttf")

## OpenType's weight axis tag, "wght", as Godot numbers it.
const WGHT := 0x77676874

static var _cache := {}


## Cinzel at 700, tracked by `tracking_em` of its size (the spec gives 0.1–0.3 em).
static func label(size: int, tracking_em := 0.12) -> FontVariation:
	return _variation("label:%d:%s" % [size, tracking_em], CINZEL, 700,
		roundi(size * tracking_em))


## Alegreya italic at 500: the narrator.
static func narration() -> FontVariation:
	return _variation("narration", ALEGREYA_ITALIC, 500, 0)


## Alegreya roman at 400: what the player types or says.
static func voice() -> FontVariation:
	return _variation("voice", ALEGREYA, 400, 0)


## Alegreya Sans: every other piece of UI copy. 400, 500 or 700.
static func ui(weight := 400) -> Font:
	match weight:
		500:
			return SANS_MEDIUM
		700:
			return SANS_BOLD
		_:
			return SANS


static func _variation(key: String, base: Font, weight: int, spacing: int) -> FontVariation:
	if _cache.has(key):
		return _cache[key]
	var font := FontVariation.new()
	font.base_font = base
	font.variation_opentype = {WGHT: weight}
	font.spacing_glyph = spacing
	_cache[key] = font
	return font
