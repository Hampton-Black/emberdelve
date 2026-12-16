class_name PartyRing
extends Control

## A party member's veil ring (spec §5.4, §6.2): a leather disc, an initial, and the hit points
## as an arc in yours-green that runs clockwise from the top. An empty ring is a dashed circle:
## the party's open places, which invariant #2 makes worth drawing. At 0 hp the ring goes grey
## and stays put. Drawn, so it holds no facts; party_badge.gd tells it what to show.

## Hit points as a fraction of the maximum, 0 to 1.
var fraction := 1.0:
	set(value):
		fraction = clampf(value, 0.0, 1.0)
		queue_redraw()
var letter := "":
	set(value):
		letter = value
		queue_redraw()
## A place in the party with nobody in it.
var empty := false:
	set(value):
		empty = value
		queue_redraw()

## In the filigree plate the ring is a portrait: the hit points move to the bar beside it, and the
## ring is gold, lit brighter while it is this member's turn (spec §6.7).
var portrait := false:
	set(value):
		portrait = value
		queue_redraw()
var lit := false:
	set(value):
		lit = value
		queue_redraw()

const DASHES := 18
const ARC_POINTS := 64


func _init(side := 0) -> void:
	mouse_filter = MOUSE_FILTER_IGNORE
	if side > 0:
		custom_minimum_size = Vector2(side, side)


func _draw() -> void:
	var c := size * 0.5
	var r := minf(size.x, size.y) * 0.5
	if empty:
		_dashed_circle(c, r - 1.0, Palette.fade(Palette.GOLD, 0.28), 1.0)
		return
	var width := maxf(2.0, r * 0.09)
	var ring_r := r - width * 0.5
	var dead := fraction <= 0.0
	if portrait:
		draw_circle(c, ring_r, Palette.LEATHER)
		draw_circle(c, ring_r - width, Palette.fade(Palette.PLAYER_VOICE, 0.32))
		if lit:
			draw_arc(c, r - 1.0, 0.0, TAU, ARC_POINTS, Palette.fade(Palette.ACTIVE, 0.35),
				width * 2.0, true)
		draw_arc(c, ring_r, 0.0, TAU, ARC_POINTS, Palette.ACTIVE if lit else Palette.GOLD,
			width, true)
	else:
		draw_circle(c, ring_r - width * 0.5, Palette.LEATHER)
	if not portrait:
		draw_arc(c, ring_r, 0.0, TAU, ARC_POINTS, Palette.TRACK, width, true)
	if not dead and not portrait:
		draw_arc(c, ring_r, -PI * 0.5, -PI * 0.5 + TAU * fraction, ARC_POINTS, Palette.YOURS,
			width, true)
	if letter.is_empty():
		return
	var font_size := roundi(r * 0.8)
	var font := ChromeFonts.label(font_size, 0.0)
	var text_size := font.get_string_size(letter, HORIZONTAL_ALIGNMENT_LEFT, -1, font_size)
	var baseline := c.y + (font.get_ascent(font_size) - font.get_descent(font_size)) * 0.5
	draw_string(font, Vector2(c.x - text_size.x * 0.5, baseline), letter,
		HORIZONTAL_ALIGNMENT_LEFT, -1, font_size, Palette.DISABLED if dead else Palette.LIGHT_INK)


func _dashed_circle(c: Vector2, r: float, color: Color, width: float) -> void:
	var step := TAU / DASHES
	for i in DASHES:
		var a := i * step
		draw_arc(c, r, a, a + step * 0.55, 6, color, width, true)
