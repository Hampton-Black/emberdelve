# M1 — Generated site evaluation

**The deliverable of the milestone.** Spec §11
(`../superpowers/specs/2026-09-16-m1-generated-site-design.md`) is one question:

> Can the world be made rather than authored?

**Status: PASS, signed 2026-12-13 by the player, against four Godot sessions on generated sites.**
Hampton played the sessions on `claude/project-thread-r8oxxh` (PR 6) and judged them: *"I was pretty
impressed, definitely didn't feel like mush."* All four reached an ending. Two runs extracted with the
reliquary, one was lost in the hoard, and one extracted with nothing typed at all. Three of the four
replay identically in the suite.

**Two rows of the gate table were not met, and the pass is the player's call over them.** No hidden
prop was revealed in any session (criterion 3). No door was faced while hurt (criterion 4). Both
are explained in §4 and carried forward in §7. Neither is a generator fault. Criterion 4 is the
same miss M4 recorded.

---

## 1. What was under test

All four sessions were played by the author in the Godot client, voice on, on 2026-12-13. Each seed
was drawn at boot or by DESCEND AGAIN, and neither the player nor the author had dumped or read it
before play.

| Log (`../evidence/archive/m1/`) | Seed | Site | Clock (UTC) | Typed | Rooms | Ending |
|---|---|---|---|---|---|---|
| `20261213-214515-9529e6b9` | 15265905 | Yarnash Hollow Cache | 21:45–22:18 | 10 | 5 of 5 | `EXTRACTED_WITH_OBJECTIVE` |
| `20261213-223119-7249ca12` | 982182159 | Torvulun Strongroom of the Ashen Lamp | 22:31–22:42 | 2 | 4 of 5 | `EXTRACTED_WITH_OBJECTIVE` |
| `20261213-225833-5a19c35f` | 510762227 | Ashcor Barrow of the Lost Thane | 22:58–23:09 | 1 | 4 of 5 | `PARTY_LOST` |
| `20261213-231059-48068866` | 970347603 | Vane Hesk Strongroom | 23:11–23:17 | 0 | 4 of 5 | `EXTRACTED_WITH_OBJECTIVE` |

The model split was the one signed that day (ADR-0008): `claude-haiku-5-5` on tools with reasoning
off, and `claude-opus-5-5` on prose at low. The dress pass ran on the tools model (`DM_MODEL_DRESS`
unset), per the m1s.7 measurement: Haiku 5.5 with reasoning off failed 0 of 20 sites, at a mean of
about 8.8s a site. Low reasoning was 37% slower for prose that was only marginally better.

The build moved between sessions, because each run's findings were fixed before the next run (§3).
The fourth log predates 7993ca9 (a wanderer always attacks). On its last crossing, ALERT drew
`SOMETHING_WANDERS_IN` without a fight, and the engine now asks for an initiative roll that the log
never recorded. It stays as evidence and is not replayed (see `../evidence/archive/m1/README.md`).

---

## 2. The gate, point by point

| # | Criterion | Result |
|---|---|---|
| 1 | Each session is a delve to an ending on a generated site; one may be lost | **Met.** Four endings: three extracted with the reliquary, one `PARTY_LOST` |
| 2 | Nothing on the board contradicts what the narrator was given | **Not counted row by row.** The player reported no contradiction between door copy, fires, signs and the board. The one mismatch found in play, wary skeletons that never acted, was a furnishing rule, and was fixed (§3) |
| 3 | Something was found: one `reveal_prop` per session | **Not met.** Every site placed five hidden alcoves, and none was revealed. See §4 |
| 4 | Hurt, in front of a door, the decision is uncertain | **Not met.** The lowest HP at any crossing was 12 of 20. See §4 |
| 5 | The two sites read as two places; the mush check | **Met, by the player.** The mush check was read as the 20 dressed sites from `--measure-dress`, and then in play. One repeat was noted: §4 |
| 6 | Both sessions replay offline, identical, and still replay after a change to `PropPlacer` | **Met.** Three sessions replay. A scratch change made every prop count take its maximum, which changed `--dump 15265905`, and all three still replayed identical. The change was reverted, not committed |
| 7 | The authored site passes `SiteRules`, boots under `--site authored`, and its fixtures replay | **Met.** The server suite passes, `crypt-fight.jsonl` included. |

---

## 3. What play turned up, and what was fixed between runs

Each run was reviewed from its log, and the fix landed before the next one. These are the commits on
the branch.

- **The skeletons in a generated room stood there.** The furnisher made every occupant WARY. A wary
  skeleton that never acts read as scenery. Now only the objective room's occupant is wary, and the
  rest are hostile (9700d0a).
- **DESCEND AGAIN kept the old site on screen.** The client rebuilt rooms only when a room id
  changed, and every generated site reuses role ids (`entrance`, `objective`…). `Table.site_reset`
  now clears the world (9700d0a).
