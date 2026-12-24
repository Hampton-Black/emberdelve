package dm.region;

import dm.generate.SiteRules;
import dm.region.Geography.*;
import dm.region.Region.*;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dm.region.Geography.Position.ground;
import static dm.region.Geography.Terrain.*;
import static dm.region.Region.Place.*;

/** M6 §8 Q4. All distances are changes of hex, before any watch or terrain cost. */
public final class RegionRules {
    private static final Position START = ground(Hex.START);

    private RegionRules() {}

    public static void validate(Region region) {
        var land = region.land();
        require(land.tiles().size() == 37 && land.tiles().stream().map(Tile::hex).toList()
                .containsAll(Hex.region()), "Expected the start and three complete rings");
        require(land.tile(Hex.START).terrain() == WOODS, "The safe start must be wooded");
        validateWater(land);
        validateSites(region);

        var mine = region.site(ABANDONED_MINE).entrance();
        var abbey = region.site(DROWNED_ABBEY).entrance();
        var fromHome = distances(land, START, true);
        for (var site : region.sites()) {
            require(fromHome.containsKey(site.entrance()), "Unreachable " + site.place());
        }
        require(fromHome.containsKey(ground(region.dam())), "Unreachable dam");
        detour(land, START, mine, abbey);
        var publicRoutes = distances(land, START, false);
        require(publicRoutes.containsKey(region.site(ANCIENT_PRISON).entrance()),
                "The prison must be reachable without finding a secret passage");
        for (var link : land.links()) {
            if (link.kind() == Kind.HIDDEN_CUT) {
                require(publicRoutes.containsKey(link.a()) && publicRoutes.containsKey(link.b()),
                        "Each end of the cut needs an independent approach");
            }
        }
        validateOpening(region);
        validateRoads(region);
        validateChoice(region);
    }

    private static void validateWater(Geography land) {
        var river = land.river();
        for (var tile : land.tiles()) {
            if (tile.terrain() == EXPOSED_SHORE) {
                require(tile.elevation() > 0 && tile.elevation() <= land.highWaterMark()
                        && land.tiles().stream().anyMatch(t -> t.terrain() == DEEP_WATER
                                && t.hex().distance(tile.hex()) == 1), "Exposed land must border the lake");
            }
            if (tile.terrain() == RIVER) require(river.contains(tile.hex()), "Unconnected river");
        }
        require(!river.getFirst().inside() && land.tile(river.getLast()).terrain() == DEEP_WATER,
                "The river must run into the reservoir from beyond the rim");
        for (int i = 1; i < river.size(); i++) {
            require(river.get(i).distance(river.get(i - 1)) == 1, "Gap in river");
            if (i < river.size() - 1) require(land.tile(river.get(i)).terrain() == RIVER, "Missing banks");
        }
        var seen = new HashSet<Set<Position>>();
        for (var link : land.links()) {
            var a = link.a();
            var b = link.b();
            require(legal(land, a) && legal(land, b), "Passage over impassable terrain " + link);
            require(!a.equals(b) && seen.add(Set.of(a, b)), "Duplicate passage " + link);
            if (link.kind() == Kind.LAND || link.kind() == Kind.HIDDEN_CUT) {
                require(a.hex().distance(b.hex()) == 1, "Land must join neighbours");
                if (a.bank() != Bank.WHOLE && b.bank() != Bank.WHOLE) {
                    require(a.bank() == b.bank(), "Changing banks needs a crossing");
                } else if (a.bank() != Bank.WHOLE || b.bank() != Bank.WHOLE) {
                    var bank = a.bank() == Bank.WHOLE ? b : a;
                    require(bank.bank() == Geography.bankFacing(river, link.other(bank).hex()),
                            "Passage bypasses the river");
                }
            } else {
                require(a.hex().equals(b.hex()) && a.bank() != b.bank(), "Crossing must join opposite banks");
            }
        }
    }

    private static boolean legal(Geography land, Position p) {
        if (!p.hex().inside()) return false;
        var terrain = land.tile(p.hex()).terrain();
        return terrain.passable() && (terrain == RIVER) == (p.bank() != Bank.WHOLE);
    }

