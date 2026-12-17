package dm.generate;

import dm.content.ContentLoader;
import dm.model.Direction;
import dm.model.Exit;
import dm.model.FloorType;
import dm.model.LightingPreset;
import dm.model.Prop;
import dm.model.PropType;
import dm.model.RoomRole;
import dm.model.Square;
import dm.model.WallType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoomCompositionTest {
    private static final SiteGenerator GENERATOR = new SiteGenerator(new ContentLoader());

    @Test
    void theTombFacesTheEntryAndCandlesFlankItsLongAxis() {
        var shape = new RoomShape(11, 15, FloorType.STONE, WallType.STONE, LightingPreset.DIM);
        for (var direction : Direction.values()) {
            int x = 5 + direction.dx() * 5;
            int y = 7 + direction.dy() * 7;
            var door = new Exit("back", x, y, direction, "entrance");
            var room = new SiteGenerator.PlacedRoom(new SiteLayout.Node("depth", RoomRole.DEPTH, 0, 1),
                    "crypt", shape, List.of(door), door.inward(11, 15));
            var drawn = List.of(
                    new Prop("back", PropType.DOOR, x, y, direction.facing(), false),
                    new Prop("tomb", PropType.SARCOPHAGUS, 5, 9, 0, false),
                    new Prop("candles", PropType.SCENERY, 4, 9, 0, false, List.of(), "candles"),
                    new Prop("a", PropType.PILLAR, 1, 1, 0, false, List.of(), "column"),
                    new Prop("b", PropType.PILLAR, 1, 2, 0, false, List.of(), "pillar"));
            var props = RoomComposition.arrange(room, drawn);
            assertEquals(drawn.stream().map(Prop::id).toList(), props.stream().map(Prop::id).toList());
            var tomb = props.get(1);
            assertEquals(direction.facing(), tomb.rotation());
            assertTrue((tomb.x() - 5) * direction.dx() + (tomb.y() - 7) * direction.dy() < 0);
            var candles = props.get(2);
            assertEquals(Math.abs(direction.dy()), Math.abs(candles.x() - tomb.x()));
            assertEquals(Math.abs(direction.dx()), Math.abs(candles.y() - tomb.y()));
            var a = props.get(3);
            var b = props.get(4);
            assertEquals("pillar", a.appearance());
            assertEquals(a.appearance(), b.appearance());
            assertEquals(tomb.x() + 2 * direction.dx(), (a.x() + b.x()) / 2);
            assertEquals(tomb.y() + 2 * direction.dy(), (a.y() + b.y()) / 2);
            assertTrue(SpatialValidator.check(shape, props, room.arrival()).isEmpty());
        }
    }

    @Test
    void storageGroupsSuppliesBehindTheTableAndLeavesTheMiddleOpen() {
        var room = GENERATOR.generate(118).room("depth");
        var table = room.prop("furniture-0");
        assertEquals("table_small", table.appearance());
        var supplies = room.props().stream().filter(p -> p.type() == PropType.CONTAINER).toList();
        assertEquals(2, supplies.size());
        for (var p : supplies) {
            assertEquals(room.height() - 1, p.y());
            assertEquals(table.y() + 1, p.y());
            assertTrue(Math.abs(p.x() - table.x()) <= 1);
        }
        for (int x = 1; x < room.width() - 1; x++) {
            assertFalse(room.isObstructed(x, room.height() / 2));
        }
    }

    @Test
    void twoCryptPrizesHaveDifferentFocalPoints() {
        var site = GENERATOR.generate(158);
        for (var id : List.of("objective", "hoard")) {
            var room = site.room(id);
            var prize = room.props().stream().filter(p -> !p.hidden() && p.actions().contains("take"))
                    .findFirst().orElseThrow();
            var focus = id.equals("hoard") ? prize : room.prop("sarcophagus-0");
            var fires = room.props().stream().filter(p -> p.type() == PropType.BRAZIER)
                    .map(p -> new Square(p.x(), p.y())).toList();
            assertTrue(fires.contains(new Square(focus.x(), focus.y() - 2)));
            assertTrue(fires.contains(new Square(focus.x(), focus.y() + 2)));
            assertFalse(room.isObstructed(prize.x() - 1, prize.y()));
        }
    }

    @Test
    void theWideHoardKeepsTallPillarsClearOfTheApproach() {
        var room = GENERATOR.generate(158).room("hoard");
        // From corner four a full shaft at (5,3) hid a fighter at (6,4).
        var pillars = room.props().stream().filter(p -> p.type() == PropType.PILLAR).toList();
        assertEquals(4, pillars.size());
        for (var p : pillars) {
            assertTrue(Math.abs(p.y() - room.height() / 2) >= 4);
        }
    }

    @Test
    void aSingleLanternDoesNotBecomeAShrine() {
        var shape = new RoomShape(8, 8, FloorType.STONE, WallType.CARVED, LightingPreset.DIM);
        var entry = new Exit("back", 4, 0, Direction.SOUTH, "entrance");
        var room = new SiteGenerator.PlacedRoom(new SiteLayout.Node("depth", RoomRole.DEPTH, 0, 1),
                "halloween", shape, List.of(entry), entry.inward(8, 8));
        var sparse = List.of(new Prop("lamp", PropType.FURNITURE, 0, 4, 270, false, List.of(),
                "lantern_standing"));
        assertEquals(sparse, RoomComposition.arrange(room, sparse));
    }
}
