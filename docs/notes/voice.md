# Voice: the narration queue, the parser, and what play measured

Moved out of `AGENTS.md` on 2026-12-14. Read before changing `godot/autoload/clock.gd`, `NarrationParser`, `prompts/dm.md`, or anything that decides who speaks. The decision on markers is ADR-0015; narration as a text channel is ADR-0004.

> Parts of this were written for the retired Vite/React client (ADR-0006). Where a line names a browser or a web API, the rule carried over to Godot and the mechanism did not.

Narration is spoken through an **ordered queue** (`godot/autoload/clock.gd`): one line at a
time, strictly in arrival order, because two sentences talking over each other is the worst thing
a spoken DM can do. A new turn silences whatever is left from the last one.

`Table` calls `Clock.hold` for a dramatic roll. During combat `World` calls
`Clock.hold_for_motion` as a figure starts to move. The queue waits until that figure stops
or leaves the scene, even with voice disabled. Exploration travel leaves the queue free.

**Walking during speech** (`emberdelve-zlr`). The exploration bar still follows
`Table.actions_held()`. Floor clicks and doors use `Table.can_walk()`. Once the
server sends a quiet room the player can walk even before the DM's first word.
`Table.apply_diffs` starts a confirmed party walk immediately. A typed turn can
move a creature or start combat in reconcile, so its moves stay in sequence.
The client waits for that turn's `NarrationEnd` on the wire and for
`Clock.has_pending_effects()` to clear. A roll, queued board change, held fight
or reaction still blocks exploration. A click crossing retires the previous
room's `TurnSink` before the next scene. `Table` checks the scene that received
each queued completion. Only the new arrival can release its fight.

**The voice also paces the transcript.** The model streams a whole turn in about three seconds
and the voice takes twenty to say it, so text appended on arrival has the player speed-reading
ahead of the narrator. Each line is committed to the transcript by the queue, as it starts being
spoken — measured within 1ms of the utterance. No words-per-minute constant to tune, and it stays
correct if the voice changes. With voice off, lines reveal on arrival.
`Clock._drain` skips both `prime` and `speak` in that case. A call to
`HttpVoice.prime` alone starts a speech request.

Dropped lines are still revealed. Interrupting stops the *speech*, not the *record* — text that
vanished from the transcript because nobody got round to saying it would be a bug.

`VoiceBackend` is the seam. With a voice key, `TtsClient` requests ElevenLabs
Flash v2.5 on the server. The key stays there. Godot uses OS TTS when no key
is configured or an HTTP request fails. The queue advances on completion,
error or cancellation.

Casting is a small closed table matched by name prefix, so it degrades to pitch and rate on a
machine without those voices. On macOS: **Daniel** narrates, **Ralph** is the skeleton.

## Measured, and worth keeping

- **The parser decides who speaks, not the model.** The rule is one line: **quoted runs belong to
  the marked creature, everything else belongs to the narrator.** A marker names who is speaking
  and stays in force; an unmarked quotation goes to the last creature that spoke. Four separate
  model behaviours forced this, all observed in dry runs — opening with `[[skeleton]]` and never
  closing it, speaking twice off one marker, putting the marker *after* the dialogue, and
  omitting the marker entirely on a second line. Do not try to fix any of them with prompt text;
  that was tried first and it is not reliable.
- **Prompt and parser must agree.** `dm.md` used to say "return to `[[narrator]]` when the speech
  ends". The model obeyed — and then never re-marked the skeleton, so every later line of dialogue
  came out in the narrator's voice. The instruction was undoing the parser's own default. It now
  says the marker stays in force.
- **A blank line closes a quotation.** Models write unbalanced quote marks, and without this one
  stray `"` flips the parity and mis-voices the rest of the turn.
- **A new turn lets the sentence in the air finish** and drops the rest. Cutting a voice mid-word
  is jarring in a way that cutting between sentences is not. Only errors cut dead.
