package dm.woodland;

import dm.content.ContentLoader;
import dm.region.Geography;
import dm.region.Region;
import dm.region.RegionGenerator;
import dm.wire.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static dm.woodland.ValeWalk.Stretch.*;
import static dm.woodland.Woodland.Place.*;
import static dm.woodland.WoodlandTest.request;
import static org.junit.jupiter.api.Assertions.*;

class ValeWalkTest {
    private final RegionGenerator generator=new RegionGenerator(new ContentLoader());
    @TempDir Path directory;

    private Journey open(String name,ValeWalk.Stretch stretch) throws IOException {
        var game=new Journey(directory.resolve(name));
        game.startVale(6,96,stretch);
        return game;
    }

    private static Journey.View advance(Journey game) throws IOException {
        int next=game.state().route().getFirst();
        return (Journey.View)game.act(request("advance",next));
    }

    private static void finish(Journey game) throws IOException {
        while (!game.state().route().isEmpty()) advance(game);
    }

    private static Journey.Preview preview(Journey game,String action,int target) throws IOException {
        var s=game.state();
        var result=(Journey.Preview)game.act(request(action,target));
        assertSame(s,game.state());
        return result;
    }

    private void replay(Journey game,String log) throws IOException {
        assertTrue(game.state().matches(Journey.replay(directory.resolve(log))));
    }

    @Test void replayTheFiveCrossingsInThePlayerSession() throws Exception {
        var log=Path.of("../docs/evidence/m6/vale-play.jsonl");
        Woodland m=null;
        int at=0, crossings=0, steps=0;
        for (var line:Files.readAllLines(log)) {
            var event=Json.MAPPER.readValue(line,Journey.Change.class);
            if (event instanceof Journey.Started start) {
                m=start.land();
                at=m.start();
            } else if (event instanceof Journey.Arrived a) {
                assertTrue(Trails.legalStep(m,at,a.cell()));
                assertEquals(m.cost(a.cell()),a.cost());
                if (!m.vale().hex(m,at).equals(m.vale().hex(m,a.cell()))) crossings++;
                at=a.cell();
                steps++;
            }
        }
        assertEquals(5,crossings);
        assertEquals(915,steps);
        var end=Journey.replay(log);
        assertEquals(3147,end.at());
        assertEquals(213,end.spent());
        assertEquals(Set.of(FORK,SHORE),end.read());
    }

    @Test void replayTheThreeRecordedClientWalks() throws Exception {
        var logs=Path.of("src/test/resources/sessions");
        var ridge=Journey.replay(logs.resolve("vale-ridge.jsonl"));
        assertEquals(18773,ridge.at());
        assertEquals(132,ridge.steps());
        assertEquals(264,ridge.spent());
        assertTrue(ridge.found().containsAll(Set.of(CREST,SHORE,FORK,TRAIL,BRIDGE)));
        assertTrue(ridge.route().isEmpty());
        var back=Journey.replay(logs.resolve("vale-return.jsonl"));
        assertEquals(11897,back.at());
        assertEquals(146,back.steps());
        assertEquals(313,back.spent());
        assertEquals(Set.of(TRAIL),back.read());
        var river=Journey.replay(logs.resolve("vale-river.jsonl"));
        assertEquals(10617,river.at());
        assertEquals(131,river.steps());
        assertEquals(399,river.spent());
        assertTrue(river.found().containsAll(Set.of(TOWER,BRIDGE,FORD)));
        assertEquals(Set.of(TOWER),river.read());
        assertEquals(-1,river.waypoint());
    }

    @Test void aBearingDoesNotChooseABranchAndAPreviewDoesNotInterrupt() throws Exception {
        try (var game=open("fork",RIDGE)) {
            var m=game.state().land();
            var roads=m.vale().roads();
            int aim=roads.getFirst().reversed().get(5), branch=roads.get(2).get(6);
            int fork=m.places().get(FORK);
            game.act(request("waypoint",branch));
            assertEquals(aim,preview(game,"preview",aim).route().getLast());
            var along=preview(game,"followPreview",aim);
            assertEquals(fork,along.route().getLast());
            game.act(request("follow",aim));
            assertEquals(along.route(),game.state().route());
            advance(game);
            assertTrue(preview(game,"followPreview",branch).route().contains(branch));
            preview(game,"preview",aim);
            finish(game);
            assertEquals(fork,game.state().at());
            assertEquals(branch,game.state().waypoint());
            assertEquals(along.cost(),game.state().spent());
            assertTrue(game.state().found().containsAll(Set.of(CREST,FORK,SHORE)));
            replay(game,"fork");
        }
    }