    private static void validateSites(Region region) {
        var places = EnumSet.allOf(Place.class);
        require(region.sites().size() == 3 && region.sites().stream().map(Site::place).toList().containsAll(places),
                "Expected all three sites");
        var premises = region.lore().premises();
        require(premises.size() == 3 && premises.stream().map(Premise::place).toList().containsAll(places)
                && premises.stream().allMatch(p -> p.required() == (p.place() == DROWNED_ABBEY)),
                "Only the abbey is required");
        var occupied = new HashSet<>(Set.of(Hex.START, region.dam()));
        for (var site : region.sites()) {
            require(occupied.add(site.entrance().hex()), "Keep sites distinct and the start safe");
            var violations = SiteRules.check(site.rooms(), site.place().objective);
            require(violations.isEmpty(), "Invalid " + site.place() + " " + violations);
            require(Sign.from(site.rooms()).equals(site.sign()), "Sign and occupants disagree");
        }
        var camp = region.camp();
        require(camp.clearing().equals(region.site(ABANDONED_MINE).entrance())
                && camp.outside() == Share.SMALL && camp.underground() == Share.MAIN, "Missing mine camp");
    }

    private static void validateOpening(Region region) {
        var o = region.opening();
        var land = region.land();
        require(o.woods().along() < o.crest().along() && o.crest().along() < o.crossroads().along()
                && o.woods().elevation() < o.crest().elevation()
                && o.crossroads().elevation() < o.crest().elevation(), "Expected an uphill reveal then descent");
        require(o.reservoir().distance(Hex.START) == 1 && land.tile(o.reservoir()).terrain() == DEEP_WATER
                && land.tile(o.shore()).terrain() == EXPOSED_SHORE && o.shore().distance(o.reservoir()) == 1
                && region.dam().distance(o.reservoir()) == 1, "Overlook disagrees with the shore");
        require(o.focus().equals(switch (o.view()) {
            case SLUICES -> region.dam();
            case BELL_TOWER -> region.site(DROWNED_ABBEY).entrance().hex();
            case MILESTONES -> o.shore();
        }), "Overlook points at the wrong landmark");
    }

    private static void validateRoads(Region region) {
        var survey = region.survey();
        var local = survey.local().stream().map(Tile::hex).toList();
        require(local.size() == 7 && local.containsAll(Hex.region().stream()
                .filter(h -> h.distance(Hex.START) <= 1).toList()), "Map the start and its neighbours only");
        require(survey.sites().size() == 2 && survey.sites().containsAll(List.of(
                new KnownSite(DROWNED_ABBEY, region.site(DROWNED_ABBEY).entrance().hex()),
                new KnownSite(ABANDONED_MINE, region.site(ABANDONED_MINE).entrance().hex()))),
                "The starting map shows the abbey and mine only");
        require(region.roads().containsAll(survey.roads()), "Survey invents a road");
        require(survey.local().stream().noneMatch(t -> t.terrain() == DEEP_WATER || t.terrain() == EXPOSED_SHORE)
                && survey.roads().stream().anyMatch(r -> r.purpose() == Purpose.TRADE),
                "Show the through road and the land before the flood");
        boolean approach = false;
        for (var road : region.roads()) {
            var path = road.course();
            if (road.purpose() == Purpose.TRADE) {
                require(!path.getFirst().hex().inside() && !path.getLast().hex().inside()
                        && path.contains(START), "Through traffic must reach both rims");
            } else {
                var destination = road.purpose() == Purpose.ORE_CARTS ? ABANDONED_MINE : DROWNED_ABBEY;
                require(path.getFirst().equals(START) && path.getLast().equals(region.site(destination).entrance()),
                        "Road misses its destination");
                if (survey.roads().contains(road) && traversable(region.land(), path)) approach = true;
            }
            for (int i = 1; i < path.size(); i++) {
                var a = path.get(i - 1);
                var b = path.get(i);
                if (!a.hex().inside() || !b.hex().inside()) {
                    require(road.purpose() == Purpose.TRADE && (i == 1 || i == path.size() - 1)
                            && a.hex().distance(b.hex()) == 1, "Only the ends of the trade road leave the map");
                    continue;
                }
                if (region.land().tile(a.hex()).terrain() == DEEP_WATER
                        || region.land().tile(b.hex()).terrain() == DEEP_WATER) {
                    require(a.hex().distance(b.hex()) == 1, "Gap in the drowned road");
                    continue;
                }
                var link = region.land().link(a, b);
                require(link.isPresent() && switch (link.get().kind()) {
                    case LAND, BRIDGE, BROKEN_BRIDGE -> true;
                    case FORD, HIDDEN_CUT -> false;
                }, "Road misses its crossing or reveals a secret");
            }
        }
        require(approach, "No charted approach to a known site");
    }

