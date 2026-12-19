package dm.decide;

import dm.content.ContentLoader;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.model.Event;
import dm.model.Stance;
import dm.model.StanceChoice;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The stance pass as decision questions (Jev spec §3). Two skeletons against the fighter. */
class StanceQuestionsTest {

    /** The crypt, the fighter at (6,5), two skeletons, combat started with the fighter first. */
    static GameEngine twoSkeletons(EventLog log) {
        return twoSkeletons(log, 6, 8, 7, 8);
    }

    static GameEngine twoSkeletons(EventLog log, int x1, int y1, int x2, int y2) {
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(20, 20, 1, 1, 10, 1),
                Rooms.authored(content, "crypt", "gallery"));
        engine.start();
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter", fighter.x(), fighter.y(), 6, 5,
                0));
        engine.spawnHostile("skeleton", x1, y1);
        engine.spawnHostile("skeleton", x2, y2);
        engine.combat().start(new CombatSink.Buffer());
        return engine;
    }

    static List<String> hostileIds(GameEngine engine) {
        return StanceQuestions.hostiles(engine.state()).stream().map(e -> e.id()).toList();
    }

    @Test
    @DisplayName("one choice per living hostile, closed stances, protect named per ally")
    void questionPerMonster() {
        var engine = twoSkeletons(new EventLog());
        var ids = hostileIds(engine);
        assertEquals(2, ids.size());
        var request = StanceQuestions.request(engine.state(), engine.combat().view()).orElseThrow();
        assertEquals(2, request.questions().size());
        var first = (Question.Choice) request.questions().get("stance." + ids.get(0));
        assertEquals(List.of("press", "hold", "fall_back", "flee", "protect:" + ids.get(1)),
                List.copyOf(first.options().keySet()));
    }

    @Test
    @DisplayName("the board is words: health bands and distances, no hit point numbers")
    void stateIsWords() {
        var engine = twoSkeletons(new EventLog());
        var state = StanceQuestions.request(engine.state(), engine.combat().view()).orElseThrow()
                .state();
        var monster = state.path("monsters").get(0);
        assertEquals("unhurt", monster.path("health").asText());
        assertEquals("3 squares away", monster.path("nearest hero").asText());
        assertEquals("brute", monster.path("fights as").asText());
        assertFalse(state.toString().contains("\"hp\""));
        assertTrue(state.path("guidance").asText().startsWith("Read the fiction"));
    }

    @Test
    @DisplayName("each monster carries its temperament, and nothing calls press the default")
    void temperamentNotDefault() {
        var engine = twoSkeletons(new EventLog());
        var request = StanceQuestions.request(engine.state(), engine.combat().view()).orElseThrow();
        assertEquals("mindless, feels no fear or pain",
                request.state().path("monsters").get(0).path("temperament").asText());
        assertFalse(request.toJson("m").toString().toLowerCase().contains("default"));
    }

    @Test
    @DisplayName("confident picks are played, weak, missing or unoffered ones leave the role")
    void reading() {
        var engine = twoSkeletons(new EventLog());
        var ids = hostileIds(engine);
        var request = StanceQuestions.request(engine.state(), engine.combat().view()).orElseThrow();
        String body = """
                {"model":"jev-test","answers":{
                  "stance.%s":{"type":"choice","choice":"protect:%s","confidence":0.9,
                    "probabilities":{}},
                  "stance.%s":{"type":"choice","choice":"flee","confidence":0.3,
                    "probabilities":{}}},
                 "usage":{"input_tokens":1}}""".formatted(ids.get(0), ids.get(1), ids.get(1));
        var reading = StanceQuestions.read(Decision.parse(body, 100), request, 0.5);
        assertEquals(List.of(new StanceChoice(ids.get(0), Stance.PROTECT, ids.get(1))),
                reading.choices());
        assertEquals(List.of(ids.get(1)), reading.lowConfidence());
        assertEquals(0.3, reading.minConfidence(), 1e-9);

        String invented = """
                {"model":"jev-test","answers":{
                  "stance.%s":{"type":"choice","choice":"dance","confidence":0.99,
                    "probabilities":{}}}}""".formatted(ids.get(0));
        var junk = StanceQuestions.read(Decision.parse(invented, 1), request, 0.5);
        assertTrue(junk.choices().isEmpty());
        assertEquals(ids, junk.unreadable());
    }

    @Test
    @DisplayName("no hostile here, no request")
    void nobodyToAsk() {
        var content = new ContentLoader();
        var engine = new GameEngine(content, new EventLog(), new ScriptedDiceRoller(10),
                Rooms.authored(content, "crypt"));
        engine.start();
        assertTrue(StanceQuestions.request(engine.state(), null).isEmpty());
    }
}
