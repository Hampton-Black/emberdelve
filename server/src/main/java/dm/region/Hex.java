package dm.region;

import java.util.ArrayList;
import java.util.List;

/** Axial coordinates. The playable width of a local patch never changes regional scale. */
public record Hex(int q, int r) {
    public static final Hex START = new Hex(0, 0);
    public static final int MILES_ACROSS = 6;
    public static final int RINGS = 3;

    public int distance(Hex other) {
        int x = q - other.q;
        int y = r - other.r;
        return Math.max(Math.abs(x + y), Math.max(Math.abs(x), Math.abs(y)));
    }

    public boolean inside() {
        return distance(START) <= RINGS;
    }

    /** Reading order on the page, north to south. */
    public static List<Hex> region() {
        var cells = new ArrayList<Hex>();
        for (int r = -RINGS; r <= RINGS; r++) {
            for (int q = -RINGS; q <= RINGS; q++) {
                var hex = new Hex(q, r);
                if (hex.inside()) cells.add(hex);
            }
        }
        return List.copyOf(cells);
    }

    @Override public String toString() {
        return "(" + q + "," + r + ")";
    }
}
