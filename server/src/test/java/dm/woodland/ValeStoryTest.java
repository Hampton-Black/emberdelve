package dm.woodland;

import dm.content.ContentLoader;
import dm.generate.Theme;
import dm.region.Region;
import dm.region.RegionGenerator;
import dm.wire.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static dm.woodland.Woodland.Place;
import static dm.woodland.Woodland.Place.*;
import static dm.woodland.WoodlandTest.request;
import static org.junit.jupiter.api.Assertions.*;

class ValeStoryTest {
    private final RegionGenerator generator=new RegionGenerator(new ContentLoader());
    @TempDir Path dir;

    private static Journey.Request order(String action,String key) {
        return new Journey.Request(action,"knight",-1,key,0,0,1);
    }

    private static Journey.View finish(Journey j,Journey.Request action) throws Exception {
        var v=(Journey.View)j.act(action);
        while (!v.route().isEmpty()) v=(Journey.View)j.act(request("advance",v.route().getFirst()));
        return v;
    }

    private static Journey.View examine(Journey j,Place p) throws Exception {
        var v=finish(j,order("walk",p.name()));
        assertTrue(v.read().contains(p),p+" "+v.cue());
        return v;
    }

    private static void startAt(Journey j,Woodland m,int start) throws Exception {
        j.startVale(new Woodland(m.seed(),m.width(),m.rows(),start,m.heights(),m.ground(),m.places(),null,m.region()));
    }

    @Test void theRendezvousIsOptionalAndOnlyAnExplicitTakePacksTheBundle() throws Exception {
        for (boolean take:List.of(false,true)) {
            var log=dir.resolve("camp"+take);
            try (var j=new Journey(log)) {
                j.startRegion(6,96);
                var brief=(Journey.View)j.initial().get("view");
                assertTrue(brief.note().contains("Nell"));
                assertFalse(brief.canTake());
                var m=j.state().land();
                var view=finish(j,order("follow","ORE_CARTS"));
                assertEquals(m.places().get(MINE),view.at());
                assertTrue(view.read().isEmpty());
                assertEquals("Paper on a post",view.labels().get(NOTE));
                assertEquals("Oilcloth bundle",view.labels().get(BUNDLE));
                assertNull(finish(j,request("takeBundle",-1)).supplies());
                if (take) {
                    assertTrue(examine(j,NOTE).note().contains("Three names"));
                    var first=examine(j,BUNDLE);
                    assertTrue(first.canTake());
                    assertTrue(first.note().contains("white marks"));
                    assertEquals(first.spent(),examine(j,BUNDLE).spent());
                    var packed=finish(j,request("takeBundle",-1));
                    assertEquals(new Journey.Supplies(1,1),packed.supplies());
                    assertFalse(packed.canTake());
                    assertEquals(packed.supplies(),finish(j,request("takeBundle",-1)).supplies());
                }
                int away=m.region().chart().roads().stream().filter(r->r.id().equals("ORE_CARTS"))
                        .findFirst().orElseThrow().cells().reversed().get(22);
                assertEquals(away,finish(j,request("walk",away)).at());
                assertEquals(m.places().get(MINE),finish(j,request("walk",m.places().get(MINE))).at());
                assertEquals(take?"Empty oilcloth":"Oilcloth bundle",j.state().label(BUNDLE));
                assertEquals(take?new Journey.Supplies(1,1):null,j.state().supplies());
                assertTrue(j.state().matches(Journey.replay(log)));
            }
        }
    }

