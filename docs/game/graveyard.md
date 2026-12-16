# Idea graveyard

Ideas that are good, or might be, and are not for now. Parking one here is how it stops eating
the current milestone. Nothing here is work: an idea leaves this page only as a spec or a bead.

**Adding one:** one line, where it came from, and what would bring it back. If you cannot say what
would bring it back, it still goes here; say "unknown". **Taking one out:** move it to a spec or a
bead and delete the line, or strike it with the reason it died.

The design's own long list, with the condition that brings each back, is
`docs/ai-dm-system-design.md` §16 (Postgres, resume, multiplayer, inventory, levels 6+ and the
rest). The order of what is next is `docs/roadmap.md`. This page is everything else.

## Parked

| Idea | From | Comes back when |
|---|---|---|
| Terrain from the generator's room templates | M5 phase 5 (`emberdelve-m5c.30`) | It has its own spec; encounter depth is its seam |
| Rogue hiding | M5 spec | Cover exists (terrain) |
| Environmental stunts: kick the brazier, cut the rope | M5 spec | Terrain exists |
| Passive perception | M6 spec review (`emberdelve-pp4`, on the M6 branch) | Its own spec |
| Fleeing, for the party | AGENTS.md, deliberately absent | Exits stop being illegal in combat |
| Party splits | AGENTS.md, deliberately absent | A party of more than one |
| Character sheet, inventory screen, a UI redesign | Hampton's notebook list, 2026-12-16 | Inventory exists as objects (design §16) |
| Music, ambient bed, more effects | Hampton's notebook list, 2026-12-16 | Unknown; no spec yet |
| New settings: a village, a mine | `claude/project-thread-week88` branch | A spec places it on the roadmap |
| An open map for each site, under fog of war | Roadmap, decided 2026-12-15 | After the overworld starts; needs a spec |
| A second objective, or a different one | M1 spec | The campaign layer gives a site another reason |

## Dead

Ideas tried or argued and dropped for good. The reason stays, so they are not argued again.

| Idea | Why it died |
|---|---|
| Meta-progression: stash, upgrades, run tiers | It competes with the campaign layer (design §16) |
| Runtime asset generation | Never (design §16) |
| A web client | Replaced by the Godot client (ADR-0006) |
| A free-orbit camera | It breaks the isometric read and grid picking (AGENTS.md) |
| Re-rolling from a seed to replay | Rolls are logged as events (invariant 6) |
