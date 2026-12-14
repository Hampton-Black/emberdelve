package dm.generate;

import dm.model.RoomRole;

import java.util.ArrayList;
import java.util.List;

/**
 * A site's topology: five rooms in a tree rooted at the entrance, each with a role. M1 spec §4b.
 *
 * <p>No geometry. Packing places these rooms in one world frame and cuts the doors (§5b, §5c);
 * this is only who leads to whom, and what each room is for.
 *
 * @param rooms the entrance first; every other room after its parent
 */
public record SiteLayout(List<Node> rooms) {

    /**
     * One room in the tree.
     *
     * @param parent the index of the room this one is entered from, or -1 for the entrance
     */
    public record Node(String roomId, RoomRole role, int parent, int depth) {
    }

    public SiteLayout {
        rooms = List.copyOf(rooms);
    }

    public Node entrance() {
        return rooms.getFirst();
    }

    public List<Node> children(Node node) {
        int index = rooms.indexOf(node);
        return rooms.stream().filter(n -> n.parent() == index).toList();
    }

    public Node parentOf(Node node) {
        return node.parent() < 0 ? null : rooms.get(node.parent());
    }

    public Node withRole(RoomRole role) {
        return rooms.stream().filter(n -> n.role() == role).findFirst().orElse(null);
    }

    /** The rooms from the entrance to {@code node}, both ends included. */
    public List<Node> pathTo(Node node) {
        var path = new ArrayList<Node>();
        for (var at = node; at != null; at = parentOf(at)) {
            path.addFirst(at);
        }
        return path;
    }

    /** Which of the two shapes worth generating this is (§4b). */
    public Shape shape() {
        return rooms.stream().allMatch(n -> children(n).size() <= 1) ? Shape.CHAIN : Shape.FORK;
    }

    /** The authored chain, or a fork where objective and depth sit on different arms. */
    public enum Shape { CHAIN, FORK }

    /** The tree, indented, one room a line. What {@code --dump} prints first. */
    public String dump() {
        var out = new StringBuilder();
        out.append(shape().name().toLowerCase()).append('\n');
        dump(entrance(), "", out);
        return out.toString();
    }

    private void dump(Node node, String indent, StringBuilder out) {
        out.append(indent).append(node.roomId()).append("  ").append(node.role()).append('\n');
        for (var child : children(node)) {
            dump(child, indent + "  ", out);
        }
    }
}
