package dm.decide;

import dm.model.CombatVerb;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The three formats not yet wired into play: player intent, watch weight, tone. */
class FormatsTest {

    @Test
    @DisplayName("intent offers only the verbs and targets the server lists, plus none")
    void intentFromLegalSets() {
        var engine = StanceQuestionsTest.twoSkeletons(new dm.state.EventLog());
        var view = engine.combat().view();
        var request = IntentQuestions.request("I kick the skeleton over", engine.state(), view,
                "fighter");
        var actions = (Question.Choice) request.questions().get(IntentQuestions.ACTION);
        var offered = view.actions().stream().map(IntentQuestions::key).toList();
        var keys = List.copyOf(actions.options().keySet());
        assertEquals(offered, keys.subList(0, keys.size() - 1));
        assertEquals("none", keys.getLast());
        actions.options().values().forEach(v -> assertNotNull(v, "every verb has a meaning"));
        var targets = (Question.Choice) request.questions().get(IntentQuestions.TARGET);
        assertTrue(targets.options().containsKey("none"));
        assertEquals("I kick the skeleton over",
                request.state().path("player typed").asText());
    }

    @Test
    @DisplayName("intent: a confident verb is taken, talk and low confidence hand off")
    void intentReading() {
        String shove = """
                {"answers":{"is_action":{"type":"noul","noul":0.92},
                 "action":{"type":"choice","choice":"shove","confidence":0.81,"probabilities":{}},
                 "target":{"type":"choice","choice":"skeleton","confidence":0.9,"probabilities":{}}}}""";
        var intent = IntentQuestions.read(Decision.parse(shove, 1), 0.6);
        assertEquals(CombatVerb.SHOVE, intent.verb().orElseThrow());
        assertEquals("skeleton", intent.targetId().orElseThrow());
        assertFalse(intent.handOff());
        assertTrue(IntentQuestions.read(Decision.parse(shove, 1), 0.85).handOff());

        String talk = """
                {"answers":{"is_action":{"type":"noul","noul":0.1},
                 "action":{"type":"choice","choice":"attack","confidence":0.5,"probabilities":{}}}}""";
        assertTrue(IntentQuestions.read(Decision.parse(talk, 1), 0.6).handOff());
    }

    @Test
    @DisplayName("every combat verb has plain words for the picker")
    void everyVerbExplained() {
        for (var verb : CombatVerb.values()) {
            assertNotNull(IntentQuestions.meaning(verb), verb.name());
        }
    }

    @Test
    @DisplayName("a watch asks one score, from one line to a full scene")
    void watch() {
        var request = WatchQuestions.request(new WatchQuestions.Watch("forest", "hills",
                "three wolves", "hungry", List.of("fresh tracks"), "", false,
                "the cult finishes its rite in two days"));
        var score = (Question.Score) request.questions().get(WatchQuestions.WEIGHT);
        assertEquals(3, score.levels().size());
        assertEquals("three wolves", request.state().path("encounter").asText());
        var read = WatchQuestions.read(Decision.parse(
                "{\"answers\":{\"weight\":{\"type\":\"score\",\"score\":1.7,\"confidence\":0.6,"
                        + "\"probabilities\":{}}}}", 1));
        assertEquals(1.7, read.getAsDouble(), 1e-9);
    }

    @Test
    @DisplayName("tone asks one yes/no per rule and an overall score")
    void tone() {
        var request = ToneQuestions.request("You feel a chill as you decide to run.");
        assertEquals(ToneQuestions.RULES.size() + 1, request.questions().size());
        var reading = ToneQuestions.read(Decision.parse("""
                {"answers":{"player_mind":{"type":"noul","noul":0.94},
                 "overall":{"type":"score","score":0.4,"confidence":0.7,"probabilities":{}}}}""", 1));
        assertEquals(0.94, reading.broken().get("player_mind"), 1e-9);
        assertEquals(0.4, reading.overall(), 1e-9);
    }
}
