package dm;

import dm.ai.DmService;
import dm.content.ContentLoader;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.ScriptedDiceRoller;
import dm.model.Outcome;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Playtest 2026-12-17: walking into a room that started a fight ran the enemy's turn, and offered
 * Shield against it, while the narrator was still describing the room. The Shield panel waited
 * behind the voice and its window ran out before it was ever shown.
 */
class VoiceGateTest {

    private static final ContentLoader CONTENT = new ContentLoader();

    private static GameEngine hero(String kind, Integer... faces) {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(faces));
        engine.usePregen(kind);
        engine.start();
        engine.moveTo(kind, 6, 4, new CombatSink.Buffer());
        return engine;
    }

    @Test
    @DisplayName("a fight a DM turn leaves on the enemy's initiative waits for the client to finish speaking (emberdelve-hwn)")
    void enemyTurnWaitsForSpoken() throws Exception {
        var engine = hero("cleric", 1, 20, 1, 1, 1, 1);
        engine.spawnSkeleton(6, 6);
        engine.combat().start(new CombatSink.Buffer());
        assertFalse(engine.combat().isPlayerTurn(), "the skeleton should have won initiative");

        var dm = new DmService(new ScriptedDmClient(), new ScriptedDmClient("You step in."),
                engine, CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"),
                CONTENT.prompt("dm-reconcile"));
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, dm, outbound::add).withLiveTimings(8_000, 45_000);

        handler.handleMessage(Json.MAPPER.createObjectNode().put("type", "begin"));
        awaitNarrationEnd(outbound);
        Thread.sleep(300);
        assertFalse(engine.combat().isPlayerTurn(), "the skeleton moved under the narration");

        handler.handleMessage(Json.MAPPER.createObjectNode().put("type", "spoken"));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!engine.combat().isPlayerTurn() && System.nanoTime() < deadline) {
            Thread.sleep(15);
        }
        assertTrue(engine.combat().isPlayerTurn(), "spoken should hand the fight over");
    }

    @Test
    @DisplayName("the Shield window starts when the panel is shown, not when the offer is sent (emberdelve-3zf)")
    void shieldWindowStartsWhenShown() throws Exception {
        // Initiative (the wizard first), then the owlbear's 8 + 7 twice: see CombatFeedbackTest.
        var engine = hero("wizard", 1, 20, 8, 1, 1, 8);
        engine.spawnHostile("owlbear", 6, 5);
        engine.combat().start(new CombatSink.Buffer());
        var results = new CopyOnWriteArrayList<ServerMessage.ReactionResult>();
        var prompts = new CopyOnWriteArrayList<ServerMessage.ReactionPrompt>();
        var firstResult = new CountDownLatch(1);
        var socket = new WsHandler[1];
        socket[0] = WsHandler.forTest(engine, null, message -> {
            if (message instanceof ServerMessage.ReactionPrompt offer) {
                prompts.add(offer);
                boolean take = prompts.size() == 1;
                // The panel sits behind the voice for longer than the whole answer window.
                Thread.ofVirtual().start(() -> {
                    try {
                        Thread.sleep(400);
                    } catch (InterruptedException e) {
                        return;
                    }
                    socket[0].handleMessage(Json.MAPPER.createObjectNode()
                            .put("type", "reactionShown").put("promptId", offer.promptId()));
                    socket[0].handleMessage(Json.MAPPER.createObjectNode().put("type", "react")
                            .put("actorId", "wizard").put("promptId", offer.promptId())
                            .put("take", take));
                });
            }
            if (message instanceof ServerMessage.ReactionResult result) {
                results.add(result);
                firstResult.countDown();
            }
        }).withLiveTimings(150, 3_000);

        socket[0].handleMessage(Json.MAPPER.createObjectNode().put("type", "endTurn")
                .put("actorId", "wizard"));
        assertTrue(firstResult.await(5, TimeUnit.SECONDS), "no reaction result");
        assertEquals(Outcome.MISS, results.getFirst().result().outcome(),
                "shown late and answered inside its own window, Shield should have turned the hit");
    }

    private static void awaitNarrationEnd(List<ServerMessage> outbound) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            if (outbound.stream().anyMatch(ServerMessage.NarrationEnd.class::isInstance)) {
                return;
            }
            Thread.sleep(15);
        }
        throw new AssertionError("no NarrationEnd: " + outbound);
    }
}
