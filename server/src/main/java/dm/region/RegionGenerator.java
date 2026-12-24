package dm.region;

import dm.content.ContentLoader;
import dm.engine.Rooms;
import dm.generate.GenRandom;
import dm.generate.SiteGenerator;
import dm.region.Geography.*;
import dm.region.Region.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static dm.region.Geography.Position.ground;
import static dm.region.Geography.Terrain.*;
import static dm.region.Region.Place.*;

/** Fit one history to a seeded basin. Stages 1 and 2 of the on-foot design (§11). */
public final class RegionGenerator {
    private final SiteGenerator sites;
    private final Lore lore;

    public RegionGenerator(ContentLoader content) {
        sites = new SiteGenerator(content);
        lore = content.drownedVale();
    }

    public Region generate(long seed) {
        return generate(sites.generate(seed).toRooms());
    }

    /** The generated delve at boot supplies the same five rooms as the offline seed dump. */
    public Region generate(Rooms abbey) {
        long seed = abbey.seed();
        var random = new GenRandom(seed * 104_729 + 73);
        var frame = new Frame(random.between(0, 5), random.chance(0.5));
        return new Vale(frame, random).layOut(abbey);
    }

    /** Work in valley coordinates, then turn the trade road and its tributary together. */
    private record Frame(int turns, boolean reflect) {
        Hex at(int q, int r) {
            if (reflect) {
                q += r;
                r = -r;
            }
            for (int i = 0; i < turns; i++) {
                int next = -r;
                r += q;
                q = next;
            }
            return new Hex(q, r);
        }
    }

    private final class Vale {
        private final Frame frame;
        private final GenRandom random;
        private final List<Hex> river;
        private final boolean wide;
        private final boolean inlet;
        private final boolean broken;

        Vale(Frame frame, GenRandom random) {
            this.frame = frame;
            this.random = random;
            river = List.of(at(1, -4), at(1, -3), at(1, -2), at(1, -1), at(1, 0));
            wide = random.chance(0.5);
            inlet = wide && random.chance(0.5);
            broken = random.chance(0.65);
        }

        private Hex at(int q, int r) {
            return frame.at(q, r);
        }

        private Position point(int q, int r) {
            return ground(at(q, r));
        }

        private Position bank(int r, int side) {
            return new Position(at(1, r), Geography.bankFacing(river, at(side, r)));
        }

        Region layOut(Rooms rooms) {
            long seed = rooms.seed();
            var tiles = Hex.region().stream().map(this::tile).toList();
            var land = new Geography(tiles, 1, river, connections(tiles));
            var abbey = point(wide ? 3 : 2, 0);
            var mine = random.pick(List.of(point(-1, -2), point(-1, -1), point(0, -2), point(0, -1)));
            var prison = random.pick(tiles.stream().filter(t -> t.terrain() == EXPOSED_SHORE)
                    .map(Tile::hex).filter(h -> !h.equals(abbey.hex()) && !h.equals(at(0, 1)))
                    .map(Position::ground).toList());
            var dam = at(0, 1);
            var roads = roads(abbey, mine);
            // A later bridge collapse cannot change where the mine was or what was surveyed.
            boolean riverRoute = random.chance(0.5);
            var cue = random.pick(List.of(Cue.values()));
            var survey = survey(tiles, roads, cue, abbey, mine);
            var choice = choice(roads, riverRoute, cue);
            var delves = List.of(site(DROWNED_ABBEY, abbey, rooms),
                    site(ABANDONED_MINE, mine, sites.generate(seed * 7919 + 1, ABANDONED_MINE.objective).toRooms()),
                    site(ANCIENT_PRISON, prison, sites.generate(seed * 7919 + 2, ANCIENT_PRISON.objective).toRooms()));
            var result = new Region(seed, lore, land, delves, dam, new Camp(mine, Share.SMALL, Share.MAIN),
                    opening(dam, abbey.hex()), roads, survey, choice);
            RegionRules.validate(result);
            return result;
        }

        private Tile tile(Hex h) {
            if (h.equals(Hex.START)) return new Tile(h, WOODS, 4);
            if (h.equals(at(1, 0)) || wide && h.equals(at(2, 0)) || inlet && h.equals(at(2, -1))) {
                return new Tile(h, DEEP_WATER, 0);
            }
            if (river.contains(h)) return new Tile(h, RIVER, h.distance(river.getLast()));
            if (h.equals(at(1, 1)) || h.equals(at(2, 0)) || h.equals(at(2, -1))
                    || wide && (h.equals(at(2, 1)) || h.equals(at(3, 0)) || h.equals(at(3, -1)))) {
                return new Tile(h, EXPOSED_SHORE, 1);
            }
            if (h.equals(at(0, -1)) || h.equals(at(0, 2)) || h.equals(at(-1, 2))
                    || h.equals(at(1, 2))) return new Tile(h, HILLS, random.between(4, 6));
            // Keep the old valley floor and the passes open. The outer ridges can close in.
            var rim = Set.of(at(-3, 1), at(-3, 2), at(-3, 3), at(-2, 3), at(-1, 3),
                    at(0, 3), at(0, -3), at(2, -3), at(3, -3));
            if (h.equals(at(0, -3)) || rim.contains(h) && random.chance(0.45)) {
                return new Tile(h, MOUNTAIN, random.between(7, 10));
            }
            Terrain cover = random.pick(List.of(GRASS, WOODS, WOODS, HILLS));
            return new Tile(h, cover, cover == HILLS ? 4 : random.between(2, 3));
        }