    @Test void theDoorWaitsForFootstepsAndTheNameWaitsForInspection() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        var log=dir.resolve("door");
        try (var j=new Journey(log)) {
            j.startVale(m);
            var opening=Json.MAPPER.writeValueAsString(j.initial());
            assertFalse(opening.contains("Ancient Prison"));
            assertFalse(opening.contains("DOOR"));
            assertFalse(opening.contains("HATCH_SIGN"));
            assertFalse(opening.contains("roomId"));
            int goal=m.places().get(DOOR);
            assertTrue(((Journey.Preview)j.act(request("preview",goal))).route().isEmpty());
            assertThrows(IllegalArgumentException.class,()->j.act(order("walk","DOOR")));
            startAt(j,m,m.places().get(STEPS));
            assertFalse(j.state().found().contains(DOOR));
            var v=finish(j,request("walk",goal));
            assertNotEquals(goal,v.at());
            assertEquals("Sealed doorway",v.labels().get(DOOR));
            assertFalse(v.read().contains(DOOR));
            assertFalse(Json.MAPPER.writeValueAsString(v).contains("Prison"));
            assertFalse(((Journey.Preview)j.act(order("preview","DOOR"))).label().contains("Prison"));
            assertEquals("Ancient Prison",examine(j,DOOR).labels().get(DOOR));
            assertFalse(j.state().found().contains(MINE));
            assertTrue(j.state().matches(Journey.replay(log)));
        }
    }

    @Test void signsAreFromActualRoomsAndLookingCloserNeverEnters() throws Exception {
        var seen=new HashSet<Boolean>();
        for (int seed=1;seed<=100 && seen.size()<2;seed++) {
            var region=generator.generate(seed);
            var mine=region.site(Region.Place.ABANDONED_MINE);
            boolean wolf=mine.sign().kind().equals("wolf");
            if (Theme.draw(mine.seed())!=Theme.BEASTS || !wolf && mine.rooms().stream()
                    .anyMatch(r->r.occupants().stream().anyMatch(o->o.kind().equals("wolf"))) || !seen.add(wolf)) continue;
            var m=RegionTerrain.build(region,96);
            var log=dir.resolve("animals"+seed);
            try (var j=new Journey(log)) {
                startAt(j,m,m.places().get(MINE));
                var v=(Journey.View)j.initial().get("view");
                assertEquals(wolf,v.labels().get(MINE_SIGN).equals("Paw prints"));
                assertFalse(v.labels().get(MINE_SIGN).contains("Wolf"));
                assertFalse(v.read().contains(MINE_SIGN));
                var sign=examine(j,MINE_SIGN);
                assertTrue(sign.note().startsWith(mine.sign().observation()));
                assertEquals(wolf,sign.labels().get(MINE_SIGN).contains("Wolf"));
                assertEquals(sign.spent(),examine(j,MINE_SIGN).spent());
                assertSame(m.region(),j.state().land().region());
                assertTrue(j.state().matches(Journey.replay(log)));
                System.out.println("Mine sign "+seed+" "+mine.sign().kind());
            }
        }
        assertEquals(Set.of(true,false),seen);
    }

    @Test void aLateSurveyOrNoteComplementsWhatWasAlreadySeen() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        for (var pair:List.of(List.of(CHART,SHORE),List.of(DAM,NOTE))) {
            for (var first:pair) {
                var second=first==pair.getFirst()?pair.getLast():pair.getFirst();
                var match=pair.contains(CHART)?"seventh stone":"three signatures";
                var log=dir.resolve("early-"+first);
                try (var j=new Journey(log)) {
                    startAt(j,m,m.places().get(first));
                    assertFalse(examine(j,first).note().contains(match));
                    var seen=j.state().known();
                    RegionWalkTest.scout(j,m.places().get(second));
                    assertFalse(j.state().read().contains(second));
                    assertTrue(examine(j,second).note().contains(match));
                    assertTrue(seen.stream().allMatch(j.state().known()::get));
                    assertTrue(j.state().read().containsAll(pair));
                    assertTrue(j.state().matches(Journey.replay(log)));
                }
            }
        }
    }

    @Test void tracksDoNotOpenTheCutAndCrossingItDoesNotReadTheTracks() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        var cut=m.region().cut();
        for (var hinted:List.of(true,false)) {
            var log=dir.resolve("hint-"+hinted);
            try (var j=new Journey(log)) {
                startAt(j,m,hinted?m.places().get(PRINTS):cut.getLast()+1);
                if (hinted) {
                    var tracks=examine(j,PRINTS);
                    assertTrue(tracks.note().contains("crook"));
                    assertTrue(tracks.passage().isEmpty());
                    assertTrue(((Journey.Preview)j.act(request("preview",cut.getFirst()))).route().isEmpty());
                    assertTrue(examine(j,IVY).note().contains("first turn"));
                }
                var walk=hinted?cut:cut.reversed();
                assertTrue(j.state().passage().contains(walk.getFirst()));
                assertFalse(j.state().passage().contains(walk.getLast()));
                for (int cell:walk) assertEquals(cell,finish(j,request("walk",cell)).at());
                if (!hinted) {
                    assertTrue(j.state().read().isEmpty());
                    int verge=m.places().get(IVY);
                    assertEquals(verge,finish(j,request("walk",verge)).at());
                    examine(j,PRINTS);
                    assertTrue(examine(j,IVY).note().contains("first turn"));
                }
                assertTrue(j.state().passage().containsAll(cut));
                assertTrue(j.state().matches(Journey.replay(log)));
            }
        }
    }

    @Test void followAndRetraceBothWaysAlongTheSluices() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        int dam=m.places().get(DAM);
        var road=m.region().uncharted().stream().filter(r->r.id().equals("PILGRIMAGE")).findFirst().orElseThrow().cells();
        for (int side:List.of(-1,1)) {
            var log=dir.resolve("walkway"+side);
            try (var j=new Journey(log)) {
                int start=road.get(road.indexOf(dam)+side*7);
                startAt(j,m,start);
                for (String mode:List.of("","RETRACE")) for (int goal:List.of(dam,start)) {
                    // An uncharted section can end at the edge of sight just short of the junction.
                    // Once it has been walked, retracing must cover it in a single order.
                    var route=(Journey.View)j.act(new Journey.Request("follow","knight",goal,mode,0,0,1));
                    if (!mode.isEmpty()) assertTrue(route.route().contains(goal));
                    while(j.state().at()!=goal) {
                        if (j.state().route().isEmpty())
                            j.act(new Journey.Request("follow","knight",goal,mode,0,0,1));
                        int next=j.state().route().getFirst();
                        assertTrue(Trails.legalStep(m,j.state().at(),next));
                        assertTrue(m.distance(goal,next)<m.distance(goal,j.state().at()));
                        j.act(request("advance",next));
                    }
                    j.act(request("stop",-1));
                }
                assertTrue(j.state().matches(Journey.replay(log)));
            }
        }
    }

    @Test void wallAndApproachesAgreeAfterPlacement() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        var f=m.region().stories().fronts().get(DAM);
        try (var j=new Journey(dir.resolve("wall"))) {
            startAt(j,m,m.places().get(DAM));
            var from=f.cell(m.width(),-6,-1);
            var to=f.cell(m.width(),6,-1);
            assertEquals(from,finish(j,request("walk",from)).at());
            assertEquals(to,finish(j,request("walk",to)).at());
            for (int x=-f.halfWidth();x<=f.halfWidth();x++) {
                int wall=f.cell(m.width(),x,0);
                assertTrue(((Journey.Preview)j.act(request("preview",wall))).route().isEmpty());
                assertFalse(m.open(wall));
            }
            assertEquals(from,finish(j,new Journey.Request("follow","knight",from,"RETRACE",0,0,2)).at());
            assertTrue(examine(j,DAM).note().contains("wheel"));
            assertTrue(examine(j,GAUGE).note().contains("brass"));
            assertTrue(j.state().matches(Journey.replay(dir.resolve("wall"))));
        }
    }
}
