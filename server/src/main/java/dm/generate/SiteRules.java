package dm.generate;

import dm.content.RoomDefinition;
import dm.model.Objective;
import dm.model.Exit;
import dm.model.LightingPreset;
import dm.model.PropType;
import dm.model.RoomRole;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * M1 spec §5a: the specification made executable. One validator, pure, run against both kinds of
 * site, returning every violation rather than throwing on the first — the same shape as
 * {@link SpatialValidator}, one scale up.
 *
 * <p>The authored five-room site must pass. If it fails a rule, either the rule is wrong or the
 * authored site broke the specification, and both are findings that cost no play.
 *
 * <p>The first room in the list is where the party starts. That is also the order
 * {@code Rooms} keeps, so a site is checked exactly as it is booted.
 */
public final class SiteRules {

    private SiteRules() {
    }

    /** M4 §5a's delve figures were computed for five. Spec §4b. */
    public static final int ROOM_COUNT = 5;
    /** The objective is shallow, so the player can leave the moment they have it. Spec §4b. */
    public static final int MAX_OBJECTIVE_CROSSINGS = 2;
    /**
     * Rooms with authored occupants, the hoard's included. Counted beside skeletons because a
     * skeleton cap alone would let four one-skeleton fights through five rooms — and since a
     * room with skeletons holds at least one, a room cap that left the hoard out could never
     * bind. Spec §7c, §16 Q2. Constants for step 6 to tune.
     */
    public static final int MAX_OCCUPIED_ROOMS = 3;
    public static final int MAX_SKELETONS = 3;
    public static final int MAX_BRUTES = 1;
    /** How far a hidden prop may stand from the thing a player would search to find it. §7b. */
    public static final int MAX_HOST_DISTANCE = 2;

    /** What a player would search: solid, and the kind of thing with a back or an inside. */
    public static final Set<PropType> HOST_TYPES = EnumSet.of(
            PropType.CONTAINER, PropType.FURNITURE, PropType.STATUE,
            PropType.SARCOPHAGUS, PropType.BRAZIER, PropType.PILLAR);

    /**
     * Topology and roles only: what a layout can be held to before anything is placed in it
     * (order of work step 4).
     */
    public static List<String> checkTopologyAndRoles(List<RoomDefinition> rooms) {
        var violations = new ArrayList<String>();
        var byId = new LinkedHashMap<String, RoomDefinition>();
        rooms.forEach(r -> byId.put(r.roomId(), r));
        topology(rooms, byId, violations);
        roles(rooms, byId, depths(rooms.getFirst(), byId), violations);
        return List.copyOf(violations);
    }

    public static List<String> check(List<RoomDefinition> rooms) {
        return check(rooms, Objective.of(rooms));
    }

    public static List<String> check(List<RoomDefinition> rooms, Objective objective) {
        var violations = new ArrayList<String>();
        if (rooms.isEmpty()) {
            return List.of("A site needs rooms");
        }
        var byId = new LinkedHashMap<String, RoomDefinition>();
        for (var room : rooms) {
            if (byId.put(room.roomId(), room) != null) {
                violations.add("Two rooms share the id " + room.roomId());
            }
        }

        topology(rooms, byId, violations);
        var depth = depths(rooms.getFirst(), byId);
        roles(rooms, byId, depth, violations);
        for (var room : rooms) {
            contents(room, objective, violations);
            fires(room, violations);
        }
        budget(rooms, violations);
        return List.copyOf(violations);
    }

    // ---- Topology -------------------------------------------------------------------------

