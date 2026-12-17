package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.model.Direction;
import dm.model.Disposition;
import dm.model.EndingReport;
import dm.model.LightingPreset;
import dm.model.Prop;
import dm.model.PropType;
import dm.model.RoomRole;
import dm.model.Square;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What goes in each room of a packed site, by role. M1 spec §7.
 *
 * <ul>
 *   <li>Props from the kit's appearance layer (§7a). The objective gets the reliquary; the hoard
 *       its greed prize, a second takeable.</li>
 *   <li>Every room a hidden {@code ALCOVE} beside a host a player would search (§7b).</li>
 *   <li>Occupants inside §7c's bounds and the site budget: the objective holds mobs about one
 *       site in three and never a brute; depth rooms the mobs; the hoard one brute.</li>
 *   <li>Fires that only go dark (§7e as revised by {@code emberdelve-ujz}).</li>
 * </ul>
 *
 * <p>The generator decides that each thing exists and where. The words — hints, descriptions,
 * fire lines — are the dress pass's (§8b).
 */
final class SiteFurnisher {

    /** About one site in three puts mobs in the objective room (§7c, §15 Q4). */
    static final double OBJECTIVE_MOBS_CHANCE = 1.0 / 3.0;
    /** A passage holds none or one mob. */
    static final double PASSAGE_MOB_CHANCE = 0.5;
    /** A dim room may have fires to put out; a torchlit one always does. */
    static final double DIM_FIRES_CHANCE = 0.5;

    static final String RELIQUARY = EndingReport.OBJECTIVE_NAME;
    static final String GREED_PRIZE = "gold-chest";
    static final String ALCOVE = "alcove";
    static final String CACHE = "cache";
    static final String CACHE_APPEARANCE = "coin_bag";

    private SiteFurnisher() {
    }

    /** Every room furnished, or null when one cannot be: the caller reseeds. */
    static List<RoomDefinition> furnish(GenRandom random, ContentLoader content,
                                        SiteLayout layout,
                                        List<SiteGenerator.PlacedRoom> placed,
                                        Theme theme, GenRandom themeRandom) {
        var mobs = budget(random, layout);
        var rooms = new ArrayList<RoomDefinition>();
        for (var room : placed) {
            var kit = content.kit(room.kitId());
            var reserved = SiteGenerator.doorwaySquares(room);
            var props = new ArrayList<Prop>(SiteGenerator.doors(room.exits()));

            var role = room.node().role();
            if (role == RoomRole.OBJECTIVE
                    && !placeAgainstWall(random, room, reserved, props, RELIQUARY, "chest")) {
                return null;
            }
            if (role == RoomRole.HOARD
                    && !placeAgainstWall(random, room, reserved, props, GREED_PRIZE, "chest_gold")) {
                return null;
            }

            props = new ArrayList<>(PropPlacer.place(random, kit, room.shape(), room.arrival(),
                    reserved, props));
            var alcove = alcove(random, room, reserved, props);
            if (alcove == null) {
                return null;
            }
            props.add(alcove.prop());
            if (!SpatialValidator.check(room.shape(), props, room.arrival()).isEmpty()) {
                return null;
            }
            // After the check, which allows one prop to a square: the cache shares the
            // alcove's. It is not solid, so it changes nothing the check measures (§7f).
            props.add(cache(alcove.prop()));
            var spawn = spawnAwayFrom(room, props);
            if (spawn == null) {
                return null;
            }
            var occupants = occupants(room, props, spawn,
                    theme.fill(themeRandom, mobs.getOrDefault(room.node().roomId(), 0)));
            if (occupants == null) {
                return null;
            }
            rooms.add(definition(room, props, alcove.host(), spawn, occupants,
                    fires(random, room.shape().lighting())));
        }
        if (rooms.stream().noneMatch(r -> r.fires() != null)) {
            // Something in every site for ALERT to put out: the warning beat (emberdelve-ujz).
            return null;
        }
        return rooms;
    }

    /** Every site-level rule (§5a): a furnished site is held to the whole of SiteRules. */
    static List<String> rulesFor(List<RoomDefinition> rooms) {
        return SiteRules.check(rooms);
    }

