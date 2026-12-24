package dm.generate;

import dm.content.ContentLoader;
import dm.content.KitDefinition;
import dm.content.RoomDefinition;
import dm.engine.Rooms;
import dm.model.Direction;
import dm.model.Exit;
import dm.model.Prop;
import dm.model.Objective;
import dm.model.PropType;
import dm.model.RoomOrigin;
import dm.model.Square;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A whole site from a seed: topology, rooms shaped from kits, doors cut into walls, rooms packed
 * into one world frame. M1 spec §4 and §5; contents by role are {@link SiteFurnisher}'s.
 *
 * <p>Reseed, never repair, at site scale as at room scale: an attempt whose rooms overlap, whose
 * unjoined rooms touch, or whose contents a validator refuses is thrown away for the next attempt
 * seed. The topology stays the seed's, so a reseed changes where things are, not what they are.
 */
public final class SiteGenerator {

    private static final Logger log = LoggerFactory.getLogger(SiteGenerator.class);
    private static final int MAX_ATTEMPTS = 200;
    /** The kits a site is dressed from (§7a: at least two per site). */
    static final List<String> KITS = List.of("crypt", "ruins", "halloween");

    private final ContentLoader content;

    public SiteGenerator(ContentLoader content) {
        this.content = content;
    }

    /** One room of a site, before its words. */
    public record PlacedRoom(SiteLayout.Node node, String kitId, RoomShape shape,
                             List<Exit> exits, Square arrival) {
    }

    /** A generated site: what {@code SiteLaidOut} records, plus how it was made. */
    public record GeneratedSite(long seed, SiteLayout layout, List<RoomDefinition> rooms,
                                Map<String, String> kits) implements SiteDresser.Layout {

        public Rooms toRooms() {
            return Rooms.site(seed, rooms);
        }

        public RoomDefinition room(String roomId) {
            return rooms.stream().filter(r -> r.roomId().equals(roomId)).findFirst()
                    .orElseThrow();
        }
    }

    public GeneratedSite generate(long seed) {
        return generate(seed, Objective.RELIQUARY);
    }

