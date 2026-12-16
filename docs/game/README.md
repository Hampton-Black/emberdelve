# The game

What Emberdelve is, as a game: how it plays, looks, sounds and reads. How it is *built* is in
`docs/notes/`; what is next is `docs/roadmap.md`. Each page is short enough to read in a few
minutes, and an agent loads only the page its task needs.

| Page | What it holds | Load it when |
|---|---|---|
| `brief.md` | The game on one page: premise, pillars, loop, what it is not | First, and for any design question |
| `rulebook.md` | **Every number**: stat blocks, themes, clocks, DCs, combat, endings | Touching content, balance, the engine or the harness |
| `look.md` | Feel, camera, colour, type, motion | Chrome, lighting, a scene or a figure |
| `tone.md` | How every word sounds, with lines that worked | Prompts, the dress pass, any copy |
| `assets.md` | Every figure, kit and sound, and its status | Adding or replacing an asset |
| `world.md` | World rules, and a sample region for M6 | The dress pass, the overworld, lore |
| `graveyard.md` | Ideas parked or dead, and what brings each back | You have an idea that is not in the current milestone |

**Keep them true.** These pages describe the game as it is on `main`. A change that makes one
wrong fixes it in the same commit. The rulebook outranks every other page on a number; the
content files and constants it names must agree with it.

The idea for this folder came from a Reddit post on documents that make an AI-assisted game
better on r/aigamedev: a one-page brief, a small rulebook, a visual guide, a tone guide,
an asset table, an idea graveyard and a lore file, each kept short and handed to an agent per task.