- **Writing more about brevity made the model more verbose.** Replacing the length rule with a
  seven-line explanation (speech rate, dead air, the arithmetic) took narration from 514 to 654
  characters a turn. Replacing it with two blunt lines took it to **393**. Terse instructions win
  on length; measure before believing an edit helped.
- **The prompt's own example was a markdown code fence, and the model copied the fence.** It
  arrived as a segment and got read aloud. `NarrationParser` now drops any segment with no letter
  or digit in it; the example is plain prose.
- **Narration costs about 20 characters per second of speech.** 400 characters is ~20 seconds the
  player sits through before acting. This is the real ceiling on turn length, not the token budget.

## Who and what is here

`DmService.partyIdentity` reads the party list for the room and the road.
With one member, “you” is that hero. The rest and Arcane Recovery cues use
the same second person. The six-turn window still carries earlier dialogue.
The current projection takes precedence when the scene has changed.

`Entities present` lists living occupants in this room. `The fight` names and
counts living opponents. `Dead` gives positions for bodies here and names
alone for earlier kills elsewhere in this site. An escapee can speak again
in the room it reached. Only a living creature here can supply the inferred
voice of an unmarked combat quotation. A marker for an absent or dead
speaker falls back to the narrator and clears that guess. The special
arrival voice for `[[skeleton]]` is available before its first spawn.

After a take, `worldState` omits the room's original overview and sensory
paragraphs. Either can still place the prize on the floor. It reports what
was taken here, the remaining props, current fires and ways out. A return
to a completed optional site records its prize as already recovered.
The abbey contract stays open while the hero carries the reliquary inside.
Only `RegionEnded(WON)` confirms fulfilment.

These are inputs to the DM. The parser controls speaker attribution.
It cannot check every claim in free prose. `ContinuityTest` checks the
inputs and voice choices against [Wren](../evidence/m6/phase-4-wren.md)
and [Corwin](../evidence/m6/phase-4-corwin.md).

## Combat narration

The DM does not go quiet when a fight starts, which was the loudest thing wrong with T10 — a
narrator who describes your exploration beautifully and then falls silent the instant a sword comes
out is the most obvious possible tell that nobody is running this game.

Measured: **708–782ms to first token, 1.3–1.6s total, 150–204 characters.** Far quicker than an
exploration turn, because there is no tool phase — nothing is left to adjudicate, so it is one
streaming prose call.

- **The engine states facts; the model writes prose.** `CombatSink.beat` carries plain sentences —
  "Vessk hits Roderick for 7 damage" — and never a word of description. Neither side does the
  other's job.
- **A wound is described, not counted.** The beat says "badly hurt", never "3 of 7". `dm.md`
  forbids reading hit points aloud, and handing the model a fraction is an invitation to read it.
- **The enemy's whole turn is one call**, move and swing together. One call per action would put
  combat on a five-second-per-click clock, which is what design doc §7's "dramatic beats only"
  exists to prevent. The player's own swings are narrated only on a kill, a crit or a fumble —
  decided structurally from the roll outcome and the diffs, never by reading the beat text.
- **The animation is the cover.** The enemy turn is still animating on the client when the prose
  call starts, exactly as the dice cover an exploration turn, so the narration is free rather than
  additive.
- **One narration at a time, and the asymmetry is deliberate.** Narration the *player* asked for
  (the opening, a typed turn) waits on the lock, because dropping it would silently swallow
  something they did. Narration the *engine* generated gives up, because a swing narrated ten
  seconds late is worse than one not narrated at all. Dropped beats are logged.
- **Walking into a fight announces the threat first** (`emberdelve-hwn`, `emberdelve-m6o.28`).
  A scene that arrives in combat stays in exploration until the introduction
  finishes. The client opens the initiative ceremony and sends `spoken`.
  The first enemy turn waits for that acknowledgement (60 s backstop).
