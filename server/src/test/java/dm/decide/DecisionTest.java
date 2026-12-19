package dm.decide;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DecisionTest {

    private static String resource(String name) throws Exception {
        return Files.readString(Path.of("src/test/resources/decide", name));
    }

    @Test
    @DisplayName("a response reads into one typed answer per key, a box kept as unread")
    void readsEveryType() throws Exception {
        var d = Decision.parse(resource("triage-example.json"), 140);
        assertEquals("jev-1.14.0", d.model());
        assertEquals(406, d.inputTokens());
        assertEquals(140, d.millis());
        assertEquals(0.96, d.noul("is_urgent").orElseThrow().yes(), 1e-9);
        var dept = d.choice("department").orElseThrow();
        assertEquals("billing", dept.choice());
        assertEquals(0.98, dept.confidence(), 1e-9);
        assertEquals(3, dept.probabilities().size());
        assertEquals(1.21, d.score("frustration").orElseThrow().score(), 1e-9);
        assertInstanceOf(Answer.Other.class, d.answers().get("where"));
        assertTrue(d.choice("is_urgent").isEmpty(), "a noul is not a choice");
    }

    @Test
    @DisplayName("a body with no answers, or not JSON, is a failed decision")
    void rejectsJunk() {
        assertThrows(DecisionClient.DecisionFailed.class,
                () -> Decision.parse("{\"model\":\"x\",\"answers\":{}}", 1));
        assertThrows(DecisionClient.DecisionFailed.class, () -> Decision.parse("<html>", 1));
    }

    @Test
    @DisplayName("the request body has the API's shape: model, state, typed questions")
    void requestShape() {
        var state = dm.wire.Json.MAPPER.createObjectNode().put("text", "hello");
        var request = new DecisionRequest(state, new java.util.LinkedHashMap<>(Map.of(
                "a", new Question.Noul("Is it a greeting?", "yes it is", null))));
        var body = request.toJson("jev-latest");
        assertEquals("jev-latest", body.path("model").asText());
        assertEquals("hello", body.path("state").path("text").asText());
        var q = body.path("questions").path("a");
        assertEquals("noul", q.path("type").asText());
        assertEquals("yes it is", q.path("criteria").path("true").asText());
        assertTrue(q.path("criteria").path("false").isMissingNode());

        var choice = new Question.Choice("Pick", Map.of("x", "the x")).toJson();
        assertEquals("the x", choice.path("criteria").path("x").asText());
        var score = new Question.Score("Rate", List.of("low", "high")).toJson();
        assertEquals("high", score.path("criteria").get(1).asText());
    }

    @Test
    @DisplayName("the API's bounds are checked before a call is made")
    void bounds() {
        assertThrows(IllegalArgumentException.class, () -> new Question.Choice("x", Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new Question.Score("x", List.of("only one")));
        assertThrows(IllegalArgumentException.class,
                () -> new DecisionRequest(dm.wire.Json.MAPPER.createObjectNode(), Map.of()));
    }
}
