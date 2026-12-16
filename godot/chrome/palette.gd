class_name Palette
extends RefCounted

## Every colour the chrome draws, in one place (spec §5.1, "Ember & Filigree").
##
## The chrome's scripts name a role here and never write a hex of their own, so a colour that
## means "yours" or "the DM is present" means it everywhere. Names are roles, not hues: change
## a value here and every surface that plays that role follows.
##
## The spec's pixel numbers are measured at 1600 wide and the scene's base is 1920, so every
## size taken from it goes through px().

## The spec's reference width over the project's base width (§12 call 1).
const SCALE := 1.2

## Window, behind everything.
const GROUND := Color("0d0a08")
## Filigree panel fill: a vertical gradient from LEATHER_TOP to LEATHER_BOTTOM, drawn flat as
## LEATHER where a gradient is not worth a texture.
const LEATHER_TOP := Color("281d14")
const LEATHER_BOTTOM := Color("13100a")
const LEATHER := Color("1f1710")
## Action slots, cards, buttons.
const SLOT_TOP := Color("33261a")
const SLOT_BOTTOM := Color("1b140e")
## Empty bars, slot wells.
const TRACK := Color("2a1f15")
## Keylines, tabs, dividers (at 30%), legal-move tint.
const GOLD := Color("c9a46a")
## Slots, cards and plates that are not active.
const DIM_GOLD := Color("7a6040")
## Labels, captions.
const LABEL := Color("e0d2b4")
## Body UI text.
const INK := Color("d8cbb2")
## Emphasis, numbers, the action pip, the current subtitle.
const LIGHT_INK := Color("f3e8d3")
## Secondary text, and the earlier subtitle line. MUTED_DIM on leather is the floor for anything
## under 18 px.
const MUTED := Color("b9a88c")
const MUTED_DIM := Color("9c8a6c")
## The quiet bar only, on QUIET_BACK.
const QUIET := Color("b4b1ad")
const QUIET_BACK := Color(20 / 255.0, 20 / 255.0, 22 / 255.0, 0.5)
## Party allegiance, and its bar gradient.
const YOURS := Color("7fae56")
const YOURS_TOP := Color("8fbe62")
const YOURS_BOTTOM := Color("4f7a32")
## Enemy allegiance, and its text on a dark ground.
const THEIRS := Color("b83a30")
const THEIRS_TEXT := Color("f2b2a6")
## Whose turn; a crit face; the bonus pip and the bonus-slot diamond.
const ACTIVE := Color("f0d67a")
## The DM is present. Nothing else.
const EMBER := Color("e8833a")
## The reaction pip and window.
const REACTION := Color("9fb8d8")
## Party light segments.
const LIGHT_METER := Color("f0b45a")
## The player's lines and the "RODERICK SAYS" label.
const PLAYER_VOICE := Color("7fa8d0")
## Every hostile's lines (§12 answer 5: violet, where it was #8fae72).
const HOSTILE_VOICE := Color("c3b1dc")
## Door tags and door quads, in the world only.
const EXIT := Color("7fd6c8")
## A check's outcome word.
const SUCCESS := Color("a9cf86")
const FAILURE := Color("e0705f")
## Behind a modal: the check overlay, the ending.
const OVERLAY_DIM := Color(9 / 255.0, 6 / 255.0, 4 / 255.0, 0.74)
## A control the server does not offer now.
const DISABLED := Color("6f685e")
## A drop shadow under a panel.
const SHADOW := Color(0, 0, 0, 0.6)

## The dice are objects on the table rather than chrome, but they are drawn by the chrome, so
## their colours live here too.
const DIE_TEXT := Color("d8cfc2")
const DIE_DIM := Color("8d8375")
const DIE_BODY := Color("e3d8c4")
const DIE_BODY_EDGE := Color("26232e")
const DIE_FACET := Color("cbbea6")
const DIE_NUMBER := Color("1a1820")
const DIE_DISCARD_BODY := Color("4f4a44")
const DIE_DISCARD_NUMBER := Color("2a2732")


## A size from the spec (measured at 1600 wide) at the project's 1920 base.
static func px(n: float) -> int:
	return roundi(n * SCALE)


## The same role at another opacity.
static func fade(color: Color, alpha: float) -> Color:
	return Color(color, alpha)
