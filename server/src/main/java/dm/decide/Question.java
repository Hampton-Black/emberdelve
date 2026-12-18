package dm.decide;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dm.wire.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One question put to a decision model (TypeSafe's System One API, which Jev answers): a closed
 * set of answers the model picks among, never prose. The three kinds the API has that read text;
 * its fourth, {@code box}, reads images and Emberdelve has none to send.
 */
public sealed interface Question {

    /** The question as the API's {@code questions} map holds it. */
    ObjectNode toJson();

    /** Yes or no. The answer is the probability of yes. */
    record Noul(String instructions, String whenTrue, String whenFalse) implements Question {

        public Noul(String instructions) {
            this(instructions, null, null);
        }

        @Override
        public ObjectNode toJson() {
            var node = Json.MAPPER.createObjectNode();
            node.put("type", "noul");
            node.put("instructions", instructions);
            if (whenTrue != null || whenFalse != null) {
                var criteria = node.putObject("criteria");
                if (whenTrue != null) {
                    criteria.put("true", whenTrue);
                }
                if (whenFalse != null) {
                    criteria.put("false", whenFalse);
                }
            }
            return node;
        }
    }

    /**
     * One of a closed set: {@code options} maps each answer's key, which comes back as the pick,
     * to what it means. 1 to 255 options (the API's bound). Insertion order is kept.
     */
    record Choice(String instructions, Map<String, String> options) implements Question {

        public static final int MAX_OPTIONS = 255;

        public Choice {
            if (options.isEmpty() || options.size() > MAX_OPTIONS) {
                throw new IllegalArgumentException("a choice takes 1 to 255 options, not "
                        + options.size());
            }
            options = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(options));
        }

        @Override
        public ObjectNode toJson() {
            var node = Json.MAPPER.createObjectNode();
            node.put("type", "choice");
            node.put("instructions", instructions);
            var criteria = node.putObject("criteria");
            options.forEach(criteria::put);
            return node;
        }
    }

    /** A place on an ordered scale, lowest first: 2 to 10 levels. */
    record Score(String instructions, List<String> levels) implements Question {

        public Score {
            if (levels.size() < 2 || levels.size() > 10) {
                throw new IllegalArgumentException("a score takes 2 to 10 levels, not "
                        + levels.size());
            }
            levels = List.copyOf(levels);
        }

        @Override
        public ObjectNode toJson() {
            var node = Json.MAPPER.createObjectNode();
            node.put("type", "score");
            node.put("instructions", instructions);
            var criteria = node.putArray("criteria");
            levels.forEach(criteria::add);
            return node;
        }
    }
}
