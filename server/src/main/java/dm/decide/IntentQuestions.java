package dm.decide;

import dm.model.CombatVerb;
import dm.model.CombatView;
import dm.state.WorldState;
import dm.wire.Json;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Free text in combat as decision questions (M5 spec §14 Q7, settled: typing maps onto an existing
 * action or stays narration). Three questions in one call: is it an action at all, which verb of
 * the ones the server offers now ({@link CombatView#actions()}), and at whom. Every option comes
 * from the server's legal sets, plus {@code none}, so a pick can never name a move the engine
 * would refuse. Not wired into play: the Q7 mechanics tool was never built, and this is the
 * format a trial would test against it.
 */
public final class IntentQuestions {

    static final String IS_ACTION = "is_action";
    static final String ACTION = "action";
    static final String TARGET = "target";
    static final String NONE = "none";

    private IntentQuestions() {
    }

    public static DecisionRequest request(String playerText, WorldState state, CombatView view,
                                          String actorId) {
        var board = Json.MAPPER.createObjectNode();
        board.put("situation", "A tabletop fantasy fight. It is the player's turn. The player "
                + "typed something; it may be an action for their character or just talk.");
        board.put("player typed", playerText);
        var room = board.putArray("creatures here");
        for (var e : state.entitiesHere()) {
            if (!e.isAlive() || e.id().equals(actorId)) {
                continue;
            }
            var node = room.addObject();
            node.put("id", e.id());
            node.put("name", e.name());
            node.put("is", e.kind());
        }

        var questions = new LinkedHashMap<String, Question>();
        questions.put(IS_ACTION, new Question.Noul(
                "Is the player declaring something their character does right now in the fight?",
                "They describe an attack, a move, a shove, a spell or another deed for this turn.",
                "They talk, ask a question, describe a feeling, or speak in character only."));
        var actions = new LinkedHashMap<String, String>();
        for (var verb : view.actions()) {
            actions.put(key(verb), meaning(verb));
        }
        actions.put(NONE, "None of these fits what they typed.");
        questions.put(ACTION, new Question.Choice(
                "Which one game action is closest to what the player typed?", actions));

        var targets = new LinkedHashSet<String>();
        targets.addAll(view.legalTargets());
        targets.addAll(view.rangedTargets());
        targets.addAll(view.pushTargets());
        var targetOptions = new LinkedHashMap<String, String>();
        for (var id : targets) {
            String name = state.find(id).map(e -> e.name() + ", the " + e.kind()).orElse(id);
            targetOptions.put(id, name);
        }
        targetOptions.put(NONE, "No creature, or none of these.");
        questions.put(TARGET, new Question.Choice(
                "Which creature, if any, is the player's action aimed at?", targetOptions));
        return new DecisionRequest(board, questions);
    }

    /**
     * What a pick comes to: a verb and target the server offered, or a hand-off to the tools
     * model (the LLM) when the text is not an action, the verb is {@code none}, or either pick is
     * under the floor.
     */
    public record Intent(Optional<CombatVerb> verb, Optional<String> targetId, boolean handOff,
                         double confidence) {
    }

    public static Intent read(Decision decision, double minConfidence) {
        double yes = decision.noul(IS_ACTION).map(Answer.Noul::yes).orElse(0.0);
        var action = decision.choice(ACTION);
        var target = decision.choice(TARGET);
        if (yes < 0.5 || action.isEmpty() || NONE.equals(action.get().choice())) {
            return new Intent(Optional.empty(), Optional.empty(), true,
                    action.map(Answer.Choice::confidence).orElse(0.0));
        }
        Optional<CombatVerb> verb;
        try {
            verb = Optional.of(CombatVerb.valueOf(action.get().choice().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return new Intent(Optional.empty(), Optional.empty(), true, 0.0);
        }
        Optional<String> targetId = target.map(Answer.Choice::choice).filter(t -> !NONE.equals(t));
        double confidence = Math.min(action.get().confidence(),
                target.map(Answer.Choice::confidence).orElse(1.0));
        return new Intent(verb, targetId, confidence < minConfidence, confidence);
    }

    static String key(CombatVerb verb) {
        return verb.name().toLowerCase(Locale.ROOT);
    }

    /** What each verb means in plain words, so the model picks by meaning and not by name. */
    static String meaning(CombatVerb verb) {
        return MEANINGS.get(verb);
    }

    private static final Map<CombatVerb, String> MEANINGS = new java.util.EnumMap<>(Map.ofEntries(
            Map.entry(CombatVerb.ATTACK, "Strike a creature within reach with a melee weapon."),
            Map.entry(CombatVerb.SHOVE, "Push a creature away or knock it prone."),
            Map.entry(CombatVerb.DASH, "Run: double movement this turn."),
            Map.entry(CombatVerb.DISENGAGE, "Step away carefully so enemies get no free swing."),
            Map.entry(CombatVerb.DODGE, "Focus on defence until the next turn."),
            Map.entry(CombatVerb.POTION, "Drink a healing potion."),
            Map.entry(CombatVerb.STAND, "Get up from the ground."),
            Map.entry(CombatVerb.GRAPPLE, "Grab and hold a creature."),
            Map.entry(CombatVerb.ESCAPE, "Break free of a creature's grip."),
            Map.entry(CombatVerb.RELEASE, "Let go of a creature being held."),
            Map.entry(CombatVerb.SECOND_WIND, "Catch a second wind and recover some health."),
            Map.entry(CombatVerb.ACTION_SURGE, "Push for an extra action this turn."),
            Map.entry(CombatVerb.STEADY_AIM, "Take careful aim for a better shot."),
            Map.entry(CombatVerb.CUNNING_DASH, "Dart quickly as a bonus action."),
            Map.entry(CombatVerb.CUNNING_DISENGAGE, "Slip away nimbly as a bonus action."),
            Map.entry(CombatVerb.SHOOT, "Shoot or throw at a creature from a distance."),
            Map.entry(CombatVerb.CAST, "Cast a spell."),
            Map.entry(CombatVerb.TURN_UNDEAD, "Present a holy symbol to drive back the undead."),
            Map.entry(CombatVerb.PRESERVE_LIFE, "Call on divine power to heal.")));
}