    public GeneratedSite generate(long seed, Objective objective) {
        var layout = LayoutGenerator.generate(seed);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            var random = new GenRandom(seed * 7919 + attempt);
            var placed = shapeAndCut(random, layout);
            var structural = placed.stream().map(SiteGenerator::bare).toList();
            var packing = packingViolations(layout, structural);
            if (!packing.isEmpty()) {
                log.debug("seed {} attempt {} packing rejected: {}", seed, attempt, packing);
                continue;
            }
            var rooms = SiteFurnisher.furnish(random, content, layout, placed, objective,
                    Theme.draw(seed), new GenRandom(seed * 104_729 + 31 + attempt));
            if (rooms == null) {
                continue;
            }
            var violations = new ArrayList<String>();
            for (var room : rooms) {
                violations.addAll(exitViolations(room));
            }
            violations.addAll(SiteRules.check(rooms, objective));
            if (!violations.isEmpty()) {
                log.debug("seed {} attempt {} rejected: {}", seed, attempt, violations);
                continue;
            }
            var kits = new LinkedHashMap<String, String>();
            placed.forEach(p -> kits.put(p.node().roomId(), p.kitId()));
            return new GeneratedSite(seed, layout, rooms, kits);
        }
        throw new IllegalStateException("No legal site for seed " + seed);
    }

    // ---- Shapes and doors -----------------------------------------------------------------

    private List<PlacedRoom> shapeAndCut(GenRandom random, SiteLayout layout) {
        var kits = new LinkedHashMap<String, String>();
        for (var node : layout.rooms()) {
            kits.put(node.roomId(), random.pick(KITS));
        }
        if (kits.values().stream().distinct().count() < 2) {
            // At least two kits per site (§7a): the last room takes another.
            var last = layout.rooms().getLast().roomId();
            var other = KITS.stream().filter(k -> !k.equals(kits.get(last))).toList();
            kits.put(last, random.pick(other));
        }

        var shapes = new LinkedHashMap<String, RoomShape>();
        for (var node : layout.rooms()) {
            shapes.put(node.roomId(), ShapeGenerator.generate(random, content.kit(kits.get(node.roomId()))));
        }

        // Which wall each door is cut into. The entrance's way out is on its south wall, as the
        // crypt's stair is; a room's door back is opposite the wall its parent's door is in.
        var exits = new LinkedHashMap<String, List<Exit>>();
        var used = new LinkedHashMap<String, Set<Direction>>();
        for (var node : layout.rooms()) {
            exits.put(node.roomId(), new ArrayList<>());
            used.put(node.roomId(), new HashSet<>());
        }
        var entrance = layout.entrance();
        var entranceShape = shapes.get(entrance.roomId());
        exits.get(entrance.roomId()).add(cut(random, "stair-south", Direction.SOUTH,
                entranceShape, "", true));
        used.get(entrance.roomId()).add(Direction.SOUTH);

        for (var node : layout.rooms()) {
            for (var child : layout.children(node)) {
                var free = new ArrayList<>(List.of(Direction.values()));
                free.removeAll(used.get(node.roomId()));
                var direction = random.pick(free);
                used.get(node.roomId()).add(direction);
                exits.get(node.roomId()).add(cut(random, "door-" + direction.lowerName(),
                        direction, shapes.get(node.roomId()), child.roomId(), false));
                var back = direction.opposite();
                used.get(child.roomId()).add(back);
                exits.get(child.roomId()).add(cut(random, "door-" + back.lowerName(), back,
                        shapes.get(child.roomId()), node.roomId(), false));
            }
        }

        var placed = new ArrayList<PlacedRoom>();
        for (var node : layout.rooms()) {
            var roomExits = List.copyOf(exits.get(node.roomId()));
            var shape = shapes.get(node.roomId());
            // The party arrives inside the door it came through: the way out for the entrance,
            // the door back to the parent everywhere else.
            var arrivalDoor = node.parent() < 0
                    ? roomExits.getFirst()
                    : roomExits.stream()
                            .filter(e -> e.toRoomId().equals(layout.parentOf(node).roomId()))
                            .findFirst().orElseThrow();
            placed.add(new PlacedRoom(node, kits.get(node.roomId()), shape, roomExits,
                    arrivalDoor.inward(shape.width(), shape.height())));
        }
        return placed;
    }

    /** A doorway on a wall, never in a corner: a door in a corner has no wall either side. */
    private static Exit cut(GenRandom random, String id, Direction wall, RoomShape shape,
                           String toRoomId, boolean wayOut) {
        int w = shape.width();
        int h = shape.height();
        return switch (wall) {
            case NORTH -> new Exit(id, random.between(1, w - 2), h - 1, wall, toRoomId, wayOut);
            case SOUTH -> new Exit(id, random.between(1, w - 2), 0, wall, toRoomId, wayOut);
            case EAST -> new Exit(id, w - 1, random.between(1, h - 2), wall, toRoomId, wayOut);
            case WEST -> new Exit(id, 0, random.between(1, h - 2), wall, toRoomId, wayOut);
        };
    }

    /** A room as packing needs it: shape and doors, nothing in it. */
    static RoomDefinition bare(PlacedRoom room) {
        return new RoomDefinition(room.node().roomId(), room.node().roomId(),
                room.shape().width(), room.shape().height(), room.shape().floorType(),
                room.shape().wallType(), room.shape().lighting(), List.of(), room.exits(),
                new RoomDefinition.StartPositions(
                        List.of(new RoomDefinition.Point(room.arrival().x(), room.arrival().y())),
                        new RoomDefinition.Point(room.arrival().x(), room.arrival().y())),
                new RoomDefinition.DmNotes(null, null, null, null, null), null, List.of(),
                room.node().role());
    }

    /** The DOOR prop each doorway carries; its id is the exit's (M3: one object, one id). */
    static List<Prop> doors(List<Exit> exits) {
        return exits.stream()
                .map(e -> new Prop(e.id(), PropType.DOOR, e.x(), e.y(),
                        e.direction().facing(), false, List.of(), ""))
                .toList();
    }

    // ---- Packing (§5b) --------------------------------------------------------------------

    /** A room's footprint in the world frame, x east and z south. */
    record Footprint(String roomId, double west, double east, double north, double south) {

        static Footprint of(RoomDefinition room, RoomOrigin origin) {
            return new Footprint(room.roomId(),
                    origin.x() - room.width() / 2.0, origin.x() + room.width() / 2.0,
                    origin.z() - room.height() / 2.0, origin.z() + room.height() / 2.0);
        }

        /** Rock between the two, along whichever axis has more of it. Negative is overlap. */
        double gap(Footprint other) {
            double gx = Math.max(other.west - east, west - other.east);
            double gz = Math.max(other.north - south, north - other.south);
            return Math.max(gx, gz);
        }

        boolean overlaps(Footprint other) {
            double ox = Math.min(east, other.east) - Math.max(west, other.west);
            double oz = Math.min(south, other.south) - Math.max(north, other.north);
            return ox > 1e-9 && oz > 1e-9;
        }
    }

    /**
     * Two rooms overlap, or two rooms not joined by a door share a wall plane or a corner: either
     * rejects the attempt. Unjoined rooms keep at least one square of rock between them, which is
     * what makes every shared plane a doorway's plane and {@code emberdelve-xgg.9} unreachable.
     */
    public static List<String> packingViolations(SiteLayout layout, List<RoomDefinition> rooms) {
        var violations = new ArrayList<String>();
        var origins = Rooms.site(0L, rooms).origins();
        if (origins.size() != rooms.size()) {
            violations.add("Only " + origins.size() + " of " + rooms.size() + " rooms placed");
            return violations;
        }
        var footprints = rooms.stream()
                .map(r -> Footprint.of(r, origins.get(r.roomId())))
                .toList();
        for (int i = 0; i < footprints.size(); i++) {
            for (int j = i + 1; j < footprints.size(); j++) {
                var a = footprints.get(i);
                var b = footprints.get(j);
                if (a.overlaps(b)) {
                    violations.add(a.roomId() + " overlaps " + b.roomId());
                    continue;
                }
                boolean joined = rooms.get(i).exits().stream()
                        .anyMatch(e -> e.toRoomId().equals(b.roomId()));
                if (!joined && a.gap(b) < 1 - 1e-9) {
                    violations.add(a.roomId() + " and " + b.roomId()
                            + " are not joined and have no rock between them");
                }
            }
        }
        return violations;
    }

    // ---- Exits (§5c) ----------------------------------------------------------------------

    /**
     * Nothing but the door stands on a doorway or on the square inside it, and every doorway is
     * reachable from every other and from the arrival square — hidden solid props counted as
     * solid, so revealing a secret can never seal a room.
     */
    public static List<String> exitViolations(RoomDefinition room) {
        var violations = new ArrayList<String>();
        var solid = new HashSet<Square>();
        for (var prop : room.props()) {
            if (prop.type().blocksMovement()) {
                solid.add(new Square(prop.x(), prop.y()));
            }
        }
        var exitIds = room.exits().stream().map(Exit::id).collect(java.util.stream.Collectors.toSet());
        for (var exit : room.exits()) {
            var inward = exit.inward(room.width(), room.height());
            for (var prop : room.props()) {
                if (exitIds.contains(prop.id())) {
                    continue;
                }
                if ((prop.x() == exit.x() && prop.y() == exit.y())
                        || (prop.x() == inward.x() && prop.y() == inward.y())) {
                    violations.add(room.roomId() + ": " + prop.id() + " stands in "
                            + exit.id() + "'s way");
                }
            }
        }
        var start = room.startPositions().party().getFirst();
        var reached = flood(room, solid, new Square(start.x(), start.y()));
        for (var exit : room.exits()) {
            if (!reached.contains(exit.square())) {
                violations.add(room.roomId() + ": " + exit.id()
                        + " cannot be reached from the arrival square");
            }
        }
        return violations;
    }

    private static Set<Square> flood(RoomDefinition room, Set<Square> solid, Square from) {
        var reached = new HashSet<Square>();
        if (solid.contains(from)) {
            return reached;
        }
        var queue = new java.util.ArrayDeque<Square>();
        reached.add(from);
        queue.add(from);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    var next = new Square(at.x() + dx, at.y() + dy);
                    if (next.x() < 0 || next.y() < 0 || next.x() >= room.width()
                            || next.y() >= room.height() || solid.contains(next)
                            || !reached.add(next)) {
                        continue;
                    }
                    queue.add(next);
                }
            }
        }
        return reached;
    }

    /** Squares no prop may take: every doorway, and the square inside it. */
    static Set<Square> doorwaySquares(PlacedRoom room) {
        var reserved = new HashSet<Square>();
        for (var exit : room.exits()) {
            reserved.add(exit.square());
            reserved.add(exit.inward(room.shape().width(), room.shape().height()));
        }
        return reserved;
    }

    /** Every kit a site may draw from, by id. */
    KitDefinition kit(String kitId) {
        return content.kit(kitId);
    }
}
