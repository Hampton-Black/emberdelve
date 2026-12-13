package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.model.Prop;
import dm.model.Square;

import java.util.ArrayList;
import java.util.List;

/**
 * What goes in each room of a packed site. M1 spec §7.
 */
final class SiteFurnisher {

    private SiteFurnisher() {
    }

    /** Every room furnished, or null when one cannot be: the caller reseeds. */
    static List<RoomDefinition> furnish(GenRandom random, ContentLoader content,
                                        SiteLayout layout,
                                        List<SiteGenerator.PlacedRoom> placed) {
        var rooms = new ArrayList<RoomDefinition>();
        for (var room : placed) {
            var kit = content.kit(room.kitId());
            var doors = SiteGenerator.doors(room.exits());
            var props = PropPlacer.place(random, kit, room.shape(), room.arrival(),
                    SiteGenerator.doorwaySquares(room), doors);
            if (!SpatialValidator.check(room.shape(), props, room.arrival()).isEmpty()) {
                return null;
            }
            var spawn = spawnAwayFrom(room, props);
            if (spawn == null) {
                return null;
            }
            rooms.add(definition(room, props, spawn));
        }
        return rooms;
    }

    /** Site-level rules this step can be held to. */
    static List<String> rulesFor(List<RoomDefinition> rooms) {
        return SiteRules.checkTopologyAndRoles(rooms);
    }

    private static RoomDefinition definition(SiteGenerator.PlacedRoom room, List<Prop> props,
                                             Square spawn) {
        var definitions = props.stream()
                .map(p -> new RoomDefinition.PropDefinition(p.id(), p.type(), p.x(), p.y(),
                        p.rotation(), p.hidden(), null, null, null, p.actions(), p.appearance()))
                .toList();
        return new RoomDefinition(room.node().roomId(), null, room.shape().width(),
                room.shape().height(), room.shape().floorType(), room.shape().wallType(),
                room.shape().lighting(), definitions, room.exits(),
                new RoomDefinition.StartPositions(
                        List.of(new RoomDefinition.Point(room.arrival().x(), room.arrival().y())),
                        new RoomDefinition.Point(spawn.x(), spawn.y())),
                new RoomDefinition.DmNotes(null, null, null, null, null), null, List.of(),
                room.node().role());
    }

    /** The open square farthest from the arrival, so a hostile is something walked toward. */
    static Square spawnAwayFrom(SiteGenerator.PlacedRoom room, List<Prop> props) {
        Square best = null;
        int bestDistance = -1;
        var reserved = SiteGenerator.doorwaySquares(room);
        for (int x = 1; x < room.shape().width() - 1; x++) {
            for (int y = 1; y < room.shape().height() - 1; y++) {
                final int fx = x;
                final int fy = y;
                var square = new Square(x, y);
                if (reserved.contains(square) || props.stream()
                        .anyMatch(p -> p.x() == fx && p.y() == fy && p.type().blocksMovement())) {
                    continue;
                }
                int distance = Math.max(Math.abs(x - room.arrival().x()),
                        Math.abs(y - room.arrival().y()));
                if (distance > bestDistance) {
                    best = square;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }
}
