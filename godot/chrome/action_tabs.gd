class_name ActionTabs
extends RefCounted

## Which tab of the action bar each verb sits under (spec §6.7, §12 answer 3). This is a client
## table on purpose: the server says which verbs are open (CombatView.actions) and the client only
## files them. Spells sit under the class tab; PASSIVES is hidden until something passive needs a
## slot. A verb this table has never heard of falls into COMMON, so a new server verb shows up on
## the bar rather than vanishing; a test fails until it is filed here.

const Badge := preload("res://chrome/party_badge.gd")

enum Tab { COMMON, CLASS, ITEMS, PASSIVES }

## Tabs the bar shows, in order. PASSIVES is left out on purpose.
const SHOWN: Array[int] = [Tab.COMMON, Tab.CLASS, Tab.ITEMS]

## Every CombatVerb (server enum), plus MOVE, which is a slot but not a verb on the wire.
const TABS := {
	"ATTACK": Tab.COMMON,
	"SHOOT": Tab.COMMON,
	"SHOVE": Tab.COMMON,
	"GRAPPLE": Tab.COMMON,
	"ESCAPE": Tab.COMMON,
	"RELEASE": Tab.COMMON,
	"DASH": Tab.COMMON,
	"DISENGAGE": Tab.COMMON,
	"DODGE": Tab.COMMON,
	"STAND": Tab.COMMON,
	"MOVE": Tab.COMMON,
	"POTION": Tab.ITEMS,
	"SECOND_WIND": Tab.CLASS,
	"ACTION_SURGE": Tab.CLASS,
	"STEADY_AIM": Tab.CLASS,
	"CUNNING_DASH": Tab.CLASS,
	"CUNNING_DISENGAGE": Tab.CLASS,
	"CAST": Tab.CLASS,
	"TURN_UNDEAD": Tab.CLASS,
	"PRESERVE_LIFE": Tab.CLASS,
}

## The slot buttons combat_bar.gd builds, by node name, in the order they fill their tab.
const SLOTS := [
	["Attack", "ATTACK"], ["Shoot", "SHOOT"], ["Shove", "SHOVE"], ["Grapple", "GRAPPLE"],
	["Dash", "DASH"], ["Disengage", "DISENGAGE"], ["Dodge", "DODGE"], ["Move", "MOVE"],
	["Stand", "STAND"], ["Escape", "ESCAPE"], ["Release", "RELEASE"],
	["SecondWind", "SECOND_WIND"], ["ActionSurge", "ACTION_SURGE"], ["SteadyAim", "STEADY_AIM"],
	["CunningDash", "CUNNING_DASH"], ["CunningDisengage", "CUNNING_DISENGAGE"], ["Cast", "CAST"],
	["TurnUndead", "TURN_UNDEAD"], ["PreserveLife", "PRESERVE_LIFE"],
	["Potion", "POTION"],
]

## What each verb costs, for the slot's diamond and its hover line. Display only: whether it can
## be spent is CombatView's to say.
const BONUS := ["POTION", "SECOND_WIND", "STEADY_AIM", "CUNNING_DASH", "CUNNING_DISENGAGE"]
const FREE := ["MOVE", "STAND", "RELEASE", "ACTION_SURGE"]

## Lucide icons (ISC, LICENSE-lucide.txt beside them), white so the slot can tint them.
const ICONS := {
	"ATTACK": preload("res://chrome/icons/sword.svg"),
	"SHOOT": preload("res://chrome/icons/bow-arrow.svg"),
	"SHOVE": preload("res://chrome/icons/move-right.svg"),
	"GRAPPLE": preload("res://chrome/icons/grab.svg"),
	"ESCAPE": preload("res://chrome/icons/unlink.svg"),
	"RELEASE": preload("res://chrome/icons/hand.svg"),
	"DASH": preload("res://chrome/icons/chevrons-right.svg"),
	"DISENGAGE": preload("res://chrome/icons/undo-2.svg"),
	"DODGE": preload("res://chrome/icons/shield.svg"),
	"STAND": preload("res://chrome/icons/arrow-up-from-line.svg"),
	"MOVE": preload("res://chrome/icons/footprints.svg"),
	"POTION": preload("res://chrome/icons/flask-conical.svg"),
	"SECOND_WIND": preload("res://chrome/icons/heart-pulse.svg"),
	"ACTION_SURGE": preload("res://chrome/icons/zap.svg"),
	"STEADY_AIM": preload("res://chrome/icons/crosshair.svg"),
	"CUNNING_DASH": preload("res://chrome/icons/chevrons-right.svg"),
	"CUNNING_DISENGAGE": preload("res://chrome/icons/undo-2.svg"),
	"CAST": preload("res://chrome/icons/sparkles.svg"),
	"TURN_UNDEAD": preload("res://chrome/icons/sun.svg"),
	"PRESERVE_LIFE": preload("res://chrome/icons/hand-heart.svg"),
}


static func tab_of(verb: String) -> int:
	return int(TABS.get(verb, Tab.COMMON))


## "COMMON", the hero's class ("FIGHTER"), "ITEMS".
static func title(tab: int, hero_kind: String) -> String:
	match tab:
		Tab.CLASS:
			return Badge.class_of(hero_kind).to_upper() if hero_kind != "" else "CLASS"
		Tab.ITEMS:
			return "ITEMS"
		Tab.PASSIVES:
			return "PASSIVES"
	return "COMMON"


## "Action", "Bonus action" or "Free", for the hover line.
static func cost_of(verb: String) -> String:
	if BONUS.has(verb):
		return "Bonus action"
	if FREE.has(verb):
		return "Free"
	return "Action"


## "1" to "9" then "0" for the first row of ten; nothing for the second.
static func hotkey(index: int) -> String:
	if index < 0 or index > 9:
		return ""
	return str((index + 1) % 10)
