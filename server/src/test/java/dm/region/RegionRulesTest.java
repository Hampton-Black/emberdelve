package dm.region;

import dm.content.ContentLoader;
import dm.region.Geography.*;
import dm.region.Region.Choice;
import dm.region.Region.Cue;
import dm.wire.Json;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dm.region.Geography.Kind.*;
import static dm.region.Geography.Position.ground;
import static dm.region.Region.Place.*;
import static org.junit.jupiter.api.Assertions.*;

class RegionRulesTest {
    private final RegionGenerator generator = new RegionGenerator(new ContentLoader());

    @Test
    void brokenBridgeRequiresGoingUpstreamAndBackAtEveryWidth() throws Exception {
        var region = generator.generate(1);
        var land = region.land();
        var bridge = crossing(land, BROKEN_BRIDGE);
        var ford = crossing(land, FORD);
        var pair = List.of(bridge.a().hex(), ford.a().hex());
        var neighbours = new Geography(pair.stream().map(land::tile).toList(), land.highWaterMark(), pair,
                land.links().stream().filter(l -> pair.contains(l.a().hex()) && pair.contains(l.b().hex())).toList());
        var read = Json.MAPPER.readValue(Json.MAPPER.writeValueAsBytes(neighbours), Geography.class);
        assertEquals(neighbours, read);
        assertEquals(4, read.links().size());
        assertEquals(2, RegionRules.distances(read, bridge.a(), true).get(bridge.b()));
        assertEquals(0, RegionRules.distances(read, ford.a(), true).get(ford.b()));

        for (int width : List.of(64, 96, 128)) {
            assertEquals(6, Hex.MILES_ACROSS);
            assertEquals(18, new Hex(3, 0).distance(Hex.START) * Hex.MILES_ACROSS);
            for (var bank : List.of(Bank.LEFT, Bank.RIGHT)) {
                var near = new Position(bridge.a().hex(), bank);
                var upstream = new Position(ford.a().hex(), bank);
                var shared = read.link(near, upstream).orElseThrow();
                assertSame(shared, read.link(upstream, near).orElseThrow());
                assertEquals(near, shared.other(upstream));
                assertEquals(width / 8.0 * (bank == Bank.LEFT ? -1 : 1), shared.edgeOffset(width));
            }
        }
        var cutOff = without(read, ford);
        assertFalse(RegionRules.distances(cutOff, bridge.a(), true).containsKey(bridge.b()));
        assertThrows(IllegalArgumentException.class,
                () -> RegionRules.detour(cutOff, bridge.a(), ford.a(), bridge.b()));
    }

    @Test
    void reachingTheNearBankDoesNotCountAsReachingASiteOnTheFarOne() {
        var r = generator.generate(1);
        var bridge = crossing(r.land(), BROKEN_BRIDGE);
        var inaccessible = bridge.b();
        var isolated = new Geography(r.land().tiles(), r.land().highWaterMark(), r.land().river(), r.land().links().stream()
                .filter(link -> link.equals(bridge)
                        || !link.a().equals(inaccessible) && !link.b().equals(inaccessible)).toList());
        assertTrue(RegionRules.distances(isolated, ground(Hex.START), true).containsKey(bridge.a()));
        var prison = r.site(ANCIENT_PRISON);
        var sites = List.of(r.site(DROWNED_ABBEY), r.site(ABANDONED_MINE), new Region.Site(
                ANCIENT_PRISON, inaccessible, prison.seed(), prison.rooms(), prison.sign()));
        var disconnected = new Region(r.seed(), r.lore(), isolated, sites, r.dam(), r.camp(),
                r.opening(), r.roads(), r.survey(), r.choice());
        var failure = assertThrows(IllegalArgumentException.class, () -> RegionRules.validate(disconnected));
        assertEquals("Unreachable ANCIENT_PRISON", failure.getMessage());
    }

    @Test
    void oneStepCountsAndASecretThatErasesTheDetourRejectsTheLayout() {
        var home = ground(Hex.START);
        var mine = ground(new Hex(1, 0));
        var abbey = ground(new Hex(1, 1));
        var bend = ground(new Hex(2, 0));
        var track = ground(new Hex(0, 1));
        var cut = new Link(mine, abbey, HIDDEN_CUT);
        var tiles = List.of(home, mine, abbey, bend, track).stream()
                .map(p -> new Tile(p.hex(), Terrain.GRASS, 2)).toList();
        var direct = new Geography(tiles, 0, List.of(), List.of(new Link(home, mine, LAND),
                new Link(mine, bend, LAND), new Link(bend, abbey, LAND), new Link(home, track, LAND),
                new Link(track, abbey, LAND), cut));
        // With a two-step direct route, the bend costs exactly one extra step via the mine.
        assertEquals(1, RegionRules.detour(without(direct, cut), home, mine, abbey));
        assertThrows(IllegalArgumentException.class, () -> RegionRules.detour(direct, home, mine, abbey));
    }

