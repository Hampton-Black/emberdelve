package dm.engine;

import dm.model.Diff;
import dm.model.RollResult;
import dm.model.Stance;

import java.util.List;

/**
 * Where a combat action's consequences go, in the order they happen.
 *
 * <p>A return value would not do. The skeleton's turn is {@code move, pause, swing} — emitting the
 * attack roll before the move diff would land the dice while the token was still sliding. Pushing
 * through a sink makes that ordering a property of the code rather than of a convention.
 */
public interface CombatSink {

    void diffs(List<Diff> diffs);

    void roll(RollResult result);

    /** One save per creature against the same effect. Non-visual sinks keep the roll order. */
    default void saves(List<RollResult> results) {
        results.forEach(this::roll);
    }

    /**
     * One plain sentence of what just happened, for whoever is going to narrate it.
     *
     * <p>One second-person sentence from {@link dm.ai.BeatRenderer}, facts only —
     * "Vessk hits you for 6 damage. You are now bloodied.", not "the blade bites deep".
     * The engine knows what happened and the model knows how to say it, and neither should
     * be doing the other's job. Default no-op: most callers only want the diffs.
     */
    default void beat(String fact) {
    }

    /** An actual withdrawal or door crossing. Ordinary skirmishing is still a regular beat. */
    default void retreat(String actorId, Stance action, String fact) {
        beat(fact);
    }

    /** Between closing initiative and returning to the road, while the fallen opponent is here. */
    default void clearingWon(String fact) {
    }

    /**
     * A condition landed on a creature. The player's own action narrates when one does (M5 spec
     * §10d), and that is decided structurally, never by reading the beat text.
     */
    default void conditionLanded() {
    }

    /**
     * A condition ran out or was saved off at a turn's end, which the player did not choose and
     * has to be told about: otherwise "paralyzed, lost a turn, paralyzed again" narrates as one
     * long paralysis (playtest 2026-12-15).
     */
    default void conditionEnded() {
    }

    /**
     * A spell that spent a slot was cast (M5 phase 3b). A slot is a delve's worth of something,
     * so the narrator stops for it as it does for a kill; a cantrip is narrated like a swing.
     */
    default void slotSpent() {
    }

    /** Collects instead of sending, for callers that need the consequences as values. */
    final class Buffer implements CombatSink {
        private final List<Diff> diffs = new java.util.ArrayList<>();
        private final List<RollResult> rolls = new java.util.ArrayList<>();
        private final List<String> beats = new java.util.ArrayList<>();

        @Override
        public void diffs(List<Diff> more) {
            diffs.addAll(more);
        }

        @Override
        public void roll(RollResult result) {
            rolls.add(result);
        }

        public List<Diff> collectedDiffs() {
            return List.copyOf(diffs);
        }

        @Override
        public void beat(String fact) {
            beats.add(fact);
        }

        public List<RollResult> collectedRolls() {
            return List.copyOf(rolls);
        }

        public List<String> collectedBeats() {
            return List.copyOf(beats);
        }

        private int conditionsLanded;

        @Override
        public void conditionLanded() {
            conditionsLanded++;
        }

        public int conditionsLanded() {
            return conditionsLanded;
        }

        private int conditionsEnded;

        @Override
        public void conditionEnded() {
            conditionsEnded++;
        }

        public int conditionsEnded() {
            return conditionsEnded;
        }
    }
}
