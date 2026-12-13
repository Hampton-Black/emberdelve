package dm.engine;

import dm.model.RollResult;
import dm.model.Square;

/**
 * A named point inside an action where an eligible reactor is asked whether it reacts — the
 * interrupt point M5 spec §4 says the coarse attack was missing.
 *
 * <p>Phase 0 opens every window and nobody answers, so an action resolves exactly as it did
 * before the seam existed. Phase 1 puts the first reactor behind {@link LeavesReach}: the
 * opportunity attack. Plan {@code 2026-12-13-m5-phase0-groundwork.md} §3.
 */
sealed interface Window permits Window.LeavesReach, Window.AttackRolled, Window.DamageLanding {

    /**
     * A mover steps from a square inside {@code reactorId}'s reach to one outside it. Asked once
     * per reactor per step, along the path the move actually takes.
     */
    record LeavesReach(String moverId, String reactorId, Square from, Square to)
            implements Window {}

    /** The attack roll is known; damage has not been rolled. Where Shield will answer. */
    record AttackRolled(String actorId, String targetId, RollResult attack) implements Window {}

    /** Damage is rolled and about to land. Where resistance-style reactions will answer. */
    record DamageLanding(String actorId, String targetId, RollResult damage) implements Window {}
}
