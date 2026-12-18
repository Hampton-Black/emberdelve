package dm.decide;

import com.fasterxml.jackson.core.JsonProcessingException;
import dm.wire.Json;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * What one call returned: the model that answered (an alias such as {@code jev-latest} resolves
 * to a version), one answer per question key, the billable input tokens, and the round trip in
 * milliseconds as this server measured it. {@code body} is the response as received, for the log.
 */
public record Decision(String model, Map<String, Answer> answers, int inputTokens, long millis,
                       String body) {

    public Decision {
        answers = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(answers));
    }

    /** Reads a 200 response body. Throws {@link DecisionClient.DecisionFailed} if it is not one. */
    public static Decision parse(String body, long millis) {
        try {
            var root = Json.MAPPER.readTree(body);
            var answers = new LinkedHashMap<String, Answer>();
            root.path("answers").properties()
                    .forEach(e -> answers.put(e.getKey(), Answer.read(e.getValue())));
            if (answers.isEmpty()) {
                throw new DecisionClient.DecisionFailed("no answers in the response");
            }
            return new Decision(root.path("model").asText(""), answers,
                    root.path("usage").path("input_tokens").asInt(), millis, body);
        } catch (JsonProcessingException e) {
            throw new DecisionClient.DecisionFailed("unreadable response: " + e.getOriginalMessage());
        }
    }

    public Optional<Answer.Choice> choice(String key) {
        return answers.get(key) instanceof Answer.Choice c ? Optional.of(c) : Optional.empty();
    }

    public Optional<Answer.Noul> noul(String key) {
        return answers.get(key) instanceof Answer.Noul n ? Optional.of(n) : Optional.empty();
    }

    public Optional<Answer.Score> score(String key) {
        return answers.get(key) instanceof Answer.Score s ? Optional.of(s) : Optional.empty();
    }
}
