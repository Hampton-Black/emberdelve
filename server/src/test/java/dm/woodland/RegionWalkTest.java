package dm.woodland;

import dm.content.ContentLoader;
import dm.region.Geography;
import dm.region.Geography.*;
import dm.region.Region;
import dm.region.RegionGenerator;
import dm.wire.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static dm.woodland.Woodland.Place.*;
import static dm.woodland.WoodlandTest.request;
import static org.junit.jupiter.api.Assertions.*;

class RegionWalkTest {
    private final RegionGenerator generator=new RegionGenerator(new ContentLoader());
    @TempDir Path dir;

    @Test void replayThePlayersDetourFromTheBridgeToTheMine() throws Exception {
        var log=Path.of("../docs/evidence/m6/region-play.jsonl");
        var end=Journey.replay(log);
        checkRecordedSteps(log,end,FORK,SHORE,BRIDGE,TRAIL,CAMP,MINE,LAMP,FORD,TOWER);
        assertTrue(end.found().contains(ABBEY));
        assertEquals(905,end.steps());
        assertEquals(2336,end.spent());
        assertEquals(209042,end.at());
    }

    @Test void replayThePlayersWalkPastTheDamToTheAbbey() throws Exception {
        var log=Path.of("../docs/evidence/m6/region-dam.jsonl");
        var end=Journey.replay(log);
        var cells=checkRecordedSteps(log,end,FORK,SHORE,DAM,ABBEY);
        // In this recorded terrain the paved road ran through the wall drawn by Godot (m6o.21).
        assertEquals(153389,cells.get(154));
        assertEquals(List.of(end.land().places().get(DAM),151358,151359,151360),cells.subList(163,167));
        assertEquals(701,end.steps());
        assertEquals(1531,end.spent());
        assertEquals(142548,end.at());
    }

    @Test void replayTheWalkFromTheSluicesToTheDoorway() throws Exception {
        var log=Path.of("../docs/evidence/m6/region-shore.jsonl");
        var end=Journey.replay(log);
        var cells=checkRecordedSteps(log,end,DAM,GAUGE,STEPS,DOOR);
        assertTrue(cells.containsAll(List.of(153389,151358,151359)));
        assertEquals(264,end.steps());
        assertEquals(580,end.spent());
        assertFalse(end.found().contains(MINE));
        assertEquals("Ancient Prison",end.label(DOOR));
        assertFalse(end.read().contains(HATCH_SIGN));
    }

    @Test void replayThePlayersReturnToTheShoreAfterTheAbbey() throws Exception {
        var log=Path.of("../docs/evidence/m6/region-stories.jsonl");
        var end=Journey.replay(log);
        var cells=checkRecordedSteps(log,end,CHART,BELLS,FORK,SHORE,RUTS,NOTE,NOTE,
                MINE_SIGN,SHIFT,BUNDLE,MINE,GAUGE,DAM,STEPS,LEDGER,ABBEY_SIGN,ABBEY,HATCH_SIGN,DOOR);
        var m=end.land();
        int door=m.places().get(DOOR);
        // The first approach came close. The return from the abbey triggered the pause.
        assertEquals(5,cells.subList(0,726).stream().mapToInt(c->m.distance(c,door)).min().orElseThrow());
        assertEquals(4,m.distance(cells.get(726),door));
        assertEquals("Ancient Prison",end.label(DOOR));
        assertEquals(new Journey.Supplies(1,1),end.supplies());
        assertEquals(749,end.steps());
        assertEquals(1826,end.spent());
        assertEquals(169041,end.at());
    }

    private static List<Integer> checkRecordedSteps(Path log,Journey.State end,Woodland.Place... expected) throws Exception {
        var m=end.land();
        var cells=new ArrayList<Integer>();
        cells.add(m.start()); // Step zero.
        var inspected=new ArrayList<Woodland.Place>();
        for (String line:java.nio.file.Files.readAllLines(log)) {
            var change=Json.MAPPER.readValue(line,Journey.Change.class);
            if (change instanceof Journey.Arrived a) {
                assertTrue(Trails.legalStep(m,cells.getLast(),a.cell()));
                assertEquals(m.cost(a.cell()),a.cost());
                cells.add(a.cell());
            } else if (change instanceof Journey.Inspected i) inspected.add(i.place());
        }
        assertEquals(List.of(expected),inspected);
        assertEquals(Set.copyOf(inspected),end.read());
        assertEquals(end.steps()+1,cells.size());
        assertEquals(end.at(),cells.getLast());
        return cells;
    }

