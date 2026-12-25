extends VBoxContainer

## The party, top left under the lintel (spec §6.2, §6.7). Two dresses, set by Chrome:
##
## - **Veil:** each member's ring, hit points as its arc, with the name beside it.
## - **Filigree** (a fight): the same member on a framed plate: a gold portrait ring, lit on their
##   turn, the name and class, an HP bar with the numbers printed on it, and the armour class in a
##   small shield.
##
## In the Vale the ring keeps its numbers beside it. The space below belongs to the clue card.
## In rooms the party's empty places stack below as dashed rings. Table supplies the member in
## both worlds and the current armour class in a fight.

## The party has three places; the delve fills one (spec §6.2).
const PLACES := 3
const YOURS := Palette.YOURS
## The class each pregen plays, until the wire carries it (spec §6.7). Keyed by entity kind.
const CLASSES := {"fighter": "Fighter", "rogue": "Rogue", "cleric": "Cleric", "wizard": "Wizard"}
## The plate's width at the 1920 base (236 at 1600).
const PLATE_WIDTH := 283

var travelling := false
var _framed := false


func hp_fraction(hp: int, max_hp: int) -> float:
	return clampf(float(hp) / float(maxi(max_hp, 1)), 0.0, 1.0)


static func class_of(kind: String) -> String:
	return String(CLASSES.get(kind, kind.capitalize()))


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	add_theme_constant_override("separation", Palette.px(14))
	_build()
	if travelling:
		Table.woodland_changed.connect(_refresh.unbind(1))
	else:
		Table.scene_changed.connect(_refresh)
		Table.combat_changed.connect(_refresh)
	dress(false)


func _party() -> Array:
	if travelling:
		return Table.woodland.get("members", [])
	var out: Array = []
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			out.append(e)
	return out


func _ignore(node: Control) -> void:
	node.mouse_filter = MOUSE_FILTER_IGNORE


func _label(node_name: String, font: Font, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	_ignore(l)
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	l.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	return l


func _build() -> void:
	var plate := FiligreePanel.new()
	plate.name = "Plate"
	_ignore(plate)
	plate.size_flags_horizontal = SIZE_SHRINK_BEGIN
	add_child(plate)

	var row := HBoxContainer.new()
	row.name = "Member"
	_ignore(row)
	row.add_theme_constant_override("separation", Palette.px(14))
	plate.add_child(row)

	var ring := PartyRing.new(Palette.px(60))
	ring.name = "Portrait"
	ring.size_flags_vertical = SIZE_SHRINK_CENTER
	row.add_child(ring)

	var col := VBoxContainer.new()
	col.name = "Col"
	_ignore(col)
	col.size_flags_vertical = SIZE_SHRINK_CENTER
	col.size_flags_horizontal = SIZE_EXPAND_FILL
	col.add_theme_constant_override("separation", Palette.px(5))
	row.add_child(col)

	var head := HBoxContainer.new()
	head.name = "Head"
	_ignore(head)
	col.add_child(head)
	var name_l := _label("Name", ChromeFonts.label(Palette.px(13), 0.12), Palette.px(13),
		Palette.LABEL)
	name_l.uppercase = true
	name_l.size_flags_horizontal = SIZE_EXPAND_FILL
	head.add_child(name_l)
	if travelling:
		col.add_child(_label("TravelStats", ChromeFonts.ui(700), Palette.px(17), Palette.LIGHT_INK))
		return
	head.add_child(_label("Class", ChromeFonts.ui(), Palette.px(11), Palette.MUTED))

	var stats := HBoxContainer.new()
	stats.name = "Stats"
	_ignore(stats)
	stats.add_theme_constant_override("separation", Palette.px(10))
	col.add_child(stats)

	var track := ColorRect.new()
	track.name = "HpBack"
	_ignore(track)
	track.color = Palette.TRACK
	track.custom_minimum_size = Vector2(Palette.px(150), Palette.px(12))
	track.size_flags_vertical = SIZE_SHRINK_CENTER
	stats.add_child(track)

	var fill := ColorRect.new()
	fill.name = "HpFill"
	_ignore(fill)
	fill.color = YOURS
	fill.set_anchors_and_offsets_preset(Control.PRESET_LEFT_WIDE)
	fill.anchor_right = 1.0
	fill.offset_right = 0.0
	track.add_child(fill)

	var hp := _label("Hp", ChromeFonts.label(Palette.px(9), 0.08), Palette.px(9), Palette.LIGHT_INK)
	hp.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	hp.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	hp.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	track.add_child(hp)

	var shield := ArmourShield.new(Vector2(Palette.px(22), Palette.px(24)))
	shield.name = "Shield"
	stats.add_child(shield)
	var ac := _label("Ac", ChromeFonts.label(Palette.px(11), 0.0), Palette.px(11), Palette.LABEL)
	ac.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	ac.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	ac.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	shield.add_child(ac)

	for i in PLACES - 1:
		var place := PartyRing.new(Palette.px(52))
		place.name = "Empty%d" % i
		place.empty = true
		place.size_flags_horizontal = SIZE_SHRINK_BEGIN
		add_child(place)


## Veil (false) or filigree (true). Chrome decides which; the badge only wears it.
func dress(framed: bool) -> void:
	_framed = framed
	var plate: FiligreePanel = $Plate
	plate.framed = framed
	plate.custom_minimum_size = Vector2(Palette.px(PLATE_WIDTH), 0) if framed else Vector2.ZERO
	var ring: PartyRing = $Plate/Member/Portrait
	ring.portrait = framed
	ring.custom_minimum_size = Vector2.ONE * Palette.px(46 if framed else 60)
	if not travelling:
		$Plate/Member/Col/Head/Class.visible = framed
		$Plate/Member/Col/Stats.visible = framed
	_refresh()


func is_framed() -> bool:
	return _framed


func _refresh() -> void:
	var party := _party()
	visible = not party.is_empty()
	if party.is_empty():
		return
	var member: Dictionary = party[0]
	var who := String(member.get("name", ""))
	var id := String(member.get("id", ""))
	$Plate/Member/Col/Head/Name.text = who
	$Plate/Member/Col/Head/Name.add_theme_color_override("font_color",
		Palette.ACTIVE if _framed else Palette.LABEL)
	var role := class_of(String(member.get("kind", "")))
	var hp := int(member.get("hp", 0))
	var max_hp := int(member.get("maxHp", 1))
	var ring: PartyRing = $Plate/Member/Portrait
	ring.letter = who.substr(0, 1).to_upper()
	ring.fraction = hp_fraction(hp, max_hp)
	if travelling:
		$Plate/Member/Col/TravelStats.text = "%s   ·   %d/%d HP   ·   AC %d" % [role, hp, max_hp, member.ac]
		return
	$Plate/Member/Col/Head/Class.text = role
	var beat = Table.combat_beat
	ring.lit = beat != null and String(beat["view"].get("activeId", "")) == id
	$Plate/Member/Col/Stats/HpBack/Hp.text = "%d/%d" % [hp, max_hp]
	$Plate/Member/Col/Stats/Shield/Ac.text = str(Table.ac_of(id))
	var fill: ColorRect = $Plate/Member/Col/Stats/HpBack/HpFill
	fill.color = YOURS
	fill.anchor_right = hp_fraction(hp, max_hp)
	fill.offset_right = 0.0
	# More members than one fill the empty places from the top; a fourth would need a design.
	for i in PLACES - 1:
		(get_node("Empty%d" % i) as Control).visible = i + 1 >= party.size()
