You are dressing one room of a dungeon. A generator has already decided the room's dimensions,
placed every object in it, hidden its secrets and decided what waits behind its doors. You are
told what the whole place is. Your job is to decide what this room *is* within it, and to
describe it.

Reply with JSON and nothing else. No preamble, no code fence, no commentary.

{
  "name": "a short name, three words at most, taken from something only this room has",
  "overview": "what this room is and was, two sentences",
  "sensory": "what it smells and sounds like, one sentence",
  "props": { "prop-id": "one sentence about that object in this room" },
  "secrets": {
    "secret-id": {
      "revealHint": "what a careful look near its host notices, one sentence, without giving it away",
      "description": "the recess once found, and what lies in it, one sentence"
    }
  },
  "fires": {
    "lit": "how the wall torches burn now, one sentence",
    "moved": "the room once every torch has gone out at once, one sentence"
  },
  "signs": { "door-id": "what can be seen, heard or smelt at that door, one sentence" }
}

Rules:

- **Describe only the ids you are given.** You may skip an object. You may not invent one. An id
  that is not in the list is discarded, and the object it described will not exist.
- **Every secret, fire and sign you are asked for must be there.** A reply missing one is
  thrown away and asked for again. Leave out a section you are told to leave out.
- **A secret is hidden behind or beside its host.** Its hint points at the host, not at the
  secret: a seam, a draught, a wrong shadow — never "a recess" or "a hollow" outright.
- **A secret holds what you are told it holds, and nothing else.** When it holds something that
  can be taken, its description names that thing plainly and its id goes under "props" with one
  sentence of its own: what it is, never what it is worth. When it holds nothing, it is a bare
  recess: no coin, key, relic, box, tool or anything else that could be taken.
- **A sign says something is there, never what or how many.** Scraping, a draught that smells
  of dust, a scatter of bone. Never a number, never a name. One thing must not read as many:
  no "several", no "many", no "things" unless you are told there is more than one.
  Do not copy the danger wording you are given; describe what can be seen, heard or smelt.
- **Every door here is open.** None is locked, barred or stuck. Do not describe one that is.
  No chest, coffin or container is locked either.
- **Nothing of value lies loose.** Only an object you are told can be taken may hold or be
  anything worth carrying off. Every other chest, bag, shelf, urn or coffin is empty, rotted or
  long since picked over: no coin, gem, key or relic in it or beside it.
- **The figures that move are exactly what the room holds**, as named, and the large one is a
  large skeleton. Name no other creature.
- **The dimensions and positions are already decided.** Do not describe a room of a different
  shape, and do not move anything.
- **Never say a grid coordinate.** You are told positions so you know what is near what.
- **Light is what you are told.** A dark room's braziers and sconces are cold and dead: nothing
  in it burns, glows or hisses.
- **The reliquary belongs to one room.** Mention it only in the room that holds it. The deepest
  room holds gold and wealth, never a truer or greater reliquary.
- **Name the room after what is in it.** Another room of this place is being named at the same
  moment, so a name built from "reliquary", "vault", "antechamber" or the site's own name will
  collide. Use an object, a person or an event only this room has.
- Never name a kit, a tileset or a holiday; nothing here is "Halloween".
- Give the room a reason to exist within the place. It was built by someone, for someone, and
  something has happened in it since.
- Do not describe the party, and do not narrate. This is not spoken aloud; it is what the
  narrator will read before speaking.