    @Test void districtAndRoadCoverage() {
        var failures=new ArrayList<String>();
        for (int seed=1;seed<=20;seed++) for (int n:List.of(64,96,128)) {
            var r=generator.generate(seed);
            var m=RegionTerrain.build(r,n);
            var atlas=m.region();
            var id=seed+"/"+n+" ";
            assertEquals(37,atlas.chart().districts().size());
            assertEquals(Set.of(ABBEY,MINE),atlas.chart().sites().keySet());
            var front=atlas.stories().fronts().get(DAM);
            for (int x=-front.halfWidth();x<=front.halfWidth();x++) {
                assertTrue(m.open(front.cell(m.width(),x,-1)),id);
                for (int row=0;row<front.depth();row++)
                    assertFalse(m.open(front.cell(m.width(),x,row)),id);
            }
            assertTrue(Trails.visible(m,m.places().get(FORK)).get(m.places().get(BELLS)),id+"missed choice");
            assertTrue(m.distance(m.places().get(FORK),m.places().get(BELLS))<=9,id+"late choice");
            for (var sign:List.of(LEDGER,ABBEY_SIGN,MINE_SIGN)) {
                int entrance=m.places().get(sign==MINE_SIGN?MINE:ABBEY);
                int clue=m.places().get(sign);
                assertTrue(m.distance(entrance,clue)<=9 && Trails.visible(m,entrance).get(clue),id+sign);
            }
            var reachable=Trails.reachable(m);
            for (var d:atlas.chart().districts()) {
                var t=r.land().tile(d.hex()).terrain();
                if (t.passable() && t!=Terrain.RIVER && !near(m,reachable,d.centre()))
                    failures.add(id+"stranded "+t+" "+d.hex());
            }
            for (var p:m.places().entrySet()) if (!reachable.get(p.getValue())) failures.add(id+p.getKey());
            var all=new ArrayList<>(atlas.chart().roads());
            all.addAll(atlas.uncharted());
            for (var road:all) {
                var cells=road.cells();
                assertEquals(m.start(),cells.getFirst());
                for (int j=1;j<cells.size();j++) {
                    int a=cells.get(j-1), b=cells.get(j);
                    if (Trails.legalStep(m,a,b)) continue;
                    if (road.id().equals("TRADE") && (!m.open(a) || !m.open(b))) continue;
                    if (m.places().containsKey(BRIDGE) && road.id().equals("BRIDGE_ROAD")
                            && m.distance(m.places().get(BRIDGE),b)<9) continue;
                    failures.add(id+road.id()+" blocked "+m.ground().charAt(a)+m.ground().charAt(b)+" "+j+" at "+a+" "+b);
                    break;
                }
            }
        }
        assertTrue(failures.isEmpty(),()->failures.size()+" "+failures.stream().limit(22).toList());
    }

