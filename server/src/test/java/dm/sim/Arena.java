package dm.sim;

import dm.content.RoomDefinition;
import dm.model.FloorType;
import dm.model.LightingPreset;
import dm.model.Square;
import dm.model.WallType;

import java.util.ArrayList;
import java.util.List;

/**
 * Open ground with every foe already beside the hero (M5 spec §9a).
 *
 * <p>This is the Python sim's picture of a fight, put on a real board: nobody has to walk, so
 * every foe swings on its first turn, which is what both M4 sessions showed and what PR 3's
 * corrected figures assume. Nine by nine, hero in the middle, foes filled into the eight squares
 * around them starting due south.
 */
final class Arena {

    static final String ROOM_ID = "arena";
    private static final Square CENTRE = new Square(4, 4);

    /** Clockwise from due south, so one foe, two and three always land in the same places. */
    private static final int[][] AROUND = {
            {0, 1}, {1, 1}, {-1, 1}, {1, 0}, {-1, 0}, {1, -1}, {-1, -1}, {0, -1}};

    static final RoomDefinition ROOM = new RoomDefinition(ROOM_ID, "Arena", 9, 9,
            FloorType.STONE, WallType.STONE, LightingPreset.DARK, List.of(), List.of(),
            new RoomDefinition.StartPositions(
                    List.of(new RoomDefinition.Point(CENTRE.x(), CENTRE.y())),
                    new RoomDefinition.Point(CENTRE.x(), CENTRE.y() + 1)),
            new RoomDefinition.DmNotes("o", "s", null, null, null));

    static Stage of(String name, List<Stage.Foe> roster) {
        if (roster.size() > AROUND.length) {
            throw new IllegalArgumentException("only eight squares touch the hero");
        }
        var placed = new ArrayList<Stage.Foe>();
        for (int i = 0; i < roster.size(); i++) {
            var foe = roster.get(i);
            placed.add(new Stage.Foe(foe.kind(), CENTRE.x() + AROUND[i][0],
                    CENTRE.y() + AROUND[i][1], foe.dexOverride()));
        }
        return new Stage(name, ROOM, CENTRE, List.copyOf(placed));
    }

    private Arena() {
    }
}
