package dm;

import com.fasterxml.jackson.databind.JsonNode;
import dm.ai.DmClient;
import dm.ai.DmService;
import dm.content.ContentLoader;
import dm.engine.DiceRoller;
import dm.engine.GameEngine;
import dm.engine.ScriptedDiceRoller;
import dm.model.Diff;
import dm.model.Event;
import dm.model.Exit;
import dm.model.RegionEnding;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import dm.woodland.Travel;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/** The live socket dispatcher, including the boundaries where a dungeon scene would be wrong. */
class ExpeditionTest {
    private final ContentLoader content = new ContentLoader();
    private final LinkedBlockingQueue<ServerMessage> frames = new LinkedBlockingQueue<>();
    private final Expedition game = new Expedition(new AtomicLong(1)::getAndIncrement, null, "none", "none");
    private GameEngine engine;
    private WsHandler socket;

    private void connect(DiceRoller dice) {
        engine = new GameEngine(content, new EventLog(), dice);
        socket = new WsHandler(engine, null, false, false, frames::add, null, game);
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
        assertEquals(0, engine.state().delveNumber());
        frames.clear();
        assertEquals(step, travel().walk().at());
        return sign;
    }

    @Test void aHostileNightOpensOneBoardAndReturnsSurvivorsToTheSameStep() {
        var sign = campAtSign();
        send("shoot", "targetId", engine.combat().view().rangedTargets().getFirst());
        assertTrue(travel().outdoors());
        var dawn = picture();
        assertFalse(dawn.has("land"));
        assertEquals(sign.at("/view/at").asInt(), dawn.at("/view/at").asInt());
        assertEquals(sign.path("watches").asInt() + 2, dawn.path("watches").asInt());
        assertEquals(1, engine.log().events().stream().filter(Event.Camped.class::isInstance).count());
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
