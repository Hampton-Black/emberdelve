package dm.engine;

import dm.model.RollResult;

/**
 * Asks a player whether to spend a reaction that costs something (M5 spec §14 Q5): Shield, the
 * only one at level 3. The engine asks and records the answer; how the asking is done is the
 * caller's. A socket holds the enemy turn and declines on a timeout; a test or the harness
 * answers at once; a replay answers from the log.
 */
@FunctionalInterface
public interface ReactionPrompt {

    /** Never asks; always declines. What a test gets unless it says otherwise. */
    ReactionPrompt DECLINE = (reactorId, attackerId, attack) -> false;

    /**
     * Whether {@code reactorId} casts Shield against {@code attack}, which hits now and would miss
     * with +5. Blocks until answered.
     */
    boolean shield(String reactorId, String attackerId, RollResult attack);
}
