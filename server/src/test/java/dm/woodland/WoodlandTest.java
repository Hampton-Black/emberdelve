package dm.woodland;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;

import static dm.woodland.Woodland.Place.*;
import static org.junit.jupiter.api.Assertions.*;

class WoodlandTest {
    @TempDir Path directory;

    @Test void layouts() {
        for (int seed=0;seed<60;seed++) {
            for (int width : List.of(64,96,128)) {
                var m=Woodland.generate(seed,width);
                var again=Woodland.generate(seed,width);
                assertArrayEquals(m.heights(),again.heights());
                assertEquals(m.ground(),again.ground());
                assertEquals(m.places(),again.places());
                assertEquals(7, new HashSet<>(m.places().values()).size());
                var connected=Trails.reachable(m);
                for (int i:m.places().values()) assertTrue(connected.get(i));
                assertTrue(m.open(m.start()));
            }
        }
    }

    static Journey.Request request(String action,int cell) {
        return new Journey.Request(action,"knight",cell,"",0,0,1);
    }

    @Test void replayTheCompassWalk() throws Exception {
        var walk=Journey.replay(Path.of("src/test/resources/sessions/woodland-compass.jsonl"));
        assertEquals(3904,walk.at());
        assertEquals(574,walk.spent());
        assertEquals(Set.of(CAMP,POST,LAMP,FORD),walk.read());
        assertEquals(-1,walk.waypoint());
    }

    @Test void replayThePinOnTheWatchtowerSupport() throws Exception {
        var walk=Journey.replay(Path.of("src/test/resources/sessions/woodland-tower.jsonl"));
        assertEquals(2661,walk.at());
        assertEquals(519,walk.spent());
        assertTrue(walk.read().contains(TOWER));
        // Replay preserves the old session, including its uncleared pin.
        assertEquals(2564,walk.waypoint());
        assertFalse(walk.land().open(walk.waypoint()));
        assertEquals(1,walk.land().distance(walk.at(),walk.waypoint()));
        assertTrue(Trails.atWaypoint(walk.land(),walk.at(),walk.waypoint(),walk.known()));
        assertTrue(Trails.route(walk.land(),walk.at(),walk.waypoint(),walk.known()).isEmpty());
    }

    @Test void aPinWithinTwoSquaresStillNeedsAnApproach() {
        var known=new BitSet();
        known.set(0,3);
        var water=new Woodland(7,3,1,0,new int[3],"gwg",Map.of());
        var cliff=new Woodland(7,3,1,0,new int[]{0,0,100},"ggg",Map.of());
        var ford=new Woodland(7,3,1,0,new int[3],"gf#",Map.of());
        assertFalse(Trails.atWaypoint(water,0,2,known));
        assertFalse(Trails.atWaypoint(cliff,0,2,known));
        assertTrue(Trails.atWaypoint(ford,0,2,known));
        known.clear(1);
        assertFalse(Trails.atWaypoint(ford,0,2,known));
        var corner=new Woodland(7,2,2,0,new int[4],"gTTg",Map.of());
        known.set(0,4);
        assertFalse(Trails.atWaypoint(corner,0,3,known));
    }

    @Test void markingUnknownGroundGivesNoRouteOrDiscovery() throws Exception {
        var log=directory.resolve("waypoint");
        try (var game=new Journey(log)) {
            game.start(7,96);
            var before=game.state();
            int ford=before.land().places().get(FORD);
            var preview=game.act(request("preview",ford));
            var mark=(Journey.View)game.act(request("waypoint",ford));
            assertEquals(ford,mark.waypoint());
            assertFalse(mark.waypointNearby());
            assertEquals(before.at(),mark.at());
            assertEquals(0,mark.spent());
            assertTrue(mark.route().isEmpty());
            assertFalse(mark.markers().containsKey(FORD));
            assertTrue(mark.stones().isEmpty());
            assertEquals(before.known(),game.state().known());
            assertEquals(preview,game.act(request("preview",ford)));
            assertThrows(IllegalArgumentException.class,()->game.act(request("waypoint",Integer.MAX_VALUE)));
            game.act(request("walk",before.land().index(51,81)));
            game.act(request("advance",game.state().route().getFirst()));
            assertEquals(ford,Journey.replay(log).waypoint());
            var walking=game.state();
            var cleared=(Journey.View)game.act(request("waypoint",-1));
            assertEquals(-1,cleared.reachedWaypoint());
            assertEquals(walking.route(),game.state().route());
            assertEquals(walking.spent(),game.state().spent());
            assertEquals(-1,Journey.replay(log).waypoint());
        }
    }

