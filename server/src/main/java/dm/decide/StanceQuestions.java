package dm.decide;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dm.ai.BeatRenderer;
import dm.model.CombatView;
import dm.model.EffectView;
import dm.model.Entity;
import dm.model.Role;
import dm.model.Stance;
import dm.model.StanceChoice;
import dm.state.WorldState;
import dm.wire.Json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The stance pass (M5 spec §8) as decision questions: one {@code choice} per living hostile, its
 * options the closed {@link Stance} set, with {@code protect} spelled out once per ally it could
 * stand by. The state is the board as words: Jev is weak with numbers (TypeSafe's own caveat), so
 * hit points are {@link BeatRenderer#condition bands} and distance is "beside" or "N squares".
 *
 * <p>A pick below the confidence floor is dropped, and that monster plays its role, which is
 * exactly what a missed LLM call leaves it. {@code CombatEngine.setStances} checks every choice
 * again; this never decides what is legal.
 */
public final class StanceQuestions {

    /** Prefix of each monster's question key: {@code stance.<entityId>}. */
    static final String KEY = "stance.";
    static final String PROTECT = "protect:";

    /**
     * The guidance, once, in the state rather than in every question. Unlike
     * {@code dm-stance.md} it never calls press the default: a picker takes that as the answer,
     * and Jev then pressed in nearly every saved round (docs/notes/decisions.md, 2026-12-19).
     */
    static final String GUIDANCE = "Read the fiction. Mindless undead and constructs press. A "
            + "living creature that is badly hurt usually falls back or flees to save itself. A "
            + "bodyguard protects its master; a sentry holds a doorway. A creature that has not "
            + "been hurt or frightened does not flee.";

    /** What each kind is like, in words: without it Jev pulls back wounded skeletons too. */
    static String temperament(String kind) {
        return switch (kind) {
            case "goblin" -> "cunning and cowardly, values its own skin";
            case "hobgoblin" -> "a disciplined soldier, gives ground only when badly hurt";
            case "rat", "bat", "wolf" -> "a wild animal, shies from pain once badly hurt";
            case "skeleton", "zombie", "brute", "ooze" -> "mindless, feels no fear or pain";
            default -> "a living creature that wants to survive";
        };
    }

    private StanceQuestions() {
    }

    /** The living hostiles here, in id order: the monsters this round's call is for. */
    public static List<Entity> hostiles(WorldState state) {
        return state.entitiesHere().stream()
                .filter(Entity::isAlive)
                .filter(e -> !e.isPlayerControlled())
                .sorted(java.util.Comparator.comparing(Entity::id))
                .toList();
    }

    /** Empty when there is no hostile here to ask about. */
    public static Optional<DecisionRequest> request(WorldState state, CombatView view) {
        return request(state, view == null ? 0 : view.round(),
                view == null ? List.of() : view.effects());
    }

    /**
     * The same question from a folded log alone, with no engine: what a saved session's board
     * would have asked. Outside a fight it reads as a first round with no effects.
     */
    public static Optional<DecisionRequest> request(WorldState state) {
        return state.combat()
                .map(c -> request(state, c.round(), c.effects().stream()
                        .map(e -> new EffectView(e.holderId(), e.kind())).toList()))
                .orElseGet(() -> request(state, 0, List.of()));
    }

    private static Optional<DecisionRequest> request(WorldState state, int round,
                                                     List<EffectView> effects) {
        var hostiles = hostiles(state);
        if (hostiles.isEmpty()) {
            return Optional.empty();
        }
        var heroes = state.entitiesHere().stream()
                .filter(Entity::isAlive).filter(Entity::isPlayerControlled).toList();

        ObjectNode board = Json.MAPPER.createObjectNode();
        board.put("situation", "A fight in a dungeon room. The monsters' round is about to begin. "
                + "Choose what each monster means to do this round; the game moves it and rolls "
                + "its dice.");
        board.put("round", ordinal(round));
        var party = board.putArray("party");
        for (var hero : heroes) {
            var h = party.addObject();
            h.put("name", hero.name());
            h.put("is", hero.kind());
            h.put("health", health(hero));
            h.put("conditions", conditions(effects, hero.id()));
        }
        var monsters = board.putArray("monsters");
        for (var m : hostiles) {
            var node = monsters.addObject();
            node.put("id", m.id());
            node.put("name", m.name());
            node.put("is", m.kind());
            node.put("fights as", Role.of(m.kind()).name().toLowerCase(Locale.ROOT));
            node.put("health", health(m));
            node.put("nearest hero", nearest(m, heroes));
            node.put("conditions", conditions(effects, m.id()));
            node.put("temperament", temperament(m.kind()));
        }
        board.put("guidance", GUIDANCE);

        var questions = new LinkedHashMap<String, Question>();
        for (var m : hostiles) {
            questions.put(KEY + m.id(), new Question.Choice(
                    "What does " + m.name() + " (monster id " + m.id() + ") mean to do this round?",
                    options(m, hostiles)));
        }
        return Optional.of(new DecisionRequest(board, questions));
    }

    static Map<String, String> options(Entity self, List<Entity> hostiles) {
        var options = new LinkedHashMap<String, String>();
        options.put("press", "Close in and fight.");
        options.put("hold", "Stand its ground and fight only what it can reach from where it is.");
        options.put("fall_back", "Withdraw out of reach. A monster with a bow keeps shooting.");
        options.put("flee", "Run for a door and leave the fight, raising the alarm. Only if hurt "
                + "or frightened.");
        for (var ally : hostiles) {
            if (!ally.id().equals(self.id())) {
                options.put(PROTECT + ally.id(), "Stand beside " + ally.name() + " (" + ally.id()
                        + ") and fight from there, guarding it.");
            }
        }
        return options;
    }

    /**
     * What came back, read against the questions asked. A pick under {@code minConfidence}, an
     * option that was never offered, or a missing answer leaves that monster on its role.
     */
    public record Reading(List<StanceChoice> choices, List<String> lowConfidence,
                          List<String> unreadable, double minConfidence) {
    }

    public static Reading read(Decision decision, DecisionRequest asked, double minConfidence) {
        var choices = new ArrayList<StanceChoice>();
        var low = new ArrayList<String>();
        var bad = new ArrayList<String>();
        double lowest = 1.0;
        for (var entry : asked.questions().entrySet()) {
            String id = entry.getKey().substring(KEY.length());
            var offered = ((Question.Choice) entry.getValue()).options();
            var answer = decision.choice(entry.getKey());
            if (answer.isEmpty() || !offered.containsKey(answer.get().choice())) {
                bad.add(id);
                continue;
            }
            lowest = Math.min(lowest, answer.get().confidence());
            if (answer.get().confidence() < minConfidence) {
                low.add(id);
                continue;
            }
            choices.add(choiceFor(id, answer.get().choice()));
        }
        return new Reading(List.copyOf(choices), List.copyOf(low), List.copyOf(bad), lowest);
    }

    static StanceChoice choiceFor(String id, String option) {
        if (option.startsWith(PROTECT)) {
            return new StanceChoice(id, Stance.PROTECT, option.substring(PROTECT.length()));
        }
        return new StanceChoice(id, Stance.valueOf(option.toUpperCase(Locale.ROOT)), "");
    }

    /** The narrator's bands, with "unhurt" for a creature nobody has touched. */
    static String health(Entity e) {
        return e.hp() >= e.maxHp() ? "unhurt" : BeatRenderer.condition(e);
    }

    private static String nearest(Entity monster, List<Entity> heroes) {
        int best = heroes.stream().mapToInt(monster::distanceTo).min().orElse(-1);
        if (best < 0) {
            return "none in sight";
        }
        return best <= 1 ? "beside it" : best + " squares away";
    }

    private static String conditions(List<EffectView> effects, String id) {
        var kinds = effects.stream().filter(e -> e.holderId().equals(id))
                .map(e -> e.kind().name().toLowerCase(Locale.ROOT).replace('_', ' '))
                .distinct().toList();
        return kinds.isEmpty() ? "none" : String.join(", ", kinds);
    }

    private static String ordinal(int round) {
        return switch (round) {
            case 0, 1 -> "first";
            case 2 -> "second";
            case 3 -> "third";
            default -> round + "th";
        };
    }
}
