package dm.region;

import dm.content.ContentLoader;
import dm.region.Geography.*;
import dm.region.Region.*;
import dm.wire.Json;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashSet;

import static dm.region.Geography.Position.ground;
import static dm.region.Region.Place.*;
import static org.junit.jupiter.api.Assertions.*;

class RegionGeneratorTest {
    private final RegionGenerator generator = new RegionGenerator(new ContentLoader());

    @Test
    void theOldSurveyShowsTheBridgeWithoutHintingAtTheCollapseOrTheFord() throws Exception {
        var r = generator.generate(1);
        var survey = r.survey();
        assertEquals(7, survey.local().size());
        assertTrue(survey.local().stream().allMatch(t -> t.hex().distance(Hex.START) <= 1));
        assertEquals(2, survey.sites().size());
        var bridge = survey.roads().stream().filter(road -> road.purpose() == Purpose.BRIDGE_ROAD)
                .findFirst().orElseThrow();
        var course = bridge.course();
        assertEquals(Condition.BROKEN, r.condition(bridge, course.get(1), course.get(2)));
        var trade = survey.roads().stream().filter(road -> road.purpose() == Purpose.TRADE)
                .findFirst().orElseThrow();
        assertEquals(Condition.BEYOND, r.condition(trade, trade.course().getFirst(), trade.course().get(1)));
        assertEquals(Condition.SUBMERGED, r.condition(trade, ground(Hex.START), ground(r.opening().reservoir())));
        assertTrue(r.land().link(trade.course().getFirst(), trade.course().get(1)).isEmpty());
        assertEquals(Terrain.GRASS, survey.local().stream().filter(t -> t.hex().equals(r.opening().reservoir()))
                .findFirst().orElseThrow().terrain());
        var json = Json.MAPPER.writeValueAsString(survey);
        for (String secret : new String[]{"ANCIENT_PRISON", "rooms", "occupants", "sign", "BROKEN",
                "FORD", "HIDDEN_CUT", "EXPOSED_SHORE", "DEEP_WATER"}) {
            assertFalse(json.contains(secret), secret);
        }
        var brief = r.lore().brief();
        assertTrue(brief.contains("Nell") && brief.contains("Abandoned Mine") && brief.contains("torches")
                && brief.contains("healing potions") && brief.contains("reliquary"));
        assertTrue(brief.contains("when you leave the abbey alive with it"), brief);
        assertFalse(brief.contains("miners") || brief.contains("prison") || brief.contains("sluices"));
    }

    @Test
    void twentyValesFitTheHistory() {
        var cues = EnumSet.noneOf(Cue.class);
        var views = EnumSet.noneOf(View.class);
        var shores = new HashSet<Long>();
        var detours = new HashSet<Integer>();
        for (int seed = 1; seed <= 20; seed++) {
            var region = generator.generate(seed);
            assertEquals(region, generator.generate(seed));
            assertEquals(37, region.land().tiles().size());
            var fromHome = RegionRules.distances(region.land(), ground(Hex.START), true);
            for (var site : region.sites()) {
                assertTrue(fromHome.containsKey(site.entrance()));
                assertEquals(5, site.rooms().size());
                assertTrue(site.toRooms().structure(site.sign().roomId()).occupants().stream()
                        .anyMatch(o -> o.kind().equals(site.sign().kind())));
            }
            assertTrue(fromHome.containsKey(ground(region.dam())));
            var mine = region.site(ABANDONED_MINE).entrance();
            var abbey = region.site(DROWNED_ABBEY).entrance();
            detours.add(RegionRules.detour(region.land(), ground(Hex.START), mine, abbey));
            cues.add(region.choice().cue());
            views.add(region.opening().view());
            shores.add(region.land().tiles().stream().filter(t -> t.terrain() == Terrain.EXPOSED_SHORE).count());
        }
        assertEquals(EnumSet.allOf(Cue.class), cues);
        assertEquals(EnumSet.allOf(View.class), views);
        assertTrue(shores.size() >= 2);
        assertTrue(detours.contains(1));
        assertTrue(detours.size() >= 3);
    }
}
