extends Label

## The chin's compact readout (spec §6.7, chrome spec §8.2): the fight's last decided roll as one
## line, "Vessk 9 + 3 = 12 vs AC 16 · MISS". It reads the transcript, so it changes only once the
## die has landed and the gate has let the roll through: it never answers before the die does.
## Damage and initiative are not decided rolls, so they leave the line as it was.

## Where this fight's rolls start in the transcript; anything earlier belongs to the walk here.
var _from := 0


## The line for one roll, or "" for a roll with nothing decided (damage, initiative).
static func line_for(result: Dictionary) -> String:
	var request: Dictionary = result["request"]
	var actor := Table.entity(String(request.get("actorId", "")))
	var cap := Tumble.caption(result, Tumble.players_side(actor))
	if cap["outcome"] == "":
		return ""
	var who := String(actor.get("name", request.get("actorId", "")))
	var target := " vs %s" % cap["target"] if cap["target"] != "" else ""
	return "%s %s%s · %s" % [who, cap["arithmetic"], target, cap["outcome"]]


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
	clip_text = true
	add_theme_font_override("font", ChromeFonts.ui(500))
	add_theme_font_size_override("font_size", Palette.px(12))
	add_theme_color_override("font_color", Palette.INK)
	Table.combat_opened.connect(_on_opened)
	Table.transcript_changed.connect(_redraw)
	_redraw()


func _on_opened(_order_size: int) -> void:
	_from = Table.transcript.size()
	_redraw()


func _redraw() -> void:
	if _from > Table.transcript.size():
		_from = 0
	for i in range(Table.transcript.size() - 1, _from - 1, -1):
		var entry: Dictionary = Table.transcript[i]
		if entry.get("kind") != "roll":
			continue
		var words := line_for(entry["result"])
		if words == "":
			continue
		text = words
		var actor := Table.entity(String(entry["result"]["request"].get("actorId", "")))
		var cap := Tumble.caption(entry["result"], Tumble.players_side(actor))
		add_theme_color_override("font_color", Tumble.TONE_COLOR[cap["tone"]])
		visible = true
		return
	text = ""
	visible = false