- **A first visit was narrated as a return.** "The party has been in this room before" printed on
  every arrival. It now counts arrivals in the log (5d6a89c).
- **Stopping for the DM at every door felt restrictive.** A return to a room where nothing has
  changed is now one capped sentence. The current room's doors glow while the DM is speaking, so
  the player can see they are free to go (41881b8).
- **Clicking a creature out of combat walked onto it.** That click is now refused on the client
  (da62864).
- **A wanderer that came in and did nothing.** `SOMETHING_WANDERS_IN` now starts a fight, the same
  as `PATROL_ARRIVES`: the player's choice, "Always attack" (7993ca9).
- **The ending kept talking after DESCEND AGAIN.** A close still streaming when the player
  restarted went on into the new delve. It was spoken, written into the new log, and kept in the
  new DM's history. A restart now drops prose from the delve it replaced (dc77b1e).

What the player liked, in their words from the reviews: the sparse torches and dark rooms, the
layouts, and taking the chests, which was "humorous and realistic".

---

## 4. The two unmet rows, and one repeat

**Nothing was found (criterion 3).** Every site placed an alcove in each room, and no player
action reached one. Search actions went to the furniture the dress pass described: a shrine, a
coffin, a bookcase, a chest. Those resolved as `roll_check` and `assert_fact`, never as
`reveal_prop`. The alcoves are empty by the player's own choice for this gate (bead
`emberdelve-0sg`, a takeable cache, comes after it). That leaves the player with no reason to look
for one, and the dressing does not point at one. This is the same finding M3 carried about the
gallery niche: a hint on the wrong wall goes unfollowed. `0sg` is where it gets its reason.

**No door was a hard call (criterion 4).** Fighter HP at each crossing:

| Session | Damage taken | Lowest HP at a door | Note |
|---|---|---|---|
| Yarnash Hollow Cache | 8 | 12 | then rested to 16 |
| Torvulun Strongroom | 5 | 15 | |
| Ashcor Barrow | 21 | 16 | died in the hoard: a fight, then `PATROL_ARRIVES` |
| Vane Hesk Strongroom | 0 | 20 | |

The death was two fights in one room after entering at 16 HP. It was not a door taken while hurt.
That is the M4 finding again: the ladder places the window and play never reaches it
(`emberdelve-8xh`). The spec says this miss is "a finding about the ladder rather than a generator
bug". It is recorded there, and the player passed M1 over it.

**Two of four sites were moneylenders' strongrooms.** Torvulun (the Ashen Lamp) and Vane Hesk (the
Guild of Tallow Hesk) are both a guild of moneylenders with a strongroom under a counting-house.
The seeded premise shape and syllables differ, but the dress model fills the same shape the same
way. One repeat in four does not read as mush to the player. If it grows, the fix is in the premise
table that `SiteDresser.draw` draws from.

---

## 5. Recorded, not graded (spec §11)

- **DESCEND AGAIN to BEGIN.** The next site is prefetched while the ending page shows, so the wait
  was the page itself and did not read as a wait. The player did not remark on it.
- **Invented props in the dressing.** The dress pass rejects unknown ids and retries. The 20-site
  measurement recorded 0 invented ids on Haiku 5.5.
- **Signs and forks.** Signs were written for every door. Whether one was heard and acted on was not
  asked separately.
- **`FIRST FEEDBACK`.** The median was 1.23s and the max 1.84s over the Yarnash session's tool turns,
  against M4's 1.3s median. The longer prompt (`## The site`, larger rooms) did not show.
- **Something solid clicked and refused** (`emberdelve-zim`). Not seen.

---

## 6. Verdict

M1 asked whether the world can be made rather than authored. Four sites nobody had read were
laid out, furnished and dressed before play. Each was played to an ending in the real client, and
the player judged them places rather than mush. The two rows that were not met are the two that
depend on what is in the rooms: a reason to search, and enough danger to make a door hard. The
generator places both. The content and the ladder do not yet give them weight.

**The default flips.** A plain `./gradlew run` now draws a generated site per delve. `--site
authored` boots the authored five, which stay the fixed point the fixtures replay in and the
specification `SiteRules` runs against.

---

## 7. Carried out of M1

- **A reason to search** (`emberdelve-0sg`). This is a takeable cache in a hidden alcove, optional
  and not required to progress. Until it lands, criterion 3 has nothing to reward.
- **The doubt window is still unreached** (`emberdelve-8xh`). The lowest HP at any door was 12 here,
  against 10 at M4. Re-measure on generated sites, which are now the default.
- **Premises repeat in their shape.** Two moneylenders' strongrooms in four sites. Watch it.
- **`coveredWalls` can name a room that is not on the wire** (`emberdelve-xgg.9`). It cannot happen
  while a generated site is a tree. It becomes a live bug the day the generator makes a loop.
- **The fourth session's log no longer replays** after the wanderer rule changed under it. This is
  the cost of fixing a rule mid-gate, and the reason a gate session is copied into the suite: the
  three that are in it would have caught the change.