    private static boolean near(Woodland m,BitSet visited,int at) {
        for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) if (visited.get(at+x+z*m.width())) return true;
        return false;
    }

    private static Journey.Request order(String action,String road,int cell) {
        return new Journey.Request(action,"knight",cell,road,0,0,1);
    }

    private static void finish(Journey j) throws Exception {
        while(!j.state().route().isEmpty()) j.act(request("advance",j.state().route().getFirst()));
    }

    @Test void planAndWalkToTheAbbey() throws Exception {
        for (int seed:List.of(6,8)) try (var j=new Journey(dir.resolve("abbey"+seed))) {
            j.startRegion(seed,96);
            var m=j.state().land();
            var map=Json.MAPPER.writeValueAsString(j.initial());
            assertFalse(map.contains("PRISON"));
            assertFalse(map.contains("FORD"));
            assertFalse(map.contains("BROKEN"));
            var road=m.region().chart().roads().stream().filter(r->r.id().equals("BRIDGE_ROAD")).findFirst().orElseThrow();
            int goal=m.places().get(ABBEY);
            var before=j.state();
            var plan=(Journey.Preview)j.act(order("followPreview",road.id(),-1));
            assertEquals(goal,plan.route().getLast());
            assertSame(before,j.state());
            j.act(order("follow",road.id(),-1));
            assertEquals(plan.route(),j.state().route());
            finish(j);
            if (seed==6) {
                assertTrue(j.state().found().contains(BRIDGE));
                assertNotEquals(goal,j.state().at());
            } else {
                assertEquals(goal,j.state().at());
                assertEquals(plan.cost(),j.state().spent());
            }
            assertTrue(j.state().matches(Journey.replay(dir.resolve("abbey"+seed))));
        }
    }

    private static Journey.Preview preview(Journey game,String key,int cell) throws Exception {
        var before=game.state();
        var p=(Journey.Preview)game.act(order("followPreview",key,cell));
        assertSame(before,game.state());
        return p;
    }

    @Test void eitherChartedWayFromTheDamReachesTheAbbeyWithoutTheMine() throws Exception {
        var lengths=new HashSet<Integer>();
        for (var road:List.of("PILGRIMAGE","HIGH_ROAD")) {
            var log=dir.resolve(road);
            try (var j=new Journey(log)) {
                j.startRegion(1,96);
                var m=j.state().land();
                var plan=preview(j,road,-1);
                assertTrue(plan.route().contains(m.places().get(DAM)));
                assertEquals(m.places().get(ABBEY),plan.route().getLast());
                lengths.add(plan.route().size());
                start(j,road,-1);
                finish(j);
                assertEquals(m.places().get(ABBEY),j.state().at());
                assertFalse(j.state().found().contains(MINE));
                assertTrue(j.state().found().containsAll(List.of(BELLS,ABBEY_SIGN,LEDGER)));
                assertTrue(j.state().passage().isEmpty());
                assertTrue(j.state().read().isEmpty());
                assertEquals(plan.cost(),j.state().spent());
                assertTrue(j.state().matches(Journey.replay(log)));
            }
        }
        assertEquals(2,lengths.size());
    }

    private static void start(Journey game,String key,int cell) throws Exception {
        var p=preview(game,key,cell);
        assertFalse(p.route().isEmpty(),p.label());
        game.act(order("follow",key,cell));
        assertEquals(p.route(),game.state().route());
    }

    private static Region variant(Region r, Kind oldKind, Kind newKind) {
        var g=r.land();
        var links=g.links().stream().filter(l->l.kind()!=oldKind || newKind!=null).map(
                l->l.kind()==oldKind?new Link(l.a(),l.b(),newKind):l).toList();
        // With an intact bridge, the public alternative crosses there instead of at the removed ford.
        var choice=r.choice();
        if (newKind==Kind.BRIDGE) {
            var bridge=r.roads().stream().filter(a->a.purpose()==Region.Purpose.BRIDGE_ROAD).findFirst().orElseThrow();
            choice=new Region.Choice(bridge.course().getFirst(),choice.cue(),choice.shore(),bridge.course());
        }
        return new Region(r.seed(),r.lore(),new Geography(g.tiles(),g.highWaterMark(),g.river(),links),
                r.sites(),r.dam(),r.camp(),r.opening(),r.roads(),r.survey(),choice);
    }

    @Test void aRockOrTreeOnTheBankDoesNotHideTheFordForever() throws Exception {
        for (int n:List.of(64,96,128)) {
            var r=generator.generate(n==128?23:24);
            var m=RegionTerrain.build(r,n);
            int ford=m.places().get(FORD);
            assertTrue(m.open(ford));
            assertTrue(m.region().stones().stream().anyMatch(i->m.distance(i,ford)<=2));
            try (var j=new Journey(dir.resolve("ford"+n))) {
                j.startVale(new Woodland(m.seed(),m.width(),m.rows(),ford,m.heights(),m.ground(),m.places(),null,m.region()));
                var inspected=(Journey.View)j.act(order("walk",FORD.name(),-1));
                assertTrue(inspected.read().contains(FORD));
                assertEquals(m.region().stones(),inspected.stones());
            }
        }
    }

    @Test void theSurveyCannotTestAnUnseenBridgeFordOrCut() throws Exception {
        var r=generator.generate(6);
        try (var real=new Journey(dir.resolve("real")); var other=new Journey(dir.resolve("other"))) {
            real.startVale(RegionTerrain.build(r,96));
            var changed=variant(variant(variant(r,Kind.BROKEN_BRIDGE,Kind.BRIDGE),Kind.FORD,null),Kind.HIDDEN_CUT,null);
            other.startVale(RegionTerrain.build(changed,96));
            assertEquals(Json.MAPPER.writeValueAsString(real.initial()),Json.MAPPER.writeValueAsString(other.initial()));
            var m=real.state().land();
            for (int target:List.of(m.places().get(TOWER),m.region().stones().getFirst(),m.region().cut().getFirst())) {
                real.act(request("waypoint",target));
                other.act(request("waypoint",target));
                assertEquals(preview(real,"RETRACE",target),preview(other,"RETRACE",target));
                assertTrue(preview(real,"RETRACE",target).route().isEmpty());
                assertEquals(real.state().spent(),0);
            }
            for (var j:List.of(real,other)) start(j,"BRIDGE_ROAD",-1);
            while (!real.state().route().isEmpty()) {
                assertEquals(preview(real,"BRIDGE_ROAD",-1),preview(other,"BRIDGE_ROAD",-1));
                int next=real.state().route().getFirst();
                var a=real.act(request("advance",next));
                var b=other.act(request("advance",next));
                if (!real.state().found().contains(BRIDGE))
                    assertEquals(Json.MAPPER.writeValueAsString(a),Json.MAPPER.writeValueAsString(b));
            }
            assertTrue(real.state().found().contains(BRIDGE));
            assertTrue(other.state().found().contains(SPAN));
            assertTrue(other.state().following());
        }
    }

    @Test void aPinIsIndependentOfTheRouteAndUnselectedForksStillPause() throws Exception {
        try (var j=new Journey(dir.resolve("fork"))) {
            j.startRegion(6,96);
            var m=j.state().land();
            var route=preview(j,"BRIDGE_ROAD",-1).route();
            int goal=m.places().get(ABBEY);
            int fork=route.indexOf(m.places().get(FORK));
            assertEquals(route,preview(j,"",route.get(fork+13)).route());
            start(j,"",route.get(5));
            assertEquals(route.subList(0,fork+1),j.state().route());
            var before=j.state();
            j.act(request("waypoint",goal));
            preview(j,"ORE_CARTS",-1);
            assertEquals(before.at(),j.state().at());
            assertEquals(before.known(),j.state().known());
            assertEquals(before.route(),j.state().route());
            finish(j);
            assertEquals(m.places().get(FORK),j.state().at());
            assertEquals(goal,j.state().waypoint());
            assertFalse(j.state().found().contains(ABBEY));
            start(j,"ORE_CARTS",-1);
            finish(j);
            assertEquals(m.places().get(MINE),j.state().at());
            assertTrue(j.state().found().contains(MINE));
            assertTrue(j.state().matches(Journey.replay(dir.resolve("fork"))));
        }
    }

    @Test void followThroughSeveralDistrictsStopAtRimAndRetraceToStart() throws Exception {
        try (var j=new Journey(dir.resolve("out"))) {
            j.startRegion(6,64);
            var m=j.state().land();
            var road=preview(j,"PASS",-1);
            var edge=road.route().getLast();
            assertTrue(m.region().edge(edge));
            assertTrue(road.route().stream().allMatch(m::contains));
            start(j,"PASS",-1);
            finish(j);
            assertEquals(edge,j.state().at());
            assertEquals(road.cost(),j.state().spent());
            assertTrue(preview(j,"PASS",-1).route().isEmpty());
            var back=preview(j,"RETRACE",m.start());
            start(j,"RETRACE",m.start());
            finish(j);
            assertEquals(m.start(),j.state().at());
            assertEquals(road.cost()+back.cost(),j.state().spent());
            assertTrue(j.state().known().get(edge));
            assertTrue(j.state().matches(Journey.replay(dir.resolve("out"))));
        }
    }

    // Only the driver can see the entire field. Each order must be legal from current observations.
    static void scout(Journey j,int to) throws Exception {
        var m=j.state().land();
        var all=new BitSet();
        all.set(0,m.ground().length());
        m.region().cut().forEach(all::clear);
        var route=Trails.route(m,j.state().at(),to,all);
        assertFalse(route.isEmpty());
        int pos=0;
        while(pos<route.size()) {
            int target=Math.min(pos+9,route.size()-1);
            while (target>pos && !j.state().paths().get(route.get(target))) target--;
            while (true) {
                j.act(request("walk",route.get(target)));
                if (!j.state().route().isEmpty()) break;
                assertTrue(target-- > pos,"No known approach to "+route.get(pos));
            }
            finish(j);
            assertEquals(route.get(target),j.state().at());
            pos=target+1;
        }
    }

    @Test void afterScoutingRetraceViaTheFordAndReturnOnTheOtherBank() throws Exception {
        try (var j=new Journey(dir.resolve("banks"))) {
            j.startRegion(6,96);
            start(j,"BRIDGE_ROAD",-1);
            finish(j);
            var m=j.state().land();
            int tower=m.places().get(TOWER), before=j.state().at();
            assertFalse(j.state().found().contains(FORD));
            j.act(request("waypoint",tower));
            assertTrue(preview(j,"RETRACE",tower).route().isEmpty());
            scout(j,tower);
            assertTrue(j.state().found().contains(FORD));
            assertEquals(-1,j.state().waypoint());
            for (int target:List.of(before,tower)) {
                var prev=j.state();
                var plan=preview(j,"RETRACE",target);
                assertTrue(plan.route().stream().anyMatch(m.region().stones()::contains));
                assertTrue(plan.route().stream().noneMatch(m.region().span()::contains));
                start(j,"RETRACE",target);
                finish(j);
                assertEquals(target,j.state().at());
                assertEquals(prev.steps()+plan.route().size(),j.state().steps());
                assertEquals(prev.spent()+plan.cost(),j.state().spent());
            }
            assertTrue(j.state().matches(Journey.replay(dir.resolve("banks"))));
        }
    }

    @Test void seeingBothMouthsDoesNotTellUsWhetherTheMiddleIsOpen() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        var cut=m.region().cut();
        int middle=cut.get(cut.size()/2);
        var blocked=new StringBuilder(m.ground());
        blocked.setCharAt(middle,'r');
        int start=cut.getFirst()-1;
        var a=dir.resolve("through");
        var b=dir.resolve("blocked");
        try (var through=new Journey(a);var collapse=new Journey(b)) {
            for (var j:List.of(through,collapse)) {
                j.startVale(new Woodland(m.seed(),m.width(),m.rows(),start,m.heights(),
                        j==through?m.ground():blocked.toString(),m.places(),null,m.region()));
                assertTrue(j.state().found().contains(IVY));
                assertTrue(preview(j,"RETRACE",cut.getFirst()).route().isEmpty());
                j.act(order("walk",IVY.name(),-1));
                finish(j);
                assertTrue(j.state().read().contains(IVY));
                assertTrue(j.state().passage().contains(cut.getFirst()));
                // Enter the first bend, turn back and walk round the ridge in the open.
                for (int cell:cut.subList(0,6)) {
                    j.act(request("walk",cell));
                    finish(j);
                    assertEquals(cell,j.state().at());
                }
                assertFalse(j.state().passage().contains(middle));
                assertTrue(preview(j,"RETRACE",cut.getLast()).route().isEmpty());
                start(j,"RETRACE",start);
                finish(j);
                var outside=new BitSet();
                outside.set(0,m.ground().length());
                cut.forEach(outside::clear);
                int far=cut.getLast()+1;
                var around=Trails.route(m,start,far,outside);
                assertFalse(around.isEmpty());
                for (int next:around) {
                    j.act(request("walk",next));
                    finish(j);
                    assertEquals(next,j.state().at());
                }
                assertTrue(j.state().passage().containsAll(List.of(cut.getFirst(),cut.getLast())));
                assertFalse(j.state().passage().contains(middle));
                assertTrue(preview(j,"RETRACE",middle).route().isEmpty());
            }
            assertEquals(Json.MAPPER.valueToTree(through.initial()),Json.MAPPER.valueToTree(collapse.initial()));
            var back=preview(through,"RETRACE",start);
            assertFalse(back.route().isEmpty());
            assertEquals(back,preview(collapse,"RETRACE",start));
            assertFalse(back.route().contains(middle));
            assertTrue(through.state().matches(Journey.replay(a)));
            assertTrue(collapse.state().matches(Journey.replay(b)));
        }
    }

    @Test void eitherEndOfTheCutWorksWithoutKnowingItsOtherEnd() throws Exception {
        var m=RegionTerrain.build(generator.generate(6),96);
        var cut=m.region().cut();
        for (var path:List.of(cut,cut.reversed())) {
            int a=path.getFirst(), b=path.getLast();
            var log=dir.resolve("pass"+a);
            try (var j=new Journey(log)) {
                j.startVale(new Woodland(m.seed(),m.width(),m.rows(),a,m.heights(),m.ground(),m.places(),null,m.region()));
                assertTrue(j.state().passage().contains(a));
                assertFalse(j.state().passage().contains(b));
                assertTrue(preview(j,"RETRACE",b).route().isEmpty());
                for (int cell:path.subList(1,path.size())) {
                    if (cell==j.state().at()) continue;
                    j.act(request("walk",cell));
                    finish(j);
                    assertEquals(cell,j.state().at());
                }
                start(j,"RETRACE",a);
                finish(j);
                assertEquals(a,j.state().at());
                assertTrue(j.state().passage().containsAll(cut));
                assertTrue(j.state().matches(Journey.replay(log)));
            }
        }
    }
}
