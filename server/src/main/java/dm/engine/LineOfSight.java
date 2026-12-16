package dm.engine;

import dm.model.Square;

import java.util.function.BiPredicate;

/**
 * Line of sight on the grid (M5 phase 3a, spec §16c). A segment from the centre of one square to
 * the centre of the other, walked square by square (a supercover line, Amanatides and Woo): every
 * square it passes through, ends excluded, must not block sight. Where the segment passes exactly
 * through a corner it touches both squares beside the corner, and is blocked only if both block,
 * so a gap between two pillars set diagonally is a gap. Creatures never block sight.
 *
 * <p>Pure and stateless, so cover (phase 5) and Hide can stand on it later.
 */
public final class LineOfSight {

    private LineOfSight() {
    }

    public static boolean clear(Square from, Square to, BiPredicate<Integer, Integer> blocks) {
        int x = from.x();
        int y = from.y();
        int dx = Math.abs(to.x() - x);
        int dy = Math.abs(to.y() - y);
        int sx = Integer.signum(to.x() - x);
        int sy = Integer.signum(to.y() - y);
        // Integer form of the walk: compare the next x boundary crossing with the next y one,
        // both scaled by 2 * dx * dy so the half-square offset of a centre stays exact.
        long tx = dy;
        long ty = dx;
        int steps = dx + dy;
        while (steps > 0) {
            if (tx == ty) {
                // Through a corner: the two squares beside it are touched, not entered.
                boolean sideX = blocks.test(x + sx, y);
                boolean sideY = blocks.test(x, y + sy);
                x += sx;
                y += sy;
                tx += 2L * dy;
                ty += 2L * dx;
                steps -= 2;
                if (sideX && sideY) {
                    return false;
                }
            } else if (tx < ty) {
                x += sx;
                tx += 2L * dy;
                steps--;
            } else {
                y += sy;
                ty += 2L * dx;
                steps--;
            }
            if (steps > 0 && blocks.test(x, y)) {
                return false;
            }
            if (steps <= 0) {
                break;
            }
        }
        return true;
    }
}