    @Test void handWalkingAndFollowingPayForExactlyTheSameGroundAndSeeTheSameThings() throws Exception {
        try (var auto=open("auto",RIDGE);var manual=open("manual",RIDGE)) {
            var m=auto.state().land();
            var v=m.vale();
            int aim=v.roads().get(2).get(6);
            auto.act(request("follow",aim));
            int cost=0,steps=0,crossings=0;
            while (!auto.state().route().isEmpty()) {
                var before=auto.state();
                int next=before.route().getFirst();
                if (!v.hex(m,before.at()).equals(v.hex(m,next))) crossings++;
                var view=advance(auto);
                manual.act(request("walk",next));
                assertEquals(List.of(next),manual.state().route());
                advance(manual);
                cost+=m.cost(next);
                assertEquals(++steps,view.steps());
                assertEquals(cost,view.spent());
                assertEquals(manual.state().at(),view.at());
                assertEquals(manual.state().spent(),view.spent());
                assertEquals(manual.state().known(),auto.state().known());
                assertEquals(manual.state().found(),auto.state().found());
                if (view.at()==m.places().get(FORK) || view.cue().equals(TRAIL.title)) assertTrue(view.following());
            }
            assertEquals(1,crossings);
            assertTrue(auto.state().found().containsAll(Set.of(TRAIL,BRIDGE,CAMP)));
            assertFalse(preview(auto,"followPreview",v.roads().get(2).getLast()).route().contains(v.centre()));
            replay(auto,"auto");
            replay(manual,"manual");
        }
    }

    @Test void stopShortThenTurnAsideInspectAndReturnAcrossGrass() throws Exception {
        try (var game=open("return",RIDGE)) {
            var m=game.state().land();
            var v=m.vale();
            int aim=v.roads().get(2).get(6);
            game.act(request("follow",aim));
            while (v.hex(m,game.state().route().getFirst()).equals(v.neighbour())) advance(game);
            var shortOfEdge=game.state();
            game.act(request("stop",-1));
            game.act(request("advance",shortOfEdge.route().getFirst()));
            assertEquals(shortOfEdge.spent(),game.state().spent());
            assertEquals(shortOfEdge.at(),game.state().at());
            assertTrue(game.state().route().isEmpty());
            replay(game,"return");
            game.act(request("follow",shortOfEdge.route().getFirst()));
            while (!game.state().found().contains(TRAIL)) advance(game);
            assertTrue(game.state().following());
            assertEquals(v.bridgeHex(),v.hex(m,game.state().at()));
            game.act(new Journey.Request("walk","knight",-1,TRAIL.name(),0,0,1));
            assertFalse(game.state().following());
            finish(game);
            assertTrue(game.state().read().contains(TRAIL));
            var observed=game.state().found();
            int cost=game.state().spent();
            var path=pathThroughTerrain(m,game.state().at(),m.places().get(FORK),true);
            boolean returned=false;
            for (int target:path) {
                game.act(request("walk",target));
                assertEquals(List.of(target),game.state().route());
                advance(game);
                cost+=m.cost(target);
                if (v.hex(m,target).equals(v.neighbour())) {
                    assertNotEquals('p',m.ground().charAt(target));
                    returned=true;
                    break;
                }
            }
            assertTrue(returned);
            assertEquals(cost,game.state().spent());
            assertTrue(game.state().found().containsAll(observed));
            assertEquals(Set.of(TRAIL),game.state().read());
            replay(game,"return");
        }
    }

    // The test driver can read the terrain. Actual orders still need a known legal route.
    private static List<Integer> pathThroughTerrain(Woodland m,int from,int to,boolean offRoad) {
        var open=new BitSet();
        for (int i=0;i<m.ground().length();i++) {
            if (offRoad && m.ground().charAt(i)=='p' && m.distance(i,m.vale().other())>m.scale()*.40) continue;
            open.set(i);
        }
        return Trails.route(m,from,to,open);
    }

    @Test void theSurveyLooksTheSameUntilThePartySeesTheDamagedSpan() throws Exception {
        var r=generator.generate(6);
        var g=r.land();
        var links=g.links().stream().map(l->l.kind()==Geography.Kind.BROKEN_BRIDGE ?
                new Geography.Link(l.a(),l.b(),Geography.Kind.BRIDGE) : l).toList();
        var intact=new Region(r.seed(),r.lore(),new Geography(g.tiles(),g.highWaterMark(),g.river(),links),
                r.sites(),r.dam(),r.camp(),r.opening(),r.roads(),r.survey(),r.choice());
        try (var broken=open("broken",RIDGE);var whole=new Journey(directory.resolve("whole"))) {
            whole.startVale(ValeTerrain.build(intact,96,RIDGE));
            var v=broken.state().land().vale();
            int end=v.roads().get(2).getLast();
            assertEquals(Json.MAPPER.valueToTree(whole.initial()),Json.MAPPER.valueToTree(broken.initial()));
            for (var game:List.of(broken,whole)) game.act(request("follow",end));
            while (!broken.state().found().contains(BRIDGE)) {
                assertEquals(preview(whole,"followPreview",end),preview(broken,"followPreview",end));
                assertEquals(preview(whole,"preview",v.centre()),preview(broken,"preview",v.centre()));
                var b=advance(broken);
                var w=advance(whole);
                if (!b.markers().containsKey(BRIDGE)) {
                    assertEquals(Json.MAPPER.valueToTree(w),Json.MAPPER.valueToTree(b));
                    assertTrue(w.planks().isEmpty());
                }
            }
            assertTrue(broken.state().route().isEmpty());
            assertTrue(whole.state().found().contains(SPAN));
            finish(whole);
            assertEquals(end,whole.state().at());
            replay(whole,"whole");
        }
    }

