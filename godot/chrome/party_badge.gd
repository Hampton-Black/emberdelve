extends VBoxContainer

## The party, top left under the lintel (spec §6.2). In the veil: each member's ring with their
## name beside it, and the party's empty places stacked below as dashed rings, because the party
## is a list (invariant #2) and the empty frames are the feature. In a fight the member's hit
## points and armour class show beside the name; the filigree party frame replaces this in
## chr.8. Reads Table; holds no facts (invariant #3). The armour class is the server's, through
## Table.ac_of: Shield and corrosion move it.

## The party has three places; the delve fills one (spec §6.2).
const PLACES := 3
const YOURS := Palette.YOURS


func hp_fraction(hp: int, max_hp: int) -> float:
	return clampf(float(hp) / float(maxi(max_hp, 1)), 0.0, 1.0)


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	add_theme_constant_override("separation", Palette.px(14))
	_build()
	Table.scene_changed.connect(_refresh)
	Table.combat_changed.connect(_refresh)
	_refresh()


func _party() -> Array:
	var out: Array = []
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			out.append(e)
	return out


func _ignore(node: Control) -> void:
	node.mouse_filter = MOUSE_FILTER_IGNORE


func _build() -> void:
	var row := HBoxContainer.new()
	row.name = "Member"
	_ignore(row)
	row.add_theme_constant_override("separation", Palette.px(14))
	add_child(row)

	var ring := PartyRing.new(Palette.px(60))
	ring.name = "Portrait"
	row.add_child(ring)

	var col := VBoxContainer.new()
	col.name = "Col"
	_ignore(col)
	col.size_flags_vertical = SIZE_SHRINK_CENTER
	col.add_theme_constant_override("separation", Palette.px(3))
	row.add_child(col)

	var name_l := Label.new()
	name_l.name = "Name"
	_ignore(name_l)
	name_l.uppercase = true
	name_l.add_theme_font_override("font", ChromeFonts.label(Palette.px(13), 0.12))
	name_l.add_theme_font_size_override("font_size", Palette.px(13))
	name_l.add_theme_color_override("font_color", Palette.LABEL)
	name_l.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	col.add_child(name_l)

	var stats := VBoxContainer.new()
	stats.name = "Stats"
	_ignore(stats)
	stats.add_theme_constant_override("separation", Palette.px(3))
	col.add_child(stats)

	var track := ColorRect.new()
	track.name = "HpBack"
	_ignore(track)
	track.color = Palette.TRACK
	track.custom_minimum_size = Vector2(Palette.px(96), Palette.px(5))
	stats.add_child(track)

	var fill := ColorRect.new()
	fill.name = "HpFill"
	_ignore(fill)
	fill.color = YOURS
	fill.set_anchors_and_offsets_preset(Control.PRESET_LEFT_WIDE)
	fill.anchor_right = 1.0
	fill.offset_right = 0.0
	track.add_child(fill)

	var numbers := HBoxContainer.new()
	numbers.name = "Numbers"
	_ignore(numbers)
	numbers.add_theme_constant_override("separation", Palette.px(10))
	stats.add_child(numbers)
	for part in ["Hp", "Ac"]:
		var l := Label.new()
		l.name = part
		_ignore(l)
		l.add_theme_font_override("font", ChromeFonts.label(Palette.px(11), 0.08))
		l.add_theme_font_size_override("font_size", Palette.px(11))
		l.add_theme_color_override("font_color", Palette.INK if part == "Hp" else Palette.LABEL)
		numbers.add_child(l)

	for i in PLACES - 1:
		var place := PartyRing.new(Palette.px(52))
		place.name = "Empty%d" % i
		place.empty = true
		place.size_flags_horizontal = SIZE_SHRINK_BEGIN
		add_child(place)


func _refresh() -> void:
	var party := _party()
	visible = not party.is_empty()
	if party.is_empty():
		return
	var member: Dictionary = party[0]
	var who := String(member.get("name", ""))
	$Member/Col/Name.text = who
	var hp := int(member.get("hp", 0))
	var max_hp := int(member.get("maxHp", 1))
	var ring: PartyRing = $Member/Portrait
	ring.letter = who.substr(0, 1).to_upper()
	ring.fraction = hp_fraction(hp, max_hp)
	$Member/Col/Stats/Numbers/Hp.text = "%d/%d" % [hp, max_hp]
	$Member/Col/Stats/Numbers/Ac.text = "AC %d" % Table.ac_of(String(member.get("id", "")))
	var fill: ColorRect = $Member/Col/Stats/HpBack/HpFill
	fill.color = YOURS
	fill.anchor_right = hp_fraction(hp, max_hp)
	fill.offset_right = 0.0
	# The veil ring is the name only; numbers come with the fight (§5.4).
	$Member/Col/Stats.visible = Table.combat_beat != null
	# More members than one fill the empty places from the top; a fourth would need a design.
	for i in PLACES - 1:
		(get_node("Empty%d" % i) as Control).visible = i + 1 >= party.size()
