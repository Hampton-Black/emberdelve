extends VBoxContainer

## The narration as subtitles over the world (spec §2.3, §6.2): the speaker's label and the one
## sentence the voice is saying now. Nothing else: the record is the journal and the chin log,
## and a subtitle that keeps the last line up turns the room into a page of text.
##
## A line comes up as the voice queue starts saying it (Table.line_said) and goes soon after
## the voice finishes it (Clock.line_finished), with a short linger so the last words can be
## read. A line that is not spoken — voice off, or the player's own typed line — stays up for
## as long as it takes to read. A line a new turn cut from the voice never comes up at all.
##
## The line is never trimmed: a sentence the narrator is still saying stays whole.

const NARRATOR_LABEL := "THE DM"
## The current line's measure, at the 1920 base.
const MEASURE := 940

var _speaker_row: HBoxContainer
var _speaker: Label
var _diamond: ChromeDiamond
var _current: Label

## When the line starts to fade, in ticks. WAIT_FOR_VOICE until the voice finishes it.
var _fade_at := 0
## A spoken line's backstop: a voice that never reports the end must not pin the line up.
var _backstop_at := 0
var _shown_text := ""
var _tween: Tween

const WAIT_FOR_VOICE := -1
## How long a spoken line stays after its last word. Long enough to finish reading it.
const LINGER_MS := 900
const FADE_SECONDS := 0.35


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	alignment = ALIGNMENT_END
	add_theme_constant_override("separation", Palette.px(8))
	_build()
	Table.line_said.connect(_on_line)
	Clock.line_finished.connect(_on_voice_finished)
	Table.transcript_changed.connect(_on_transcript)
	_clear()


func _build() -> void:
	_speaker_row = HBoxContainer.new()
	_speaker_row.name = "Speaker"
	_speaker_row.mouse_filter = MOUSE_FILTER_IGNORE
	_speaker_row.alignment = BoxContainer.ALIGNMENT_CENTER
	_speaker_row.add_theme_constant_override("separation", Palette.px(6))
	add_child(_speaker_row)

	_diamond = ChromeDiamond.new(Palette.px(7), Palette.EMBER)
	_diamond.name = "Diamond"
	_speaker_row.add_child(_diamond)

	_speaker = Label.new()
	_speaker.name = "Label"
	_speaker.mouse_filter = MOUSE_FILTER_IGNORE
	_speaker.add_theme_font_override("font", ChromeFonts.label(Palette.px(11), 0.24))
	_speaker.add_theme_font_size_override("font_size", Palette.px(11))
	_speaker.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	_speaker_row.add_child(_speaker)

	_current = _line("Current", Palette.px(28), Palette.LIGHT_INK)
	_current.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	add_child(_current)


func _line(node_name: String, font_size: int, color: Color) -> Label:
	var l := Label.new()
	l.name = node_name
	l.mouse_filter = MOUSE_FILTER_IGNORE
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.custom_minimum_size = Vector2(Palette.px(MEASURE), 0)
	l.size_flags_horizontal = SIZE_SHRINK_CENTER
	l.add_theme_font_override("font", ChromeFonts.narration())
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", color)
	l.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	l.add_theme_constant_override("shadow_offset_x", 0)
	l.add_theme_constant_override("shadow_offset_y", 2)
	l.add_theme_constant_override("shadow_outline_size", Palette.px(6))
	return l


func current_text() -> String:
	return _current.text


## How long an unspoken line stays up: time to read it, at a comfortable pace, and never less
## than a glance.
static func reading_ms(text: String) -> int:
	return maxi(2500, 1200 + int(text.length() * 1000.0 / 15.0))


## Who is speaking the current line, and in what colour: THE DM in ember with its diamond, the
## hero by name in their voice colour, a creature by the name the server gave it.
func speaker_of(entry: Dictionary) -> Dictionary:
	var id := String(entry.get("speakerId", "narrator"))
	match Casting.kind_for(id):
		"narrator":
			return {"label": NARRATOR_LABEL, "color": Palette.EMBER, "dm": true}
		"player":
			return {"label": _hero_name().to_upper(), "color": Palette.PLAYER_VOICE, "dm": false}
		"skeleton":
			return {"label": String(Table.entity(id).get("name", id)).to_upper(),
				"color": Palette.HOSTILE_VOICE, "dm": false}
	return {"label": String(Table.entity(id).get("name", id)).to_upper(),
		"color": Palette.GOLD, "dm": false}


func _hero_name() -> String:
	for e in Table.scene.get("entities", []):
		if bool(e.get("isPlayerControlled", false)):
			return String(e.get("name", ""))
	return ""


func _on_line(line: Dictionary) -> void:
	if bool(line.get("dropped", false)):
		return
	var text := String(line.get("text", ""))
	if text.is_empty():
		return
	_show(line, Time.get_ticks_msec())


func _show(line: Dictionary, now: int) -> void:
	var text := String(line.get("text", ""))
	_shown_text = text
	_current.text = text
	if bool(line.get("spoken", false)):
		_fade_at = WAIT_FOR_VOICE
		_backstop_at = now + 3 * reading_ms(text)
	else:
		_fade_at = now + reading_ms(text)
		_backstop_at = _fade_at
	var who := speaker_of(line)
	_speaker.text = String(who["label"])
	_speaker.add_theme_color_override("font_color", who["color"])
	_diamond.visible = bool(who["dm"])
	# The player's own line, while the DM considers it, is in their voice and a size down.
	var theirs := Casting.kind_for(String(line.get("speakerId", ""))) == "player"
	_current.add_theme_color_override("font_color",
		Palette.PLAYER_VOICE if theirs else Palette.LIGHT_INK)
	_current.add_theme_font_size_override("font_size", Palette.px(22 if theirs else 28))
	_speaker_row.visible = not _speaker.text.is_empty()
	if _tween != null:
		_tween.kill()
		_tween = null
	modulate.a = 1.0
	visible = true


func _on_voice_finished() -> void:
	voice_finished(Time.get_ticks_msec())


## The voice finished the line it was saying; the subtitle stays a moment, then goes.
func voice_finished(now: int) -> void:
	if visible and _fade_at == WAIT_FOR_VOICE:
		_fade_at = now + LINGER_MS


## Whether the line on screen is due to go at [param now].
func fade_due(now: int) -> bool:
	if not visible or _tween != null:
		return false
	if _fade_at == WAIT_FOR_VOICE:
		return now >= _backstop_at
	return now >= _fade_at


func _process(_delta: float) -> void:
	if fade_due(Time.get_ticks_msec()):
		_fade()


func _fade() -> void:
	_tween = create_tween()
	_tween.tween_property(self, "modulate:a", 0.0, FADE_SECONDS)
	_tween.tween_callback(func() -> void:
		_tween = null
		_clear())


## A reset site empties the record; whatever was up belonged to it.
func _on_transcript() -> void:
	if Table.transcript.is_empty():
		_clear()


func _clear() -> void:
	if _tween != null:
		_tween.kill()
		_tween = null
	visible = false
	modulate.a = 1.0
	_shown_text = ""
	_current.text = ""
	_fade_at = 0
	_backstop_at = 0