    @Test void passingWithinTwoSquaresClearsThePinAndKeepsTheRestOfTheWalk() throws Exception {
        var log=directory.resolve("arrival");
        try (var game=new Journey(log)) {
            game.start(7,96);
            var m=game.state().land();
            var walk=(Journey.View)game.act(request("walk",m.index(44,85)));
            int mark=m.index(43,85);
            assertFalse(walk.route().contains(mark));
            var placed=(Journey.View)game.act(request("waypoint",mark));
            assertTrue(placed.waypointNearby());
            var near=(Journey.View)game.act(request("advance",walk.route().getFirst()));
            assertEquals(3,m.distance(near.at(),mark));
            assertEquals(mark,near.waypoint());
            assertEquals(-1,near.reachedWaypoint());
            var arrived=(Journey.View)game.act(request("advance",walk.route().get(1)));
            assertEquals(2,m.distance(arrived.at(),mark));
            assertEquals(mark,arrived.reachedWaypoint());
            assertEquals(-1,arrived.waypoint());
            assertFalse(arrived.waypointNearby());
            assertEquals(walk.route().subList(2,walk.route().size()),arrived.route());
            assertEquals(walk.route().stream().limit(2).mapToInt(m::cost).sum(),arrived.spent());
            var next=(Journey.View)game.act(request("advance",arrived.route().getFirst()));
            assertEquals(-1,next.reachedWaypoint());
            assertEquals(-1,Journey.replay(log).waypoint());
        }
    }

    @Test void aClosePinBehindCoverStaysHidden() throws Exception {
        try (var game=new Journey(directory.resolve("cover"))) {
            game.start(7,96);
            var s=game.state();
            var m=s.land();
            int obscured=java.util.stream.IntStream.range(0,m.ground().length())
                    .filter(i->m.contains(i) && m.distance(s.at(),i)<=6 && !s.visible().get(i))
                    .findFirst().orElseThrow();
            var view=(Journey.View)game.act(request("waypoint",obscured));
            assertFalse(view.waypointNearby());
            assertEquals(obscured,view.waypoint());
            var here=(Journey.View)game.act(request("waypoint",s.at()));
            assertEquals(s.at(),here.reachedWaypoint());
            assertEquals(-1,here.waypoint());
        }
    }

    @Test void inspectingTheMarkedPostCountsAsArrivalFromBesideIt() throws Exception {
        var log=directory.resolve("post");
        try (var game=new Journey(log)) {
            game.start(7,96);
            var m=game.state().land();
            int post=m.places().get(POST);
            for (int step:Trails.route(m,m.start(),post,Trails.reachable(m))) {
                if (step==post) break;
                game.act(request("walk",step));
                game.act(request("advance",step));
            }
            game.act(request("waypoint",post));
            assertEquals(post,game.state().waypoint());
            assertEquals(1,m.distance(game.state().at(),post));
            var view=(Journey.View)game.act(new Journey.Request("walk","knight",-1,"POST",0,0,1));
            assertEquals(post,view.reachedWaypoint());
            assertTrue(view.read().contains(POST));
            assertEquals(-1,Journey.replay(log).waypoint());
        }
    }

