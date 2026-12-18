package dm.generate;

import dm.model.Direction;
import dm.model.Prop;
import dm.model.PropType;
import dm.model.RoomRole;
import dm.model.Square;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/**
 * Give the kit draw a composition relative to the door from the parent. Work on a copy
 * before secrets and occupants are placed. A group that won't fit stays where it was drawn.
 */
final class RoomComposition {
    private final SiteGenerator.PlacedRoom room;
    private final List<Prop> props;
    private final Direction entry;
    private final int width;
    private final int length;

    private RoomComposition(SiteGenerator.PlacedRoom room, List<Prop> drawn) {
        this.room = room;
        props = new ArrayList<>(drawn);
        // SiteLayout visits parents first, so the stair or door back is cut first.
        entry = room.exits().getFirst().direction();
        width = entry.dx() == 0 ? room.shape().width() : room.shape().height();
        length = entry.dx() == 0 ? room.shape().height() : room.shape().width();
    }

    static List<Prop> arrange(SiteGenerator.PlacedRoom room, List<Prop> drawn) {
        var plan = new RoomComposition(room, drawn);
        plan.compose();
        if (!plan.reseatCandles()
                || !SpatialValidator.check(room.shape(), plan.props, room.arrival()).isEmpty()) {
            return drawn;
        }
        return List.copyOf(plan.props);
    }

    // Looking in from the entry wall. Depth zero is the threshold.
    private Square at(int across, int depth) {
        return switch (entry) {
            case SOUTH -> new Square(across, depth);
            case NORTH -> new Square(width - 1 - across, length - 1 - depth);
            case WEST -> new Square(depth, width - 1 - across);
            case EAST -> new Square(length - 1 - depth, across);
        };
    }

    private List<Prop> ofType(PropType type) {
        return props.stream().filter(p -> p.type() == type && p.actions().isEmpty()).toList();
    }

    private void compose() {
        int centre = width / 2;
        var prize = props.stream().filter(p -> p.actions().contains("take")).toList();
        if (!prize.isEmpty()) {
            // As in the initial draw, stay one square in from the wall.
            for (int offset : List.of(0, -2, 2)) {
                if (place(prize, List.of(at(centre + offset, length - 2)))) break;
            }
        }
        var tombs = ofType(PropType.SARCOPHAGUS);
        if (!tombs.isEmpty()) {
            int far = Math.min(length - 4, (2 * length + 1) / 3);
            burial(tombs, prize.isEmpty() ? far : length / 2);
        } else if (room.kitId().equals("ruins")) {
            store();
            frame(ofType(PropType.STATUE), prize.isEmpty() ? length / 3 : length - 3);
        } else if (room.kitId().equals("halloween")) {
            shrine(!prize.isEmpty());
        }
    }

    private void shrine(boolean hasPrize) {
        var furnishings = ofType(PropType.FURNITURE);
        if (furnishings.stream().noneMatch(p -> p.appearance().startsWith("shrine"))) return;
        for (int offset : hasPrize ? List.of(-2, 2) : List.of(0, -3, 2)) {
            int side = width / 2 + offset;
            if (place(furnishings, List.of(at(side, length - 1), at(side + 1, length - 1)))) {
                frame(ofType(PropType.PILLAR), length - 3);
                return;
            }
        }
    }

    private void burial(List<Prop> tombs, int depth) {
        int centre = width / 2;
        if (!place(tombs, List.of(at(centre, depth)))) return;
        // Keep both ends open. A third fire stays at the perimeter.
        var fires = ofType(PropType.BRAZIER);
        int litRow = room.node().role() == RoomRole.HOARD ? length - 2 : depth;
        place(fires.subList(0, Math.min(2, fires.size())),
                List.of(at(centre - 2, litRow), at(centre + 2, litRow)));
        var pillars = ofType(PropType.PILLAR);
        if (pillars.size() >= 2) frame(pillars.subList(0, 2), depth - 2);
        if (pillars.size() >= 4) frame(pillars.subList(2, 4), depth + 2);
    }

