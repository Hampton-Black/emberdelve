# Emberdelve in one page

**Premise.** You take one hero into a five-room ruin that nobody has seen before, find the
reliquary, and get back out before your light dies and the place wakes up. A language model is
your Dungeon Master: it describes the rooms, voices the dead, and answers whatever you type. It
does not get to cheat.

**Genre.** A solo, turn-based dungeon delve on D&D 5e rules (SRD 5.2.1), with free-text
exploration and grid combat.

**Session length.** One delve is one sitting: 13 to 30 minutes in the four M5 gate sessions.

**Camera.** Stylized isometric 3D, one of four fixed corners, turned 90° with Q and E. Never free
orbit.

## Three pillars

1. **The world is real.** The server owns every die, rule and fact. If the DM says a skeleton
   stands up, a skeleton is on the board, or it is a bug. A trick you type becomes a real check
   against a real DC.
2. **Every room costs something.** Two clocks, LIGHT and ALERT, tick as you go. Potions, torches
   and rests run out. Pressing deeper is a choice you can lose.
3. **A table, not a menu.** You talk to the DM in plain words, and the DM talks back with voices.
   It should feel like a good DM running a short game for one player.

## The core loop

```
enter a room → read the signs → look, talk, search or fight → pay in light and alert
     ↑                                                                  │
     └──────────────── go deeper, or turn back for the way out ─────────┘
```

A delve ends when you walk out (with the reliquary or without) or when your hero falls.

## What makes it different

Most AI game masters are a chat window that forgets. Emberdelve splits the job: the model
proposes and narrates, the engine adjudicates and remembers (`docs/ai-dm-system-design.md` §1).
That is what lets an improvised scene keep its promises.

## Not this game, for now

- Not multiplayer, not a virtual tabletop, not a chat window with pictures.
- No save and load; a delve is one run.
- No character sheet screen, no inventory screen, no crafting, no meta-progression.
- No free camera, no pixel art, no 2D sprites.
- No level past 3, and one hero at a time.

The rest that was cut or parked is in `graveyard.md`. Where the project is going next is
`docs/roadmap.md`.