    @Test void partialWalk() throws Exception {
        var path=directory.resolve("walk");
        try (var game=new Journey(path)) {
            game.start(7,96);
            var s=game.state();
            var m=s.land();
            var hidden=(Journey.Preview)game.act(request("preview",m.places().get(FORD)));
            assertTrue(hidden.route().isEmpty());
            assertSame(s,game.state());
            int goal=s.known().stream().filter(i->m.distance(s.at(),i)>6)
                    .filter(i->!Trails.route(m,s.at(),i,s.known()).isEmpty()).findFirst().orElseThrow();
            var preview=(Journey.Preview)game.act(request("preview",goal));
            game.act(request("walk",goal));
            assertEquals(preview.route(),game.state().route());
            int first=preview.route().getFirst();
            game.act(request("advance",first));
            game.act(request("stop",0));
            game.act(request("advance",goal));
            assertEquals(first,game.state().at());
            assertEquals(m.cost(first),game.state().spent());
            assertTrue(game.state().route().isEmpty());
            var replay=Journey.replay(path);
            assertEquals(first,replay.at());
            assertEquals(game.state().known(),replay.known());
            assertEquals(m.cost(first),replay.spent());
            assertThrows(IllegalArgumentException.class,()->game.act(
                    new Journey.Request("walk","other",goal,"",0,0,1)));
        }
    }

    @Test void redirectDiscardsTheOldRouteAndItsCost() throws Exception {
        var log=directory.resolve("redirect");
        try (var game=new Journey(log)) {
            game.start(7,96);
            var start=game.state().at();
            var m=game.state().land();
            game.act(request("walk",m.index(51,81)));
            var route=game.state().route();
            game.act(request("advance",route.getFirst()));
            var seen=game.state().known();
            game.act(request("walk",start));
            game.act(request("advance",route.get(1)));
            assertEquals(seen,game.state().known());
            assertEquals(List.of(start),game.state().route());
            game.act(request("advance",start));
            assertEquals(start,game.state().at());
            assertEquals(m.cost(route.getFirst())+m.cost(start),Journey.replay(log).spent());
        }
    }

    @Test void theRiverDoesNotGiveAwayTheFord() throws Exception {
        try (var game=new Journey(directory.resolve("river"))) {
            game.start(7,96);
            var m=game.state().land();
            var surface=(Map<?,?>)game.initial().get("land");
            assertFalse(surface.containsKey("places"));
            assertFalse(surface.get("ground").toString().contains("f"));
            int stone=m.ground().indexOf('f');
            assertEquals(-22,((int[])surface.get("heights"))[stone]);
            var steps=Trails.route(m,m.start(),m.places().get(FORD),Trails.reachable(m));
            boolean sawWater=false;
            for (int step:steps) {
                game.act(request("walk",step));
                var view=(Journey.View)game.act(request("advance",step));
                if (view.markers().containsKey(FORD)) {
                    assertTrue(view.stones().contains(stone));
                    break;
                }
                if (game.state().visible().get(stone)) {
                    sawWater=true;
                    assertTrue(view.stones().isEmpty());
                    var preview=(Journey.Preview)game.act(request("preview",stone));
                    assertEquals("No known route",preview.label());
                    assertTrue(preview.route().isEmpty());
                }
            }
            assertTrue(sawWater);
            assertTrue(game.state().found().contains(FORD));
        }
    }

    @Test void exploreBothDirections() throws Exception {
        for (int seed : List.of(1,7,24)) {
            var log=directory.resolve("story"+seed);
            try (var game=new Journey(log)) {
                game.start(seed,96);
                var m=game.state().land();
                var order = seed==7 ? List.of(LAMP,POST,CAMP,BRIDGE,FORD,CAVE,TOWER)
                        : List.of(POST,LAMP,BRIDGE,FORD,CAMP,TOWER,CAVE);
                int count=0;
                for (var p:order) {
                    // Test driver knows the geography. Every actual step must be in the party's view.
                    var target=m.places().get(p);
                    var route=Trails.route(m,game.state().at(),target,Trails.reachable(m));
                    for (int cell:route) {
                        game.act(request("walk",cell));
                        assertEquals(List.of(cell),game.state().route(),"seed "+seed+" approaching "+p);
                        game.act(request("advance",cell));
                    }
                    var result=(Journey.View)game.act(new Journey.Request("walk","knight",target,p.name(),0,0,2));
                    assertEquals(p.title,result.cue());
                    if (++count==2) assertTrue(result.note().contains("silver thread"));
                }
                assertEquals(Set.copyOf(order),Journey.replay(log).read());
            }
        }
    }
}
