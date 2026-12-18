package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.model.PropType;

/**
 * A whole generated site as text: what {@code --dump <seed>} prints, with no key and no server.
 * M1 spec §9: the tree, each room's grid, its role, kit, occupants, hidden props and fires. The
 * mush check (§10) reads twenty of these before any session is played.
 */
public final class SiteDumper {

    private SiteDumper() {
    }

    public static String dump(ContentLoader content, long seed) {
        return dump(new SiteGenerator(content).generate(seed));
    }

    public static String dump(SiteGenerator.GeneratedSite site) {
        var out = new StringBuilder();
        out.append("site, seed ").append(site.seed()).append('\n');
        var rooms = site.toRooms();
        out.append("backdrop ").append(rooms.backdrop()).append('\n');
        out.append(site.layout().dump());
        var origins = rooms.origins();
        for (var room : site.rooms()) {
            out.append('\n');
            var origin = origins.get(room.roomId());
            out.append(room.roomId()).append("  ").append(room.role())
                    .append("  kit ").append(site.kits().get(room.roomId()))
                    .append("  ").append(room.width()).append('x').append(room.height())
                    .append("  ").append(room.floorType()).append(" / ").append(room.wallType())
                    .append(" / ").append(room.lighting())
                    .append("  at (").append(origin.x()).append(", ").append(origin.z())
                    .append(")\n");
            for (var exit : room.exits()) {
                out.append("  ").append(exit.id()).append(" -> ")
                        .append(exit.wayOut() ? "the way out" : exit.toRoomId()).append('\n');
            }
            for (var occupant : room.occupants()) {
                out.append("  occupant ").append(occupant.kind()).append(' ')
                        .append(occupant.disposition()).append('\n');
            }
            for (var prop : room.props()) {
                if (room.isHeld(prop)) {
                    out.append("  hidden ").append(prop.id()).append(" in ")
                            .append(prop.host()).append('\n');
                } else if (prop.hidden()) {
                    out.append("  hidden ").append(prop.id()).append(" behind ")
                            .append(prop.host()).append('\n');
                }
                if (prop.actions().contains("take")) {
                    out.append("  takeable ").append(prop.id()).append('\n');
                }
            }
            if (room.fires() != null) {
                out.append("  fires ").append(room.lighting()).append(" -> ")
                        .append(room.fires().to()).append('\n');
            }
            grid(room, out);
        }
        out.append("\n@ arrival  g spawn  + door  S sarcophagus  b brazier  | pillar  % rubble  "
                + "a alcove  C container  T statue  F furniture  r remains  , scenery  "
                + "o occupant\n");
        return out.toString();
    }

    private static void grid(RoomDefinition room, StringBuilder out) {
        var start = room.startPositions().party().getFirst();
        var spawn = room.startPositions().skeletonSpawn();
        // North-up, as RoomDumper prints: larger y is north.
        for (int y = room.height() - 1; y >= 0; y--) {
            out.append("  |");
            for (int x = 0; x < room.width(); x++) {
                out.append(glyph(room, x, y, start, spawn));
            }
            out.append("|\n");
        }
    }

    private static char glyph(RoomDefinition room, int x, int y, RoomDefinition.Point start,
                              RoomDefinition.Point spawn) {
        for (var occupant : room.occupants()) {
            if (occupant.x() == x && occupant.y() == y) {
                return 'o';
            }
        }
        for (var prop : room.props()) {
            if (prop.x() == x && prop.y() == y) {
                if (prop.type() == PropType.DOOR) {
                    return '+';
                }
                if (prop.type() == PropType.ALCOVE) {
                    return 'a';
                }
                return glyphFor(prop.type());
            }
        }
        if (start.x() == x && start.y() == y) {
            return '@';
        }
        if (spawn.x() == x && spawn.y() == y) {
            return 'g';
        }
        return '.';
    }

    private static char glyphFor(PropType type) {
        return switch (type) {
            case SARCOPHAGUS -> 'S';
            case BRAZIER -> 'b';
            case PILLAR -> '|';
            case RUBBLE -> '%';
            case ALCOVE -> 'a';
            case DOOR -> '+';
            case CONTAINER -> 'C';
            case STATUE -> 'T';
            case FURNITURE -> 'F';
            case REMAINS -> 'r';
            case SCENERY -> ',';
        };
    }
}
