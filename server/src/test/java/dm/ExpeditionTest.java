package dm;

import com.fasterxml.jackson.databind.JsonNode;
import dm.ai.DmClient;
import dm.ai.DmService;
import dm.content.ContentLoader;
import dm.engine.DiceRoller;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.generate.SiteDresser;
import dm.model.Consumable;
import dm.model.Diff;
import dm.model.Event;
import dm.model.Exit;
import dm.model.RegionEnding;
import dm.region.Encounter;
import dm.region.Region;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import dm.woodland.Travel;
import dm.woodland.WatchLoop;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/** The live socket dispatcher, including the boundaries where a dungeon scene would be wrong. */
class ExpeditionTest {
    private final ContentLoader content = new ContentLoader();
    private final LinkedBlockingQueue<ServerMessage> frames = new LinkedBlockingQueue<>();
    private Expedition game = new Expedition(new AtomicLong(1)::getAndIncrement, null, "none", "none");
    private GameEngine engine;
    private WsHandler socket;

    private void connect(DiceRoller dice) {
        connect(dice, null);
    }

    private void connect(DiceRoller dice, DmClient prose) {
        engine = new GameEngine(content, new EventLog(), dice);
        var dm = prose == null ? null : new DmService(new ScriptedDmClient(), prose, engine,
                content.prompt("dm-tools"), content.prompt("dm"), content.prompt("dm-reconcile"));
        socket = new WsHandler(engine, dm, false, false, frames::add, null, game);
        socket.connect(null);
        assertInstanceOf(ServerMessage.Hello.class, frames.remove());
        assertInstanceOf(ServerMessage.RegionTitle.class, frames.remove());
        assertTrue(engine.log().events().isEmpty());
        send("begin", "pregen", "rogue");
    }

    private void send(String type, String... fields) {
        var message = Json.MAPPER.createObjectNode().put("type", type).put("actorId", "rogue");
        for (int i = 0; i < fields.length; i += 2) message.put(fields[i], fields[i+1]);
        socket.handleMessage(message);
    }

    private Travel travel() {
        return engine.state().travel().orElseThrow();
    }

    private JsonNode picture() {
        var frame = frames.stream().filter(ServerMessage.Woodland.class::isInstance)
                .reduce((a, b) -> b).orElseThrow();
        JsonNode body = Json.MAPPER.valueToTree(frame);
        assertEquals("woodland", body.path("type").asText());
        frames.clear();
        return body.path("data");
    }

    private void follow(String road) {
        send("travel", "action", "follow", "place", road);
        finishWalk();
        // Inspect the front door just off the end of the charted track.
        send("travel", "action", "walk", "place", road.equals("ORE_CARTS") ? "MINE" : "ABBEY");
        finishWalk();
    }

    private void finishWalk() {
        while (!travel().walk().route().isEmpty()) {
            frames.clear();
            send("travel", "action", "advance", "cell", travel().walk().route().getFirst().toString());
        }
    }

    private List<String> journeyLines() {
        return frames.stream().filter(ServerMessage.Journey.class::isInstance)
                .map(ServerMessage.Journey.class::cast).map(line -> {
                    assertFalse(line.journalOnly());
                    assertTrue(line.segment().isNarrator());
                    return line.segment().text();
                }).toList();
    }

    @Test void theCommissionIsReadOnceAfterTheMapAndThePlayerHasControl() {
        var prose = new ScriptedDmClient();
        connect(new ScriptedDiceRoller(6), prose);
        var opening = assertInstanceOf(ServerMessage.Woodland.class, frames.remove());
        assertInstanceOf(ServerMessage.NarrationEnd.class, frames.remove());
        var lines = journeyLines();
        String text = String.join(" ", lines);
        assertTrue(text.contains("Drowned Vale") && text.contains("Drowned Abbey"));
        assertTrue(text.contains("reliquary") && text.contains("missing crew"));
        assertTrue(text.contains("Nell"));
        String note = Json.MAPPER.valueToTree(opening).at("/data/view/note").asText();
        String message = note.substring(note.indexOf('“'), note.indexOf('”') + 1);
        assertTrue(text.endsWith(message));
        assertEquals("I’ve left the spare torches and healing draughts there.”", lines.getLast());
        assertFalse(text.matches("(?is).*(prison|miners|voices|white marks|forty-three).*"));
        assertTrue(prose.conversations().isEmpty());
        assertEquals(lines, engine.log().events().stream().filter(Event.NarrationLogged.class::isInstance)
                .map(Event.NarrationLogged.class::cast).map(Event.NarrationLogged::text).toList());
        assertEquals(0, travel().walk().spent());
        frames.clear();
        socket.connect(null);
        assertTrue(journeyLines().isEmpty(), "reattaching to a walk is not a departure");
        assertTrue(picture().at("/view/note").asText().contains(message));
    }

    @Test void readCorwinsFirstInspectionsExactlyAsSeenIncludingMatchesButNeverHisRereads() {
        var events = EventLog.load(Path.of("../docs/evidence/m6/20261224-203643-17ed2e34.jsonl")).events();
        // Order lines, including both a click from beside the clue and the last step of a walk.
        for (int line : List.of(343, 390, 405, 416, 422, 462, 475, 478, 864, 1245,
                1270, 1281, 1302, 1487, 1496, 2055, 2079, 2090)) {
            var log = new EventLog();
            events.subList(0, line - 1).forEach(log::append);
            engine = new GameEngine(content, log, new ScriptedDiceRoller(6));
            socket = new WsHandler(engine, null, false, false, frames::add, null, game);
            var request = assertInstanceOf(Event.TravelOrdered.class, events.get(line - 1)).request();
            send("travel", "actorId", request.actorId(), "action", request.action(),
                    "place", request.place(), "cell", String.valueOf(request.cell()));
            assertInstanceOf(ServerMessage.Woodland.class, frames.element());
            var lines = journeyLines();
            var card = picture();
            String note = card.at("/view/note").asText();
            assertFalse(note.isBlank(), "line " + line);
            // The bundle, mine and paper on the post are revisits. The bell stones currently
            // have the exact same inscription as the fork just read.
            boolean fresh = !List.of(422, 478, 864, 1281).contains(line);
            assertEquals(fresh, card.path("newCue").asBoolean(), "line " + line);
            assertEquals(fresh ? note : "", String.join(" ", lines), "line " + line);
            if (line == 416) assertEquals("Follow the white marks.”", lines.getLast());
            if (line == 1496) assertTrue(note.contains("three signatures"));
        }
    }

