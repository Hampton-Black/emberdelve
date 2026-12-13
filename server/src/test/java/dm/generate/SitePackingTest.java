package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.engine.Rooms;
import dm.model.Exit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** M1 spec §5b, §5c; order of work step 5. Closes emberdelve-xgg.9 by construction. */
class SitePackingTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    private static final SiteGenerator GENERATOR = new SiteGenerator(CONTENT);
    private static final int SWEEP = 300;

    @Test
    @DisplayName("packed sites have no overlapping rooms, and unjoined rooms never touch")
    void noOverlapNoTouch() {
        for (long seed = 0; seed < SWEEP; seed++) {
            var site = GENERATOR.generate(seed);
            assertEquals(List.of(), SiteGenerator.packingViolations(site.layout(), site.rooms()),
                    "seed " + seed);
            assertEquals(5, site.toRooms().origins().size(), "every room placed, seed " + seed);
        }
    }

    @Test
    @DisplayName("every doorway is clear and reachable, and its DOOR prop carries the exit's id")
    void exitsAreClearAndReachable() {
        for (long seed = 0; seed < SWEEP; seed++) {
            var site = GENERATOR.generate(seed);
            for (var room : site.rooms()) {
                assertEquals(List.of(), SiteGenerator.exitViolations(room),
                        "seed " + seed + " " + room.roomId());
                for (var exit : room.exits()) {
                    var door = room.prop(exit.id());
                    assertEquals(dm.model.PropType.DOOR, door.type());
                    assertEquals(exit.x(), door.x());
                    assertEquals(exit.y(), door.y());
                }
            }
        }
    }

    /**
     * emberdelve-xgg.9, closed against a real generated site. A room is shipped when visited or
     * seen through the current room's door. In a tree whose unjoined rooms never touch, every
     * segment a room gives up is on the wall it shares with its parent, and the parent of a
     * shipped room is always shipped too — so no shipped room is ever told to give up stone to a
     * room that is not on the wire.
     */
    @Test
    @DisplayName("every shared plane is a doorway's, so a shipped room never yields to an absent one")
    void coveredWallsOnlyFaceTheParent() {
        for (long seed = 0; seed < SWEEP; seed++) {
            var site = GENERATOR.generate(seed);
            var rooms = site.toRooms();
            var covered = rooms.coveredWalls();
            var layout = site.layout();
            for (var node : layout.rooms()) {
                var parent = layout.parentOf(node);
                var segments = covered.getOrDefault(node.roomId(), java.util.Set.of());
                if (parent == null) {
                    assertTrue(segments.isEmpty(), "the entrance yields to nobody");
                    continue;
                }
                var towardParent = site.room(node.roomId()).exits().stream()
                        .filter(e -> e.toRoomId().equals(parent.roomId()))
                        .map(Exit::direction).findFirst().orElseThrow();
                for (var segment : segments) {
                    assertEquals(towardParent, segment.direction(),
                            "seed " + seed + ": " + node.roomId() + " gives up " + segment);
                }
            }

            // Walk to every room; whatever is shipped there carries its parent along with it.
            for (var current : layout.rooms()) {
                var visited = layout.pathTo(current).stream()
                        .map(SiteLayout.Node::roomId).collect(Collectors.toSet());
                var shipped = new HashSet<>(visited);
                site.room(current.roomId()).exits().stream()
                        .filter(e -> !e.wayOut()).map(Exit::toRoomId).forEach(shipped::add);
                for (var roomId : shipped) {
                    var node = layout.rooms().stream()
                            .filter(n -> n.roomId().equals(roomId)).findFirst().orElseThrow();
                    var parent = layout.parentOf(node);
                    if (!covered.getOrDefault(roomId, java.util.Set.of()).isEmpty()) {
                        assertTrue(shipped.contains(parent.roomId()),
                                "seed " + seed + ": " + roomId + " yields to " + parent.roomId()
                                        + ", which is not on the wire from " + current.roomId());
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("packing refuses two unjoined rooms that share a wall plane")
    void packingRefusesTouchingRooms() {
        // Three rooms in a row, the far two joined only through the middle, then the middle
        // narrowed to nothing so the outer two would touch. Easier to show with a layout where a
        // fork's two arms bend back into each other: find a seed whose first attempt does.
        var layout = new SiteLayout(List.of(
                new SiteLayout.Node("a", dm.model.RoomRole.ENTRANCE, -1, 0),
                new SiteLayout.Node("b", dm.model.RoomRole.OBJECTIVE, 0, 1),
                new SiteLayout.Node("c", dm.model.RoomRole.HOARD, 0, 1)));
        var a = room("a", 10, 10, List.of(
                new Exit("door-north", 5, 9, dm.model.Direction.NORTH, "b"),
                new Exit("door-east", 9, 8, dm.model.Direction.EAST, "c")));
        var b = room("b", 10, 10, List.of(new Exit("door-south", 5, 0, dm.model.Direction.SOUTH, "a")));
        var c = room("c", 10, 10, List.of(new Exit("door-west", 0, 1, dm.model.Direction.WEST, "a")));
        var violations = SiteGenerator.packingViolations(layout, List.of(a, b, c));
        assertTrue(violations.stream().anyMatch(v -> v.contains("b") && v.contains("c")),
                violations.toString());
    }

    private static RoomDefinition room(String id, int w, int h, List<Exit> exits) {
        return new RoomDefinition(id, id, w, h, dm.model.FloorType.STONE, dm.model.WallType.STONE,
                dm.model.LightingPreset.DIM, List.of(), exits,
                new RoomDefinition.StartPositions(List.of(new RoomDefinition.Point(1, 1)),
                        new RoomDefinition.Point(2, 2)),
                new RoomDefinition.DmNotes(null, null, null, null, null));
    }

    @Test
    @DisplayName("--dump shows the placed site: every room's grid, doors and origin")
    void dumpShowsThePlacedSite() {
        var text = SiteDumper.dump(CONTENT, 11);
        assertEquals(text, SiteDumper.dump(CONTENT, 11), "reproducible on one build");
        var site = GENERATOR.generate(11);
        for (var room : site.rooms()) {
            assertTrue(text.contains(room.roomId() + "  " + room.role()), text);
        }
        assertTrue(text.contains("+"), "doors on the grid");
        assertTrue(text.contains("at ("), "origins");
    }

    @Test
    @DisplayName("every site draws on at least two kits")
    void twoKits() {
        for (long seed = 0; seed < SWEEP; seed++) {
            Map<String, String> kits = GENERATOR.generate(seed).kits();
            assertTrue(kits.values().stream().distinct().count() >= 2, "seed " + seed);
        }
    }
}
