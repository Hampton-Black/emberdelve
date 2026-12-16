package dm.model;

/**
 * One monster's stance for the round. {@code protectId} names the ally a {@link Stance#PROTECT}
 * stands by, and is empty for every other stance.
 */
public record StanceChoice(String entityId, Stance stance, String protectId) {

    public StanceChoice {
        protectId = protectId == null ? "" : protectId;
    }
}
