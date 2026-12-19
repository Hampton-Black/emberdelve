package dm.decide;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dm.wire.Json;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One call's worth: the {@code state} every question reads, built from server state, and the
 * questions keyed by name. Every key comes back in the answers. Asking more questions in one
 * call costs input tokens, not time (TypeSafe's own figure).
 */
public record DecisionRequest(JsonNode state, Map<String, Question> questions) {

    public DecisionRequest {
        if (questions.isEmpty()) {
            throw new IllegalArgumentException("a request needs at least one question");
        }
        questions = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(questions));
    }

    /** The request body for {@code POST /v1/systemone}. */
    public ObjectNode toJson(String model) {
        var body = Json.MAPPER.createObjectNode();
        body.put("model", model);
        body.set("state", state);
        var qs = body.putObject("questions");
        questions.forEach((key, question) -> qs.set(key, question.toJson()));
        return body;
    }
}
