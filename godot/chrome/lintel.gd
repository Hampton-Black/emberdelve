extends HBoxContainer

## The lintel line, top left, in every mode (spec §6.1): where you are, what you came for, and
## how much light you carry. Reads Table; holds no facts of its own (invariant #3).
##
## The room's name is the server's (`RoomView.name`, emberdelve-eql), so a generated room reads
## as itself and the line changes on a crossing. The objective line is a client caption switched
## on `holdingObjective`; the objective's name reaches the client only in the ending report, and
## every site's objective is the reliquary. In combat the objective line drops and the location
## and the meter stay.

const LightMeter := preload("res://chrome/light_meter.gd")

const SEEKING := "The reliquary lies somewhere below."
const CARRYING := "You carry the reliquary. The way out is behind you."

var _location: Label
var _objective: Label
var _diamond: ChromeDiamond
var _meter: Control


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	add_theme_constant_override("separation", Palette.px(18))
	_build()
	Table.scene_changed.connect(_refresh)
	Table.combat_changed.connect(_refresh)
	_refresh()


func _build() -> void:
	var text := VBoxContainer.new()
	text.name = "Text"
	text.mouse_filter = MOUSE_FILTER_IGNORE
	text.add_theme_constant_override("separation", Palette.px(4))
	add_child(text)

	_location = Label.new()
	_location.name = "Location"
	_location.mouse_filter = MOUSE_FILTER_IGNORE
	_location.add_theme_font_override("font", ChromeFonts.label(Palette.px(17), 0.24))
	_location.add_theme_font_size_override("font_size", Palette.px(17))
	_location.add_theme_color_override("font_color", Palette.LABEL)
	_location.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	text.add_child(_location)

	var line := HBoxContainer.new()
	line.name = "ObjectiveLine"
	line.mouse_filter = MOUSE_FILTER_IGNORE
	line.add_theme_constant_override("separation", Palette.px(6))
	text.add_child(line)

	_diamond = ChromeDiamond.new(Palette.px(8), Palette.EMBER)
	_diamond.name = "Diamond"
	line.add_child(_diamond)

	_objective = Label.new()
	_objective.name = "Objective"
	_objective.mouse_filter = MOUSE_FILTER_IGNORE
	_objective.add_theme_font_override("font", ChromeFonts.narration())
	_objective.add_theme_font_size_override("font_size", Palette.px(16))
	_objective.add_theme_color_override("font_color", Palette.INK)
	_objective.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	line.add_child(_objective)

	var divider := ColorRect.new()
	divider.name = "Divider"
	divider.mouse_filter = MOUSE_FILTER_IGNORE
	divider.color = Palette.fade(Palette.GOLD, 0.3)
	divider.custom_minimum_size = Vector2(1, Palette.px(38))
	divider.size_flags_vertical = SIZE_SHRINK_BEGIN
	add_child(divider)

	_meter = LightMeter.new()
	_meter.name = "LightMeter"
	add_child(_meter)


## "THE LONG GALLERY": the room the party stands in, by the server's own name for it.
func location_text() -> String:
	# A room the server has not named arrives as null, not as a missing key.
	var room_name: Variant = Table.room().get("name")
	return "" if room_name == null else String(room_name).to_upper()


func objective_text() -> String:
	return CARRYING if bool(Table.scene.get("holdingObjective", false)) else SEEKING


func _refresh() -> void:
	visible = not Table.scene.is_empty()
	_location.text = location_text()
	_objective.text = objective_text()
	var outside: bool = Table.room().get("floorType") == "GRASS"
	_objective.get_parent().visible = not outside and Table.combat_beat == null
	_meter.visible = not outside
	$Divider.visible = not outside
