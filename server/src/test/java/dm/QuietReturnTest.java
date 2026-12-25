package dm;

import dm.ai.DmService;
import dm.content.ContentLoader;
import dm.engine.ClockDraw;
import dm.engine.GameEngine;
import dm.engine.NameDraw;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A return crossing is narrated short (playtest 2026-12-13): one sentence when nothing changed,
 * two when something did, cut in code because the prompt alone never held it.
 */
class QuietReturnTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    private static final String LONG = "You come back into the crypt, the sarcophagus squat and "
            + "grey under its carved lid. The braziers still burn on either side of it, low and "
            + "steady. Dust hangs in their light. Somewhere above, water drips onto stone, and the "
            + "smell of old wax and colder ash is exactly as you left it.";

    @Test
    @DisplayName("going back into a room where nothing changed is one sentence; a first visit is not cut")
    void quietReturnIsOneSentence() throws Exception {
        ClockDraw quiet = options -> dm.model.ConsequenceId.IT_PASSES_BY;
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10),
                Rooms.authored(CONTENT, "crypt", "gallery", "chapel", "undercroft", "vault"),
                quiet, NameDraw.random());
        engine.start();
        var prose = new ScriptedDmClient(LONG, LONG);
        var dm = new DmService(new ScriptedDmClient(), prose, engine,
                CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        var handler = WsHandler.forTest(engine, dm, outbound::add);

        var out = engine.room().exits().stream().filter(e -> "gallery".equals(e.toRoomId()))
                .findFirst().orElseThrow();
        handler.handleMessage(Json.MAPPER.createObjectNode().put("type", "enterExit")
                .put("exitId", out.id()));
        var first = narrated(outbound);
        assertEquals(LONG, first, "a first visit is not cut");

        outbound.clear();
        var back = engine.room().exits().stream().filter(e -> "crypt".equals(e.toRoomId()))
                .findFirst().orElseThrow();
        handler.handleMessage(Json.MAPPER.createObjectNode().put("type", "enterExit")
                .put("exitId", back.id()));
        var again = narrated(outbound);

        var directive = prose.conversations().getLast().getLast().content();
        if (directive.contains("You pass back through a familiar room")) {
            assertTrue(directive.contains("One sentence."), directive);
            assertEquals("You come back into the crypt, the sarcophagus squat and grey under "
                    + "its carved lid.", again.strip());
        } else {
            // A clock moved on the way back: news, so two sentences' room, still cut.
            assertTrue(directive.contains("Two sentences at most."), directive);
            assertTrue(again.length() <= DmServiceAccess.RETURN_MAX_CHARS, again);
        }
    }

    private static String narrated(List<ServerMessage> outbound) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            if (outbound.stream().anyMatch(ServerMessage.NarrationEnd.class::isInstance)) {
                var sb = new StringBuilder();
                outbound.stream().filter(ServerMessage.Narration.class::isInstance)
                        .map(ServerMessage.Narration.class::cast)
                        .forEach(n -> sb.append(n.segment().text()));
                return sb.toString().strip();
            }
            Thread.sleep(15);
        }
        throw new AssertionError("no NarrationEnd: " + outbound);
    }
}
