package dm.sim;

import dm.content.RoomDefinition;
import dm.model.Square;

import java.util.List;

/**
 * One fight, set up: the ground it is fought on, where the hero stands, and who is against them.
 *
 * <p>A {@code dexOverride} is how the cross-check runs a foe at the Python mirror's stats where
 * the two disagree (the brute's DEX: +1 in content, 0 in the Python file). {@code null} means
 * content as written.
 */
record Stage(String name, RoomDefinition room, Square hero, List<Foe> foes) {

    record Foe(String kind, int x, int y, Integer dexOverride) {
        Foe(String kind, int x, int y) {
            this(kind, x, y, null);
        }
    }
}