    @Test
    void impassableTerrainCannotAcquireAShortcutOrAnUnmarkedCrossing() {
        var region = generator.generate(1);
        var land = region.land();
        for (var blocked : List.of(Terrain.MOUNTAIN, Terrain.DEEP_WATER)) {
            var h = land.tiles().stream().filter(t -> t.terrain() == blocked).findFirst().orElseThrow().hex();
            var neighbour = land.tiles().stream().filter(t -> t.hex().distance(h) == 1
                    && t.terrain().passable() && t.terrain() != Terrain.RIVER).findFirst().orElseThrow();
            var invalid = new Link(ground(neighbour.hex()), ground(h), LAND);
            var links = new ArrayList<>(land.links());
            links.add(invalid);
            var altered = new Geography(land.tiles(), land.highWaterMark(), land.river(), links);
            assertThrows(IllegalArgumentException.class, () -> RegionRules.validate(with(region, altered, region.choice())));
        }
        var bad = new Link(crossing(land, FORD).a(), crossing(land, BROKEN_BRIDGE).b(), LAND);
        var links = new ArrayList<>(land.links());
        links.add(bad);
        var altered = new Geography(land.tiles(), land.highWaterMark(), land.river(), links);
        assertThrows(IllegalArgumentException.class, () -> RegionRules.validate(with(region, altered, region.choice())));
    }

    @Test
    void deadEndsDuplicateRoutesAndSecretOnlyAlternativesDoNotCount() {
        var region = generator.generate(6);
        var choice = region.choice();
        assertEquals("Upstream ford", choice.alternativeName(region.land()));
        var shore = choice.shore();
        var duplicate = new Choice(choice.fork(), Cue.SIGNPOST, shore, shore);
        assertThrows(IllegalArgumentException.class,
                () -> RegionRules.validateChoice(with(region, region.land(), duplicate)));
        var deadEnd = new Choice(choice.fork(), Cue.SIGNPOST, shore, choice.alternative().subList(0, 2));
        assertThrows(IllegalArgumentException.class,
                () -> RegionRules.validateChoice(with(region, region.land(), deadEnd)));
        var ford = crossing(region.land(), FORD);
        var missing = without(region.land(), ford);
        assertThrows(IllegalArgumentException.class, () -> RegionRules.validateChoice(with(region, missing, choice)));
        var start = choice.alternative().getFirst();
        var bank = choice.alternative().get(1);
        var links = new ArrayList<>(without(region.land(), region.land().link(start, bank).orElseThrow()).links());
        links.add(new Link(start, bank, HIDDEN_CUT));
        var secret = new Geography(region.land().tiles(), region.land().highWaterMark(), region.land().river(), links);
        assertThrows(IllegalArgumentException.class, () -> RegionRules.validateChoice(with(region, secret, choice)));
        var cut = crossing(region.land(), HIDDEN_CUT);
        var independent = without(region.land(), cut);
        RegionRules.validateChoice(with(region, independent, choice));
        var publicRoutes = RegionRules.distances(independent, ground(Hex.START), false);
        assertTrue(publicRoutes.containsKey(cut.a()));
        assertTrue(publicRoutes.containsKey(cut.b()));
        assertEquals(1, RegionRules.distances(region.land(), cut.b(), true).get(cut.a()));
        assertTrue(RegionRules.distances(region.land(), cut.b(), false).get(cut.a()) > 1);
    }

    private static Region with(Region r, Geography land, Choice choice) {
        return new Region(r.seed(), r.lore(), land, r.sites(), r.dam(), r.camp(),
                r.opening(), r.roads(), r.survey(), choice);
    }

    private static Link crossing(Geography land, Kind kind) {
        return land.links().stream().filter(link -> link.kind() == kind).findFirst().orElseThrow();
    }

    private static Geography without(Geography land, Link link) {
        return new Geography(land.tiles(), land.highWaterMark(), land.river(),
                land.links().stream().filter(l -> !l.equals(link)).toList());
    }
}
