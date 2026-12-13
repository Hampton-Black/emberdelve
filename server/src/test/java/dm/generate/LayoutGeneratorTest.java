package dm.generate;

import dm.content.RoomDefinition;
import dm.model.Direction;
import dm.model.Exit;
import dm.model.FloorType;
import dm.model.LightingPreset;
import dm.model.RoomRole;
import dm.model.WallType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** M1 spec §4b; order of work step 4. */
class LayoutGeneratorTest {

    private static final int SWEEP = 2000;

    /** The layout as bare rooms with doors, so SiteRules can hold it to topology and roles. */
    static List<RoomDefinition> asRooms(SiteLayout layout) {
        var rooms = new ArrayList<RoomDefinition>();
        for (var node : layout.rooms()) {
            var exits = new ArrayList<Exit>();
            if (node == layout.entrance()) {
                exits.add(new Exit("way-out", 0, 0, Direction.SOUTH, "", true));
            }
            var parent = layout.parentOf(node);
            if (parent != null) {
                exits.add(new Exit("to-" + parent.roomId(), 0, 0, Direction.SOUTH,
                        parent.roomId(), false));
            }
            for (var child : layout.children(node)) {
                exits.add(new Exit("to-" + child.roomId(), 0, 0, Direction.NORTH,
                        child.roomId(), false));
            }
            rooms.add(new RoomDefinition(node.roomId(), node.roomId(), 10, 10, FloorType.STONE,
                    WallType.STONE, LightingPreset.DIM, List.of(), exits,
                    new RoomDefinition.StartPositions(List.of(new RoomDefinition.Point(1, 1)),
                            new RoomDefinition.Point(2, 2)),
                    new RoomDefinition.DmNotes("o", "s", null, null, null), null, List.of(),
                    node.role()));
        }
        return rooms;
    }

    @Test
    @DisplayName("every seed in a large sweep passes SiteRules' topology and role checks")
    void sweepPassesTopologyAndRoles() {
        for (long seed = 0; seed < SWEEP; seed++) {
            var layout = LayoutGenerator.generate(seed);
            assertEquals(5, layout.rooms().size());
            assertEquals(RoomRole.ENTRANCE, layout.entrance().role());
            var violations = SiteRules.checkTopologyAndRoles(asRooms(layout));
            assertEquals(List.of(), violations, "seed " + seed + "\n" + layout.dump());
        }
    }

    @Test
    @DisplayName("both shapes come up: the authored chain, and a fork")
    void bothShapes() {
        var shapes = EnumSet.noneOf(SiteLayout.Shape.class);
        boolean forkSplitsObjectiveFromDepth = false;
        for (long seed = 0; seed < 200; seed++) {
            var layout = LayoutGenerator.generate(seed);
            shapes.add(layout.shape());
            if (layout.shape() == SiteLayout.Shape.FORK) {
                var hoardPath = layout.pathTo(layout.withRole(RoomRole.HOARD));
                forkSplitsObjectiveFromDepth |= !hoardPath.contains(layout.withRole(RoomRole.OBJECTIVE));
            }
        }
        assertEquals(EnumSet.allOf(SiteLayout.Shape.class), shapes);
        assertTrue(forkSplitsObjectiveFromDepth, "a fork puts the hoard on another arm");
    }

    @Test
    @DisplayName("a seed lays out the same tree every time, and seeds differ")
    void reproducible() {
        assertEquals(LayoutGenerator.generate(42), LayoutGenerator.generate(42));
        assertEquals(LayoutGenerator.generate(42).dump(), LayoutGenerator.generate(42).dump());
        long distinct = java.util.stream.LongStream.range(0, 50)
                .mapToObj(s -> LayoutGenerator.generate(s).dump()).distinct().count();
        assertTrue(distinct > 3, "only " + distinct + " distinct trees in 50 seeds");
    }

    @Test
    @DisplayName("--dump prints the tree with its roles")
    void dumpPrintsTheTree() {
        var text = SiteDumper.dump(new dm.content.ContentLoader(), 7);
        assertTrue(text.startsWith("site, seed 7\n"), text);
        for (var role : List.of("ENTRANCE", "OBJECTIVE", "HOARD")) {
            assertTrue(text.contains(role), text);
        }
    }
}