    static void validateChoice(Region region) {
        var choice = region.choice();
        var a = choice.shore();
        var b = choice.alternative();
        for (var path : List.of(a, b)) {
            require(!path.isEmpty() && path.getFirst().equals(START)
                    && path.getLast().equals(region.site(DROWNED_ABBEY).entrance())
                    && !path.contains(region.site(ABANDONED_MINE).entrance())
                    && new HashSet<>(path).size() == path.size()
                    && traversable(region.land(), path), "Need two through routes without mine or secrets");
            if (choice.cue() == Cue.SURVEY) {
                require(region.survey().roads().stream().anyMatch(road -> road.course().equals(path)),
                        "Both alternatives must be charted");
            }
        }
        int fork = a.indexOf(choice.fork());
        require(fork >= 0 && fork + 1 < Math.min(a.size(), b.size())
                && a.subList(0, fork + 1).equals(b.subList(0, fork + 1))
                && !a.get(fork + 1).equals(b.get(fork + 1)), "Cue must precede the split");
        // The difference must persist to a river crossing or a real stretch of high ground
        // before the roads meet again. Two steps round one obstacle do not qualify.
        var branch = b.subList(fork + 1, b.size()).stream().takeWhile(p -> !a.contains(p)).toList();
        require(a.subList(fork + 1, a.size() - 1).stream()
                .anyMatch(p -> region.land().tile(p.hex()).terrain() == EXPOSED_SHORE), "Missing shore approach");
        require(branch.stream().filter(p -> region.land().tile(p.hex()).terrain() == HILLS).count() >= 2
                || branch.stream().anyMatch(p -> p.bank() == Bank.LEFT)
                && branch.stream().anyMatch(p -> p.bank() == Bank.RIGHT), "Expected a ridge or river crossing");
    }

    private static boolean traversable(Geography land, List<Position> path) {
        for (int i = 1; i < path.size(); i++) {
            var link = land.link(path.get(i - 1), path.get(i));
            if (link.isEmpty() || !link.get().open(false)) return false;
        }
        return true;
    }

    /** Zero-cost links join banks. Queue those ahead of a step to another hex (0–1 BFS). */
    public static Map<Position, Integer> distances(Geography land, Position start, boolean includeSecrets) {
        var distance = new HashMap<Position, Integer>();
        var queue = new ArrayDeque<Position>();
        distance.put(start, 0);
        queue.add(start);
        while (!queue.isEmpty()) {
            var here = queue.removeFirst();
            for (var link : land.links()) {
                if (!link.open(includeSecrets) || !(link.a().equals(here) || link.b().equals(here))) continue;
                var next = link.other(here);
                int cost = distance.get(here) + link.steps();
                if (cost >= distance.getOrDefault(next, Integer.MAX_VALUE)) continue;
                distance.put(next, cost);
                if (link.steps() == 0) queue.addFirst(next);
                else queue.addLast(next);
            }
        }
        return Map.copyOf(distance);
    }

    public static int detour(Geography land, Position start, Position mine, Position abbey) {
        var direct = distances(land, start, true);
        var via = distances(land, mine, true);
        require(direct.containsKey(mine) && direct.containsKey(abbey) && via.containsKey(abbey),
                "Unreachable site entrance");
        int extra = direct.get(mine) + via.get(abbey) - direct.get(abbey);
        require(extra >= 1, "The mine must cost at least one extra step");
        return extra;
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalArgumentException(reason);
    }
}
