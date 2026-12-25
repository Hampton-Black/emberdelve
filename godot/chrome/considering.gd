extends HBoxContainer

## "The DM considers…" (spec §6.3). Three ember diamonds breathing beside one italic line, shown
## only when a turn has been sent and, 600 ms later, nothing has answered it: no die thrown and no
## line of narration committed. A thrown die is the cover (ADR-0005), so the beat is exactly the
## tool-free turn. It leaves on the first committed narration line. Presentation only: it reads
## Table and touches nothing on the DM's path.

const TEXT := "The DM considers…"
## How long a sent turn may go unanswered before the beat shows.
const GRACE_MS := 600
const BREATH_SECONDS := 1.2

## When the floor passed to the DM, or -1 while the player has it.
var _sent_at := -1
## A die was thrown or the narrator spoke since the turn was sent.
var _answered := false
var _diamonds: Array[ChromeDiamond] = []
var _breath: Tween


func _ready() -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	alignment = ALIGNMENT_CENTER
	add_theme_constant_override("separation", Palette.px(10))
	_build()
	visible = false
	Table.scene_changed.connect(func() -> void:
		if Table.combat_held():
			_hide())
	Table.transcript_changed.connect(_on_transcript)
	Table.started_changed.connect(_on_transcript)
	Table.roll_thrown.connect(func(_r) -> void: _answer())
	_on_transcript()


func _build() -> void:
	var dots := HBoxContainer.new()
	dots.name = "Diamonds"
	dots.mouse_filter = MOUSE_FILTER_IGNORE
	dots.add_theme_constant_override("separation", Palette.px(5))
	add_child(dots)
	for i in 3:
		var d := ChromeDiamond.new(Palette.px(7), Palette.EMBER)
		d.size_flags_vertical = SIZE_SHRINK_CENTER
		dots.add_child(d)
		_diamonds.append(d)
	var line := Label.new()
	line.name = "Line"
	line.text = TEXT
	line.mouse_filter = MOUSE_FILTER_IGNORE
	line.add_theme_font_override("font", ChromeFonts.narration())
	line.add_theme_font_size_override("font_size", Palette.px(22))
	line.add_theme_color_override("font_color", Palette.MUTED)
	line.add_theme_color_override("font_shadow_color", Palette.SHADOW)
	line.add_theme_constant_override("shadow_offset_y", 2)
	add_child(line)


## The rule, apart from the clock so it can be tested without waiting.
static func shows(sent_at: int, now: int, answered: bool) -> bool:
	return sent_at >= 0 and not answered and now - sent_at >= GRACE_MS


func _on_transcript() -> void:
	if not Table.awaiting_dm or not Table.started or Table.combat_held():
		_sent_at = -1
		_answered = false
		_hide()
		return
	var last: Dictionary = Table.transcript[-1] if not Table.transcript.is_empty() else {}
	var narrated: bool = last.get("kind", "") == "prose" \
			and Casting.kind_for(String(last.get("speakerId", ""))) != "player"
	if _sent_at < 0:
		# The floor has just passed. A line already committed means it was never unanswered.
		_sent_at = Time.get_ticks_msec()
		_answered = narrated
		set_process(not _answered)
		return
	if narrated:
		_answer()


func _answer() -> void:
	_answered = true
	_hide()


func _process(_delta: float) -> void:
	if shows(_sent_at, Time.get_ticks_msec(), _answered) and not visible:
		visible = true
		_breathe()
		set_process(false)


func _hide() -> void:
	set_process(false)
	visible = false
	if _breath != null:
		_breath.kill()
		_breath = null


func _breathe() -> void:
	_breath = create_tween().set_loops()
	for i in _diamonds.size():
		_breath.parallel().tween_property(_diamonds[i], "modulate:a", 0.25, BREATH_SECONDS * 0.5) \
				.set_delay(i * 0.18)
	_breath.chain()
	for d in _diamonds:
		_breath.parallel().tween_property(d, "modulate:a", 1.0, BREATH_SECONDS * 0.5)


func is_showing() -> bool:
	return visible