    private void frame(List<Prop> pair, int depth) {
        if (pair.size() != 2) return;
        int centre = width / 2;
        // In a wide crypt, a tight pair can hide a figure on the approach at a diagonal.
        int gap = Math.min(width / 3, 4);
        place(pair, List.of(at(centre - gap, depth), at(centre + gap, depth)));
    }

    /** Keep the working side of the table accessible. Stock lines the wall behind it. */
    private void store() {
        var stock = new ArrayList<>(ofType(PropType.FURNITURE));
        stock.addAll(ofType(PropType.CONTAINER));
        if (stock.size() < 2) return;
        // Tables and chairs first. Bookcases always go against the wall.
        stock.sort(Comparator.comparing(p -> p.appearance().equals("bookcase")));
        int arrival = entry.dx() == 0 ? room.arrival().x() : room.arrival().y();
        if (entry == Direction.NORTH || entry == Direction.WEST) arrival = width - 1 - arrival;
        int preferred = arrival < width / 2 ? width - 1 : 0;
        for (int wall : List.of(preferred, width - 1 - preferred)) {
            int inside = wall == 0 ? 1 : width - 2;
            for (int depth : List.of(length * 2 / 3, length / 2, length / 3)) {
                if (place(stock, List.of(at(inside, depth), at(wall, depth),
                        at(wall, depth + 1), at(wall, depth - 1), at(wall, depth + 2)))) return;
            }
        }
    }

    /** Move the whole group together. Keep door jambs and landings clear. */
    private boolean place(List<Prop> group, List<Square> slots) {
        if (group.size() > slots.size()) return false;
        var targets = slots.subList(0, group.size());
        for (var target : targets) {
            if (room.exits().stream().anyMatch(e -> Math.abs(e.x() - target.x()) <= 1
                    && Math.abs(e.y() - target.y()) <= 1)) return false;
            if (props.stream().anyMatch(p -> !PropPlacer.isCandleGroup(p.appearance())
                    && !group.contains(p) && square(p).equals(target))) return false;
        }
        // A full shaft on one side calls for a matching one across the aisle.
        var shaft = group.stream().filter(p -> p.type() == PropType.PILLAR)
                .map(Prop::appearance).filter(a -> !a.equals("column")).findFirst();
        for (int i = 0; i < group.size(); i++) {
            var p = group.get(i);
            var at = targets.get(i);
            int rotation = switch (p.type()) {
                case SARCOPHAGUS -> entry.facing();
                case STATUE -> entry.opposite().facing();
                default -> SiteFurnisher.facingInto(room, at);
            };
            var look = shaft.orElse(p.appearance());
            props.set(props.indexOf(p), new Prop(p.id(), p.type(), at.x(), at.y(), rotation,
                    p.hidden(), p.actions(), look));
        }
        return true;
    }

    private boolean reseatCandles() {
        var taken = new HashSet<>(SiteGenerator.doorwaySquares(room));
        for (var p : props) {
            if (!PropPlacer.isCandleGroup(p.appearance())) taken.add(square(p));
        }
        for (int i = 0; i < props.size(); i++) {
            var p = props.get(i);
            if (!PropPlacer.isCandleGroup(p.appearance())) continue;
            var at = PropPlacer.candles(room.shape(), taken, room.arrival(), props, square(p),
                    p.appearance().equals("plaque_candles"));
            if (at == null) return false;
            taken.add(at);
            int rotation = PropPlacer.onWall(room.shape(), at) ? PropPlacer.wallFacing(room.shape(), at) : 0;
            props.set(i, new Prop(p.id(), p.type(), at.x(), at.y(), rotation,
                    p.hidden(), p.actions(), p.appearance()));
        }
        return true;
    }

    private static Square square(Prop p) {
        return new Square(p.x(), p.y());
    }
}
