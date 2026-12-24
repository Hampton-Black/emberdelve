package dm.woodland;

import dm.content.ContentLoader;
import dm.engine.*;
import dm.model.*;
import dm.region.Region;
import dm.sim.HeroPolicy;
import dm.state.EventLog;
import dm.state.SessionWriter;

import java.time.Instant;
import java.util.*;

import static dm.woodland.Woodland.Place.*;

/** Pilot for both the tuning runs and the replay checks. No tool calls or debug crossings. */
final class RegionRun {
    final GameEngine engine;
    final Region region;
    final Woodland land;
    final EventLog log;
    final String actor;

    /** Force the same road warning and wary meeting on both walks. Only the hoard run is fatal. */
    static RegionRun scripted(Region region, Woodland land, SessionWriter writer, RegionEnding ending) {
        var road = new ScriptedDiceRoller(1, 3, 4, 6, 6, 6);
        var miss = new ScriptedDiceRoller(1);
        var hit = new ScriptedDiceRoller(20);
        var run = new RegionRun(region, land, request -> switch (request.purpose()) {
            case ENCOUNTER, REACTION -> road.roll(request);
            case ATTACK -> (ending == RegionEnding.LOST && request.actorId().equals("fighter")
                    ? miss : hit).roll(request);
            default -> hit.roll(request);
        }, writer, "fighter");
        run.abbey();
        if (ending == RegionEnding.WON) {
            run.delve(Region.Place.DROWNED_ABBEY);
        } else {
            run.enter(Region.Place.DROWNED_ABBEY);
            run.reach(RoomRole.HOARD);
        }
        return run;
    }

    RegionRun(Region region, Woodland land, DiceRoller dice, SessionWriter writer, String actor) {
        this.region = region;
        this.land = land;
        this.actor = actor;
        log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, region.seed(), "none", "none"));
        var draws = new Random(region.seed());
        engine = new GameEngine(new ContentLoader(), log, dice, region.site(Region.Place.DROWNED_ABBEY).toRooms(),
                options -> options.get(draws.nextInt(options.size())), NameDraw.seeded(region.seed()));
        engine.usePregen(actor);
        engine.road().start(region, land);
    }

    Travel travel() { return engine.state().travel().orElseThrow(); }
    Walk.State walk() { return travel().walk(); }
    boolean lost() { return travel().ending().orElse(null) == RegionEnding.LOST; }

    /** Follow the old cart road until a hostile reaction opens the board. Leave initiative to the player. */
    void approachFight(boolean campAtSign) {
        int mine = land.places().get(MINE);
        while (!engine.combat().isActive()) {
            int from = walk().at();
            order("follow", "ORE_CARTS", mine);
            while (!walk().route().isEmpty()) advance();
            if (campAtSign && travel().warning().isPresent()) camp();
            if (walk().at() == from) throw new IllegalStateException("No meeting on the cart road");
        }
    }

    Object order(String action, String place, int cell) {
        return engine.road().act(new Walk.Request(action, actor, cell, place, 0, 0, 0));
    }

    void advance() { order("advance", null, walk().route().getFirst()); }

    void finish() {
        while (!walk().route().isEmpty()) advance();
        fight();
    }

    void camp() { order("camp", null, -1); }

    void mine() {
        follow("ORE_CARTS", land.places().get(MINE));
        if (!lost()) walkTo(walk().target(MINE));
    }

    void abbey() {
        if (walk().at() != land.start()) follow("RETRACE", land.places().get(FORK));
        if (lost()) return;
        int goal = land.places().get(ABBEY);
        if (land.region().chart().roads().stream().anyMatch(r -> r.id().equals("PILGRIMAGE"))) {
            follow("PILGRIMAGE", goal);
        } else {
            // Bell stones mark this branch on the ground. Aim only as far as the party can see.
            var road = land.region().uncharted().stream().filter(r -> r.id().equals("PILGRIMAGE"))
                    .findFirst().orElseThrow().cells();
            int i = road.indexOf(walk().at());
            while (walk().at() != goal) {
                if (i < 0 || i >= road.size() - 1) throw new IllegalStateException("Off the pilgrim road");
                int target = Math.min(i + 8, road.size() - 1);
                while (target > i && !walk().paths().get(road.get(target))) target--;
                if (target <= i) throw new IllegalStateException("Lost the pilgrim road");
                walkTo(road.get(target));
                if (lost()) return;
                i = target;
            }
        }
        if (!lost()) walkTo(walk().target(ABBEY));
    }

    private void follow(String road, int target) {
        while (walk().at() != target) {
            int from = walk().at();
            order("follow", road, target);
            finish();
            if (lost()) return;
            if (walk().at() == from) throw new IllegalStateException("Blocked " + road + " at " + from);
        }
    }

    void walkTo(int target) {
        while (walk().at() != target) {
            int from = walk().at();
            order("walk", null, target);
            finish();
            if (lost()) return;
            if (walk().at() == from) throw new IllegalStateException("No known way to " + target);
        }
    }

    void bundle() {
        while (!walk().read().contains(BUNDLE)) {
            order("walk", BUNDLE.name(), -1);
            finish();
            if (lost()) return;
            if (travel().warning().isEmpty()) break;
        }
        order("takeBundle", null, -1);
        if (walk().supplies() == null) throw new IllegalStateException("Missed Nell's bundle");
        walkTo(walk().target(MINE));
    }

    void enter(Region.Place place) {
        engine.enterFromRoad(actor, place, Site.undressed(region.site(place).toRooms()));
    }

    void leave() {
        engine.crossExit(engine.room().exits().stream().filter(Exit::wayOut).findFirst().orElseThrow().id());
    }

    /** Walk only the objective branch. A wary guard need not be provoked. */
    void delve(Region.Place place) {
        enter(place);
        var path = reach(RoomRole.OBJECTIVE);
        if (lost()) return;
        engine.takeProp(place.objective.id);
        extract(path);
    }

    List<String> reach(RoomRole goal) {
        var path = path(engine.room().roomId(), "", goal);
        for (String room : path) {
            cross(room);
            if (lost()) break;
        }
        return path;
    }

    void extract(List<String> path) {
        for (int i = path.size() - 1; i >= 0; i--) {
            cross(i == 0 ? engine.rooms().first().roomId() : path.get(i - 1));
            if (lost()) return;
        }
        leave();
    }

    private List<String> path(String roomId, String parent, RoomRole goal) {
        var room = engine.rooms().structure(roomId);
        if (room.role() == goal) return new ArrayList<>();
        for (var exit : room.exits()) {
            if (exit.wayOut() || exit.toRoomId().equals(parent)) continue;
            var tail = path(exit.toRoomId(), roomId, goal);
            if (tail != null) {
                tail.addFirst(exit.toRoomId());
                return tail;
            }
        }
        return null;
    }

    private void cross(String room) {
        engine.crossExit(engine.room().exits().stream().filter(e -> e.toRoomId().equals(room))
                .findFirst().orElseThrow().id());
        fight();
    }

    void fight() {
        var combat = engine.combat();
        if (!combat.isActive()) return;
        var sink = new CombatSink.Buffer();
        for (int turn = 0; combat.isActive(); turn++) {
            if (turn > 200) throw new IllegalStateException("Fight stalled in " + engine.state().roomId());
            if (actor.equals(combat.activeId())) {
                HeroPolicy.FIGHTER.takeTurn(combat, log, actor, sink);
                if (combat.isActive() && actor.equals(combat.activeId())) combat.endTurn(actor, sink);
            } else {
                combat.runAutomaticTurns(sink, () -> {});
            }
        }
    }
}