    @Test void corwinsFirstWarningStopsTheRouteBeforeTheFriendlyMeeting() {
        var file = Path.of("../docs/evidence/m6/20261224-203643-17ed2e34.jsonl");
        var replay = ReplayRunner.replay(file);
        assertTrue(replay.matched(), replay::firstDivergence);
        assertEquals(2027, replay.compared());
        var events = EventLog.load(file).events();
        var sign = events.stream().filter(Event.SignShown.class::isInstance)
                .map(Event.SignShown.class::cast).findFirst().orElseThrow();
        assertEquals(Encounter.BAT, sign.encounter());
        var throughStop = new EventLog();
        events.subList(0, events.indexOf(sign) + 2).forEach(throughStop::append);
        var stopped = throughStop.state().travel().orElseThrow();
        assertEquals(sign.cell(), stopped.walk().at());
        assertTrue(stopped.walk().route().isEmpty());
        var meeting = events.stream().filter(Event.ReactionRolled.class::isInstance)
                .map(Event.ReactionRolled.class::cast).findFirst().orElseThrow();
        assertEquals(Encounter.Reaction.FRIENDLY, meeting.reaction());
    }

    /** Walk back and forth by the bundle until reading it will spend the second watch.
     * Corwin has already seen the bat sign. Roll the meeting on this inspection. */
    private void inspectAtTheMeeting(DiceRoller dice) {
        var events = EventLog.load(Path.of("../docs/evidence/m6/20261224-203643-17ed2e34.jsonl")).events();
        var log = new EventLog();
        events.subList(0, 415).forEach(log::append);
        engine = new GameEngine(content, log, dice);
        // Hold an enemy-first meeting at NarrationEnd until the client acknowledges the threat.
        socket = new WsHandler(engine, null, false, false, frames::add, null, game)
                .withLiveTimings(WsHandler.REACTION_TIMEOUT_MS, WsHandler.REACTION_SHOW_TIMEOUT_MS);
        for (int cell : List.of(97145, 96467, 97145, 96467)) {
            send("travel", "actorId", "wizard", "action", "walk", "cell", String.valueOf(cell));
            send("travel", "actorId", "wizard", "action", "advance", "cell", String.valueOf(cell));
        }
        assertEquals(380, travel().walk().spent());
        frames.clear();
        send("travel", "actorId", "wizard", "action", "walk", "place", "BUNDLE");
        assertEquals(2, travel().watches());
        assertTrue(travel().readNellsNote());
    }

    @Test void aMeetingAndANewWarningShareTheStepWithTheWholeNote() {
        inspectAtTheMeeting(new ScriptedDiceRoller(6, 5, 1));
        assertInstanceOf(ServerMessage.Woodland.class, frames.element());
        var lines = journeyLines();
        var card = picture();
        assertFalse(card.path("warning").asText().isBlank());
        assertTrue(lines.getFirst().contains("greets you without hostility"));
        assertEquals(card.path("warning").asText(), lines.get(1));
        assertEquals(card.at("/view/note").asText(), String.join(" ", lines.subList(2, lines.size())));
    }

    @Test void whenAnInspectionOpensAFightTheNoteGoesToTheJournalAndOnlyTheThreatIsSpoken() {
        inspectAtTheMeeting(new ScriptedDiceRoller(1, 1, 6, 18, 2));
        assertTrue(engine.combat().isActive());
        assertTrue(frames.stream().anyMatch(ServerMessage.Scene.class::isInstance));
        var journal = frames.stream().filter(ServerMessage.Journey.class::isInstance)
                .map(ServerMessage.Journey.class::cast).toList();
        assertTrue(journal.stream().allMatch(ServerMessage.Journey::journalOnly));
        assertEquals("Follow the white marks.”", journal.getLast().segment().text());
        assertInstanceOf(ServerMessage.Scene.class, List.copyOf(frames).get(journal.size()));
        assertEquals(List.of("A giant bat moves to attack."),
                frames.stream().filter(ServerMessage.Narration.class::isInstance)
                        .map(ServerMessage.Narration.class::cast).filter(line -> !line.journalOnly())
                        .map(line -> line.segment().text()).toList());
        assertInstanceOf(ServerMessage.NarrationEnd.class, List.copyOf(frames).getLast());
    }

    private static final Path CORWIN = Path.of("../docs/evidence/m6/20261225-032354-b85d84e0.jsonl");
    private static final String RECOVERY = "Your night in camp restores your strength.";

    private static String narration(List<Event> events, int first, int last) {
        return events.subList(first - 1, last).stream().filter(Event.NarrationLogged.class::isInstance)
                .map(Event.NarrationLogged.class::cast)
                .map(Event.NarrationLogged::text).collect(java.util.stream.Collectors.joining());
    }

