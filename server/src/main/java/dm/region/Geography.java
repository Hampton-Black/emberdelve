package dm.region;

import java.util.List;
import java.util.Optional;

/**
 * Connected ground, before the party knows anything about it. An undirected link belongs to
 * both neighbours. Where the river cuts an edge there is one link along each bank.
 */
public record Geography(List<Tile> tiles, int highWaterMark, List<Hex> river, List<Link> links) {
    public Geography {
        tiles = List.copyOf(tiles);
        river = List.copyOf(river);
        links = List.copyOf(links);
    }

    public enum Terrain {
        GRASS, WOODS, HILLS, MOUNTAIN, DEEP_WATER, EXPOSED_SHORE, RIVER;

        public boolean passable() {
            return this != MOUNTAIN && this != DEEP_WATER;
        }
    }

    /** Elevation relative to today's lake. The exposed band reaches the old high-water mark. */
    public record Tile(Hex hex, Terrain terrain, int elevation) {}

    public enum Bank { WHOLE, LEFT, RIGHT }

    /** A position denotes one internally connected piece of land, including a single river bank. */
    public record Position(Hex hex, Bank bank) {
        public static Position ground(Hex hex) {
            return new Position(hex, Bank.WHOLE);
        }

        @Override public String toString() {
            return hex + switch (bank) {
                case WHOLE -> "";
                case LEFT -> "L";
                case RIGHT -> "R";
            };
        }
    }

    public enum Kind { LAND, BRIDGE, BROKEN_BRIDGE, FORD, HIDDEN_CUT }

    public record Link(Position a, Position b, Kind kind) {
        public boolean joins(Position from, Position to) {
            return a.equals(from) && b.equals(to) || a.equals(to) && b.equals(from);
        }

        /** The other end of this shared edge, in either direction. */
        public Position other(Position from) {
            if (a.equals(from)) return b;
            if (b.equals(from)) return a;
            throw new IllegalArgumentException(from + " is not on " + this);
        }

        public int steps() {
            return a.hex.equals(b.hex) ? 0 : 1;
        }

        public boolean open(boolean includeSecrets) {
            return kind != Kind.BROKEN_BRIDGE && (includeSecrets || kind != Kind.HIDDEN_CUT);
        }

        /** Both patches share the same opening. Across a river seam, measure left and right
         * facing downstream. The river itself passes through the middle. */
        public double edgeOffset(int width) {
            if (steps() == 0) throw new IllegalStateException("A crossing lies inside one hex");
            if (a.bank != b.bank) return 0;
            return switch (a.bank) {
                case LEFT -> -width / 8.0;
                case WHOLE -> 0;
                case RIGHT -> width / 8.0;
            };
        }
    }

    public Tile tile(Hex hex) {
        return tiles.stream().filter(t -> t.hex.equals(hex)).findFirst().orElseThrow();
    }

    public Optional<Link> link(Position a, Position b) {
        return links.stream().filter(l -> l.joins(a, b)).findFirst();
    }

    /**
     * The Vale's river runs from just outside the rim into the reservoir. Left and right face
     * downstream. A hex beside the channel meets just one bank, even on a reflected map.
     */
    static Bank bankFacing(List<Hex> river, Hex neighbour) {
        var head = river.getFirst();
        var mouth = river.getLast();
        int side = (mouth.q() - head.q()) * (neighbour.r() - head.r())
                - (mouth.r() - head.r()) * (neighbour.q() - head.q());
        return side < 0 ? Bank.LEFT : Bank.RIGHT;
    }
}