        private List<Link> connections(List<Tile> tiles) {
            var links = new ArrayList<Link>();
            for (int i = 0; i < tiles.size(); i++) {
                var a = tiles.get(i);
                if (!a.terrain().passable()) continue;
                for (var b : tiles.subList(i + 1, tiles.size())) {
                    if (!b.terrain().passable() || a.hex().distance(b.hex()) != 1) continue;
                    if (a.terrain() == RIVER && b.terrain() == RIVER) {
                        for (var side : List.of(Bank.LEFT, Bank.RIGHT)) {
                            links.add(new Link(new Position(a.hex(), side), new Position(b.hex(), side), Kind.LAND));
                        }
                    } else if (a.terrain() == RIVER || b.terrain() == RIVER) {
                        var water = a.terrain() == RIVER ? a.hex() : b.hex();
                        var dry = a.terrain() == RIVER ? b.hex() : a.hex();
                        var bank = new Position(water, Geography.bankFacing(river, dry));
                        var kind = dry.equals(at(0, -1)) && water.equals(at(1, -1))
                                ? Kind.HIDDEN_CUT : Kind.LAND;
                        links.add(new Link(ground(dry), bank, kind));
                    } else {
                        links.add(new Link(ground(a.hex()), ground(b.hex()), Kind.LAND));
                    }
                }
            }
            links.add(new Link(bank(-1, 0), bank(-1, 2), broken ? Kind.BROKEN_BRIDGE : Kind.BRIDGE));
            links.add(new Link(bank(-2, 0), bank(-2, 2), Kind.FORD));
            return links;
        }

        private List<Road> roads(Position abbey, Position mine) {
            var trade = new ArrayList<Position>();
            for (int q = -4; q <= 4; q++) trade.add(point(q, 0));
            var carts = new ArrayList<>(List.of(ground(Hex.START)));
            if (mine.hex().distance(Hex.START) == 2) {
                carts.add(mine.hex().equals(at(-1, -1)) && random.chance(0.5) ? point(-1, 0) : point(0, -1));
            } else if (mine.hex().distance(Hex.START) == 3) {
                carts.add(point(-1, 0));
                carts.add(point(-1, -1));
            }
            carts.add(mine);
            var shore = new ArrayList<>(List.of(ground(Hex.START), point(0, 1), point(1, 1)));
            if (wide) shore.add(point(2, 1));
            shore.add(abbey);
            var high = new ArrayList<>(List.of(ground(Hex.START), point(0, 1), point(-1, 2), point(0, 2)));
            if (wide) high.addAll(List.of(point(1, 2), point(2, 1)));
            else high.add(point(1, 1));
            high.add(abbey);
            var bridge = new ArrayList<>(List.of(ground(Hex.START), bank(-1, 0), bank(-1, 2)));
            if (inlet) bridge.addAll(List.of(point(2, -2), point(3, -2)));
            else bridge.add(point(2, -1));
            if (wide) bridge.add(point(3, -1));
            bridge.add(abbey);
            return List.of(new Road(Purpose.TRADE, trade), new Road(Purpose.ORE_CARTS, carts),
                    new Road(Purpose.PILGRIMAGE, shore), new Road(Purpose.HIGH_ROAD, high),
                    new Road(Purpose.BRIDGE_ROAD, bridge));
        }

        private Choice choice(List<Road> roads, boolean riverRoute, Cue cue) {
            var shore = course(roads, Purpose.PILGRIMAGE);
            // When both alternatives must be charted, use the high road if the old span is gone.
            if (!riverRoute || broken && cue == Cue.SURVEY) {
                return new Choice(shore.get(1), cue, shore, course(roads, Purpose.HIGH_ROAD));
            }
            var other = new ArrayList<>(course(roads, Purpose.BRIDGE_ROAD));
            if (broken) {
                // Walk upstream and back on the far bank. The old bridge tells us nothing about the ford.
                other.addAll(2, List.of(bank(-2, 0), bank(-2, 2)));
            }
            return new Choice(shore.getFirst(), cue, shore, other);
        }

        private List<Position> course(List<Road> roads, Purpose purpose) {
            return roads.stream().filter(r -> r.purpose() == purpose).findFirst().orElseThrow().course();
        }

        private Survey survey(List<Tile> tiles, List<Road> roads, Cue cue, Position abbey, Position mine) {
            var local = tiles.stream().filter(t -> t.hex().distance(Hex.START) <= 1)
                    .map(t -> switch (t.terrain()) {
                        case DEEP_WATER, EXPOSED_SHORE -> new Tile(t.hex(), GRASS, t.elevation());
                        default -> t;
                    }).toList();
            var charted = roads.stream().filter(r -> switch (r.purpose()) {
                case HIGH_ROAD -> cue == Cue.SURVEY;
                case PILGRIMAGE -> cue != Cue.MILESTONES;
                default -> true;
            }).toList();
            return new Survey(local, charted, List.of(new KnownSite(DROWNED_ABBEY, abbey.hex()),
                    new KnownSite(ABANDONED_MINE, mine.hex())));
        }

        private Opening opening(Hex dam, Hex abbey) {
            var view = random.pick(List.of(View.values()));
            var shore = at(1, 1);
            var focus = switch (view) {
                case SLUICES -> dam;
                case BELL_TOWER -> abbey;
                case MILESTONES -> shore;
            };
            int bend = random.between(5, 15) * (random.chance(0.5) ? 1 : -1);
            return new Opening(new Point(-32, 0, 3), new Point(0, bend, random.between(5, 7)),
                    new Point(30, 0, 2), at(1, 0), shore, view, focus);
        }
    }

    private static Site site(Place place, Position entrance, Rooms generated) {
        var rooms = generated.structureOnly();
        return new Site(place, entrance, generated.seed(), rooms, Sign.from(rooms));
    }
}