    @Test void corwinsBellAndRecoveryReachTheJournalAndVoiceWithoutTheCampDump() throws Exception {
        var replay = ReplayRunner.replay(CORWIN);
        assertTrue(replay.matched(), replay::firstDivergence);
        var events = EventLog.load(CORWIN).events();
        var log = new EventLog();
        events.subList(0, 2304).forEach(log::append);
        engine = new GameEngine(content, log, new ScriptedDiceRoller(3));
        var prose = new ScriptedDmClient(narration(events, 2312, 2317), narration(events, 2318, 2322));
        var dm = new DmService(new ScriptedDmClient(), prose, engine, "", "", "");
        socket = new WsHandler(engine, dm, false, false, frames::add, null, game);
        var camp = assertInstanceOf(Event.TravelOrdered.class, events.get(2304)).request();
        send("travel", "actorId", camp.actorId(), "action", camp.action());
        assertInstanceOf(ServerMessage.Woodland.class, frames.remove());
        var heard = new ArrayList<String>();
        while (!heard.contains(RECOVERY)) {
            var message = assertInstanceOf(ServerMessage.Journey.class, frames.poll(2, TimeUnit.SECONDS));
            assertFalse(message.journalOnly());
            heard.add(message.segment().text());
        }
        assertEquals("The abbey bell rings across the Vale. The watch inside is roused. " + RECOVERY,
                String.join(" ", heard));
        assertEquals(1, prose.conversations().size(), "only the bell needs a description");
        assertEquals(1, log.events().stream().filter(Event.Camped.class::isInstance).count());
        assertEquals(heard, log.events().stream().skip(2304).filter(Event.NarrationLogged.class::isInstance)
                .map(Event.NarrationLogged.class::cast).map(Event.NarrationLogged::text).toList());
        assertTrue(frames.isEmpty());
    }

    @Test void aBadRoadReplyFallsBackToTheObservedFactsEvenWhenTheProviderSendsOneChunk() {
        var events = EventLog.load(CORWIN).events();
        var sign = Encounter.WOLF.sign;
        var sight = "In sight: Drowned Abbey.";
        var prose = new ScriptedDmClient(narration(events, 2320, 2322), narration(events, 2322, 2322),
                narration(events, 1348, 1348), "Fresh paw prints mark the bank. " + narration(events, 2320, 2322),
                "Fresh paw prints mark the bank. You see the abbey uphill. " + narration(events, 2320, 2322));
        connect(new ScriptedDiceRoller(6), prose);
        var heard = new ArrayList<String>();
        var warning = new WatchLoop.Observation(WatchLoop.Activity.TRAVEL, List.of(sign), WatchLoop.Delivery.NARRATE);
        var both = new WatchLoop.Observation(WatchLoop.Activity.TRAVEL, List.of(sign, sight), WatchLoop.Delivery.NARRATE);
        for (var cue : List.of(both, warning, warning, both, both)) {
            engine.road().narrate(cue, segment -> heard.add(segment.text()));
        }
        assertEquals(List.of(sign, sight, sign, sign, "Fresh paw prints mark the bank.", sight,
                "Fresh paw prints mark the bank.", "You see the abbey uphill."), heard);
    }

    @Test void corwinsSightingsKeepTheDescriptionAndSkipTheIdentityAndStageDirections() {
        var events = EventLog.load(CORWIN).events();
        var prose = new ScriptedDmClient(narration(events, 559, 560), narration(events, 1348, 1352),
                narration(events, 1947, 1951), narration(events, 1627, 1634),
                "We need to mention the paw prints.", "Fresh paw prints " + "go on ".repeat(30) + "forever.");
        connect(new ScriptedDiceRoller(6), prose);
        var heard = new ArrayList<String>();
        var sign = Encounter.WOLF.sign;
        for (String fact : List.of("In sight: Abandoned Mine.", "In sight: Drowned Abbey.",
                "In sight: Sealed doorway.", sign, sign, sign)) {
            var cue = new WatchLoop.Observation(WatchLoop.Activity.TRAVEL, List.of(fact), WatchLoop.Delivery.NARRATE);
            engine.road().narrate(cue, line -> heard.add(line.text()));
        }
        assertEquals(List.of("Ahead of you stands an abandoned mine.", "The Drowned Abbey stands within your sight.",
                "A sealed doorway stands within your sight.", "Fresh paw prints cross the path ahead.", sign, sign), heard);
    }

    /** Models a slow provider that can keep sending tokens even after cancellation. */
    private static final class HeldProse implements DmClient {
        final java.util.function.Predicate<List<ChatMessage>> hold;
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch finished = new CountDownLatch(1);
        final AtomicBoolean timedOut = new AtomicBoolean();

        HeldProse(java.util.function.Predicate<List<ChatMessage>> hold) {
            this.hold = hold;
        }

        @Override public String modelId() { return "slow-road"; }
        @Override public long ping() { return 0; }
        @Override public TurnResult streamTurn(List<ChatMessage> chat, JsonNode tools, DmListener sink) {
            if (!hold.test(chat) || started.getCount() == 0) {
                sink.onTextDelta("Inside the mine.");
                return new TurnResult("Inside the mine.", List.of());
            }
            if (chat.getLast().content().contains("abbey bell")) {
                sink.onTextDelta("Wet stone gleams as the abbey ");
                sink.onTextDelta("bell stirs. ");
            }
            started.countDown();
            try {
                while (release.getCount() > 0) {
                    try {
                        if (!release.await(4, TimeUnit.SECONDS)) {
                            timedOut.set(true);
                            break;
                        }
                    } catch (InterruptedException ignored) { }
                }
                sink.onTextDelta("Late on the road. ");
                return new TurnResult("Late on the road.", List.of());
            } finally {
                finished.countDown();
            }
        }
    }

