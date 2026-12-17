# Chrome: Ember & Filigree. The veil while exploring, filigree when the stakes arrive

**Status:** **Approved 2026-12-16**, with the review answers in §12 folded in. Drafted
2026-12-13 in Claude Design (revision 2: palette, top-right bar, combat party frame, action bar,
quick choices, frameless input, set-dressing ring). Epic: `emberdelve-chr`.
**Amends:** `docs/specs/2026-08-22-chrome-direction-design.md` (the "chrome spec"). Where the two disagree,
**this document wins for how the chrome looks and which regions exist in which mode.** The chrome
spec still wins on everything about timing, the die, `Clock`, and the wire, and every one of its
invariants (§14) stands. The reversals are listed in §2.
**Mockups:** the design canvas "Emberdelve HUD chrome" (claude.ai). The artboards named in §3
are the visual reference for every task here. **They are not exported into the repo** (§12,
answer 6). Numbers are for a 1600 × 900 reference window; the project lays out at 1920 × 1080
with `canvas_items` stretch, so every number here is multiplied by 1.2 in the scene (§12, call 1).
The room behind each mockup is a generated stand-in, not game art.

---

## 1. What this is for

The chrome spec made the frame into architecture so that the game would read as a roleplaying
game, not a well-behaved client. Play since then has added two things it did not plan for: a
narrator worth watching (Opus 5.5 in the prose slot, voiced), and M5's action economy, which puts
far more on screen during a fight. A permanent bezel spends a third of the window on both modes
equally. Exploration is where the DM talks most and the player needs least, so that is where the
frame should step back.

**Ember & Filigree** is one layout in two dresses:

- **Veil**: exploring, parleying, waiting on the DM. No panels. Scrims at the top and bottom, thin
  rings, and the narration set as large subtitles over the world. The camera frames the whole
  window.
- **Filigree**: combat, the check overlay, the reaction window. Gold 9-slice frames on every panel
  that carries stakes. The camera frames the rect left between them (chrome spec §9).

The rule for which dress a region wears: **frames appear when the stakes do.** Two things wear
neither dress and are the same in every mode: the **lintel line** (location, plus the light meter)
top left, and the **quiet bar** (verbs and camera) top right.

---

## 2. Decisions, and what they reverse

