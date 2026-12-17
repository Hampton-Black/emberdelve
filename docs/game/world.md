# World

**Draft, and Hampton's to edit.** Emberdelve has no fixed setting: in the long run each campaign
is made fresh in a session zero and adapts to its players (design §10). So this page holds two
things. **World rules** are what stays true in every campaign. **A sample region** is one
campaign written out in full, for the M6 overworld to be built and tested against, and to be
thrown away when session zero exists.

## World rules

Rules marked *enforced* are already in a prompt or in code; change those there too. The rest are
the house style, proposed for Hampton to keep, change or cut.

**Places**

- Every place below ground was built by someone, for someone, and something went wrong since.
  A particular person and a particular thing (`prompts/dress-site.md`, `dress-room.md`; enforced).
- Chapels, crypts, pits, mines, cellars, shrines: working places of ordinary people, not palaces
  of dark lords.
- A place is named in four words at most, with a made-up name of a person or place in it; never
  Sunken, Vault, Ossuary or Reliquary (enforced).
- Doors open. Nothing is locked, barred or stuck; the cost is what is behind the door (enforced).
- Nothing of value lies loose. Most chests, urns and coffins are empty or rotted. A secret is a
  recess that holds only what the generator put there: a coin bag in an alcove, or nothing
  (enforced).
- Fire is scarce and goes one way. A room's fires, once out, stay out (`LightingPreset`; enforced).

**Who is down there**

- The dead (skeletons, zombies), goblins and hobgoblins, and beasts (wolves, giant bats, giant
  rats). One kind of trouble a site (`Theme`; enforced).
- Nothing else moves: no ghosts, no cultists, no creature the room was not given (enforced).
- The dead were somebody once. A skeleton's name, and the room it stands in, say who.

**What people want**

- The reliquary is what the party came for. Nothing truer or greater lies deeper; the deepest
  room holds gold and the thing that guards it (enforced).

**Magic**

- Magic is what the four heroes, all level 3, can do: SRD 5.2.1 spells and features, and nothing past them
  (`rulebook.md`).
- A cleric can turn the dead. Nobody can raise them on purpose; when they rise, someone made a
  mistake.

**Names**

- Northern, a little rough: Ulvesk, Rathdun, Corvane, Hollowmere, Maud, Olun, Aldous Verrin
  (from the M5 gate sites). Saints and reeves, sextons and brothers, not kings and archmages.
- Monsters carry personal names from their content file (Vessk, Krell, Mother Grell).

## Sample region: the Ashwold

*A sample for M6. Its shape follows the M6 spec (on its branch): one required site, two optional
sites that each help there, and the `WATCH` clock as the deadline.*

**Premise.** Twenty winters ago a sickness came up the river into the Ashwold, a moor parish of
charcoal burners and one mill. The reeve, Edric Haelm, had the dead buried under his own chapel
instead of the churchyard, to keep them away from the water. This spring the chapel floor has
started to move.

**Why the hero is here.** The parish's last priest left the reliquary of Saint Abba under the
chapel when the dead went down with it. The miller's family wants it brought up before the
digging reaches the surface.

| Site | Known at the start | Theme | What it holds that helps |
|---|---|---|---|
| **Haelm's Burying Chapel** (required) | Yes | Undead | The reliquary of Saint Abba |
| **Tolly Charcoal Pits** | Yes | Beasts (wolves) | The burners' pitch torches: more light for the chapel |
| **Wickmill Under-Store** | No, found on the road | Goblins | The miller's physick: potions, and the sexton's note of where the reliquary lies |

**The deadline.** Each watch, the digging under the chapel goes on. When the `WATCH` clock fills,
the dead under the chapel are out of their graves: the chapel is harder (more of the dead,
awake), and the region does not end.

**Facts the DM can lean on**

- Edric Haelm is buried in his own chapel, with the parish he put there.
- The charcoal burners left the pits the year of the sickness. The wolves came after.
- The mill still turns. The miller, Gammer Wick, sends no one under it; the goblins took the
  cellar two winters back.
- Saint Abba was a local saint: a midwife, not a martyr. Her reliquary is a small iron box.

**What M6 should test with it:** does the player go to the pits or the mill first, and is that a
decision (the M6 gate question), and does the deadline press without ending the run.
