extends RefCounted

## One request, measured on the client's monotonic clock. The server echoes the id in
## its log. No gameplay decisions, timers or acknowledgements depend on these stamps.
var id: int
var request: String
var destination := ""
var times := {}
var control := ""
var listening := false
var _line := 0


func _init(start_us: int, kind: String) -> void:
	id = start_us
	request = kind


func mark(stage: String) -> void:
	if destination.is_empty() or times.has(stage):
		return
	var elapsed := (Time.get_ticks_usec() - id) / 1000.0
	times[stage] = elapsed
	print("[crossing] id=%d request=%s destination=%s %s_ms=%.1f" % [
			id, request, destination, stage, elapsed])


func received(where: String, has_cue: bool) -> void:
	destination = where
	listening = has_cue
	mark("received")


func first_control(kind: String) -> void:
	if control.is_empty():
		control = kind
		mark("control_" + kind)


## The first subtitle can precede actual sound. Record completion from the voice
## backend, one sentence at a time, even if another crossing has since started.
func revealed(spoken: bool) -> void:
	mark("first_subtitle")
	if spoken:
		_line += 1
		Clock.line_finished.connect(mark.bind("playback_end_%d" % _line), CONNECT_ONE_SHOT)
	else:
		mark("silent")
