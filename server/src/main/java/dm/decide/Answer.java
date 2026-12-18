package dm.decide;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One typed answer, as the API returns it under {@code answers.<key>}. A pick is advice to the
 * server, never a rule: whoever reads it checks it against what it asked (invariant 7).
 */
public sealed interface Answer {

    /** The probability of yes, 0 to 1. */
    record Noul(double yes) implements Answer {
    }

    /**
     * The picked option's key, the model's confidence in it, and a probability for every option.
     */
    record Choice(String choice, double confidence, Map<String, Double> probabilities)
            implements Answer {
        public Choice {
            probabilities = Map.copyOf(probabilities);
        }
    }

    /**
     * A probability-weighted place on the scale, counted from 0 at the lowest level (fractional),
     * the confidence, and a probability per level.
     */
    record Score(double score, double confidence, Map<String, Double> probabilities)
            implements Answer {
        public Score {
            probabilities = Map.copyOf(probabilities);
        }
    }

    /** An answer of a type this client does not read, such as {@code box}. */
    record Other(String type) implements Answer {
    }

    static Answer read(JsonNode node) {
        String type = node.path("type").asText("");
        return switch (type) {
            case "noul" -> new Noul(node.path("noul").asDouble());
            case "choice" -> new Choice(node.path("choice").asText(),
                    node.path("confidence").asDouble(), doubles(node.path("probabilities")));
            case "score" -> new Score(node.path("score").asDouble(),
                    node.path("confidence").asDouble(), doubles(node.path("probabilities")));
            default -> new Other(type);
        };
    }

    private static Map<String, Double> doubles(JsonNode node) {
        var out = new LinkedHashMap<String, Double>();
        node.properties().forEach(e -> out.put(e.getKey(), e.getValue().asDouble()));
        return out;
    }
}