    // ---- Takeables (§7a) ------------------------------------------------------------------

    private static boolean placeAgainstWall(GenRandom random, SiteGenerator.PlacedRoom room,
                                            Set<Square> reserved, List<Prop> props, String id,
                                            String appearance) {
        var options = new ArrayList<Square>();
        int w = room.shape().width();
        int h = room.shape().height();
        for (int x = 1; x < w - 1; x++) {
            for (int y = 1; y < h - 1; y++) {
                var square = new Square(x, y);
                // One square in from a wall: against it, with a wall square free behind for the
                // alcove that may stand there.
                boolean nearWall = x == 1 || y == 1 || x == w - 2 || y == h - 2;
                if (nearWall && free(square, reserved, props) && !square.equals(room.arrival())) {
                    options.add(square);
                }
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        var at = random.pick(options);
        props.add(new Prop(id, PropType.CONTAINER, at.x(), at.y(), facingInto(room, at), false,
                List.of("take"), appearance));
        return true;
    }

    // ---- Secrets (§7b) --------------------------------------------------------------------

    /**
     * What lies in the alcove: a takeable, hidden on the alcove's own square and found with it
     * (§7f). Draws nothing from the seed, so every site keeps the layout it had without one.
     */
    static Prop cache(Prop alcove) {
        return new Prop(CACHE, PropType.SCENERY, alcove.x(), alcove.y(), alcove.rotation(), true,
                List.of("take"), CACHE_APPEARANCE);
    }

    private record Alcove(Prop prop, String host) {
    }

    /**
     * A hidden alcove beside a host: against a wall where one is in reach, directly behind the
     * thing a player would search. Takeable hosts are a last resort, because a host carried off
     * leaves a hint pointing at nothing.
     */
    private static Alcove alcove(GenRandom random, SiteGenerator.PlacedRoom room,
                                 Set<Square> reserved, List<Prop> props) {
        var hosts = new ArrayList<>(props.stream()
                .filter(p -> SiteRules.HOST_TYPES.contains(p.type()))
                .toList());
        if (hosts.isEmpty()) {
            return null;
        }
        // Shuffle by draw so the host is the seed's choice, then prefer hosts that stay.
        var shuffled = new ArrayList<Prop>();
        while (!hosts.isEmpty()) {
            shuffled.add(hosts.remove(random.between(0, hosts.size() - 1)));
        }
        shuffled.sort(Comparator.comparing((Prop p) -> p.actions().contains("take")));

        for (int reach = 1; reach <= SiteRules.MAX_HOST_DISTANCE; reach++) {
            for (var host : shuffled) {
                Square best = null;
                for (int dx = -reach; dx <= reach; dx++) {
                    for (int dy = -reach; dy <= reach; dy++) {
                        var square = new Square(host.x() + dx, host.y() + dy);
                        if (Math.max(Math.abs(dx), Math.abs(dy)) != reach
                                || !inside(room, square) || !free(square, reserved, props)) {
                            continue;
                        }
                        if (best == null || (onWall(room, square) && !onWall(room, best))) {
                            best = square;
                        }
                    }
                }
                if (best != null) {
                    var prop = new Prop(ALCOVE, PropType.ALCOVE, best.x(), best.y(),
                            onWall(room, best) ? wallFacing(room, best)
                                    : awayFrom(host, best), true, List.of(), "");
                    return new Alcove(prop, host.id());
                }
            }
        }
        return null;
    }

    // ---- Occupants (§7c) ------------------------------------------------------------------

    /**
     * How many mobs each room holds, inside the site budget: at most three skeletons in at most
     * two rooms, two to a room, beside the hoard's brute (§16 Q2). When the objective holds mobs, a depth room
     * gets lighter.
     */
    /** The most skeletons one room holds (M5 phase 3a retune). */
    static final int MAX_PER_ROOM = 2;

    static Map<String, Integer> budget(GenRandom random, SiteLayout layout) {
        var mobs = new LinkedHashMap<String, Integer>();
        int skeletons = SiteRules.MAX_SKELETONS;
        int rooms = SiteRules.MAX_OCCUPIED_ROOMS - 1; // the hoard's brute holds one

        var objective = layout.withRole(RoomRole.OBJECTIVE);
        if (objective != null && random.chance(OBJECTIVE_MOBS_CHANCE)) {
            int n = random.between(1, 2);
            mobs.put(objective.roomId(), n);
            skeletons -= n;
            rooms--;
        }
        var depths = layout.rooms().stream().filter(n -> n.role() == RoomRole.DEPTH).toList();
        for (var depth : depths) {
            if (rooms <= 0 || skeletons <= 0) {
                break;
            }
            // Two at most since M5 phase 3a: three SRD skeletons dropped the fighter from full in
            // half its fights and the rogue in three of four (m5-phase3a-harness.md §3). The
            // draw stays, so every other choice a seed makes is unchanged.
            int n = Math.min(Math.min(random.between(2, 3), MAX_PER_ROOM), skeletons);
            mobs.put(depth.roomId(), n);
            skeletons -= n;
            rooms--;
        }
        var passages = layout.rooms().stream().filter(n -> n.role() == RoomRole.PASSAGE).toList();
        for (var passage : passages) {
            if (rooms <= 0 || skeletons <= 0) {
                break;
            }
            if (random.chance(PASSAGE_MOB_CHANCE)) {
                mobs.put(passage.roomId(), 1);
                skeletons--;
                rooms--;
            }
        }
        return mobs;
    }

    private static List<RoomDefinition.Occupant> occupants(SiteGenerator.PlacedRoom room,
                                                           List<Prop> props, Square spawn,
                                                           List<String> kinds) {
        if (room.node().role() == RoomRole.HOARD) {
            return List.of(new RoomDefinition.Occupant("brute", spawn.x(), spawn.y(),
                    Disposition.HOSTILE));
        }
        if (kinds.isEmpty()) {
            return List.of();
        }
        // Gathered round the spawn slot, far from the door the party comes through.
        var reserved = SiteGenerator.doorwaySquares(room);
        var open = new ArrayList<Square>();
        for (int x = 1; x < room.shape().width() - 1; x++) {
            for (int y = 1; y < room.shape().height() - 1; y++) {
                var square = new Square(x, y);
                if (!reserved.contains(square) && !occupied(props, square)
                        && !square.equals(room.arrival())) {
                    open.add(square);
                }
            }
        }
        open.sort(Comparator.comparingInt((Square s) -> chebyshev(s, spawn))
                .thenComparingInt(Square::x).thenComparingInt(Square::y));
        if (open.size() < kinds.size()) {
            return null;
        }
        // Occupants outside the objective attack on sight. Only the reliquary's guard is wary,
        // which keeps the authored crypt's one parley without leaving the party sharing rooms
        // with skeletons that never move (playtest 2026-12-13: five turns beside two wary ones,
        // and nothing happened).
        var disposition = room.node().role() == RoomRole.OBJECTIVE
                ? Disposition.WARY : Disposition.HOSTILE;
        var out = new ArrayList<RoomDefinition.Occupant>();
        for (int i = 0; i < kinds.size(); i++) {
            var at = open.get(i);
            out.add(new RoomDefinition.Occupant(kinds.get(i), at.x(), at.y(), disposition));
        }
        return out;
    }

    // ---- Fires (§7e, revised) -------------------------------------------------------------

    /** Wall torches ALERT can put out. The words are the dress pass's. */
    private static RoomDefinition.Fires fires(GenRandom random, LightingPreset lighting) {
        boolean lit = lighting == LightingPreset.TORCHLIT
                || (lighting == LightingPreset.DIM && random.chance(DIM_FIRES_CHANCE));
        return lit ? new RoomDefinition.Fires(null, LightingPreset.DARK, null) : null;
    }

    // ---- The room record ------------------------------------------------------------------

    private static RoomDefinition definition(SiteGenerator.PlacedRoom room, List<Prop> props,
                                             String host, Square spawn,
                                             List<RoomDefinition.Occupant> occupants,
                                             RoomDefinition.Fires fires) {
        var definitions = props.stream()
                .map(p -> new RoomDefinition.PropDefinition(p.id(), p.type(), p.x(), p.y(),
                        p.rotation(), p.hidden(), null, null, null, p.actions(), p.appearance(),
                        hostOf(p, host)))
                .toList();
        return new RoomDefinition(room.node().roomId(), null, room.shape().width(),
                room.shape().height(), room.shape().floorType(), room.shape().wallType(),
                room.shape().lighting(), definitions, room.exits(),
                new RoomDefinition.StartPositions(
                        List.of(new RoomDefinition.Point(room.arrival().x(), room.arrival().y())),
                        new RoomDefinition.Point(spawn.x(), spawn.y())),
                new RoomDefinition.DmNotes(null, null, null, null, null), fires, occupants,
                room.node().role());
    }

    /** An alcove's host is what hides it; the cache's is the alcove it lies in (§7f). */
    private static String hostOf(Prop prop, String alcoveHost) {
        if (!prop.hidden()) {
            return null;
        }
        return CACHE.equals(prop.id()) ? ALCOVE : alcoveHost;
    }

    /** The open square farthest from the arrival, so a hostile is something walked toward. */
    static Square spawnAwayFrom(SiteGenerator.PlacedRoom room, List<Prop> props) {
        Square best = null;
        int bestDistance = -1;
        var reserved = SiteGenerator.doorwaySquares(room);
        for (int x = 1; x < room.shape().width() - 1; x++) {
            for (int y = 1; y < room.shape().height() - 1; y++) {
                var square = new Square(x, y);
                if (reserved.contains(square) || occupied(props, square)) {
                    continue;
                }
                int distance = chebyshev(square, room.arrival());
                if (distance > bestDistance) {
                    best = square;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    // ---- Squares --------------------------------------------------------------------------

    /** Do not put a figure on top of visible scenery, even when it is walkable. */
    private static boolean occupied(List<Prop> props, Square square) {
        return props.stream().anyMatch(p -> p.x() == square.x() && p.y() == square.y()
                && (!p.hidden() || p.type().blocksMovement()));
    }

    private static boolean free(Square square, Set<Square> reserved, List<Prop> props) {
        return !reserved.contains(square)
                && props.stream().noneMatch(p -> p.x() == square.x() && p.y() == square.y());
    }

    private static boolean inside(SiteGenerator.PlacedRoom room, Square square) {
        return square.x() >= 0 && square.y() >= 0
                && square.x() < room.shape().width() && square.y() < room.shape().height();
    }

    private static boolean onWall(SiteGenerator.PlacedRoom room, Square square) {
        return square.x() == 0 || square.y() == 0
                || square.x() == room.shape().width() - 1
                || square.y() == room.shape().height() - 1;
    }

    private static int chebyshev(Square a, Square b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }

    /** Facing as {@code PropPlacer} turns a thing against a wall: south 0, east 90, north 180, west 270. */
    private static int wallFacing(SiteGenerator.PlacedRoom room, Square square) {
        if (square.y() == 0) {
            return 0;
        }
        if (square.x() == 0) {
            return 270;
        }
        if (square.y() == room.shape().height() - 1) {
            return 180;
        }
        return 90;
    }

    /** A thing one square in from a wall faces into the room, its back to the nearest wall. */
    private static int facingInto(SiteGenerator.PlacedRoom room, Square square) {
        int w = room.shape().width();
        int h = room.shape().height();
        int toSouth = square.y();
        int toNorth = h - 1 - square.y();
        int toWest = square.x();
        int toEast = w - 1 - square.x();
        int nearest = Math.min(Math.min(toSouth, toNorth), Math.min(toWest, toEast));
        if (nearest == toSouth) {
            return Direction.SOUTH.facing();
        }
        if (nearest == toNorth) {
            return Direction.NORTH.facing();
        }
        return nearest == toWest ? Direction.WEST.facing() : Direction.EAST.facing();
    }

    /** Back to the host: the alcove opens away from what hides it. */
    private static int awayFrom(Prop host, Square at) {
        int dx = Integer.signum(at.x() - host.x());
        int dy = Integer.signum(at.y() - host.y());
        if (Math.abs(dx) >= Math.abs(dy) && dx != 0) {
            return dx > 0 ? Direction.WEST.facing() : Direction.EAST.facing();
        }
        return dy > 0 ? Direction.SOUTH.facing() : Direction.NORTH.facing();
    }
}
