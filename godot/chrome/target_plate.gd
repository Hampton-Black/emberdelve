extends PanelContainer

## The target plate (spec §6.7): hover a creature you could strike and a small filigree plate
## over its head names it, prints its armour class and draws its hit points as an allegiance bar.
## The AC is the wire's (Table.ac_of, emberdelve-chr.3); nothing here derives one. The weapon line
## ("Longsword +5 · 1d8 + 3") waits for the attack's numbers on the wire (emberdelve-chr.23).
## It follows the world's report of what the pointer is on and changes nothing about picking.

const WIDTH := 150

var _entity_id := ""
var _name: Label
var _ac: Label
var _fill: ColorRect


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	visible = false
	var plate := StyleBoxFlat.new()
	plate.bg_color = Palette.fade(Palette.GROUND, 0.9)
	plate.border_color = Palette.fade(Palette.GOLD, 0.7)
	plate.set_border_width_all(1)
	plate.set_corner_radius_all(2)
	plate.content_margin_left = Palette.px(10)
	plate.content_margin_right = Palette.px(10)
	plate.content_margin_top = Palette.px(6)
	plate.content_margin_bottom = Palette.px(7)
	add_theme_stylebox_override("panel", plate)
	custom_minimum_size.x = Palette.px(WIDTH)
	var col := VBoxContainer.new()
	col.name = "Column"
	col.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_theme_constant_override("separation", Palette.px(4))
	add_child(col)
	var row := HBoxContainer.new()
	row.name = "Row"
	row.mouse_filter = MOUSE_FILTER_IGNORE
	row.add_theme_constant_override("separation", Palette.px(10))
	col.add_child(row)
	_name = Label.new()
	_name.name = "Name"
	_name.uppercase = true
	_name.size_flags_horizontal = SIZE_EXPAND_FILL
	_name.add_theme_font_override("font", ChromeFonts.label(Palette.px(12), 0.12))
	_name.add_theme_font_size_override("font_size", Palette.px(12))
	_name.add_theme_color_override("font_color", Palette.THEIRS_TEXT)
	row.add_child(_name)
	_ac = Label.new()
	_ac.name = "Ac"
	_ac.add_theme_font_override("font", ChromeFonts.ui(500))
	_ac.add_theme_font_size_override("font_size", Palette.px(12))
	_ac.add_theme_color_override("font_color", Palette.LIGHT_INK)
	row.add_child(_ac)
	var back := ColorRect.new()
	back.name = "HpBack"
	back.color = Palette.TRACK
	back.custom_minimum_size = Vector2(0, Palette.px(4))
	back.mouse_filter = MOUSE_FILTER_IGNORE
	col.add_child(back)
	_fill = ColorRect.new()
	_fill.name = "HpFill"
	_fill.mouse_filter = MOUSE_FILTER_IGNORE
	_fill.set_anchors_and_offsets_preset(PRESET_LEFT_WIDE)
	back.add_child(_fill)
	Table.scene_changed.connect(_refill)
	Table.combat_changed.connect(_refill)


## Show the plate for this creature, or hide it for "".
func show_for(entity_id: String, at := Vector2.ZERO) -> void:
	_entity_id = entity_id
	_refill()
	if visible:
		_place(at)


func _refill() -> void:
	var body := Table.entity(_entity_id) if not _entity_id.is_empty() else {}
	var view = Table.combat_beat["view"] if Table.combat_beat != null else {}
	var active := Table.entity(String(view.get("activeId", ""))) if view is Dictionary else {}
	var ours := not active.is_empty() and bool(active.get("isPlayerControlled", false))
	# Only while there is something to aim: the party's turn, a living creature.
	if body.is_empty() or not ours or int(body.get("hp", 0)) <= 0:
		_entity_id = ""
		visible = false
		set_process(false)
		return
	var yours := bool(body.get("isPlayerControlled", false))
	_name.text = String(body.get("name", ""))
	_name.add_theme_color_override("font_color", Palette.ACTIVE if yours else Palette.THEIRS_TEXT)
	var ac := Table.ac_of(_entity_id)
	_ac.text = "AC %d" % ac if ac > 0 else ""
	# Colour is allegiance and length is hit points, as on the cards.
	_fill.color = Palette.YOURS if yours else Palette.THEIRS
	_fill.anchor_right = clampf(float(body.get("hp", 0)) / float(maxi(int(body.get("maxHp", 1)), 1)),
		0.0, 1.0)
	_fill.offset_right = 0.0
	visible = true
	reset_size()
	set_process(true)


## Centred over the creature's head, sitting just above it.
func _place(at: Vector2) -> void:
	position = (at - Vector2(size.x * 0.5, size.y + Palette.px(8))).round()


## The camera can turn under a held hover; the plate follows the creature, not the pointer.
func _process(_delta: float) -> void:
	var world := get_node_or_null("%WorldView/SubViewport/World")
	if world != null and not _entity_id.is_empty():
		_place(world.entity_screen_point(_entity_id))


func shown_entity() -> String:
	return _entity_id