    @Test void keepThePinUntilThePartyHasWalkedBothBanks() throws Exception {
        for (int size:List.of(64,96,128)) try (var game=new Journey(directory.resolve("river"+size))) {
            game.startVale(6,size,RIVER);
            var m=game.state().land();
            var v=m.vale();
            int tower=m.places().get(TOWER), water=v.centre();
            int stone=m.ground().indexOf('f');
            assertTrue(game.state().found().contains(TOWER));
            assertFalse(game.state().found().contains(FORD));
            assertTrue(preview(game,"preview",tower).route().isEmpty());
            assertTrue(preview(game,"preview",water).route().isEmpty());
            var start=(Journey.View)game.act(request("waypoint",tower));
            assertTrue(start.stones().isEmpty());
            var last=v.hex(m,start.at());
            int cost=0,crossings=0,pulses=0;
            for (int target:pathThroughTerrain(m,start.at(),tower,false)) {
                if (!game.state().found().contains(FORD)) {
                    assertTrue(preview(game,"preview",stone).route().isEmpty());
                    assertTrue(preview(game,"preview",tower).route().isEmpty());
                }
                game.act(request("walk",target));
                assertEquals(List.of(target),game.state().route());
                var view=advance(game);
                assertEquals(cost+=m.cost(target),view.spent());
                var area=v.hex(m,view.at());
                if (!area.equals(last)) {
                    crossings++;
                    assertEquals(tower,view.waypoint());
                    assertEquals(crossings==2,view.markers().containsKey(FORD));
                }
                if (view.reachedWaypoint()!=-1) {
                    assertEquals(tower,view.reachedWaypoint());
                    assertTrue(m.distance(target,tower)<=2);
                    pulses++;
                }
                last=area;
            }
            assertEquals(2,crossings);
            assertEquals(1,pulses);
            assertEquals(-1,game.state().waypoint());
            assertTrue(game.state().found().containsAll(Set.of(BRIDGE,TOWER,FORD)));
            replay(game,"river"+size);
        }
    }

    @Test void theRoadAndTheRiverMeetAtEveryScale() {
        var errors=new ArrayList<String>();
        for (int seed=1;seed<=60;seed++) {
            var region=generator.generate(seed);
            for (int size:List.of(64,96,128)) for (var stretch:ValeWalk.Stretch.values()) {
                var m=ValeTerrain.build(region,size,stretch);
                var v=m.vale();
                String id=seed+" "+size+" "+stretch;
                var connected=Trails.reachable(m);
                if (stretch==RIVER && !Trails.sight(m,m.start(),m.places().get(TOWER),590))
                    errors.add(id+" tower hidden");
                if (stretch==RIDGE && !Trails.sight(m,m.places().get(CREST),m.places().get(SHORE),180))
                    errors.add(id+" milestone hidden");
                for (var e:m.places().entrySet()) {
                    if (e.getKey()==TOWER && stretch==RIDGE && m.places().containsKey(BRIDGE)) {
                        if (connected.get(e.getValue())) errors.add(id+" crossed water");
                    } else if (!connected.get(e.getValue())) errors.add(id+" stranded "+e.getKey());
                }
                for (var arm:v.roads()) {
                    for (int j=1;j<arm.size();j++) {
                        int a=arm.get(j-1),b=arm.get(j);
                        if (m.ground().charAt(b)=='w' && Math.abs(m.x(b)-m.x(v.centre()))<=3 &&
                                Math.abs(m.z(b)-m.z(v.centre()))<=3) continue;
                        if (!m.open(b) || m.open(a) && !Trails.legalStep(m,a,b)) {
                            errors.add(id+" blocked "+m.ground().charAt(b)+" at "+b+" height "+m.heights()[a]+"/"+m.heights()[b]);
                            break;
                        }
                    }
                }
            }
        }
        assertTrue(errors.isEmpty(),()->errors.size()+" errors "+errors.stream().limit(16).toList());
    }
}
