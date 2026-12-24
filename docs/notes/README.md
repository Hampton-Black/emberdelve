# Notes

How each part of the table works, and the measurements behind it. These are reference, not rules:
the rules are in `AGENTS.md`, the decisions in `docs/adr/`. Read the note for the area you are about
to change; if you change a number here, measure it again and say how.

| Note | Read before touching |
|---|---|
| [models.md](models.md) | `DM_MODEL_*` config, the turn's model calls, a model swap |
| [latency.md](latency.md) | anything on the DM path or `TurnMetrics` |
| [voice.md](voice.md) | `godot/autoload/clock.gd`, `NarrationParser`, `prompts/dm.md`, the opening, combat narration |
| [combat.md](combat.md) | `CombatEngine`, `CombatView`, the overlay, health bars, the roll log |
| [dice-and-sound.md](dice-and-sound.md) | `godot/dice/`, `godot/audio/`, the dice tray, anything gated on a roll |
| [characters.md](characters.md) | `godot/world/tokens/`, `godot/world/kits/`, a figure or kit swap |
| [environment-art.md](environment-art.md) | Vale scenery, clearing ground and banks, crypt kit sockets, Blender export, Godot reimport and the two-room inspection |
| [room-interiors.md](room-interiors.md) | Generated prop placement, floor alignment and wear in `room.gd` |
| [camera.md](camera.md) | Dungeon and Vale cameras, switching worlds, HUD framing and pointer coordinates |
| [overworld-exploration.md](overworld-exploration.md) | The Vale, survey, watches, road fights, crossing into a site and the expedition ending |
| [decisions.md](decisions.md) | `dm.decide`, `DM_STANCES=jev`, the Jev probe and stance trial |

Playtest observations go in `docs/playtest-findings.md` until they harden into a rule or a note.