    private static void topology(List<RoomDefinition> rooms, Map<String, RoomDefinition> byId,
                                 List<String> violations) {
        if (rooms.size() != ROOM_COUNT) {
            violations.add("A site has " + ROOM_COUNT + " rooms, not " + rooms.size());
        }
        int wayOuts = 0;
        var edges = new HashSet<String>();
        for (var room : rooms) {
            for (var exit : room.exits()) {
                if (exit.wayOut()) {
                    wayOuts++;
                    if (room != rooms.getFirst()) {
                        violations.add("The way out is in " + room.roomId()
                                + ", not the entrance");
                    }
                    continue;
                }
                var there = byId.get(exit.toRoomId());
                if (there == null) {
                    violations.add(room.roomId() + "'s " + exit.id() + " leads to "
                            + exit.toRoomId() + ", which is not in the site");
                    continue;
                }
                if (there == room) {
                    violations.add(room.roomId() + "'s " + exit.id() + " leads back into itself");
                    continue;
                }
                boolean answered = there.exits().stream()
                        .anyMatch(back -> room.roomId().equals(back.toRoomId()));
                if (!answered) {
                    violations.add(room.roomId() + "'s " + exit.id() + " to " + there.roomId()
                            + " has no door back");
                }
                edges.add(edgeKey(room.roomId(), there.roomId()));
                long doubled = room.exits().stream()
                        .filter(e -> there.roomId().equals(e.toRoomId())).count();
                if (doubled > 1) {
                    violations.add(room.roomId() + " has " + doubled + " doors to "
                            + there.roomId() + ": a second path is a cycle");
                }
            }
        }
        if (wayOuts != 1) {
            violations.add("A site has exactly one way out, not " + wayOuts);
        }
        var reached = depths(rooms.getFirst(), byId).keySet();
        for (var room : rooms) {
            if (!reached.contains(room.roomId())) {
                violations.add(room.roomId() + " cannot be reached from the entrance");
            }
        }
        if (reached.size() == rooms.size() && edges.size() != rooms.size() - 1) {
            violations.add("A site is a tree: " + rooms.size() + " rooms want "
                    + (rooms.size() - 1) + " doorways, not " + edges.size());
        }
    }