    @Test void aNewWatchOvertakesAnUnfinishedStreamWithoutWaitingForItsLastSentence() throws Exception {
        var slow = new HeldProse(chat -> chat.getLast().content().contains("abbey bell"));
        connect(new ScriptedDiceRoller(6), slow);
        // At the safe start, watch nine reveals wet stone and stirs the bell.
        for (int i = 0; i < 4; i++) send("travel", "action", "camp");
        frames.clear();
        try {
            send("travel", "action", "camp");
            assertTrue(slow.started.await(2, TimeUnit.SECONDS));
            assertInstanceOf(ServerMessage.Woodland.class, frames.remove());
            var first = assertInstanceOf(ServerMessage.Journey.class, frames.poll(2, TimeUnit.SECONDS));
            assertEquals("Wet stone gleams as the abbey bell stirs.", first.segment().text());
            assertEquals(1, slow.finished.getCount());
            send("travel", "action", "camp");
            var older = assertInstanceOf(ServerMessage.Journey.class, frames.remove());
            assertTrue(older.journalOnly());
            assertEquals(RECOVERY, older.segment().text(), "only the unspoken recovery goes to the journal");
            assertInstanceOf(ServerMessage.Woodland.class, frames.remove());
            var next = assertInstanceOf(ServerMessage.Journey.class, frames.poll(2, TimeUnit.SECONDS));
            assertFalse(next.journalOnly());
            assertTrue(next.segment().text().contains("watch inside is roused"), "watch eleven rings the bell");
            var dawn = assertInstanceOf(ServerMessage.Journey.class, frames.poll(2, TimeUnit.SECONDS));
            assertEquals(RECOVERY, dawn.segment().text());
        } finally {
            slow.release.countDown();
        }
        assertTrue(slow.finished.await(2, TimeUnit.SECONDS));
        assertNull(frames.poll(150, TimeUnit.MILLISECONDS));
    }

    @Test void aDoorDuringTheOpeningCannotDeliverOldSpeechOrEndTheNewArrival() throws Exception {
        var slow = new HeldProse(chat -> !chat.getFirst().content().contains("party's journey"));
        connect(new ScriptedDiceRoller(6), slow);
        follow("ORE_CARTS");
        send("travel", "action", "enter", "place", "ABANDONED_MINE");
        try {
            assertTrue(slow.started.await(2, TimeUnit.SECONDS));
            frames.clear();
            var door = engine.room().exits().stream().filter(e -> !e.wayOut()).findFirst().orElseThrow();
            send("enterExit", "exitId", door.id());
            assertInstanceOf(ServerMessage.Scene.class, frames.remove());
        } finally {
            slow.release.countDown();
        }
        var arrival = assertInstanceOf(ServerMessage.Narration.class, frames.poll(2, TimeUnit.SECONDS));
        assertEquals("Inside the mine.", arrival.segment().text());
        assertTrue(arrival.journalOnly(), "the new room's scenery stays in the journal");
        var foe = assertInstanceOf(ServerMessage.Narration.class, frames.poll(2, TimeUnit.SECONDS));
        assertFalse(foe.journalOnly());
        assertEquals("You face a zombie.", foe.segment().text());
        assertInstanceOf(ServerMessage.NarrationEnd.class, frames.poll(2, TimeUnit.SECONDS));
        assertNull(frames.poll(150, TimeUnit.MILLISECONDS));
        assertTrue(engine.log().delveEvents().stream().noneMatch(e -> e instanceof Event.NarrationLogged n
                && n.text().contains("Late on the road")));
    }

    @Test void theWarningAndANewRouteArriveWhileTheFirstWordIsStillPending() throws Exception {
        var slow = new HeldProse(chat -> java.util.Arrays.stream(Encounter.values())
                .anyMatch(encounter -> chat.getLast().content().contains(encounter.sign)));
        connect(ExpeditionDemo.ambush(), slow);
        int home = travel().walk().at();
        try {
            send("travel", "action", "follow", "place", "ORE_CARTS");
            finishWalk();
            assertTrue(slow.started.await(2, TimeUnit.SECONDS));
            assertFalse(slow.timedOut.get(), "the socket waited for prose");
            assertInstanceOf(ServerMessage.Woodland.class, frames.element());
            var stop = picture();
            assertEquals(2, stop.path("watches").asInt(), "seed 1 spends its first watch in safety");
            assertFalse(stop.path("warning").asText().isBlank());
            assertTrue(stop.at("/view/route").isEmpty());
            assertEquals(travel().walk().at(), stop.at("/view/at").asInt());
            send("travel", "action", "walk", "cell", String.valueOf(home));
            assertFalse(picture().at("/view/route").isEmpty());
            int next = travel().walk().route().getFirst();
            send("travel", "action", "advance", "cell", String.valueOf(next));
            assertEquals(next, picture().at("/view/at").asInt());
            assertEquals(1, slow.finished.getCount());
        } finally {
            slow.release.countDown();
        }
        assertTrue(slow.finished.await(2, TimeUnit.SECONDS));
        var words = assertInstanceOf(ServerMessage.Journey.class, frames.poll(2, TimeUnit.SECONDS));
        assertFalse(words.journalOnly());
        assertEquals(travel().warning().orElseThrow().encounter().sign, words.segment().text(),
                "a generic late reply cannot replace the sign");
        assertTrue(frames.isEmpty(), "the road never hands off initiative");
    }

    @Test void enteringTheMineDoesNotWaitForRoadProseOrReceiveItsLateWords() throws Exception {
        var slow = new HeldProse(chat -> chat.getLast().content().contains("Abandoned Mine"));
        connect(new ScriptedDiceRoller(6), slow);
        try {
            // Walk to the approach without inspecting it. A reading would already have
            // overtaken the sighting before we could test the crossing itself.
            send("travel", "action", "follow", "place", "ORE_CARTS");
            finishWalk();
            int mine = picture().at("/view/markers/MINE").intValue();
            send("travel", "action", "walk", "cell", Integer.toString(mine));
            finishWalk();
            assertTrue(slow.started.await(2, TimeUnit.SECONDS));
            assertFalse(slow.timedOut.get());
            frames.clear();
            send("travel", "action", "enter", "place", "ABANDONED_MINE");
            var entry = assertInstanceOf(ServerMessage.Journey.class, frames.remove());
            assertTrue(entry.journalOnly());
            assertTrue(entry.segment().text().contains("Abandoned Mine"));
            assertInstanceOf(ServerMessage.Scene.class, frames.remove());
            var opening = assertInstanceOf(ServerMessage.Narration.class, frames.poll(2, TimeUnit.SECONDS));
            assertEquals("Inside the mine.", opening.segment().text());
            assertInstanceOf(ServerMessage.NarrationEnd.class, frames.poll(2, TimeUnit.SECONDS));
        } finally {
            slow.release.countDown();
        }
        assertTrue(slow.finished.await(2, TimeUnit.SECONDS));
        assertNull(frames.poll(200, TimeUnit.MILLISECONDS), "no late words or second end of turn");
        assertTrue(engine.log().delveEvents().stream().noneMatch(e -> e instanceof Event.NarrationLogged n
                && n.text().contains("Late on the road")));
    }