1. **The frame is no longer permanent.** This reverses chrome spec §2.1 ("the frame is
   architecture") and §2.2 ("the frame never changes") **for exploration only.** In combat the
   frame is the architecture that spec describes: rail, cards, chin.
2. **The flip is still the combat ceremony.** Every constant in chrome spec §5.3 is reused
   unchanged (§6.5). Anything new that animates on the flip goes through `arrival()`, so that a
   reconnect backdates it.
3. **One stream survives.** Exploration shows only the earlier and current lines of the same
   `TranscriptEntry` list, as subtitles. The journal button (`L`) opens the whole list. There are
   no tabs. In combat the stream lives in the chin. "Never fade a line that is still being said"
   applies to subtitles too.
4. **Materials are leather, bone and gold.** The chrome spec deliberately left this open for a
   later pass ("a later chrome pass may reopen materials"), and this is that pass. The panels are
   warm leather-brown, the keylines gold, the text bone. **Still no parchment.** Highlights on the
   board stay gold, never VTT cyan, and exit markers stay teal.
5. **The DM has a colour.** DM ember `#e8833a` means *the DM is present*: the narration mark, the
   ember line while `awaiting_dm`, the listening orb, and the input caret. Nothing else uses it.
   The action pip is light ink.
6. **The quiet bar is grey, not gold.** System verbs and the camera share one pill, top right, in
   every mode, at 55% opacity until it is hovered or focused, so they recede behind the game.
7. **The client computes nothing new.** Nameplates show `AC 12` and `+5` as the server ships them.
   **No hit-chance percentage, ever** (invariant #1). Legal moves, targets and actions stay
   `CombatView`'s lists.
8. **The skeleton's voice colour changes** from `#8fae72` (almost the allegiance green `#7fae56`)
   to pale violet `#c3b1dc`. It is the only change here to existing behaviour. Signed off
   2026-12-16 (§12, answer 5); every hostile shares it.
9. **The world does not end at the room** (§7). A ring of dark, unpickable scenery surrounds every
   room, so that the space reads as a place and not a diorama.

---

## 3. Screens, by artboard on the design canvas

| # | Artboard | Short name | What it fixes |
|---|---|---|---|
| 1 | Exploration: the DM has spoken, you answer | `01-explore` | The veil layout; the lintel line; the quiet bar; quick choices; voice listening |
| 2 | Exploration: awaiting the DM | `02-awaiting` | `awaiting_dm` said properly (chrome spec §7.1, veil form) |
| 3 | Skill check overlay, before the throw | `03-check-before` | Chrome spec §8.3 "before", in filigree, with the cap ring |
| 4 | Skill check overlay, settled | `04-check-after` | The sum spelled out; narration landing under it |
| 5 | Parley with a wary skeleton | `05-parley` | NPC speech in its own colour; the disposition chip; typing |
| 6 | Combat opens: the frame arrives | `06-combat-opens` | The flip mid-flight |
| 7 | Combat: your turn | `07-your-turn` | Cards, party frame, action bar, target plate, chin |
| 8 | Combat: enemy round, reaction window | `08-enemy-round` | Enemy round plate; the opportunity-attack prompt |
| K | Kit: tokens, frame and component states | `kit` | Every component and state; the 9-slice |
| M | Mode map | `mode-map` | Which region exists in which mode; flip timings |

Artboards A–D at the top of the canvas are the earlier exploration. Don't build them as screens:
A is the source for the combat party frame and action bar (now in screen 7), and C for the veil.
D's "contestable ruling" card is not in this spec, because it needs a server mechanism that does
not exist.

---

## 4. Regions by mode

`DM floor` is `Table.awaiting_dm`. A dash means the region is not in the tree.

| Region | Exploring | DM floor | Check overlay | Combat, yours | Combat, theirs |
|---|---|---|---|---|---|
| Lintel line | Location, objective line, divider, light meter | Same | Dimmed | Location + light meter | Same |
| Quiet bar | Inspect, torch, inventory, journal + log, map, rest · Q, compass, E | Verbs disabled, camera live | Hidden | Same bar, rest disabled | Same |
| Party | Veil rings, empty frames stacked below | Same | Dimmed | Filigree party frame under the lintel | Same |
| Turn cards | — | — | — | Active card gold + ember point | Active card red |
| Narration | Subtitles: the line being said, then fade | Your line echoed, then "The DM considers…" | Held until the die settles | Chin log | Chin log |
| Quick choices | Up to 3 rounded chips, keys 1–3 | Hidden | Hidden | — | — |
| Input | Frameless serif + ember caret; orb; listening state | Locked; ember line on the scrim | Locked | Chin input, open | Chin input, locked |
| Action bar | — | — | — | Header, economy column, 2 × 10 slots, End Turn | Enemy-round plate with spent pips |
| Attack readout | — | — | — | Chin, compact | Chin, compact |
| Check overlay | — | — | Over everything | Saves only | Saves only |
| Reaction window | — | — | — | — | Filigree prompt, capped |
| World markers | Door tags (teal) | Door tags | — | Legal moves (gold), target plate | Enemy path, target ring |
| Set-dressing ring | Always (§7) | Same | Dimmed with the scene | Same | Same |
| Error toast | On top, in every mode, always (chrome spec §7 rule 3) | | | | |

### Godot tree

`chrome.tscn` keeps its role: one `CanvasLayer` that owns no facts.

```
Chrome (CanvasLayer)
├─ Scrims            ColorRect gradients; strong in veil, lighter under filigree
├─ LintelLine        lintel.gd + objective line + divider + LightMeter
├─ QuietBar          replaces exploration_bar.gd: verbs | divider | Q / compass / E
├─ Party             PartyRail (veil rings + empty frames) / PartyFrame (filigree, combat)
├─ TurnCards         replaces combat_bar.gd's layout; keeps its constants and arrival()
├─ Narration         Subtitles (veil): same TranscriptEntry source as transcript.gd
├─ QuickChoices      up to 3 chips (behind W-sugg, §8)
├─ InputRow          VoiceOrb + input_box.gd, frameless (veil)
├─ ActionBar         combat: header, economy column, slot grid, End Turn
├─ Chin              filigree: readout + transcript.gd + input (combat)
├─ JournalPanel      full TranscriptEntry list, opened from the quiet bar or L
├─ WorldTags         door tag, target plate: Camera3D.unproject_position
├─ CheckOverlay      chrome spec §8.3, filigree
├─ ReactionPrompt    M5 only
└─ Overlay           Banner, Toast, Ending, Title (unchanged, on top)
```

Mode switching is one function on `Chrome` that subscribes to `Table.mode_changed`,
`Table.combat_opened`, `Table.combat_changed` and the `awaiting_dm` change, and sets each region's
visibility and dress. No region decides its own mode.

---

## 5. Theme and assets

### 5.1 Palette

One `Palette` script of `const Color`s (or Theme type variations) replaces the literals in
`combat_bar.gd`, `transcript.gd`, `party_badge.gd`, `exploration_bar.gd` and `dice_tray.gd`.

| Name | Hex | Use |
|---|---|---|
| Ground | `#0d0a08` | Window, behind everything |
| Leather | `#281d14` → `#13100a` | Filigree panel fill, a vertical gradient at about 96% opacity |
| Slot | `#33261a` → `#1b140e` | Action slots, cards, buttons |
| Track | `#2a1f15` | Empty bars, slot wells |
| Gold | `#c9a46a` | Keylines, tabs, dividers (at 30%), legal-move tint |
| Dim gold | `#7a6040` | Slots, cards and plates that are not active |
| Label | `#e0d2b4` | Labels, captions |
| Ink | `#d8cbb2` | Body UI text |
| Light ink | `#f3e8d3` | Emphasis, numbers, action pip, current subtitle |
| Muted | `#b9a88c` / `#9c8a6c` | Secondary text; earlier subtitle line |
| Quiet grey | `#b4b1ad` on `rgba(20,20,22,.5)` | The quiet bar only |
| Yours | `#7fae56` (bar gradient `#8fbe62` → `#4f7a32`) | Party allegiance |
| Theirs | `#b83a30` (text on dark `#f2b2a6`) | Enemy allegiance |
| Active / crit | `#f0d67a` | Whose turn; crit face; bonus pip and bonus-slot diamond |
| DM ember | `#e8833a` | The DM is present. Nothing else |
| Reaction | `#9fb8d8` | Reaction pip and window |
| Light meter | `#f0b45a` | Party light segments |
| Player voice | `#7fa8d0` | The player's lines and the "RODERICK SAYS" label |
| Skeleton voice *(changed)* | `#c3b1dc` | Was `#8fae72` |
| Exit marker | `#7fd6c8` | Door tags and door quads, in the world only |

Text contrast: `#9c8a6c` on leather is the floor for anything under 18 px.

### 5.2 Type

| Face | Use | Sizes at 1600 |
|---|---|---|
| Cinzel 700 | Names, labels, numbers on plates and cards; tracking 0.1–0.3 em | 10–17 px; 26 on cards; 60 for a DC |
| Alegreya italic 500 | Narration | 28 current subtitle, 18 earlier line, 16 in the chin |
| Alegreya 400 | What the player types or says (veil input) | 21 |
| Alegreya Sans 400/500/700 | All other UI copy and readouts | 12–17 |

All three are OFL (Google Fonts). Commit the TTFs under `godot/chrome/fonts/` with their OFL
text. Use `FontVariation` for the weights and `spacing_glyph` for tracking.

### 5.3 The filigree 9-slice

`godot/chrome/theme/frame_filigree.svg` (source, 96 × 96, corners 32, gold `#c9a46a` with an ember
gem at each corner), plus `frame_filigree_60.png` (margins 20, for 1080p) and
`frame_filigree_120.png` (margins 40, for 4K).

```
StyleBoxTexture "Filigree"
  texture = frame_filigree_60.png
  texture_margin_left/top/right/bottom = 20
  axis_stretch_horizontal/vertical = STRETCH
  draw_center = false          # the fill is a separate StyleBoxFlat under it
  content_margin_* = 22 (left/right), 20 (top/bottom)
```

Put a `StyleBoxFlat` (leather gradient, approximated as `#1f1710`, `shadow_size` 14,
`shadow_color` `#00000099`) under it with one `FiligreePanel` scene that draws both. Every
filigree region uses that one scene.

### 5.4 Component states

See `kit`. The ones a builder is most likely to get wrong:

- **Quiet bar:** 55% opacity at rest, 100% on hover or `focus_entered` of any child. Each button
  is a 44 px circle; a disabled one is `#6f685e` with its reason as a tooltip ("Not during
  combat", "Not while a hostile is in the room").
- **Action slot (42 px):** ready; hover or selected (gold ring and glow); uses left (count
  bottom-right in `#f0d67a`); bonus action (a small `#f0d67a` diamond bottom-left); not legal now
  (dimmed, disabled); empty (dashed `#c9a46a` at 28%). Whether a slot is legal is what the server
  says. The client never greys a slot by its own reasoning.
- **Economy pips** (in the action bar, not on the party frame): action is a light-ink disc, bonus
  a gold diamond, reaction a blue ring. Each is filled when available and outlined in `#7a6040`
  when spent. The reaction pip glows only while a window is open. Movement is "Move · 15 / 30 ft"
  over a gold bar.
- **Turn card:** active yours (gold border and an ember point under it), active theirs (red),
  waiting, dead (grey, name struck through, stays in the row).
- **Party:** veil ring (name only); combat frame (§6.6); 0 HP (greyscale, stays put); empty frame
  (dashed, stacked vertically under the member).
- **Voice orb:** idle (gold ring); listening (ember, glow, wave bars, live transcript); locked
  (dim).

---

## 6. Screen by screen: what drives it, and what it needs

**Buildable now** means the fields are on the wire today. **Needs** names the wire field,
milestone or decision it waits on.

### 6.1 The lintel line and the quiet bar (every mode)

- **Lintel line**, top left: the location ("THE CRYPT", from `lintel.gd`) over the objective line,
  then a 1 px gold divider at 30%, then the light meter. The objective line is a client caption
  switched on `holdingObjective`: "The reliquary lies somewhere below." while it's false, "You
  carry the reliquary. The way out is behind you." once it's true. The objective's name only
  reaches the client in the `EndingReport`, so the caption table holds it. In combat the
  objective line drops and the location and meter stay. *Buildable now.*
- **Light meter:** four segments from `partyLight`: `FULL` 4, `LOW` 2, `GUTTERING` 1, `FAILING` 1
  pulsing, `OUT` 0 with the label in theirs-red. *Buildable now.*
- **Quiet bar**, top right: Inspect, Torch, Inventory, Journal + log (`L`), Map, Rest | Q,
  compass, E. It replaces `exploration_bar.gd`.
  - *Buildable now:* Torch (`canSpendTorch`, with the count `torches` as a small badge), Rest
    (`canRest`), Journal + log (the JournalPanel), and the camera buttons (forwarding to the
    existing Q/E path).
  - *Needs a decision:* **Inspect**, **Inventory** and **Map** have no feature behind them yet.
    Ship them hidden. Inspect could become a pick mode that composes "I examine the <prop name>"
    into the input; that is client text over existing wire data and adds no rule. Inventory is
    where potions now live outside combat.
- *Built 2026-12-16 (`chr.4`).* The room's name is on the wire (`RoomView.name`,
  `emberdelve-eql`), so the lintel reads generated rooms too and the client caption table is gone.
  The potion stays in the quiet bar with its count as a badge (`emberdelve-8kf`: no second
  inventory UI), between Inspect and Torch. In combat the bar stands and its verbs are closed with
  "Not during combat", since the potion is the bonus action there. The first reason that holds is
  the tooltip: combat, the DM has the floor, a door waiting on an answer, then the verb's own
  (none left, no torch needed yet, a hostile in the room). The compass is decoration.

### 6.2 Exploring (01)

- **Party:** Roderick's veil ring (an HP arc in yours-green, name only) and two empty dashed frames
  stacked below. Invariant #2: the empty frames are the feature.
- **Door tag:** on hover of a doorway pick target: "NORTH DOOR" over "to <caption> · click to
  cross". The caption comes from the lintel's table, keyed by `Exit.toRoomId`; a `wayOut` exit
  reads "THE WAY OUT · leaving ends the delve". Teal, above the door square. *Buildable now.*
- **Subtitles:** the one sentence the voice is saying now, 28 px italic `#f3e8d3`, max width 940,
  centred, with a text shadow. The speaker label sits above in the speaker's colour (`THE DM` in
  ember with an ember diamond for the narrator). A line enters as `Clock` starts saying it
  (`Table.line_said`) and fades 0.9 s after the voice finishes it (`Clock.line_finished`). An
  unspoken line (voice off, or the player's typed line) stays for its reading time; a line a new
  turn cut from the voice never comes up. *Changed in playtest 2026-12-16:* the earlier line is
  gone, and nothing stays up once said; the journal is the record.
- **Quick choices:** up to three rounded chips (44 px, radius 22, number key 1–3) under the
  subtitles. **Clicking one is exactly typing it:** its text is sent as the player's input, through
  the normal turn, with no tool call and no shortcut. **Needs W-sugg** (§8). Hidden when the list is
  empty.
- **Input row:** the voice orb (56 px), then the input with **no box**: Alegreya 21 px on the scrim
  with a 2 px ember caret, and a label above ("HOLD V TO SPEAK, OR TYPE AND PRESS ENTER"). It is
  still `input_box.gd`'s `LineEdit`, restyled with an empty StyleBox.
- **Listening** (shown on screen 1): the orb turns ember with a glow, wave bars on the left, the
  label "LISTENING · RELEASE V TO SEND", and the live transcript where the typed text would be.
  **Speech-to-text is out of scope** (§9); until it exists the orb is hidden and the label reads
  "TYPE AND PRESS ENTER".
- *Built 2026-12-16 (`chr.7`).* The world reports the doorway the existing intent picked
  (`World.door_hovered`), so the tag adds nothing to picking. The caption names the room beyond
  only once the party has stood in it (`RoomView.visited`); before that it reads "to somewhere
  unseen". The tag follows the door while the camera turns and is never shown in a fight.
- *Built 2026-12-16 (`chr.5`).* The room fills the window and the stone bezel is gone; two
  gradient scrims (top and bottom) carry the type, and drop to 55% in a fight. One `InputBox` moves
  between the veil and the chin: frameless over the room, boxed in the chin, so its locking rules
  stay in one script. The chin is shown only while `Table.combat_beat` is set. Until `chr.8` and
  `chr.10`, every die is thrown in a centred check overlay, the combat roll included, and the
  door choice sits in the veil column above the input.

### 6.3 Awaiting the DM (02)

Triggered by `awaiting_dm`. Input and orb are locked at 55% ("THE DM HAS THE FLOOR", "Wait for the
DM…"), the quiet bar's verbs are disabled (the camera stays live), and a 1 px ember gradient line
runs across the top of the bottom scrim. The player's own line shows under the earlier narration,
in player-voice colour.

**"The DM considers…"** (three ember diamonds breathing, 22 px italic) shows **only if no roll is
thrown within 600 ms of the turn being sent**. That is exactly the tool-free turn, which
`docs/playtest-findings.md` records as 12% of turns. When a die is thrown, the die is the cover (ADR-0005). The
line leaves on the first committed narration line. This is presentation only and touches no
DM-path latency.

*Built 2026-12-16 (`chr.6`).* The turn counts as sent when `awaiting_dm` goes true; any thrown
die or any committed line that is not the player's answers it. The opening narration counts too,
so a slow first line gets the beat. The player's line while waiting is 22 px in their colour.

### 6.4 Check overlay (03, 04)

Chrome spec §8.3 and §8.4, unchanged in behaviour. This section only gives it a look:

- The scene is dimmed to `rgba(9,6,4,.74)`, with one filigree panel, 560 wide, centred.
- **Before:** the narration's last sentence in muted italic; the roller's name in their voice
  colour; "ATHLETICS CHECK" (Cinzel 30); "DIFFICULTY CLASS" and the number at 60 px in `#f0d67a`,
  **named before the die moves**; the die at 150 px inside an ember ring that drains over
  `PROMPT_CAP_MS`; and "CLICK THE DIE, OR PRESS SPACE / It throws itself in n seconds". Ship it
  auto-throwing first, as chrome spec §12 says; until the click lands, the ring and second line
  read "Throwing…".
- **After:** the face at size; then `14 + 3 = 17` with a caption under each term (*the die*,
  *strength*, *vs 15*); then SUCCESS in `#a9cf86` or FAILURE in `#e0705f`. The captions need
  `RollResult.modifierBreakdown`; until then, the middle caption is the skill's name. The panel
  rises to 64 px from the top as the narration starts underneath it, then dissolves.

*Built 2026-12-16 (`chr.10`).* `chrome/check_overlay.gd` builds the panel and fills it the frame
the roll is thrown, so the DC is up before the die moves; it reads every number from
`Tumble.caption` and `Tumble.sample` and every time from the tray's `dismiss_ms`, and nothing in
`Clock` changed. It auto-throws: the ring is drawn but does not drain, and the second line reads
"Throwing…". A save's middle caption is its ability in words (*strength*); a skill check's is the
skill. The tray now takes `only` and `except` purpose lists and a die-only mode with no
captions, so one script draws two dice: the overlay's (everything but ATTACK) and a 40 px
`ChinDice` beside the chin readout (ATTACK only, chrome spec §8.1). While a swing is in the air
the readout's old line is hidden, and the new one shows when its own roll lands. DAMAGE and
INITIATIVE still go straight to the log.

Simultaneous saves for one area spell or Turn Undead arrive in one `saveGroup`. The overlay
shows a column per creature and reveals the verdicts together when the last die lands.
Each roll keeps its own faces, modifier and transcript entry.

### 6.5 Parley (05)

- A nameplate over the creature: its name and a disposition chip ("wary", amber). **Needs
  `EntityView.disposition`** (a new closed enum mirroring `Disposition`). Without it, the name
  alone.
- The creature's lines run through the subtitles in its voice colour, with its name as the label.
  Who speaks is already the parser's decision (`[[speaker]]`).
- While typing, the input label becomes "RODERICK SAYS · ENTER TO SEND" in player-voice colour.
- Rest in the quiet bar is disabled while a hostile is in the room (`canRest`), with the tooltip
  "Not while a hostile is in the room".

### 6.6 Combat opens (06)

On `combat_opened(order_size)`:

1. **0 ms:** the sting. The scrims ease off and the objective line drops from the lintel.
2. **`BAR_IN_DELAY_MS` / `BAR_IN_MS`:** the card row's filigree slides in, and the **party frame**
   slides in under the lintel. The veil ring hands over to it and the empty frames stack under it.
   The subtitles fade once the queue commits their line.
3. **`CHIP_DELAY_MS + i × CHIP_STAGGER_MS`, each over `CHIP_IN_MS`:** cards drop 18 px into place
   from 50% opacity, each on its own tick, as `combat_bar.gd` does today.
4. **`CHROME_DELAY_MS`:** the action bar and the chin rise from the bottom.

The "COMBAT" word (Cinzel 34, tracking 0.42 em, gold rules either side) is **optional**. It lives
for the sting and leaves on `CLOSE_MS`. Cut it if it competes with the cards.

### 6.7 Your turn (07)

- **Cards:** initiative, name, allegiance bar and turn state, from `CombatView.order` and
  `activeId`. Never AC or conditions (chrome spec §6).
- **Party frame** (filigree, 236 wide, under the lintel at left 18, top 92): a 46 px portrait ring
  (gold and lit for the active member), name, class, an HP bar in yours-green with "14 / 20"
  printed on it, and an **AC shield** (22 × 24, the number inside). Condition chips go under the HP
  bar. *Needs:* class (a pregen table until the wire carries it), `Entity.ac` (`party_badge.gd`'s
  table until then), `Entity.conditions`.
- **Action bar** (filigree, bottom centre):
  - *Header row:* name, "HP 14/20", "AC 16", and tabs COMMON · FIGHTER · ITEMS · PASSIVES. The
    tabs filter the server's action list by category, which **needs a category on each M5
    action**. Until then, show COMMON only.
  - *Economy column* (112 wide): Action, Bonus and Reaction pips, and movement as
    "Move · 15 / 30 ft" (`movementRemaining` × 5 ft) over a bar. The pips live here, not on the
    party frame.
  - *Slot grid:* 2 × 10 slots of 42 px with a 5 px gap; hotkeys 1–0 on the first row, uses left,
    a bonus diamond, empty dashed wells. Today it holds Attack alone. M5 fills it from
    `CombatView`'s action list, each action with its own legal set (M5 §10a). Potion moves here as
    a bonus slot when M5 makes it one (M5 §7).
  - *End Turn:* a 78 px round button.
- **Hover tooltip** (filigree, 270 wide, over the hovered slot): name, economy cost, "+5 to hit ·
  1d8 + 3 slashing · 5 ft", and the weapon mastery line. All of it is shipped by the server; none
  of it is computed.
- **Target plate** over a hovered legal target: name, `AC 12`, allegiance bar, "Longsword +5 ·
  1d8 + 3". **Needs `Entity.ac`.** A distance chip ("5 ft") sits at the end of the move path when
  the attack needs a move first.
- **Chin** (filigree, bottom right): the compact readout on top (`Vessk 9 + 3 = 12 vs AC 16 ·
  MISS`, chrome spec §8.2), then the log, then the input. **In combat the input keeps its
  outlined box**, open on your turn ("Talk, taunt, try something odd…").

*Built 2026-12-16 (`chr.8`).* The flip runs on the existing `combat_bar.gd` constants, unchanged,
and a reconnect backdates every step from `combat_beat.opened_at`. The turn cards sit in a centred
filigree plate with ROUND over the number; the active card is gold for yours and red for theirs,
and the hero's carries an ember point. The party badge dresses itself as the filigree party frame
in a fight (portrait ring, class, HP printed on the bar, AC in a shield) at `px(20), px(94)`. The
action bar is a filigree panel at bottom centre with the header, the economy column and a round
END TURN; the chin is a filigree panel at bottom right with the readout, the log and the boxed
input ("Talk, taunt, try something odd…"). No percentage is printed anywhere in a fight. Interim
calls, each replaced by a later bead:
- Every die still throws in the centred check overlay until `chr.10`.
- Speed is not on the wire, so Move's ceiling is the most squares seen this turn ("15 / 15" if
  first seen mid-turn).
- On the enemy turn the pips read spent and Move reads "new turn next" until `chr.11` makes it the
  enemy plate.
- The verbs are the existing text buttons in flow rows until `chr.9`'s slot grid.
- The COMBAT word lives for the sting and is behind `ChromeFlip.COMBAT_WORD`.
- The debug bar sits on the top edge, centred between the lintel and the quiet bar; it is dev only.
  *Moved in playtest 2026-12-16:* it had been left floating over the room.

*Built 2026-12-16 (`chr.9`).* The verbs are 42 px slots in a two-by-ten grid, one grid per tab,
filed by the client's `ActionTabs` table (`godot/chrome/action_tabs.gd`); a test reads the server's
`CombatVerb` enum and fails if any verb has no tab, icon or slot, and a verb the table has never
heard of falls into COMMON. Tabs: COMMON, the hero's class (shown only with something in it) and
ITEMS; PASSIVES is hidden. Each slot carries a Lucide icon (ISC, `LICENSE-lucide.txt` beside them),
its hotkey on the first row (1 to 0, pressed only when lit), a gold diamond for a bonus action and
the uses left; empty places are dashed wells. The name, the counts by level and the cost are the
hover line, as the native tooltip, until a filigree tooltip with the server's attack numbers has
something to show. KNOCK DOWN, PUSH and the spells open as a row above the grid, which grows upward
so the grid never moves under the pointer.

### 6.8 Enemy round and reaction window (08)

- The active card is red. The action bar becomes one plate: a red diamond, "THE ENEMY ROUND",
  "Your actions return on your turn", the economy column showing spent pips (reaction still
  available), and "Move · new turn next". The chin input is locked.
- **Reaction prompt (M5 only):** a filigree panel near the creature that triggered it. It holds a
  "REACTION" label in reaction blue, a draining cap bar, the trigger ("Vessk is leaving your
  reach."), the offer ("Opportunity attack · Longsword +5 vs AC 12"), and two buttons:
  **STRIKE · R** and **Let it go · Esc**. **The cap behaves like the die's (chrome spec §8.4):**
  a click shortens it, and timing out declines, so a player who walks away never stalls the
  enemy round. **Needs a server-side reaction offer** (M5 §5) carrying the actor, the kind, the
  attack's numbers and a deadline. The answer is a normal client action, and the server decides
  what it does.

*Built 2026-12-16 (`chr.11`).* On a turn that is not the party's, the action bar's verbs give way
to a plate in the same place: a red diamond, THE ENEMY ROUND and "Your actions return on your
turn"; the pips read spent and the move line reads "Move · new turn next". The hero's reaction
is not on the wire on someone else's turn, so its pip reads spent too and glows only while a
Shield offer is open. The chin input locks with "Wait for your turn…" and sends nothing. The
target plate (§6.7) hangs over a creature the next click would strike, shove or cast at, as the
world reports it from the intent it already picked (the door tag's seam): name, `AC n` from
`Table.ac_of` (the fight's `armour` first) and an allegiance bar. It leaves when the turn passes.
The weapon line waits for the attack's numbers on the wire (`chr.23`).

*Built 2026-12-16 (`chr.12`).* M5's Shield prompt (`ServerMessage.ReactionPrompt`) left the
chip row for `chrome/reaction_panel.gd`, a filigree panel beside the attacker's head and kept on
screen. The incoming attack in `reactionPrompt` throws its die once. After it lands, the panel
shows the time left on the server's deadline, “Vessk's blow would hit · 18 against your AC 16”,
“Shield · +5 AC until your next turn”, **CAST SHIELD · R** and **Let it go · Esc**.
Both answers go through `Table.answer_reaction` with the actor and prompt ID. The server
declines on timeout. Only the matching `reactionResult` reaches the transcript and triggers
the strike animation. The offer copy is a small
closed table by spell, and an unknown spell reads as its own name. The trigger line names the
total and the AC as the wire gives them; it does not say whether Shield would turn the blow,
which is the server's call.

---

### 6.9 Title and ending (new, §12 answers 7 and 8)

No artboard draws these two screens. They are designed here in the same dress, and a mockup page
is judged before either is built (T13, T14). Both stay in `Overlay`, on top of everything, and
both keep every behaviour they have today; only the look and the layout change.

**Title.** The room is already built under it, so the title is a veil over a real crypt, not a
black card.

- A heavy scrim (Ground at 86% at the edges, 70% at the centre) over the live world.
- **EMBERDELVE** in Cinzel 700, 76 px, tracking 0.32 em, gold, with a faint ember glow; under it a
  gold rule at 40% with an ember diamond at its centre; then the line *"Something has been working
  at the lid from the inside."* in Alegreya italic 22, light ink.
- **CHOOSE WHO DESCENDS** (Cinzel 12, dim gold, tracking 0.3 em) over four pregen cards in
  filigree, 250 × 150 each, 18 apart: an icon in a 46 px gold ring, the class (Cinzel 20), the
  subclass and kit line from `title.gd`'s `PREGENS` (Alegreya Sans 13, muted), and the hotkey
  1–4 bottom-right. Hover or focus is the gold glow of §5.4's slot. **No numbers on the cards:**
  AC and HP are the server's and reach the client only once a hero exists.
- At the foot, in quiet grey: "SOUND ON · THE DM SPEAKS ALOUD".
- While the socket is down the cards are dimmed and disabled, and the foot reads "Waiting for the
  table…" with the three ember diamonds of §6.3 breathing. A click outside the cards still starts
  the session as the fighter, as now.

*Built (chr.14).* `title.gd` builds the screen in code over the live room. Each card is a flat
`Button` holding a `FiligreePanel`, so the glow is the button's focus and hover style and the frame
is the shared one; the ring is drawn, gold, rather than a `PartyRing`, whose arc is hit points.
Icons are Lucide `sword`, `venetian-mask`, `sun` and `wand-sparkles`. While the title is up,
`chrome.gd` takes the lintel, the party badge, the narration column and the debug bar to alpha 0,
because the mockup veils a room, not a table; alpha rather than `visible`, since each of those
already decides its own visibility. Keys 1 to 4 pick a card. The foot's 0.24 em tracking is not
applied: `ChromeFonts.ui` carries no tracking.

**Ending.** Centred, which also closes `emberdelve-vq3`.

- The scene dims to the check overlay's `rgba(9,6,4,.74)`, after the same delay the page waits on
  today (`delay_for`: the blow and the death clip on a loss, nothing on an extraction).
- One filigree panel, 520 wide. A label in Cinzel 12: **THE DELVE ENDS**. Then the sentence in
  Alegreya italic 30: light ink for an extraction, muted `#9c8a6c` for a loss, with the lintel's
  ember diamond beside it lit on an extraction and grey on a loss.
- A gold rule at 30%, then the ledger as rows, label left in Cinzel 12 dim gold and value right in
  Cinzel 15 bone: ROOMS 3 / 5, POTIONS 1 / 2, TORCHES 0 / 1, FIGHTS 2, LOOT 2 / 6 (M1 spec §7f, a count and never a value), and the objective row
  (THE RELIQUARY · carried out). The hurt line, when there is one, sits under them in Alegreya
  italic 16, muted. Every value is the `EndingReport`'s; the client adds up nothing.
- **DESCEND AGAIN** as a gold-keyed button (Enter), turning to "Laying out the site…" with the
  breathing diamonds while the server works, and back to DESCEND AGAIN if it answers with an
  error, as now.

*Built (chr.15).* `Overlay/Ending` is now a full-rect Control holding the dim and a
`FiligreePanel` centred over the playfield. The dim stops where the DM's last lines are, the chin
in a fight's dress and the veil's narration column otherwise, and thins out under that line
rather than ending, so the close stays readable (vq3). Two changes from the text above, both
judged from the screenshot: the diamond sits in the rule, as on the title, because beside a
sentence that wraps to two lines it stood off on its own; and an objective that fell with the
party reads "lost with the party", not "fell with him", which guessed the hero's pronoun. Enter
descends; a second press while the site is laid out sends nothing.

---

## 7. The set-dressing ring

A room floating in black reads as a diorama. Scenery past the playable grid (a colonnade, a raised
dais, far braziers, a drop-off into a glowing chasm, floor that darkens with distance) reads as a
place. Every mockup backdrop now has this ring. In the game it is a separate, purely cosmetic
layer, and five rules keep it from breaking things the project has already learned:

1. **Never a way out.** The 2026-09-06 playtest finding stands: *a hole in the wall is a way out.*
   The room's own walls stay whole. Scale is shown **above and beyond** them (taller columns,
   arches, a vault rising behind, distant light), never through gaps at walking height. A gap that
   must exist is visibly choked with rubble. Exit markers stay the only teal.
2. **Never a pick target.** "Only things you can act on are pick targets" (ADR-0011): dressing has
   no collision and no pick shape, and it never shadows a door or a token. It is not on the wire,
   and the server never knows about it.
3. **Works from all four corners.** Nothing tall may sit between any of the four fixed camera
   corners and the room. Keep the camera-facing sides of the ring low (rubble, drop-offs), or hide
   occluders per corner. With only four corners, a per-corner visibility list is cheap.
4. **Always darker than anywhere you have been.** The dressing must never read as a visited or
   walkable room. Use the same near-black unshaded treatment as `Room.Level.BLACK` neighbours, or
   distance fog, with the falloff starting at the room's edge. Its far lights are glow cards, not
   real lights; real lights would light the room by degrees (the M3 lesson).
5. **Authored per biome, varied by the generator.** It is a natural asset set for the Blender
   pipeline: a crypt colonnade kit, mine shafts and timbering, village outskirts. The
   generator places it around each layout, with procedural variation.

---

## 8. Wire fields and decisions: the chrome spec's §10, extended

| Field or decision | Needed by | Status |
|---|---|---|
| `Entity.conditions` | Condition chips (party frame, tokens) | Chrome spec §10, first |
| `Entity.ac` | AC shield, target plate, "vs AC" | Chrome spec §10 |
| `RollResult.modifierBreakdown` | Term captions in the check overlay | Chrome spec §10 |
| `Entity.portrait` | Portraits; initials until then | Chrome spec §10 |
| `Scene.roomName` | Lintel; the local caption table works until then | Chrome spec §10 |
| `EntityView.disposition` *(new)* | The wary chip in a parley | New, closed enum |
| Class on `PartyMember` *(new)* | "Fighter" on the party frame | Pregen table until then |
| `CombatView` economy, actions and a category per action | Pips, slot grid, tabs, uses left | M5 §10a |
| Reaction offer *(new message)* | The reaction prompt | M5 §5 reaction window |
| **W-sugg**: `SceneState.suggestions` *(new, decision)* | Quick choices | See below |

**W-sugg, quick choices.** Up to three short player-voice actions per exploration turn. This needs
a decision before it gets a field, because it is model text reaching the renderer. Two
constraints keep it inside the invariants:

1. A choice is **display text that, when clicked, becomes the player's typed input**. It never
   calls a tool and never maps to an engine verb, so the closed-enum rule (invariant #7) is not
   in play. It is the same class as narration.
2. It must not cost the DM path latency. Produce choices in the prose call (a trailing,
   parser-stripped block), or in the background synthesis pass, never in a call of its own in
   front of narration.

If either constraint fails, drop the feature; the free-text input is the game.

Each field is one Java record change, a GDScript reader and a test, **in one commit**, per the
existing rule.

---

## 9. Out of scope

- **Speech-to-text.** The listening state is designed (§6.2) but not built. Push-to-talk needs
  its own ADR: where transcription runs, the hold key, and keys kept server-side as with TTS.
- **Inventory and Map panels.** Their buttons are in the quiet bar; the panels themselves are not
  designed.
- **Contestable rulings** (artboard D).
- **A character sheet.** An `AGENTS.md` anti-goal; the party frame is not one.
- **Hit chances**, ever (§2.7).

---

## 10. Order of work, as beads under `emberdelve-chr`

The spec's original table, amended by §12. **This pass** is the first block; the second block is
filed and left for later.

| Bead | Task | Blocked by | Acceptance |
|---|---|---|---|
| `chr.1` T1 | `Palette` constants and fonts (Cinzel, Alegreya, Alegreya Sans, OFL texts beside them); existing chrome reads its colours from them | — | No colour literals left in `godot/chrome/*.gd`; every hostile voice `#c3b1dc`; `./test.sh` green |
| `chr.2` T2 | `FiligreePanel` scene from `frame_filigree_*.png` (§5.3) | T1 | Corners crisp at 1080p and 4K; content margins as specified |
| `chr.3` W-ac | `EntityView.ac`, the armour class now (Shield and Shield of Faith included): server field, GDScript reader and test in one commit | — | `party_badge.gd`'s AC table deleted; AC shown only from the wire |
| `chr.4` T4 | Lintel line + light meter; quiet bar (torch with count, rest, journal, camera; Inspect, Inventory and Map hidden) replacing `exploration_bar.gd`; JournalPanel (`L`) | T1, T2 | The top strip of artboard 1; 55% until hovered or focused; disabled buttons carry reasons; closes `emberdelve-eql` and `emberdelve-8kf` |
| `chr.5` T5 | Veil exploration: scrims, veil ring and empty frames, subtitles, frameless input with ember caret | T4 | Artboard 1 minus quick choices and voice; subtitles never drop a line mid-utterance |
| `chr.6` T6 | Awaiting-DM state, with the 600 ms "considers…" beat | T5 | Artboard 2; the beat never shows on a turn that throws a die |
| `chr.7` T7 | Door tag on doorway hover | T5 | Tag on hover only; ADR-0011 picking tests still green |
| `chr.8` T8 | The flip and combat layout: cards (reusing `arrival()`), party frame, action bar shell, chin with readout, log and input | T2, T4, W-ac | Artboards 6 and 7; reconnect backdates; §5.3 flip constants unchanged; COMBAT word behind one constant |
| `chr.9` M5-a | Slot grid, pips, uses left and tabs: tabs from the client `ActionTabs` table, icons Lucide plus our own | T8 | Slots, pips and legality only from `CombatView`; every `CombatVerb` has a tab (test); Lucide licence in the repo |
| `chr.10` T9 | Check overlay in filigree, auto-throwing | T2 | Artboards 3 and 4; DC drawn before the die moves; no `Clock` change |
| `chr.11` T11 | Enemy-round plate; target plate with AC | T8, W-ac | Artboard 8 minus the reaction prompt |
| `chr.12` M5-b | Shield prompt as the filigree reaction panel, capped by `timeoutMs` | T11 | Timeout declines; the enemy round never stalls; opportunity attacks stay automatic |
| `chr.13` | Title and ending mockup page, judged before T13/T14 are built | — | His yes on the page |
| `chr.14` T13 | Title screen (§6.9) | T1, T2, chr.13 | The mockup; behaviour unchanged |
| `chr.15` T14 | Ending screen (§6.9), centred | T1, T2, chr.13 | The mockup; closes `emberdelve-vq3` |

**Later, filed, not this pass:** `chr.16` T3 camera rect per mode; `chr.17` T10 click-to-throw;
`chr.18` T12 set-dressing ring; `chr.19` W-mod modifier breakdown; `chr.20` W-disp disposition;
`chr.21` W-sugg quick choices (decision first, §8); `chr.22` a server category per action, which
deletes `ActionTabs`.

Each wire field is one Java record change, a GDScript reader and a test, **in one commit**.

## 11. Open questions

Questions 5 and 7 are answered or deferred in §12; the rest stand.

1. **Subtitles versus a docked log while exploring.** The chrome spec put the log in a permanent
   chin; the veil trades it for two lines plus the journal. If players scroll back often, the
   journal may want to stay docked. That needs a played session.
2. **The card row past five combatants** (chrome spec §13.1). At 84 px cards, six fit before the
   row reaches the quiet bar at 1600.
3. **The 600 ms threshold for "considers…"** is a guess, like `PROMPT_CAP_MS`. Set it from a
   played session's `FIRST FEEDBACK` numbers.
4. **The COMBAT word** (§6.6): keep it or cut it after seeing it against the sting.
5. ~~**Skeleton voice colour** (§2.8) needs sign-off.~~ Signed: violet (§12).
6. **Quick choices** (W-sugg): build them, or keep the free-text input alone.
7. **What Inspect, Inventory and Map do** (§6.1). Shipped hidden this pass.

---

## 12. Review answers, 2026-12-16

Settled with Hampton one question at a time (grilling) before any of it was built. Where an
earlier section of this document says otherwise, this section wins.

### His answers

| # | Question | Answer |
|---|---|---|
| 1 | Which branch does this build on? | **The M5 branch.** M5 rewrote `combat_bar.gd` and most of the chrome tests; building on `main` would mean redoing the action bar after M5 merged. |
| 2 | How much of §10 is this pass? | **The screens plus `Entity.ac`.** T1, T2, T4–T9, T11, M5-a and M5-b, with W-ac done as its server field, reader and test in one commit. T3, T10, T12, W-mod, W-disp, W-sugg and server-side action categories are beads for later (below). |
| 3 | Where do the action bar's tabs come from, with no category on the wire? | **A client table.** `ActionTabs` maps each `CombatVerb` to a tab. It is presentation, like the lintel's room captions: it groups what the server already offers and greys nothing on its own. A verb missing from the table falls into COMMON, and a test fails if any `CombatVerb` has no entry. When the server ships a category per action, the table is deleted. |
| 4 | What draws the slot icons? | **Lucide plus our own.** Lucide (ISC) where it has a fit; our own SVGs in the same 24-unit, 2-stroke style where it does not (Shove, Grapple, Turn Undead and similar). Every icon is one SVG under `godot/chrome/icons/`, and Lucide's licence text sits beside them. |
| 5 | Does the skeleton's voice colour change (§2.8, open question 5)? | **Yes, to violet `#c3b1dc`.** |
| 6 | Do the board images go into git (§3)? | **No: the spec only, in `docs/specs/`.** The artboards stay on the Claude Design canvas "Emberdelve HUD chrome". `docs/design/hud/` is not created. The filigree frame (`frame_filigree.svg` and its two PNGs) is a code asset and does go in, under `godot/chrome/theme/`. |
| 7 | The title and ending screens are on no artboard. How far do they change? | **Designed new**, in the Ember & Filigree style (§6.9). |
| 8 | Is the new design checked before it is built? | **A mockup page first.** Both screens go on one page for him to judge before they are built in Godot; the rest of the chrome is built meanwhile. |

### The calls made without asking, and accepted

1. **Sizes scale by 1.2.** Every pixel number here is for a 1600 × 900 window; the project lays
   out at 1920 × 1080 with `canvas_items` stretch, so a number in this spec is multiplied by 1.2
   in the scene. 28 px subtitles are 34 px in `chrome.tscn`. `Palette.px(n)` does the sum once.
2. **One violet for every hostile.** `transcript.gd` colours by `Casting.kind_for`, so the brute,
   the ghoul and the rest share the skeleton's entry. Per-monster colours are not this pass.
3. **Spells under the class tab; PASSIVES hidden.** A wizard's or cleric's spells are filed under
   WIZARD or CLERIC. Nothing on the wire is a passive, so the tab is not drawn until something
   is.
4. **Unknown verbs fall into COMMON** (answer 3), with the test that keeps the table whole.
5. **Journal plus subtitles while exploring**, as §2.3 has it. Open question 1 (a docked log) is
   settled in play, not here.
6. **T3, the camera rect per mode, is left out.** Changing the camera's rect touches picking in
   the SubViewport (ADR-0011), and a picking bug is silent. Until T3, the camera frames the whole
   window in every mode and the filigree panels sit over the world's edge. A bead holds it.
7. **The COMBAT word is behind one constant** (`ChromeFlip.COMBAT_WORD`), so cutting it after
   seeing it against the sting (open question 4) is one line.
8. **Later, as beads:** quick choices (W-sugg), disposition (W-disp), the modifier breakdown
   (W-mod), click-to-throw (T10), the set-dressing ring (T12), the camera rect (T3) and a server
   category per action.

### What `Entity.ac` covers here

`EntityView.ac` is the creature's armour class as the server computes it, read wherever this spec
prints an AC: the party frame's shield, the target plate, the action bar header and "vs AC" in
the readout. `party_badge.gd`'s local AC table is deleted.

*Built 2026-12-16:* the scene's `EntityView.ac` is `CombatEngine.acOf`, and the fight also ships
`CombatView.armour`, every combatant's armour class by id. The scene is not resent when Shield
lands mid-round, and the combat view is, so in a fight the client reads `armour` and outside one
`ac` (`Table.ac_of`). Both come from the one method, so they cannot disagree. **Conditions are not a new field:**
M5 already ships them in `CombatView.effects`, so the chips read that list in combat and nothing
outside it. `Entity.conditions` outside combat waits for a condition that can outlast a fight.
