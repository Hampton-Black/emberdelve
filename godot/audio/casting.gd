class_name Casting
extends RefCounted

## A small closed table, not a voice picker.
##
## `prefer` is matched by name prefix against whatever the machine has, so this degrades to
## pitch and rate alone on a box without these voices rather than falling silent. The macOS
## names are the good ones — Daniel is a measured British male, Ralph is croaky enough to be a
## skeleton without any pitch shifting at all.

const TABLE := {
	"narrator": {"prefer": ["Daniel", "Alex"], "pitch": 0.95, "rate": 0.96},
	"skeleton": {"prefer": ["Ralph", "Bahh", "Trinoids"], "pitch": 1.25, "rate": 1.06},
	"fighter": {"prefer": ["Reed", "Rocko", "Fred"], "pitch": 1.0, "rate": 1.0},
	"rogue": {"prefer": ["Reed", "Rocko", "Fred"], "pitch": 1.0, "rate": 1.0},
	"cleric": {"prefer": ["Moira", "Karen", "Samantha"], "pitch": 1.0, "rate": 1.0},
	"wizard": {"prefer": ["Reed", "Rocko", "Fred"], "pitch": 1.05, "rate": 1.0},
}

const DEFAULT := {"prefer": [], "pitch": 1.0, "rate": 1.0}


static func for_speaker(speaker_id: String) -> Dictionary:
	return TABLE.get(kind_for(speaker_id), DEFAULT)


## Parser speaker ids are entity ids. Voice is keyed on kind — skeleton-2 is still a skeleton,
## and every hostile kind shares the one hostile voice.
static func kind_for(speaker_id: String) -> String:
	if speaker_id == "narrator" or speaker_id == "player":
		return speaker_id
	var kind := String(Table.entity(speaker_id).get("kind", ""))
	if kind.is_empty():
		return speaker_id
	if kind in ["brute", "ghoul", "zombie", "goblin", "hobgoblin", "ogre", "rat", "wolf", "bat",
			"ooze", "spider", "owlbear"]:
		return "skeleton"
	return kind