    private static String edgeKey(String a, String b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    /** Crossings from the entrance, breadth-first. Unreachable rooms are absent. */
    static Map<String, Integer> depths(RoomDefinition entrance,
                                       Map<String, RoomDefinition> byId) {
        var depth = new LinkedHashMap<String, Integer>();
        depth.put(entrance.roomId(), 0);
        var queue = new ArrayDeque<RoomDefinition>();
        queue.add(entrance);
        while (!queue.isEmpty()) {
            var here = queue.poll();
            for (var exit : here.exits()) {
                var there = byId.get(exit.toRoomId());
                if (exit.wayOut() || there == null || depth.containsKey(there.roomId())) {
                    continue;
                }
                depth.put(there.roomId(), depth.get(here.roomId()) + 1);
                queue.add(there);
            }
        }
        return depth;
    }

    /** The rooms from the entrance to {@code target}, both ends included, in a tree. */
    private static List<String> pathTo(RoomDefinition entrance, String target,
                                       Map<String, RoomDefinition> byId) {
        var parent = new LinkedHashMap<String, String>();
        parent.put(entrance.roomId(), null);
        var queue = new ArrayDeque<RoomDefinition>();
        queue.add(entrance);
        while (!queue.isEmpty()) {
            var here = queue.poll();
            for (Exit exit : here.exits()) {
                var there = byId.get(exit.toRoomId());
                if (exit.wayOut() || there == null || parent.containsKey(there.roomId())) {
                    continue;
                }
                parent.put(there.roomId(), here.roomId());
                queue.add(there);
            }
        }
        var path = new ArrayList<String>();
        if (!parent.containsKey(target)) {
            return path;
        }
        for (String at = target; at != null; at = parent.get(at)) {
            path.addFirst(at);
        }
        return path;
    }

    // ---- Roles ----------------------------------------------------------------------------

    private static void roles(List<RoomDefinition> rooms, Map<String, RoomDefinition> byId,
                              Map<String, Integer> depth, List<String> violations) {
        var counts = new java.util.EnumMap<RoomRole, Integer>(RoomRole.class);
        for (var room : rooms) {
            if (room.role() == null) {
                violations.add(room.roomId() + " has no role");
                continue;
            }
            counts.merge(room.role(), 1, Integer::sum);
        }
        for (var role : List.of(RoomRole.ENTRANCE, RoomRole.OBJECTIVE, RoomRole.HOARD)) {
            int n = counts.getOrDefault(role, 0);
            if (n != 1) {
                violations.add("A site has exactly one " + role + ", not " + n);
            }
        }
        var entrance = rooms.getFirst();
        if (entrance.role() != null && entrance.role() != RoomRole.ENTRANCE) {
            violations.add("The party starts in " + entrance.roomId() + ", which is the "
                    + entrance.role() + ", not the ENTRANCE");
        }

        var objective = only(rooms, RoomRole.OBJECTIVE);
        if (objective != null) {
            var d = depth.get(objective.roomId());
            if (d == null || d < 1 || d > MAX_OBJECTIVE_CROSSINGS) {
                violations.add("The objective, " + objective.roomId() + ", is " + d
                        + " crossings from the entrance; it must be 1 to "
                        + MAX_OBJECTIVE_CROSSINGS);
            }
        }
        var hoard = only(rooms, RoomRole.HOARD);
        if (hoard != null) {
            int deepest = depth.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            var d = depth.get(hoard.roomId());
            if (d == null || d != deepest) {
                violations.add("The hoard, " + hoard.roomId() + ", is " + d
                        + " crossings deep; the deepest room is " + deepest);
            }
            if (objective != null
                    && pathTo(entrance, objective.roomId(), byId).contains(hoard.roomId())) {
                violations.add("The hoard, " + hoard.roomId()
                        + ", is on the way to the objective");
            }
        }
    }

    private static RoomDefinition only(List<RoomDefinition> rooms, RoomRole role) {
        var matching = rooms.stream().filter(r -> r.role() == role).toList();
        return matching.size() == 1 ? matching.getFirst() : null;
    }

    // ---- Contents -------------------------------------------------------------------------

    private static void contents(RoomDefinition room, Objective objective, List<String> violations) {
        var secrets = room.props().stream()
                .filter(RoomDefinition.PropDefinition::hidden)
                .filter(p -> p.type() == PropType.ALCOVE)
                .toList();
        if (secrets.isEmpty()) {
            violations.add(room.roomId() + " has nothing to find: no hidden ALCOVE");
        }
        for (var secret : secrets) {
            host(room, secret, violations);
        }
        held(room, violations);

        var prizes = room.props().stream().filter(p -> Objective.isObjective(p.id())).toList();
        if (room.role() != RoomRole.OBJECTIVE && !prizes.isEmpty()) {
            violations.add("The " + prizes.getFirst().id() + " is in " + room.roomId()
                    + ", which is not the OBJECTIVE");
        }
        if (room.role() == RoomRole.OBJECTIVE) {
            if (prizes.size() != 1 || !prizes.getFirst().id().equals(objective.id)) {
                violations.add("The objective room, " + room.roomId() + ", has no "
                        + objective.id + " or more than one objective");
            } else if (prizes.getFirst().hidden() || !prizes.getFirst().actions().contains("take")) {
                violations.add("The " + objective.id + " must be visible and takeable");
            }
        }
        if (room.role() == RoomRole.HOARD) {
            boolean prize = room.props().stream()
                    .filter(p -> !p.hidden())
                    .filter(p -> p.actions().contains("take"))
                    .anyMatch(p -> !Objective.isObjective(p.id()));
            if (!prize) {
                violations.add("The hoard, " + room.roomId() + ", has no greed prize");
            }
        }

        int brutes = count(room, "brute");
        int skeletons = room.occupants().size() - brutes;
        for (var o : room.occupants()) {
            if (!o.kind().equals("brute") && !Theme.KINDS.contains(o.kind())) {
                violations.add(room.roomId() + " holds a " + o.kind()
                        + ", which no theme places");
            }
        }
        if (brutes > 0 && room.role() == RoomRole.OBJECTIVE) {
            violations.add("A brute waits in the objective room, " + room.roomId());
        }
        if (brutes > 0 && skeletons > 0) {
            violations.add(room.roomId() + " holds a brute and others; that is what ALERT "
                    + "does, never what is generated");
        }
        if (room.startPositions() == null || room.startPositions().skeletonSpawn() == null) {
            violations.add(room.roomId() + " has no skeleton spawn slot");
        }
    }

    /**
     * What lies in an alcove (§7f): hidden, takeable, not solid, on the alcove's own square,
     * never the objective, and at most one to an alcove. Optional: an authored alcove holds
     * nothing, and that is allowed.
     */
    private static void held(RoomDefinition room, List<String> violations) {
        var perAlcove = new java.util.HashMap<String, Integer>();
        for (var prop : room.props()) {
            if (!room.isHeld(prop)) {
                continue;
            }
            var where = room.roomId() + "'s " + prop.id();
            var alcove = room.prop(prop.host());
            perAlcove.merge(alcove.id(), 1, Integer::sum);
            if (!prop.hidden()) {
                violations.add(where + " lies in " + alcove.id() + " but is not hidden");
            }
            if (!prop.actions().contains("take")) {
                violations.add(where + " lies in " + alcove.id() + " and cannot be taken");
            }
            if (prop.type().blocksMovement()) {
                violations.add(where + " lies in " + alcove.id() + " and is a solid "
                        + prop.type());
            }
            if (prop.x() != alcove.x() || prop.y() != alcove.y()) {
                violations.add(where + " is not on " + alcove.id() + "'s square");
            }
            if (Objective.isObjective(prop.id())) {
                violations.add("The " + prop.id() + " is hidden in "
                        + alcove.id() + " in " + room.roomId());
            }
        }
        perAlcove.forEach((alcove, count) -> {
            if (count > 1) {
                violations.add(room.roomId() + "'s " + alcove + " holds " + count
                        + " things; at most one");
            }
        });
    }

    private static void host(RoomDefinition room, RoomDefinition.PropDefinition secret,
                             List<String> violations) {
        var where = room.roomId() + "'s " + secret.id();
        if (secret.host() == null || secret.host().isBlank()) {
            violations.add(where + " names no host");
            return;
        }
        var host = room.props().stream().filter(p -> p.id().equals(secret.host())).findFirst();
        if (host.isEmpty()) {
            violations.add(where + " names a host, " + secret.host() + ", that is not there");
            return;
        }
        var h = host.get();
        if (h.hidden()) {
            violations.add(where + "'s host, " + h.id() + ", is itself hidden");
        }
        if (!h.type().blocksMovement() || !HOST_TYPES.contains(h.type())) {
            violations.add(where + "'s host, " + h.id() + ", is a " + h.type()
                    + ", not something solid a player would search");
        }
        int distance = Math.max(Math.abs(h.x() - secret.x()), Math.abs(h.y() - secret.y()));
        if (distance > MAX_HOST_DISTANCE) {
            violations.add(where + " is " + distance + " squares from its host, " + h.id()
                    + "; at most " + MAX_HOST_DISTANCE);
        }
    }

    private static int count(RoomDefinition room, String kind) {
        return (int) room.occupants().stream().filter(o -> kind.equals(o.kind())).count();
    }

    // ---- Fires and budget -----------------------------------------------------------------

    /** Fires only go dark (emberdelve-ujz, spec §16). */
    private static void fires(RoomDefinition room, List<String> violations) {
        if (room.fires() == null) {
            return;
        }
        if (room.fires().to() != LightingPreset.DARK) {
            violations.add(room.roomId() + "'s fires move to " + room.fires().to()
                    + "; fires only ever go DARK");
        }
        if (room.lighting() == LightingPreset.DARK) {
            violations.add(room.roomId() + " has fires and starts DARK: nothing to put out");
        }
    }

    private static void budget(List<RoomDefinition> rooms, List<String> violations) {
        int occupied = 0;
        int halfSlots = 0;
        int brutes = 0;
        for (var room : rooms) {
            if (!room.occupants().isEmpty()) {
                occupied++;
            }
            for (var o : room.occupants()) {
                if (!o.kind().equals("brute")) {
                    halfSlots += Theme.halfSlots(o.kind());
                }
            }
            int here = count(room, "brute");
            brutes += here;
            if (here > 0 && room.role() != RoomRole.HOARD) {
                violations.add("A brute waits in " + room.roomId() + ", which is not the hoard");
            }
        }
        if (occupied > MAX_OCCUPIED_ROOMS) {
            violations.add(occupied + " rooms hold occupants; the budget is "
                    + MAX_OCCUPIED_ROOMS);
        }
        // Counted in skeletons: a hobgoblin is two (Theme).
        if (halfSlots > 2 * MAX_SKELETONS) {
            violations.add(halfSlots / 2.0 + " skeletons' worth placed; the budget is "
                    + MAX_SKELETONS);
        }
        if (brutes > MAX_BRUTES) {
            violations.add(brutes + " brutes placed; the budget is " + MAX_BRUTES);
        }
    }
}
