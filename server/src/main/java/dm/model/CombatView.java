package dm.model;

import java.util.List;

/**
 * Everything the client needs to draw a combat turn — including the squares it may move to and
 * the creatures it may attack.
 *
 * <p>Shipping the legal sets rather than the inputs to compute them is invariant #1 taken
 * seriously. The client knows nothing about speed, difficult terrain, reach or blocking props;
 * it highlights what it is handed. When those rules grow, no client code changes.
 */
public record CombatView(
        List<Combatant> order,
        String activeId,
        int round,
        /** Squares of movement the active combatant has left. Shown, never used to compute. */
        int movementRemaining,
        boolean actionAvailable,
        List<Square> legalMoves,
        List<String> legalTargets,
        boolean bonusActionAvailable,
        /** The active combatant's reaction. Opportunity attacks spend it automatically. */
        boolean reactionAvailable,
        /** The verbs open to the active combatant now. The combat bar lights these, dims the rest. */
        List<CombatVerb> actions,
        /**
         * The subset of {@code legalMoves} whose path leaves a foe's reach while that foe still has
         * its reaction: the squares an opportunity attack waits on (M5 spec §15c P1-Q4). Empty
         * after Disengage. Computed from the same path the move walks.
         */
        List<Square> provokingMoves,
        /** Targets a shove can push: the square directly away from the shover is open. */
        List<String> pushTargets,
        List<EffectView> effects,
        /** Counted class features the active combatant has left (M5 spec §10a): counts only. */
        java.util.Map<Feature, Integer> featureUses,
        /** Who a ranged attack can reach now: in long range and in line of sight (phase 3a). */
        List<String> rangedTargets,
        /** Spells the active combatant can cast now, each with its slot and targets (phase 3b). */
        List<SpellOption> spells,
        /** The active combatant's slots left, by slot level: counts only. */
        java.util.Map<Integer, Integer> spellSlots,
        /**
         * Every combatant's armour class now, by entity id. Shield and corrosion move it
         * mid-fight, and this replaces the whole picture on every change, as the scene's
         * {@code EntityView.ac} does not. emberdelve-chr.3.
         */
        java.util.Map<String, Integer> armour
) {
}
