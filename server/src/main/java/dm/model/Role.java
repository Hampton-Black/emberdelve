package dm.model;

/**
 * How a monster fights when nobody tells it otherwise (M5 spec §8). Closed, deterministic, ties
 * by id: the same board always gets the same turn, so a replay re-runs it rather than reading it
 * back. A stance (phase 4's second half) sits above this and never replaces it.
 */
public enum Role {

    /** Close on the nearest foe and swing. */
    BRUTE,

    /** Close, swing, and with a bonus-action Disengage (Nimble Escape), step back out of reach. */
    SKIRMISHER,

    /** Lead with what holds: a web before anything else, then close and swing. */
    CONTROLLER,

    /** Shoot from as far off as its bow still reaches well; in reach, the melee weapon. */
    RANGED,

    /** Close and swing from a side its pack does not already hold, which is what surrounds. */
    SWARM;

    /** The roster's table. A kind it does not name is a brute, as every monster was before. */
    public static Role of(String kind) {
        return switch (kind) {
            case "goblin" -> SKIRMISHER;
            case "ghoul", "spider" -> CONTROLLER;
            case "hobgoblin" -> RANGED;
            case "rat", "wolf" -> SWARM;
            default -> BRUTE;
        };
    }
}
