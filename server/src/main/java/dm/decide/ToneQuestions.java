package dm.decide;

import dm.wire.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DM prose scored against the narrator's hard rules ({@code prompts/dm.md}). A soft check only:
 * TypeSafe puts Jev's overall accuracy near 68%, so a reading is logged and counted, never used to
 * hold back or rewrite a line. One {@code noul} per rule and an overall {@code score}. Not wired:
 * a trial runs it over narration already in {@code server/sessions/}.
 */
public final class ToneQuestions {

    static final String OVERALL = "overall";

    /** The rules a reader can check from the prose alone, keyed for the answers map. */
    static final Map<String, String> RULES = rules();

    static final List<String> LEVELS = List.of(
            "Breaks the narrator's rules badly.",
            "Drifts: a rule is bent or the voice slips.",
            "On tone: a spoken dungeon master describing the world.");

    private ToneQuestions() {
    }

    private static Map<String, String> rules() {
        var rules = new LinkedHashMap<String, String>();
        rules.put("player_mind", "Does the text say what the player's character feels, thinks or "
                + "decides?");
        rules.put("asks_what_next", "Does the text ask the player what they do next?");
        rules.put("game_terms", "Does the text name game machinery: a check, a roll, a number, a "
                + "difficulty, hit points or a turn?");
        rules.put("coordinates", "Does the text give a grid coordinate or square number?");
        return java.util.Collections.unmodifiableMap(rules);
    }

    public static DecisionRequest request(String prose) {
        var board = Json.MAPPER.createObjectNode();
        board.put("situation", "One reply from an AI dungeon master, to be read aloud to the "
                + "player. The narrator describes the world and never speaks for the player's "
                + "character.");
        board.put("narration", prose);
        var questions = new LinkedHashMap<String, Question>();
        RULES.forEach((key, rule) -> questions.put(key, new Question.Noul(rule)));
        questions.put(OVERALL, new Question.Score("How well does this narration keep the "
                + "narrator's voice and rules?", LEVELS));
        return new DecisionRequest(board, questions);
    }

    /** The overall score (0 bad to 2 on tone) and the probability each rule was broken. */
    public record Reading(double overall, Map<String, Double> broken) {
        public Reading {
            broken = Map.copyOf(broken);
        }
    }

    public static Reading read(Decision decision) {
        var broken = new LinkedHashMap<String, Double>();
        RULES.keySet().forEach(k -> decision.noul(k).ifPresent(n -> broken.put(k, n.yes())));
        return new Reading(decision.score(OVERALL).map(Answer.Score::score).orElse(Double.NaN),
                broken);
    }
}
