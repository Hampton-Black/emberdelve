package dm.engine;

import dm.model.Spell;
import dm.model.Square;

import java.util.ArrayList;
import java.util.List;

/**
 * Area templates on the grid (M5 spec §3 item 12): the squares a cone or a sphere covers, before
 * walls and line of effect are taken off. Pure, so the footprint the client highlights and the
 * squares the spell hits are one computation.
 *
 * <p>Distances are Chebyshev, as everywhere else (AGENTS.md, Combat): a 10-foot sphere is a 5×5
 * block. A cone is as wide as it is far (SRD 5.2.1): straight ahead it widens one square either
 * side every two squares; toward a corner it is the square block of its length in that quadrant.
 */
final class Areas {

    private Areas() {
    }

    /** The squares a cone of {@code length} from {@code origin} toward {@code (dx, dy)} covers. */
    static List<Square> cone(Square origin, int dx, int dy, int length) {
        if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || (dx == 0 && dy == 0)) {
            throw new IllegalArgumentException("a cone points at a neighbouring square");
        }
        var squares = new ArrayList<Square>();
        if (dx != 0 && dy != 0) {
            for (int a = 1; a <= length; a++) {
                for (int b = 1; b <= length; b++) {
                    squares.add(new Square(origin.x() + a * dx, origin.y() + b * dy));
                }
            }
            return List.copyOf(squares);
        }
        for (int k = 1; k <= length; k++) {
            for (int side = -k / 2; side <= k / 2; side++) {
                squares.add(dx != 0
                        ? new Square(origin.x() + k * dx, origin.y() + side)
                        : new Square(origin.x() + side, origin.y() + k * dy));
            }
        }
        return List.copyOf(squares);
    }

    /** Every square within {@code radius} of {@code center}, the center included. */
    static List<Square> sphere(Square center, int radius) {
        var squares = new ArrayList<Square>();
        for (int y = center.y() - radius; y <= center.y() + radius; y++) {
            for (int x = center.x() - radius; x <= center.x() + radius; x++) {
                squares.add(new Square(x, y));
            }
        }
        return List.copyOf(squares);
    }

    /** The template {@code spell} fills, cast from {@code caster} and aimed at {@code aim}. */
    static List<Square> template(Spell spell, Square caster, Square aim) {
        return switch (spell.area()) {
            case CONE -> cone(caster, Integer.signum(aim.x() - caster.x()),
                    Integer.signum(aim.y() - caster.y()), spell.areaSquares());
            case SPHERE -> sphere(aim, spell.areaSquares());
            case NONE -> throw new IllegalArgumentException(spell.label() + " is not an area");
        };
    }
}
