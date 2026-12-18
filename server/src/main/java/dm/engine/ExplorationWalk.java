package dm.engine;

import dm.model.Diff;
import dm.model.Square;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/** Display bends for an already accepted move. No intermediate square enters the event log. */
final class ExplorationWalk {
    private ExplorationWalk() {}

    static Diff.Walk describe(int speedFeet, Square from, Square to, int width, int height,
                              Set<Square> visibleObstacles) {
        // Six seconds of walking at the actor's listed speed, five feet per world unit.
        double secondsPerUnit = 6.0 * 5 / Math.max(5, speedFeet);
        return new Diff.Walk(secondsPerUnit, bends(from, to, width, height, visibleObstacles));
    }

    private static List<Square> bends(Square from, Square to, int width, int height,
                                       Set<Square> obstacles) {
        if (from.equals(to) || clear(from, to, obstacles)) {
            return List.of();
        }
        // Find a connected corridor, then cut across open floor to the furthest visible
        // point on it. This keeps a clear diagonal straight and avoids clipping corners.
        var parent = new HashMap<Square, Square>();
        var queue = new ArrayDeque<Square>();
        queue.add(from);
        parent.put(from, from);
        while (!queue.isEmpty() && !parent.containsKey(to)) {
            var p = queue.removeFirst();
            for (var next : List.of(new Square(p.x() + 1, p.y()), new Square(p.x() - 1, p.y()),
                    new Square(p.x(), p.y() + 1), new Square(p.x(), p.y() - 1))) {
                if (next.x() < 0 || next.x() >= width || next.y() < 0 || next.y() >= height
                        || obstacles.contains(next) || parent.containsKey(next)) {
                    continue;
                }
                parent.put(next, p);
                queue.addLast(next);
            }
        }
        if (!parent.containsKey(to)) {
            // Exploration validates the destination only. A boxed-in actor still gets there.
            return List.of();
        }
        var reverse = new ArrayList<Square>();
        for (var p = to; !p.equals(from); p = parent.get(p)) {
            reverse.add(p);
        }
        var turns = new ArrayList<Square>();
        int index = reverse.size();
        var at = from;
        while (index > 1 && !clear(at, to, obstacles)) {
            int next = 1;
            while (next < index - 1 && !clear(at, reverse.get(next), obstacles)) {
                next++;
            }
            index = next;
            at = reverse.get(index);
            turns.add(at);
        }
        return turns;
    }

    /** Half a tile of furniture plus shoulder clearance on the one-unit rig. */
    private static boolean clear(Square a, Square b, Set<Square> obstacles) {
        double dx = b.x() - a.x();
        double dy = b.y() - a.y();
        for (var p : obstacles) {
            double x = p.x() - a.x();
            double y = p.y() - a.y();
            double t = Math.clamp((x * dx + y * dy) / (dx * dx + dy * dy), 0.0, 1.0);
            if (Math.hypot(x - dx * t, y - dy * t) < 0.8) {
                return false;
            }
        }
        return true;
    }
}