    @Test void inspectingTheMineOvertakesItsSightingAndTheSameClueStaysQuietOnReturn() throws Exception {
        var slow = new HeldProse(chat -> chat.getLast().content().contains("Abandoned Mine"));
        connect(new ScriptedDiceRoller(6), slow);
        try {
            send("travel", "action", "follow", "place", "ORE_CARTS");
            finishWalk();
            assertTrue(slow.started.await(2, TimeUnit.SECONDS));
            frames.clear();
            send("travel", "action", "preview", "place", "MINE");
            assertTrue(journeyLines().isEmpty());
            assertEquals("Inspect · Abandoned Mine", picture().path("label").asText());
            send("travel", "action", "walk", "place", "MINE");
            finishWalk();
            var sighting = assertInstanceOf(ServerMessage.Journey.class, frames.remove());
            assertTrue(sighting.journalOnly());
            assertTrue(sighting.segment().text().contains("Abandoned Mine"));
            assertInstanceOf(ServerMessage.Woodland.class, frames.element());
            var sentences = journeyLines();
            String note = picture().at("/view/note").asText();
            assertTrue(note.startsWith("White stripes"));
            assertEquals(note, String.join(" ", sentences));
            assertEquals(1, slow.finished.getCount());
            int spent = travel().walk().spent();
            send("travel", "action", "walk", "place", "MINE");
            assertEquals(spent, travel().walk().spent());
            assertTrue(journeyLines().isEmpty());
            assertEquals(note, picture().at("/view/note").asText());
        } finally {
            slow.release.countDown();
        }
        assertTrue(slow.finished.await(2, TimeUnit.SECONDS));
        assertNull(frames.poll(150, TimeUnit.MILLISECONDS));
    }

    @Test void thePlayedJourneyThroughTheCampAndAbbeyReplaysToTheSameLedger() {
        var file = Path.of("../docs/evidence/m6/expedition.jsonl");
        var replay = ReplayRunner.replay(file);
        assertTrue(replay.matched(), replay::firstDivergence);
        assertEquals(687, replay.compared());
        var log = EventLog.load(file);
        assertEquals(2, log.events().stream().filter(Event.Camped.class::isInstance).count());
        assertEquals(1, log.events().stream().filter(Event.PartySpawned.class::isInstance).count());
        assertEquals(new ServerMessage.RegionOver(RegionEnding.WON, List.of("Drowned Abbey"), 0, 7),
                Expedition.report(new GameEngine(content, log, new ScriptedDiceRoller(6))));
    }

    @Test void onlyThePickedPartyAndPublicSurveyCrossTheWire() throws Exception {
        connect(new ScriptedDiceRoller(6));
        var map = picture();
        assertEquals("rogue", map.at("/members/0/kind").asText());
        assertEquals(11, map.path("deadline").asInt());
        assertTrue(map.path("entrance").isEmpty());
        assertEquals(2, map.at("/land/chart/sites").size());
        assertFalse(map.toString().contains("ANCIENT_PRISON"));
        assertTrue(Json.MAPPER.writeValueAsBytes(map).length < 4 * 1024 * 1024);
        int before = engine.log().events().size();
        assertThrows(IllegalArgumentException.class, () -> send("travel", "action", "enter", "place", "DROWNED_ABBEY"));
        assertThrows(IllegalArgumentException.class, () -> send("travel", "action", "camp", "actorId", "fighter"));
        assertThrows(IllegalArgumentException.class, () -> send("begin"));
        assertThrows(IllegalArgumentException.class, () -> send("restart"));
        assertThrows(IllegalArgumentException.class, () -> send("debugStartCombat"));
        send("travel", "action", "followPreview", "place", "ORE_CARTS", "id", "9");
        assertEquals(9, picture().path("id").asInt());
        assertEquals(before, engine.log().events().size());
        send("travel", "action", "camp");
        var camp = picture();
        assertFalse(camp.has("land"));
        assertEquals(2, camp.path("watches").asInt());
        assertEquals(1, engine.log().events().stream().filter(Event.PartySpawned.class::isInstance).count());
    }

