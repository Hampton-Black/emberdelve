extends PanelContainer

## The door tag (spec §6.2): hover a doorway and a small teal plate over its lintel says which way
## it goes. "NORTH DOOR" over "to The Long Gallery · click to cross"; the way out reads "THE WAY
## OUT" over "leaving ends the delve". It follows the world's report of what the pointer is on
## and changes nothing about picking (ADR-0011): a click still goes where it went.

const CROSS := "click to cross"
const WAY_OUT := "THE WAY OUT"
const ENDS_IT := "leaving ends the delve"
## A room never stood in has a name the party has not learned.
const UNSEEN := "somewhere unseen"

var _exit_id := ""
var _title: Label
var _caption: Label


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	visible = false
	var plate := StyleBoxFlat.new()
	plate.bg_color = Palette.fade(Palette.GROUND, 0.86)
	plate.border_color = Palette.fade(Palette.EXIT, 0.6)
	plate.set_border_width_all(1)
	plate.set_corner_radius_all(2)
	plate.content_margin_left = Palette.px(10)
	plate.content_margin_right = Palette.px(10)
	plate.content_margin_top = Palette.px(5)
	plate.content_margin_bottom = Palette.px(6)
	add_theme_stylebox_override("panel", plate)
	var col := VBoxContainer.new()
	col.name = "Column"
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_theme_constant_override("separation", Palette.px(2))
	add_child(col)
	_title = Label.new()
	_title.name = "Title"
	_title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_title.add_theme_font_override("font", ChromeFonts.label(Palette.px(12), 0.24))
	_title.add_theme_font_size_override("font_size", Palette.px(12))
	_title.add_theme_color_override("font_color", Palette.EXIT)
	col.add_child(_title)
	_caption = Label.new()
	_caption.name = "Caption"
	_caption.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_caption.add_theme_font_override("font", ChromeFonts.ui())
	_caption.add_theme_font_size_override("font_size", Palette.px(12))
	_caption.add_theme_color_override("font_color", Palette.INK)
	col.add_child(_caption)
	Table.scene_changed.connect(func() -> void: show_for(""))
	Table.combat_changed.connect(func() -> void:
		if Table.combat_beat != null:
			show_for(""))


## The words for one exit, apart from the node so they can be tested.
static func words(exit: Dictionary) -> Dictionary:
	if bool(exit.get("wayOut", false)):
		return {"title": WAY_OUT, "caption": ENDS_IT}
	var to := Table.room_by_id(String(exit.get("toRoomId", "")))
	# A room the server has not named arrives as null, not as a missing key, and String(null)
	# is an error rather than "".
	var named: Variant = to.get("name")
	var where: String = String(named) if named != null and bool(to.get("visited", false)) else UNSEEN
	if where.is_empty():
		where = UNSEEN
	var facing := String(exit.get("direction", "")).to_upper()
	var title := "%s DOOR" % facing if not facing.is_empty() else "DOOR"
	if Table.prop(String(exit.get("id", ""))).get("whiteMarks", false):
		title += " · WHITE STRIPES"
	return {"title": title, "caption": "to %s · %s" % [where, CROSS]}


## Show the tag for this exit, or hide it for "".
func show_for(exit_id: String, at := Vector2.ZERO) -> void:
	_exit_id = exit_id
	var exit := Table.exit_by_id(exit_id) if not exit_id.is_empty() else {}
	if exit.is_empty() or Table.combat_beat != null:
		_exit_id = ""
		visible = false
		set_process(false)
		return
	var said := words(exit)
	_title.text = said["title"]
	_caption.text = said["caption"]
	visible = true
	reset_size()
	_place(at)
	set_process(true)


## Centred on the doorway's lintel, sitting just above it.
func _place(at: Vector2) -> void:
	position = (at - Vector2(size.x * 0.5, size.y + Palette.px(6))).round()


## The camera can turn under a held hover; the tag follows the door, not the pointer.
func _process(_delta: float) -> void:
	var world := _world()
	if world != null and not _exit_id.is_empty():
		_place(world.door_screen_point(_exit_id))


func _world() -> Node:
	return get_node_or_null("%WorldView/SubViewport/World")


func shown_exit() -> String:
	return _exit_id
