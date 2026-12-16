@tool
class_name FiligreePanel
extends PanelContainer

## The gold 9-slice frame over a leather fill: the one way the chrome frames a panel (spec §5.3).
##
## Every filigree region (the combat bar, the check overlay, the Shield prompt, the turn order,
## the target plate) is this scene, so the frame cannot drift between them. The fill and the
## frame are drawn here in that order, under the panel's children, and the panel's own stylebox
## carries only the content margins.
##
## At 1080p the frame is the 60 px texture with 20 px corners. Where the window is scaled up
## past 1.5 (4K at the 1920 base) it draws the 120 px texture at half scale instead, so the
## corners stay as crisp as the screen allows rather than being stretched from the small one.

const FRAME_1X := preload("res://chrome/theme/frame_filigree_60.png")
const FRAME_2X := preload("res://chrome/theme/frame_filigree_120.png")
## The corner, in canvas pixels at the 1920 base.
const MARGIN := 20
## Content inset, inside the frame (spec §5.3).
const CONTENT_X := 22
const CONTENT_Y := 20
## The fill stops just inside the frame's outer line, so no leather shows past the gold.
const FILL_INSET := 2

## Draw the leather under the frame. Off for a frame laid over something already filled.
@export var filled := true:
	set(value):
		filled = value
		queue_redraw()

## Draw the frame and fill at all. Off lets one node wear the veil and the filigree in turn: the
## party, which is a bare ring while exploring and a framed plate in a fight.
@export var framed := true:
	set(value):
		framed = value
		_margins(CONTENT_X if value else 0, CONTENT_Y if value else 0)
		queue_redraw()

var _fill := StyleBoxFlat.new()
var _frame_1x := _frame_style(FRAME_1X, MARGIN)
var _frame_2x := _frame_style(FRAME_2X, MARGIN * 2)


func _init() -> void:
	_margins(CONTENT_X, CONTENT_Y)
	_fill.bg_color = Palette.LEATHER
	_fill.shadow_size = 14
	_fill.shadow_color = Palette.SHADOW


func _margins(x: int, y: int) -> void:
	var content := StyleBoxEmpty.new()
	content.content_margin_left = x
	content.content_margin_right = x
	content.content_margin_top = y
	content.content_margin_bottom = y
	add_theme_stylebox_override("panel", content)


func _notification(what: int) -> void:
	if what == NOTIFICATION_RESIZED:
		queue_redraw()


func _draw() -> void:
	if not framed:
		return
	var rect := Rect2(Vector2.ZERO, size)
	if filled:
		draw_style_box(_fill, rect.grow(-FILL_INSET))
	if uses_large_frame():
		draw_set_transform(Vector2.ZERO, 0.0, Vector2(0.5, 0.5))
		draw_style_box(_frame_2x, Rect2(Vector2.ZERO, size * 2.0))
		draw_set_transform(Vector2.ZERO, 0.0, Vector2.ONE)
	else:
		draw_style_box(_frame_1x, rect)


## Whether the window is scaled enough that the 120 px frame is the sharper one.
func uses_large_frame() -> bool:
	if not is_inside_tree():
		return false
	return get_viewport().get_final_transform().get_scale().x >= 1.5


## The frame as a StyleBox, for a panel that needs it without this scene's fill.
func frame_style() -> StyleBoxTexture:
	return _frame_1x


static func _frame_style(texture: Texture2D, margin: int) -> StyleBoxTexture:
	var style := StyleBoxTexture.new()
	style.texture = texture
	style.texture_margin_left = margin
	style.texture_margin_top = margin
	style.texture_margin_right = margin
	style.texture_margin_bottom = margin
	style.axis_stretch_horizontal = StyleBoxTexture.AXIS_STRETCH_MODE_STRETCH
	style.axis_stretch_vertical = StyleBoxTexture.AXIS_STRETCH_MODE_STRETCH
	style.draw_center = false
	return style
