package dm.sim;

import dm.content.ContentLoader;
import dm.generate.SiteGenerator;
import dm.model.Square;

import java.util.ArrayList;
import java.util.List;

/**
 * The fights generated sites stage (M5 phase 3a): every room with occupants, the hero at the
 * room's arrival square, the occupants where the furnisher put them, and every one of them in the
 * fight, wary or not, as if provoked. Rooms in the site's order, which is the order a full clear
 * walks them in.
 */
final class Sites {

    record Site(long seed, List<Stage> fights) {
    }

    static List<Site> generated(ContentLoader content, int count) {
        var generator = new SiteGenerator(content);
        var sites = new ArrayList<Site>();
        for (long seed = 1; seed <= count; seed++) {
            var site = generator.generate(seed);
            var fights = new ArrayList<Stage>();
            for (var room : site.rooms()) {
                if (room.occupants().isEmpty()) {
                    continue;
                }
                var start = room.startPositions().party().getFirst();
                var foes = room.occupants().stream()
                        .map(o -> new Stage.Foe(o.kind(), o.x(), o.y()))
                        .toList();
                fights.add(new Stage("site " + seed + ": " + room.roomId() + " ("
                        + roster(foes) + ")", room, new Square(start.x(), start.y()), foes));
            }
            sites.add(new Site(seed, List.copyOf(fights)));
        }
        return List.copyOf(sites);
    }

    /** "2 skeleton + brute": a roster as the report names it, kinds sorted. */
    static String roster(List<Stage.Foe> foes) {
        var counts = new java.util.TreeMap<String, Integer>();
        foes.forEach(f -> counts.merge(f.kind(), 1, Integer::sum));
        var parts = new ArrayList<String>();
        counts.forEach((kind, n) -> parts.add(n == 1 ? kind : n + " " + kind));
        return String.join(" + ", parts);
    }

    private Sites() {
    }
}