- **A reaction's window starts when its panel shows, not when it is sent** (`emberdelve-3zf`).
  The panel queues behind the voice; counted from the wire, Shield's 8s ran out unseen twice in
  one fight. The client sends `reactionShown`, the server's 8s start there (45s backstop), and an
  offer dropped by a new turn is declined at once.
- **The debug bar and `end turn` are locked while the DM speaks.** Starting a fight halfway through
  the opening sentence is a state the game cannot otherwise reach, and it produced exactly the
  collision the lock now refuses.

Still open: attacking during an enemy-turn narration drops the kill's own narration. The fight
stays correct and goes silent, which reads as the DM losing interest. Rare — the window is about a
second and a half. Carried out of M0 undecided: either the board locks during narration or the
beat queues. See *Known, unfixed* below.

### Combat introductions

[Isolde’s expedition](../evidence/m6/phase-4-isolde.md#what-still-waits)
spent 25–35 seconds of speech on each of three enemy-first arrivals. In the
bat room all the text was in after 1.61 s. At 128 kbit/s the clips contained
35 s of audio. `TtsClient` measures the time to fetch each complete clip.
[ElevenLabs measures time to first audio](https://elevenlabs.io/docs/overview/intro)
and lists both Flash v2.5 and v4 Turbo at about 100 ms median before network
and application overhead. Changing models would leave the words to read.

When a crossing starts combat, `DmService` requests a single sentence locating
the immediate threat. A wary occupant alone keeps the normal room description.
The same short opening applies when a rest or a typed action starts a fight
before prose. Later combat beats keep their usual length.

`CombatIntroduction` takes the first complete narrator sentence that names
a living opponent or its kind in at most 96 characters. That limit is about
six seconds at the pace of Isolde’s three introductions. If no sentence fits,
the server names the opponents from the initiative order. The usual return
cutoff would risk losing the threat halfway through a sentence. Road and camp
fights use the same selection on the watch’s narration.

The other lines keep their original speakers and order in the log and journal.
`Narration.journalOnly` skips subtitles, synthesis and playback. For a live
check, compare the server’s `COMBAT INTRO` character count and source
(`sentence` or `roster`) with Godot’s `[combat]` time from holding the
incoming fight in `Table.set_scene` to releasing it for initiative. That
interval includes any earlier speech still playing and excludes the
initiative animation.

### Retreats and clearing victories

The DM gives a short factual line for a withdrawal, a flight through a door
or the final blow in a clearing (`emberdelve-b6r`). `WsHandler.Beats` sends
these lines straight to the journal and voice queue. They need no prose call.
The usual dramatic blows and first-round attacks still get combat prose.

`MonsterAi` reports a withdrawal after a real move away. Continuing the
same stance and ordinary skirmishing get no extra line. A creature trying
to flee a clearing can only fall back. In a dungeon, `CombatEngine.flee`
names the actual door once the creature has crossed it.

On victory, `BeatRenderer.clearingVictory` uses the killing event, including
a spell that grazed for lethal damage. `Table` keeps the clearing visible
through the last spoken line or for two seconds with speech off. A second
fight in the same camp waits for its own introduction. See the
[camp exercise](../evidence/m6/phase-4.md#the-recorded-journey).

## On the road

In the [phase 2 watch loop](overworld-exploration.md#the-watch-loop-in-phase-2),
`WatchLoop` supplies the words for quiet watches and recovery at dawn.
`finishCamp` records `Camped` once the party has survived the night.
It keeps any meeting or bell ahead of the written recovery line. The
same line follows a win in the second watch. A quiet camp needs no model.

`DmService.narrateJourney` sends the party identity, setting and observed
facts of an eventful watch to the prose model without tools or room history.
`NarrationParser` has an empty speaker list. `JourneyNarration` checks
each sentence before the server records it or sends it for speech.
It allows one complete sentence per fact in order, up to 160 characters
each, the same length as a quiet room return. It skips filler until it
sees the public words for the next fact, such as *paw* for a sign.
An oversized line, fragment or recognised aside ends selection. Any
remaining facts use the engine’s original words. This also covers a reply
that ends early. Extra sentences never enter the journal. The check is
lexical and cannot verify every detail a model might add.

The [camp incident](../evidence/m6/phase-4-corwin-glm.md#what-happened-after-camp)
has a regression in `ExpeditionTest`. The opening and inspection readings
bypass selection. The keyless trial always speaks the engine facts directly.

`WsHandler.JourneyVoice` sends the walk and warning before starting the prose
call. The road has its own worker so it cannot hold the room's narration lock.
Each sentence streams as a `Journey` frame and enters the session log.
No road sentence can release initiative. A hostile reaction opens the clearing
and uses the usual room narration and `spoken` hand-off.

A new watch, discovery or reading retires the previous call. The server counts
the facts already delivered and sends only the remainder to the journal
in plain words. The server discards
late tokens and errors from the retired call. On `newCue` or entry to a board,
`Clock.skip_journey` lets the current sentence finish and keeps the rest in the
journal without speaking or subtitling them. Steps and previews leave the
voice alone. The Vale HUD has its own subtitles.
The final strike and lines already in the queue play before a return to the
road. A typed `use_exit` that leaves a site ends that room's turn immediately.
`TurnSink.leftSite` hands the destination back to the socket.

### The commission and inspections

`WatchLoop.start` sends `Walk.opening()` once on a fresh expedition.
The opening and the card share the commission and Nell’s message.
`JourneyVoice.onFoot` sends the landscape and `NarrationEnd` for the
title click before the first `Journey` line. The hero can move while
the voice prepares the first sentence. Reconnecting just sends the view.

`Walk.View.firstReading` compares the read set before the order with the
one on the final card. This covers a click within reach and the last step
of an approach. `Delivery.READING` splits that card into sentences, including
closing quotation marks. The narrator reads them directly. Both the order
and the inspection keep their wording even without a prose model.

If the inspection spends a watch, the server sends the view with the
warning immediately. The watch’s narration precedes the reading.
On a hostile reaction `JourneyVoice.openFight` sends the reading to the
journal before the clearing scene. Only combat narration can hold initiative.

## The opening

In an expedition the title click starts the walk. Entering a site resets the DM,
sends its scene and calls `openScene`. After the regional ending the player picks
a fresh hero. A direct dungeon launch still opens the first delve on the title
click (§2 step 2). In that mode `WsHandler.restartOn` opens the next site after
extraction. It sends the scene before the opening. Godot's `Table` keeps the
party in play and holds the action bar until the voice reaches `NarrationEnd`.
A keyless server sends that message immediately. After `PARTY_LOST` a new session starts
at the title.
`DmService.openScene` runs the prose phase alone — there is nothing to adjudicate yet, so the
mechanics model is not consulted and the whole thing is one streaming call. Measured at
**515–712ms to first token, 1.8–3.1s total**.

- **It is phrased as a beat, not a request for a description.** "Open the session: what they walk
  into" gets prose; "describe the room" gets an estate-agent listing of its contents.
- **Asked for by the client, not pushed on connect.** A socket opening is not a player arriving.
  Browsers refuse to play audio until someone has clicked something, so narrating at connect meant
  the DM described the room to a page that could not make a sound — and the transcript, which is
  paced by the voice, drifted away from it. `godot/chrome/title.gd` sends `begin` from inside the click that
  unlocks audio; the ordering inside that handler is the whole mechanism. It also buys the sample
  bank time to decode, which is why the first roll of a session no longer loses its rattle.
- **Once per delve.** Reconnecting leaves the guard in place. `DmService.reset` clears the
  history and drops late prose from the last site. Room visits and repeat detection read
  `EventLog.delveEvents()` because different sites can reuse room ids. `debugOpen` bypasses
  the guard for tuning.
- **The instruction stays out of `history`;** only the reply goes in. Replaying stage direction
  every turn has the model treating it as something the player said.
