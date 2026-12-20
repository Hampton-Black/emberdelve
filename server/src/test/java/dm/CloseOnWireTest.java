package dm;

import dm.ai.DmService;
import dm.content.ContentLoader;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.model.Event;
import dm.model.Ending;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * emberdelve-4h9.5: extract and PARTY_LOST replace arrival / combat narration with the close.
 */
class CloseOnWireTest {

    private static final ContentLoader CONTENT = ContentLoader.phaseTwo();

    @Test
    void finalVoiceAcknowledgementIsNotAnAction() throws Exception {
        var engine = engine(10);
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, null, outbound::add);
        handler.handleMessage(Json.MAPPER.readTree("""
                {"type":"enterExit","exitId":"stair-south"}"""));
        outbound.clear();
        handler.handleMessage(Json.MAPPER.readTree("""
                {"type":"spoken"}"""));
        assertTrue(outbound.isEmpty(), "the final acknowledgement must not raise an error toast");
        handler.handleMessage(Json.MAPPER.readTree("""
                {"type":"rest","actorId":"fighter"}"""));
        assertEquals(List.of(new ServerMessage.Error("The delve is over.")), outbound);
    }

    @Test
    @DisplayName("no-key extract still sends NarrationEnd so the hold lifts")
    void extractWithoutDmSendsNarrationEnd() throws Exception {
        var engine = engine(10);
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, null, outbound::add);

        handler.handleMessage(Json.MAPPER.readTree(
                "{\"type\":\"enterExit\",\"exitId\":\"stair-south\"}"));

        assertEquals(Ending.EXTRACTED_WITHOUT, engine.state().ending().orElseThrow());
        assertTrue(outbound.stream().anyMatch(ServerMessage.Scene.class::isInstance));
        assertTrue(outbound.stream().anyMatch(ServerMessage.NarrationEnd.class::isInstance),
                "without a DM the extract hold must lift");
    }

    @Test
    @DisplayName("extract with a DM calls close, not arrival")
    void extractWithDmCallsCloseNotArrival() throws Exception {
        var engine = engine(10);
        var prose = new ScriptedDmClient("They walk out into the air.");
        var dm = dm(engine, prose);
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, dm, outbound::add);

        handler.handleMessage(Json.MAPPER.readTree(
                "{\"type\":\"enterExit\",\"exitId\":\"stair-south\"}"));

        await(outbound, ServerMessage.NarrationEnd.class);
        assertEquals(1, prose.conversations().size(), "one close, not an arrival on top");
        var blob = blob(prose);
        assertTrue(blob.contains("The delve has ended. Two or three sentences."), blob);
        assertFalse(blob.contains("The party has just come through into this room."), blob);
        assertFalse(blob.contains("The party has come back into a room they have been"), blob);
    }

    @Test
    @DisplayName("PARTY_LOST automatic turn calls close, not narrateCombat")
    void partyLostAutomaticTurnCallsClose() throws Exception {
        var log = new EventLog();
        var engine = engine(log, 1, 20, 19, 4);
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntitySpawned(Instant.now(), fighter.withHp(1)));

        var prose = new ScriptedDmClient("He falls.");
        var dm = dm(engine, prose);
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, dm, outbound::add);

        handler.handleMessage(Json.MAPPER.readTree("{\"type\":\"debugStartCombat\"}"));

        await(outbound, ServerMessage.NarrationEnd.class);
        assertEquals(Ending.PARTY_LOST, engine.state().ending().orElseThrow());
        assertEquals(1, prose.conversations().size());
        var blob = blob(prose);
        assertTrue(blob.contains("The delve has ended. Two or three sentences."), blob);
        assertFalse(blob.contains("Narrate this moment of the fight"), blob);
    }

    @Test
    @DisplayName("DESCEND AGAIN mid-close: only the next opening reaches the new site")
    void restartDropsAnInFlightClose() throws Exception {
        var engine = engine(10);
        var asked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        // A writer still streaming the close when the player presses DESCEND AGAIN: it is asked,
        // then holds its reply until the restart has landed.
        var slow = new dm.ai.DmClient() {
            @Override
            public TurnResult streamTurn(List<ChatMessage> conversation,
                                         com.fasterxml.jackson.databind.JsonNode tools,
                                         DmListener listener) {
                boolean closing = asked.getCount() > 0;
                asked.countDown();
                try {
                    release.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                String reply = closing ? "Grey daylight spills down the stair." : "A fresh tomb.";
                listener.onTextDelta(reply);
                return new TurnResult(reply, List.of());
            }

            @Override
            public String modelId() {
                return "slow";
            }

            @Override
            public long ping() {
                return 0;
            }
        };
        var dm = new DmService(new ScriptedDmClient(), slow, engine,
                CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, dm, outbound::add);

        handler.handleMessage(Json.MAPPER.readTree(
                "{\"type\":\"enterExit\",\"exitId\":\"stair-south\"}"));
        assertTrue(asked.await(3, TimeUnit.SECONDS), "the close was never asked for");

        handler.handleMessage(Json.MAPPER.readTree("{\"type\":\"restart\"}"));
        int restartedAt = outbound.size();
        assertTrue(engine.state().ending().isEmpty(), "the restart did not land");

        release.countDown();
        await(outbound, ServerMessage.NarrationEnd.class);

        var after = outbound.subList(restartedAt, outbound.size());
        assertEquals(List.of(ServerMessage.Narration.class, ServerMessage.NarrationEnd.class),
                after.stream().map(Object::getClass).toList());
        assertEquals(List.of("A fresh tomb."), engine.log().delveEvents().stream()
                .filter(Event.NarrationLogged.class::isInstance)
                .map(Event.NarrationLogged.class::cast).map(Event.NarrationLogged::text).toList());
    }

    private static String blob(ScriptedDmClient prose) {
        return prose.conversations().stream()
                .flatMap(List::stream)
                .map(m -> m.content() == null ? "" : m.content())
                .reduce("", (a, b) -> a + "\n" + b);
    }

    private static void await(List<ServerMessage> outbound, Class<?> type) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            synchronized (outbound) {
                if (outbound.stream().anyMatch(type::isInstance)) {
                    return;
                }
            }
            Thread.sleep(15);
        }
        fail("timed out waiting for " + type.getSimpleName() + ": " + outbound);
    }

    private static GameEngine engine(Integer... faces) {
        return engine(new EventLog(), faces);
    }

    private static GameEngine engine(EventLog log, Integer... faces) {
        var engine = new GameEngine(CONTENT, log, new ScriptedDiceRoller(faces),
                Rooms.authored(CONTENT, "crypt", "gallery"));
        engine.start();
        return engine;
    }

    private static DmService dm(GameEngine engine, ScriptedDmClient prose) {
        return new DmService(new ScriptedDmClient(), prose, engine,
                CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
    }
}
