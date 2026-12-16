package dm;

import dm.content.ContentLoader;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.ScriptedDiceRoller;
import dm.model.Outcome;
import dm.model.RollPurpose;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CombatFeedbackTest {
    private GameEngine hero(String kind, Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), new EventLog(), new ScriptedDiceRoller(faces));
        engine.usePregen(kind);
        engine.start();
        engine.moveTo(kind, 6, 4, new CombatSink.Buffer());
        return engine;
    }

    @Test
    void identicalHitsHaveDistinctOffersAndOnlyTheMatchingAnswerCanSpendASlot() throws Exception {
        // Initiative, then 8 + 7 twice. The first times out, the next is shielded.
        var engine = hero("wizard", 1, 20, 8, 1, 1, 8);
        engine.spawnHostile("owlbear", 6, 5);
        engine.combat().start(new CombatSink.Buffer());
        var prompts = new CopyOnWriteArrayList<ServerMessage.ReactionPrompt>();
        var results = new CopyOnWriteArrayList<ServerMessage.ReactionResult>();
        var rolls = new CopyOnWriteArrayList<ServerMessage.Roll>();
        var done = new CountDownLatch(2);
        var socket = new WsHandler[1];
        socket[0] = WsHandler.forTest(engine, null, message -> {
            if (message instanceof ServerMessage.Roll roll) rolls.add(roll);
            if (message instanceof ServerMessage.ReactionPrompt offer) {
                prompts.add(offer);
                if (prompts.size() == 2) {
                    var reply = Json.MAPPER.createObjectNode().put("type", "react")
                            .put("actorId", "wizard").put("take", false);
                    socket[0].handleMessage(reply.put("promptId", prompts.getFirst().promptId()));
                    socket[0].handleMessage(reply.put("promptId", offer.promptId()).put("actorId", "rogue"));
                    socket[0].handleMessage(reply.put("actorId", "wizard").put("take", true));
                }
            }
            if (message instanceof ServerMessage.ReactionResult result) {
                results.add(result);
                done.countDown();
            }
        });
        socket[0].handleMessage(Json.MAPPER.createObjectNode().put("type", "endTurn").put("actorId", "wizard"));
        assertTrue(done.await(3, TimeUnit.SECONDS), results.toString());
        assertEquals(2, prompts.size());
        assertNotEquals(prompts.getFirst().promptId(), prompts.getLast().promptId());
        assertEquals(prompts.stream().map(ServerMessage.ReactionPrompt::promptId).toList(),
                results.stream().map(ServerMessage.ReactionResult::promptId).toList());
        assertEquals(Outcome.HIT, results.getFirst().result().outcome());
        var blocked = results.getLast().result();
        assertEquals(Outcome.MISS, blocked.outcome());
        assertEquals(19, blocked.request().dc().orElseThrow());
        assertEquals(prompts.getLast().attack().faces(), blocked.faces());
        assertEquals(2, engine.state().spellSlots("wizard", 1));
        assertTrue(rolls.stream().noneMatch(r -> r.result().request().purpose() == RollPurpose.ATTACK));
    }

    @Test
    void turnUndeadAndBurningHandsEachSendOneGroupBeforeDamage() {
        for (String kind : List.of("cleric", "wizard")) {
            var engine = kind.equals("wizard") ? hero(kind, 1, 1, 20, 2, 19, 3, 3, 3)
                    : hero(kind, 20, 1, 1, 2, 19);
            engine.spawnSkeleton(6, 5);
            engine.spawnSkeleton(7, 6);
            engine.combat().start(new CombatSink.Buffer());
            var messages = new ArrayList<ServerMessage>();
            var handler = WsHandler.forTest(engine, null, messages::add);
            handler.handleMessage(Json.MAPPER.createObjectNode().put("actorId", kind)
                    .put("type", kind.equals("wizard") ? "castArea" : "turnUndead")
                    .put("spell", "BURNING_HANDS").put("x", 6).put("y", 5));
            var group = assertInstanceOf(ServerMessage.SaveGroup.class, messages.getFirst());
            if (kind.equals("wizard")) {
                var damage = assertInstanceOf(ServerMessage.Roll.class, messages.get(1));
                assertEquals(RollPurpose.DAMAGE, damage.result().request().purpose());
            }
            assertEquals(List.of("skeleton", "skeleton-2"),
                    group.results().stream().map(r -> r.request().actorId()).toList());
            assertEquals(List.of(Outcome.FAILURE, Outcome.SUCCESS),
                    group.results().stream().map(r -> r.outcome()).toList());
            assertEquals(1, messages.stream().filter(ServerMessage.SaveGroup.class::isInstance).count());
            assertFalse(messages.stream().anyMatch(m -> m instanceof ServerMessage.Roll r
                    && r.result().request().purpose() == RollPurpose.SAVE));
        }
    }
}