    @Test void sightingStartsOnePassWhileThePartyKeepsWalkingAndReusesItOnReturn() throws Exception {
        var calls = new AtomicLong();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        game = new Expedition(() -> 1, (layout, premise) -> {
            // The road can also afford a distant view of the abbey.
            if (!premise.name().equals("Abandoned Mine")) return ExpeditionDemo.delayed(0).dress(layout, premise);
            calls.incrementAndGet();
            assertEquals(5, layout.rooms().size());
            started.countDown();
            try {
                assertTrue(release.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            return ExpeditionDemo.delayed(0).dress(layout, premise);
        }, "none", "none");
        connect(new ScriptedDiceRoller(6));
        assertEquals(2, picture().at("/land/chart/sites").size());
        send("travel", "action", "followPreview", "place", "ORE_CARTS");
        assertThrows(IllegalArgumentException.class, () -> send("travel", "action", "enter", "place", "ABANDONED_MINE"));
        assertEquals(0, calls.get());
        try {
            send("travel", "action", "follow", "place", "ORE_CARTS");
            finishWalk();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            send("travel", "action", "walk", "place", "MINE");
            finishWalk();
            assertEquals("ABANDONED_MINE", picture().at("/entrance/id").asText());
            assertThrows(IllegalArgumentException.class, () -> send("travel", "actorId", "wizard",
                    "action", "enter", "place", "ABANDONED_MINE"));
            assertTrue(engine.log().events().stream().noneMatch(e -> e instanceof Event.SiteChosen
                    || e instanceof Event.SiteDressed || e instanceof Event.RoomDressed));
        } finally {
            release.countDown();
        }
        for (int visit = 0; visit < 2; visit++) {
            send("travel", "action", "enter", "place", "ABANDONED_MINE");
            assertEquals(Region.Place.ABANDONED_MINE, travel().inside().orElseThrow());
            send("enterExit", "exitId", wayOut());
        }
        assertEquals(1, calls.get());
        assertEquals(2, engine.log().events().stream().filter(Event.SiteDressed.class::isInstance).count());
        // Even the same seed in a fresh expedition must have its own words.
        frames.clear();
        connect(new ScriptedDiceRoller(6));
        follow("ORE_CARTS");
        send("travel", "action", "enter", "place", "ABANDONED_MINE");
        assertEquals(2, calls.get());
    }

    @Test void aFailedSightingIsReportedOnlyAtTheDoorAndAnExplicitRetryStartsFresh() {
        var calls = new AtomicLong();
        game = new Expedition(() -> 1, (layout, premise) -> {
            if (premise.name().equals("Abandoned Mine") && calls.incrementAndGet() == 1)
                throw new SiteDresser.DressFailed("missing room");
            return ExpeditionDemo.delayed(0).dress(layout, premise);
        }, "none", "none");
        connect(new ScriptedDiceRoller(6));
        follow("ORE_CARTS");
        assertEquals("ABANDONED_MINE", picture().at("/entrance/id").asText());
        assertThrows(SiteDresser.DressFailed.class,
                () -> send("travel", "action", "enter", "place", "ABANDONED_MINE"));
        assertTrue(travel().outdoors());
        assertTrue(engine.log().events().stream().noneMatch(Event.SiteChosen.class::isInstance));
        send("travel", "action", "enter", "place", "ABANDONED_MINE");
        assertEquals(2, calls.get());
        assertEquals("equipment cache", engine.scene().objectiveName());
    }

    @Test void optionalExitGoesBackToTheDoorWithoutSendingAnotherLandscapeOrADelveEnding() {
        connect(new ScriptedDiceRoller(6));
        follow("ORE_CARTS");
        assertEquals("ABANDONED_MINE", picture().at("/entrance/id").asText());
        int at = travel().walk().at(), watches = travel().watches();
        send("travel", "action", "enter", "place", "ABANDONED_MINE");
        var scene = assertInstanceOf(ServerMessage.Scene.class, frames.remove()).scene();
        assertEquals("equipment cache", scene.objectiveName());
        assertThrows(IllegalArgumentException.class, () -> send("travel", "action", "camp"));
        frames.clear();
        send("enterExit", "exitId", wayOut());
        assertFalse(frames.stream().anyMatch(ServerMessage.Scene.class::isInstance));
        var back = picture();
        assertFalse(back.has("land"));
        assertEquals(at, back.at("/view/at").asInt());
        assertEquals(watches + 1, back.path("watches").asInt());
        send("travel", "action", "camp");
        assertEquals(watches + 3, picture().path("watches").asInt());
        socket.connect(null);
        assertTrue(picture().has("land"), "a newly attached client needs the surface");
    }

    @Test void thePaintIsVisibleBeforeReadingAndTheNoteExplainsItEvenWithoutTakingTheBundle()
            throws InterruptedException {
        connect(new ScriptedDiceRoller(6));
        follow("ORE_CARTS");
        var prose = new ScriptedDmClient();
        var dm = new DmService(new ScriptedDmClient(), prose, engine, content.prompt("dm-tools"),
                content.prompt("dm"), content.prompt("dm-reconcile"));
        // No dress calls. Inspecting only the mine entrance has left the note unread.
        socket = new WsHandler(engine, dm, false, false, frames::add, null, game);
        String first = mineEntrance(prose, false);
        send("enterExit", "exitId", wayOut());
        send("travel", "action", "walk", "place", "BUNDLE");
        finishWalk();
        send("travel", "action", "walk", "place", "MINE");
        finishWalk();
        assertEquals(2, engine.state().consumableCount(Consumable.POTION));
        assertEquals(first, mineEntrance(prose, true));
    }

    private String mineEntrance(ScriptedDmClient prose, boolean read) throws InterruptedException {
        assertEquals(read, travel().readNellsNote());
        frames.clear();
        send("travel", "action", "enter", "place", "ABANDONED_MINE");
        var scene = assertInstanceOf(ServerMessage.Scene.class, frames.remove()).scene();
        var marks = scene.rooms().stream().flatMap(r -> r.props().stream())
                .filter(dm.model.Prop::whiteMarks).toList();
        assertEquals(1, marks.size(), "the unvisited rooms carry no paint");
        assertEquals(dm.model.PropType.DOOR, marks.getFirst().type());
        assertTrue(marks.getFirst().actions().isEmpty());
        heard();
        String prompt = prose.conversations().getLast().getFirst().content();
        assertTrue(prompt.contains("two white stripes"));
        assertEquals(read, prompt.contains("Nell’s note"));
        assertEquals(!read, prompt.contains("purpose and maker are unknown"));
        return marks.getFirst().id();
    }

    @Test void aTypedExitAlsoStopsTheRoomTurnAndReturnsToTheSurvey() throws Exception {
        connect(new ScriptedDiceRoller(6));
        follow("PILGRIMAGE");
        send("travel", "action", "enter", "place", "DROWNED_ABBEY");
        String args = Json.MAPPER.writeValueAsString(Map.of("exit_id", wayOut()));
        var tools = new DmClient() {
            public String modelId() { return "script"; }
            public long ping() { return 0; }
            public TurnResult streamTurn(List<ChatMessage> chat, JsonNode schema, DmListener listener) {
                return new TurnResult("", List.of(new ToolCall("1", "use_exit", args)));
            }
        };
        var prose = new ScriptedDmClient();
        var dm = new DmService(tools, prose, engine, content.prompt("dm-tools"),
                content.prompt("dm"), content.prompt("dm-reconcile"));
        socket = new WsHandler(engine, dm, false, false, frames::add, null, game);
        frames.clear();
        send("freeText", "text", "Leave the abbey.");
        assertInstanceOf(ServerMessage.Woodland.class, frames.poll(5, TimeUnit.SECONDS));
        assertInstanceOf(ServerMessage.NarrationEnd.class, frames.poll(5, TimeUnit.SECONDS));
        assertTrue(travel().outdoors());
        assertTrue(prose.conversations().isEmpty());
    }

    private String wayOut() {
        return engine.room().exits().stream().filter(Exit::wayOut).findFirst().orElseThrow().id();
    }

    private JsonNode campAtSign() {
        connect(ExpeditionDemo.ambush());
        send("travel", "action", "follow", "place", "ORE_CARTS");
        finishWalk();
        var sign = picture();
        assertFalse(sign.path("warning").asText().isBlank());
        int step = travel().walk().at();
        send("travel", "action", "camp");
        var board = frames.stream().filter(ServerMessage.Scene.class::isInstance)
                .map(ServerMessage.Scene.class::cast).findFirst().orElseThrow().scene();
        assertEquals("clearing", board.roomId());
        assertEquals("rogue", board.combat().activeId());
        var spoken = frames.stream().filter(ServerMessage.Narration.class::isInstance)
                .map(ServerMessage.Narration.class::cast).filter(n -> !n.journalOnly()).toList();
        assertEquals(1, spoken.size());
        assertTrue(spoken.getFirst().segment().text().endsWith("moves to attack."));
        assertInstanceOf(ServerMessage.NarrationEnd.class, List.copyOf(frames).getLast());
        assertEquals(0, engine.state().delveNumber());
        frames.clear();
        assertEquals(step, travel().walk().at());
        return sign;
    }

    @Test void aHostileNightOpensOneBoardAndReturnsSurvivorsToTheSameStep() {
        var sign = campAtSign();
        var target = engine.combat().view().rangedTargets().getFirst();
        var foe = engine.state().find(target).orElseThrow();
        send("shoot", "targetId", target);
        assertTrue(travel().outdoors());
        assertLastBlow("Your shot kills " + foe.name() + ".");
        var dawn = picture();
        assertFalse(dawn.has("land"));
        assertEquals(sign.at("/view/at").asInt(), dawn.at("/view/at").asInt());
        assertEquals(sign.path("watches").asInt() + 2, dawn.path("watches").asInt());
        assertEquals(1, engine.log().events().stream().filter(Event.Camped.class::isInstance).count());
    }

    private void assertLastBlow(String line) {
        var order = List.copyOf(frames);
        var cue = new ServerMessage.Narration(dm.model.NarrationSegment.narrator(line));
        var board = order.stream().filter(ServerMessage.Woodland.class::isInstance).findFirst().orElseThrow();
        assertEquals(List.of(cue), order.stream().filter(ServerMessage.Narration.class::isInstance).toList());
        assertTrue(order.indexOf(cue) < order.indexOf(board));
        assertTrue(order.subList(0, order.indexOf(cue)).stream()
                .anyMatch(m -> m instanceof ServerMessage.Diffs d && d.diffs().stream()
                        .anyMatch(diff -> diff instanceof Diff.StatChanged s && s.to() == 0)));
        assertTrue(engine.log().events().stream().anyMatch(e -> e instanceof Event.NarrationLogged n
                && n.text().equals(line)));
    }

    /** Branch at a recorded turn with the same board, HP, spell slots and prior stances. */
    private void loadCorwinThrough(int through) {
        var file = Path.of("../docs/evidence/m6/20261224-203643-17ed2e34.jsonl");
        var log = new EventLog();
        EventLog.load(file).events().subList(0, through).forEach(log::append);
        var rooms = log.state().travel().orElseThrow().clearing()
                .map(c -> Rooms.of(c.clearing().room())).orElseGet(() -> {
                    var site = (Event.SiteLaidOut) log.delveEvents().getFirst();
                    return Rooms.site(site.seed(), site.rooms());
                });
        engine = new GameEngine(content, log, new ScriptedDiceRoller(4, 9), rooms);
    }

    @Test void arcaneRecoveryAddressesCorwinAsThePlayer() throws InterruptedException {
        loadCorwinThrough(677);
        var prose = new ScriptedDmClient("You study your spellbook.");
        var dm = new DmService(new ScriptedDmClient(), prose, engine, content.prompt("dm-tools"),
                content.prompt("dm"), content.prompt("dm-reconcile"));
        socket = new WsHandler(engine, dm, false, false, frames::add, null, game);
        send("rest", "actorId", "wizard");
        assertEquals(List.of("You study your spellbook."), heard());
        var chat = prose.conversations().getFirst();
        assertTrue(chat.getFirst().content().contains("“you” means Corwin, the only party member"));
        assertTrue(chat.stream().anyMatch(m -> m.content().contains(
                "You rest, study your spellbook and recover a level 2 spell slot.")));
    }

    private void corwinsTurn(int through, String enemy, String stance) {
        loadCorwinThrough(through);
        var tools = new DmClient() {
            public String modelId() { return "script"; }
            public long ping() { return 0; }
            public TurnResult streamTurn(List<ChatMessage> chat, JsonNode schema, DmListener listener) {
                String args = """
                        {"stances":[{"monster":"%s","stance":"%s","protect":"none"}]}
                        """.formatted(enemy, stance);
                return new TurnResult("", List.of(new ToolCall("1", "set_stances", args)));
            }
        };
        var dm = new DmService(tools, new ScriptedDmClient(), engine, content.prompt("dm-tools"),
                content.prompt("dm"), content.prompt("dm-reconcile"));
        dm.stances(content.prompt("dm-stance"));
        socket = new WsHandler(engine, dm, false, false, frames::add, null, game);
        send("spoken");
    }

    private List<String> heard() throws InterruptedException {
        var lines = new java.util.ArrayList<String>();
        while (true) {
            var frame = frames.poll(3, TimeUnit.SECONDS);
            assertNotNull(frame, "a short cue must finish its paragraph");
            if (frame instanceof ServerMessage.NarrationEnd) return lines;
            if (frame instanceof ServerMessage.Narration n && !n.journalOnly()) lines.add(n.segment().text());
        }
    }

    @Test void theNarratorNamesTheDoorWhenSnikkitsFlightEndsTheFight() throws Exception {
        corwinsTurn(562, "goblin", "flee");
        assertEquals(List.of("Snikkit flees through the west door."), heard());
        assertFalse(engine.combat().isActive());
        assertEquals("hoard", engine.state().find("goblin").orElseThrow().roomId());
    }

    @Test void greyfangFallsBackAndDiesFromTheGrazeBeforeTheRoadReturns() throws Exception {
        corwinsTurn(1649, "wolf", "fall_back");
        assertEquals(List.of("Greyfang falls back from you."), heard());
        assertTrue(engine.combat().isPlayerTurn());
        send("cast", "actorId", "wizard", "spell", "FIRE_BOLT", "targetId", "wolf");
        assertLastBlow("A graze from your Fire Bolt kills Greyfang.");
        assertTrue(travel().outdoors());
    }

    @Test void noDoorMeansWithdrawalAndTheNextBackstepStaysQuiet() throws Exception {
        corwinsTurn(1649, "wolf", "flee");
        assertEquals(List.of("Greyfang falls back from you."), heard());
        var wolf = engine.state().find("wolf").orElseThrow();
        send("moveTo", "actorId", "wizard", "x", "3", "y", "5");
        send("endTurn", "actorId", "wizard");
        while (true) {
            var frame = frames.poll(3, TimeUnit.SECONDS);
            assertNotNull(frame);
            assertFalse(frame instanceof ServerMessage.Narration);
            if (frame instanceof ServerMessage.Diffs d && d.diffs().stream().anyMatch(diff ->
                    diff instanceof Diff.CombatChanged c && c.combat() != null
                            && c.combat().round() == 4 && c.combat().activeId().equals("wizard"))) break;
        }
        assertNotEquals(wolf, engine.state().find("wolf").orElseThrow());
        assertNull(frames.poll(150, TimeUnit.MILLISECONDS));
        assertTrue(travel().clearing().isPresent());
    }

    @Test void anEnemyKillingThePartyInCampReportsLossWithoutShowingDawn() throws Exception {
        campAtSign();
        for (int i = 0; i < 8; i++) {
            send("endTurn");
            while (true) {
                var frame = frames.poll(4, TimeUnit.SECONDS);
                assertNotNull(frame, "The enemy did not finish its turn");
                assertFalse(frame instanceof ServerMessage.Woodland);
                if (frame instanceof ServerMessage.RegionOver report) {
                    assertEquals(RegionEnding.LOST, report.ending());
                    assertTrue(engine.log().events().stream().noneMatch(Event.Camped.class::isInstance));
                    frames.clear();
                    socket.connect(null);
                    assertInstanceOf(ServerMessage.Hello.class, frames.remove());
                    assertEquals(report, frames.remove());
                    return;
                }
                if (frame instanceof ServerMessage.Diffs d && d.diffs().stream().anyMatch(diff ->
                        diff instanceof Diff.CombatChanged c && c.combat() != null
                                && c.combat().activeId().equals("rogue"))) break;
            }
        }
        fail("The party survived eight critical hits");
    }

    @Test void oneRegionalReportAndANewTitleAfterExtraction() {
        connect(new ScriptedDiceRoller(6));
        follow("PILGRIMAGE");
        send("travel", "action", "enter", "place", "DROWNED_ABBEY");
        cross("objective");
        send("useProp", "action", "take", "propId", "reliquary");
        assertTrue(travel().ending().isEmpty());
        cross("entrance");
        frames.clear();
        send("enterExit", "exitId", wayOut());
        assertEquals(List.of(new ServerMessage.RegionOver(RegionEnding.WON,
                List.of("Drowned Abbey"), 0, travel().watches())),
                frames.stream().filter(ServerMessage.RegionOver.class::isInstance).toList());
        assertFalse(frames.stream().anyMatch(ServerMessage.Scene.class::isInstance));
        frames.clear();
        send("spoken");
        send("restart");
        assertInstanceOf(ServerMessage.RegionTitle.class, frames.remove());
        send("begin", "pregen", "cleric");
        assertEquals(1, journeyLines().stream().filter(line -> line.contains("Nell")).count());
        var fresh = picture();
        assertEquals(2, fresh.at("/land/seed").asInt());
        assertEquals("cleric", fresh.at("/members/0/kind").asText());
        assertEquals(0, fresh.path("watches").asInt());
        assertTrue(travel().completed().isEmpty());
    }

    private void cross(String to) {
        send("enterExit", "exitId", engine.room().exits().stream()
                .filter(e -> to.equals(e.toRoomId())).findFirst().orElseThrow().id());
    }
}
