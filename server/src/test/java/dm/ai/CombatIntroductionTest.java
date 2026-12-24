package dm.ai;

import com.fasterxml.jackson.databind.JsonNode;
import dm.ScriptedDmClient;
import dm.content.ContentLoader;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.model.Diff;
import dm.model.Directive;
import dm.model.Event;
import dm.model.NarrationSegment;
import dm.model.RollResult;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CombatIntroductionTest {
    private static final ContentLoader CONTENT = new ContentLoader();
    private static final Path ISOLDE = Path.of("../docs/evidence/m6/20261224-223250-48376849.jsonl");

    private static final class Listener implements TurnSink {
        final List<String> spoken = new ArrayList<>();
        final List<String> journal = new ArrayList<>();
        int ends;
        @Override public void narration(NarrationSegment line) { spoken.add(line.text().strip()); }
        @Override public void journal(NarrationSegment line) { journal.add(line.text().strip()); }
        @Override public void diffs(List<Diff> diffs) {}
        @Override public void roll(RollResult roll) {}
        @Override public void complete() { ends++; }
        @Override public void error(Throwable error) { fail(error); }
    }

    @Test void isoldeHearsOneCompleteThreatEvenWhenTheOldReplyStartsWithScenery() {
        var replay = ReplayRunner.replay(ISOLDE);
        assertTrue(replay.matched(), replay::firstDivergence);
        assertEquals(1197, replay.compared());

        var events = EventLog.load(ISOLDE).events();
        var log = new EventLog();
        var openings = new ArrayList<String>();
        for (int i = 0; i < events.size(); i++) {
            var event = events.get(i);
            log.append(event);
            if (!(event instanceof Event.CombatStarted) || log.state().roomId().equals("clearing")) continue;
            var layout = assertInstanceOf(Event.SiteLaidOut.class, log.delveEvents().getFirst());
            var engine = new GameEngine(CONTENT, log, new ScriptedDiceRoller(10),
                    Rooms.site(layout.seed(), layout.rooms()));
            String oldReply = events.stream().skip(i + 1).takeWhile(Event.NarrationLogged.class::isInstance)
                    .map(Event.NarrationLogged.class::cast).map(Event.NarrationLogged::text)
                    .map(String::strip).collect(Collectors.joining(" "));
            var prose = new ScriptedDmClient(oldReply);
            var dm = service(engine, prose);
            var before = engine.state().combat();
            var listener = new Listener();
            var room = engine.room();
            boolean returning = log.delveEvents().stream().filter(e -> e instanceof Event.PartyMoved m
                    && m.toRoomId().equals(room.roomId())).count() > 1;
            dm.noteCrossing("Previous room", room.name(), returning);
            dm.narrateArrival(listener);

            assertEquals(1, listener.ends);
            assertEquals(1, listener.spoken.size());
            String spoken = listener.spoken.getFirst();
            assertTrue(spoken.length() <= CombatIntroduction.MAX_CHARS && spoken.endsWith("."), spoken);
            assertEquals(oldReply, String.join(" ", listener.journal));
            assertEquals(before, engine.state().combat());
            openings.add(spoken);
        }
        assertEquals(List.of("You face a wolf.", "You face two giant bats.",
                "You face a zombie.", "You face a skeleton."), openings);
    }

    @Test void typedCrossingUsesTheSameOpeningAndLeavesTheNextCombatBeatAlone() {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10),
                Rooms.authored(CONTENT, "undercroft", "vault"));
        engine.start();
        var tools = new DmClient() {
            boolean crossed;
            @Override public TurnResult streamTurn(List<ChatMessage> chat, JsonNode schema, DmListener sink) {
                if (crossed) return new TurnResult("", List.of());
                crossed = true;
                return new TurnResult("", List.of(new ToolCall("1", ToolSchema.USE_EXIT,
                        "{\"exit_id\":\"door-north\"}")));
            }
            @Override public String modelId() { return "scripted"; }
            @Override public long ping() { return 0; }
        };
        var prose = new ScriptedDmClient("Old stone. Brakk towers over the chest. The torch dims.",
                "The blow skids off your mail. Sparks fly.");
        var dm = new DmService(tools, prose, engine, CONTENT.prompt("dm-tools"),
                CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
        var listener = new Listener();
        dm.handleFreeText("fighter", "I take the north door.", listener);
        assertTrue(engine.combat().isActive());
        assertEquals(List.of("Brakk towers over the chest."), listener.spoken);
        assertEquals(List.of("Old stone.", "The torch dims."), listener.journal);
        assertEquals(1, listener.ends);
        assertEquals(1, prose.conversations().size());
        var beat = new Listener();
        assertTrue(dm.narrateCombat(List.of("Brakk misses you."), beat));
        assertEquals(List.of("The blow skids off your mail. Sparks fly."), beat.spoken);
        assertTrue(beat.journal.isEmpty());
        assertTrue(prose.conversations().getLast().stream().anyMatch(m -> "assistant".equals(m.role())
                && m.content().contains("Old stone. Brakk towers over the chest. The torch dims.")));
    }

    @Test void aWaryCreatureGetsAnOrdinaryArrivalUntilTheEngineStartsCombat() {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10),
                Rooms.authored(CONTENT, "chapel", "undercroft"));
        engine.start();
        engine.crossExit("door-north");
        assertFalse(engine.combat().isActive());
        var prose = new ScriptedDmClient("Cold stone. Two skeletons wait at the bookcase.");
        var dm = service(engine, prose);
        var listener = new Listener();
        dm.noteCrossing("Chapel", engine.room().name(), false);
        dm.narrateArrival(listener);
        assertEquals(List.of("Cold stone. Two skeletons wait at the bookcase."), listener.spoken);
        assertTrue(listener.journal.isEmpty());
    }

    @Test void aShortThreatKeepsTheDmsWordsAndSendsTheRemainingSignsToTheJournal() {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(15, 1, 7));
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.directives().latch(Directive.aboutParty("Your torch gutters."));
        engine.combat().start(new CombatSink.Buffer());
        var prose = new ScriptedDmClient("A skeleton grips the archway. Your torch gutters.");
        var dm = service(engine, prose);
        var listener = new Listener();
        dm.noteCrossing("Stairs", engine.room().name(), true);
        dm.narrateArrival(listener);

        assertEquals(List.of("A skeleton grips the archway."), listener.spoken);
        assertEquals(List.of("Your torch gutters."), listener.journal);
        assertEquals(1, listener.ends);
        assertEquals(1, prose.conversations().size());
        var directive = prose.conversations().getFirst().getLast().content();
        assertTrue(directive.contains("Your torch gutters."), directive);
        assertTrue(directive.contains("threat"), directive);
        assertFalse(directive.contains(DmService.ARRIVAL_RETURN));
        assertTrue(engine.directives().snapshot().isEmpty());
    }

    @Test void theFirstCompleteThreatStreamsImmediatelyAndNothingElseGetsASecondClip() {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10));
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(new CombatSink.Buffer());
        var listener = new Listener();
        var intro = new CombatIntroduction(engine.state(), (line, journal) -> {
            if (journal) listener.journal(line);
            else listener.narration(line);
        });
        var parser = new NarrationParser(java.util.Map.of("skeleton", "skeleton"), null, intro);
        parser.accept("Cold air. A skele");
        assertTrue(listener.spoken.isEmpty());
        parser.accept("ton waits by the door!");
        assertEquals(List.of("A skeleton waits by the door!"), listener.spoken);
        parser.accept(" Another shadow touches the skeleton. [[skeleton]]\"Halt!\"");
        parser.finish();
        intro.finish();
        assertEquals(1, listener.spoken.size());
        assertEquals(List.of("Cold air.", "Another shadow touches the skeleton.", "\"Halt!\""),
                listener.journal);
    }

    private static DmService service(GameEngine engine, DmClient prose) {
        return new DmService(new ScriptedDmClient(), prose, engine,
                CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
    }
}
