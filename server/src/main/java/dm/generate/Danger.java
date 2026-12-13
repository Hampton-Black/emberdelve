package dm.generate;

import dm.content.RoomDefinition;

/**
 * What the room behind a door holds, as the dress pass is told it: a closed set, so a sign says
 * the kind of danger and never its size (M1 spec §8c, §15 Q3).
 */
public enum Danger {
    NOTHING, MOBS, BRUTE;

    public static Danger of(RoomDefinition behind) {
        if (behind.occupants().stream().anyMatch(o -> o.kind().equals("brute"))) {
            return BRUTE;
        }
        return behind.occupants().isEmpty() ? NOTHING : MOBS;
    }
}
