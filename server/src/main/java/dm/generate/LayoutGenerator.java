package dm.generate;

import dm.model.RoomRole;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Deals a site's topology: a tree of five rooms rooted at the entrance, with roles. M1 spec §4b.
 *
 * <p>Grown one room at a time onto a random room that still has a free wall, then roles are
 * dealt over the shape: the objective one or two crossings in, the hoard at maximum depth and
 * off the objective's path, passages on the way to the objective and depth rooms beyond it. A
 * tree that cannot take the roles is reseeded, never repaired — the same rule as
 * {@link RoomGenerator}.
 *
 * <p>No room has more than two doors onward, which keeps every shape a chain or a fork, the two
 * shapes worth generating; a star of four doors off the entrance is a hub, not a delve.
 */
public final class LayoutGenerator {

    public static final int ROOMS = SiteRules.ROOM_COUNT;
    private static final int MAX_CHILDREN = 2;
    private static final int MAX_ATTEMPTS = 100;

    private LayoutGenerator() {
    }

    public static SiteLayout generate(long seed) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            var layout = attempt(new GenRandom(seed * 31 + attempt));
            if (layout != null) {
                return layout;
            }
        }
        throw new IllegalStateException("No legal topology for seed " + seed);
    }

    private static SiteLayout attempt(GenRandom random) {
        var parents = new ArrayList<Integer>();
        var depths = new ArrayList<Integer>();
        var children = new ArrayList<Integer>();
        parents.add(-1);
        depths.add(0);
        children.add(0);
        while (parents.size() < ROOMS) {
            var open = new ArrayList<Integer>();
            for (int i = 0; i < parents.size(); i++) {
                if (children.get(i) < MAX_CHILDREN) {
                    open.add(i);
                }
            }
            int parent = random.pick(open);
            parents.add(parent);
            depths.add(depths.get(parent) + 1);
            children.add(0);
            children.set(parent, children.get(parent) + 1);
        }

        int deepest = depths.stream().mapToInt(Integer::intValue).max().orElse(0);
        var options = new ArrayList<int[]>();
        for (int objective = 1; objective < ROOMS; objective++) {
            int d = depths.get(objective);
            if (d < 1 || d > SiteRules.MAX_OBJECTIVE_CROSSINGS) {
                continue;
            }
            var path = ancestors(parents, objective);
            for (int hoard = 1; hoard < ROOMS; hoard++) {
                if (hoard != objective && depths.get(hoard) == deepest && !path.contains(hoard)) {
                    options.add(new int[]{objective, hoard});
                }
            }
        }
        if (options.isEmpty()) {
            return null;
        }
        var chosen = random.pick(options);
        int objective = chosen[0];
        int hoard = chosen[1];
        var onTheWay = ancestors(parents, objective);

        var roles = new ArrayList<RoomRole>();
        for (int i = 0; i < ROOMS; i++) {
            RoomRole role;
            if (i == 0) {
                role = RoomRole.ENTRANCE;
            } else if (i == objective) {
                role = RoomRole.OBJECTIVE;
            } else if (i == hoard) {
                role = RoomRole.HOARD;
            } else if (onTheWay.contains(i) || depths.get(i) < depths.get(objective)) {
                role = RoomRole.PASSAGE;
            } else {
                role = RoomRole.DEPTH;
            }
            roles.add(role);
        }

        var seen = new HashMap<RoomRole, Integer>();
        var nodes = new ArrayList<SiteLayout.Node>();
        for (int i = 0; i < ROOMS; i++) {
            nodes.add(new SiteLayout.Node(idFor(roles.get(i), seen), roles.get(i),
                    parents.get(i), depths.get(i)));
        }
        return new SiteLayout(nodes);
    }

    /** {@code passage}, {@code passage-2}: readable in a dump, a log and a prompt. */
    private static String idFor(RoomRole role, Map<RoomRole, Integer> seen) {
        int n = seen.merge(role, 1, Integer::sum);
        var base = role.name().toLowerCase();
        return n == 1 ? base : base + "-" + n;
    }

    /** Every room strictly between the entrance and {@code index}, the entrance included. */
    private static List<Integer> ancestors(List<Integer> parents, int index) {
        var out = new ArrayList<Integer>();
        for (int at = parents.get(index); at >= 0; at = parents.get(at)) {
            out.add(at);
        }
        return out;
    }
}
