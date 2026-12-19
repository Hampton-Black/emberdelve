package dm.decide;

import dm.wire.Json;

import java.util.LinkedHashMap;
import java.util.List;

/**
 * An M6 watch as a decision question. M6 §8 Q8 settled that the server decides which watches are
 * eventful from its own facts (a sign, a meeting, a site in view, a camp), so this does not ask
 * that. It asks how much of the narrator an eventful watch deserves, as a score from one line to a
 * full scene: a candidate for keeping a long road from turning into a wall of prose. Not wired:
 * the watch loop is M6 phase 2 ({@code emberdelve-m6o}), and {@link Watch} is a stand-in for what
 * its {@code WatchSpent} will carry.
 */
public final class WatchQuestions {

    static final String WEIGHT = "weight";
    static final List<String> LEVELS = List.of(
            "One plain line: nothing here changes the party's plans.",
            "A short beat: something worth noticing, but no decision yet.",
            "A full scene: a meeting, a danger or a discovery the player must answer.");

    private WatchQuestions() {
    }

    /**
     * What the server knows of one watch, in words. {@code encounter}, {@code reaction} and
     * {@code revealed} are empty strings when nothing of the kind happened.
     */
    public record Watch(String fromTerrain, String toTerrain, String encounter, String reaction,
                        List<String> signs, String revealed, boolean camping, String deadline) {
        public Watch {
            signs = List.copyOf(signs);
        }
    }

    public static DecisionRequest request(Watch watch) {
        var board = Json.MAPPER.createObjectNode();
        board.put("situation", "A fantasy party travels a wilderness hex map, one watch at a time.");
        board.put("from", watch.fromTerrain());
        board.put("to", watch.toTerrain());
        board.put("camping", watch.camping());
        board.put("encounter", watch.encounter().isEmpty() ? "none" : watch.encounter());
        board.put("their reaction", watch.reaction().isEmpty() ? "none" : watch.reaction());
        var signs = board.putArray("signs ahead");
        watch.signs().forEach(signs::add);
        board.put("came into view", watch.revealed().isEmpty() ? "nothing" : watch.revealed());
        board.put("time pressure", watch.deadline());
        var questions = new LinkedHashMap<String, Question>();
        questions.put(WEIGHT, new Question.Score(
                "How much narration does this watch deserve?", LEVELS));
        return new DecisionRequest(board, questions);
    }

    /** 0 is one line, 2 a full scene; fractional, probability-weighted. Empty if not answered. */
    public static java.util.OptionalDouble read(Decision decision) {
        return decision.score(WEIGHT).map(s -> java.util.OptionalDouble.of(s.score()))
                .orElse(java.util.OptionalDouble.empty());
    }
}
