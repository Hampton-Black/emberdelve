package dm.engine;

import com.fasterxml.jackson.databind.JsonNode;
import dm.ai.DmClient;
import dm.ai.DmService;
import dm.ai.ToolSchema;
import dm.content.ContentLoader;
import dm.model.ClockId;
import dm.model.Event;
import dm.model.Stance;
import dm.model.StanceChoice;
import dm.model.TurnAction;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 4 (m5c.28): the stance a monster plays this round. The fighter stands on (6,5) of the
 * crypt and wins initiative on its two 20s; the crypt's north door, (6,11), leads to the gallery.
 */
class StanceTest {

    private static GameEngine fightWith(EventLog log, String kind, int x, int y,
                                        Integer... faces) {
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(faces),
                Rooms.authored(content, "crypt", "gallery"));
        engine.start();
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter", fighter.x(), fighter.y(), 6, 5,
                0));
        engine.spawnHostile(kind, x, y);
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId());
        return engine;
    }

    private static void theirTurn(GameEngine engine, Stance stance) {
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        var id = engine.combat().activeId();
        engine.combat().setStances(List.of(new StanceChoice(id, stance, "")), true);
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
    }

    private static dm.model.Entity find(GameEngine engine, String id) {
        return engine.state().find(id).orElseThrow();
    }

    @Test
    @DisplayName("a monster that holds stays where it is")
    void holdStays() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1, 10, 1);
        theirTurn(engine, Stance.HOLD);
        var skeleton = find(engine, "skeleton");
        assertEquals(6, skeleton.x());
        assertEquals(8, skeleton.y());
        assertEquals(Stance.HOLD, engine.combat().stanceOf("skeleton"));
    }

    @Test
    @DisplayName("falling back from beside its foe, a monster Disengages and draws no free swing")
    void fallBackDisengages() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 6, 20, 20, 1, 10, 1);
        theirTurn(engine, Stance.FALL_BACK);
        var events = engine.log().events();
        assertTrue(events.stream().anyMatch(e -> e instanceof Event.ActionTaken a
                && a.actorId().equals("skeleton") && a.action() == TurnAction.DISENGAGE));
        assertTrue(find(engine, "skeleton").distanceTo(find(engine, "fighter")) > 1);
        assertFalse(events.stream().anyMatch(e -> e instanceof Event.AttackResolved));
    }

    @Test
    @DisplayName("a fleeing monster leaves through the door, ALERT ticks, and its fight ends")
    void fleeLeaves() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1, 10, 1);
        int alert = engine.state().clock(ClockId.ALERT).filled();
        theirTurn(engine, Stance.FLEE);
        var fled = engine.log().events().stream().filter(Event.Fled.class::isInstance)
                .map(Event.Fled.class::cast).findFirst().orElseThrow();
        assertEquals("skeleton", fled.entityId());
        assertEquals("door-north", fled.exitId());
        assertEquals(fled.toRoomId(), find(engine, "skeleton").roomId());
        assertTrue(engine.state().clock(ClockId.ALERT).filled() > alert, "the alarm is raised");
        assertFalse(engine.combat().isActive(), "the last foe gone ends the fight");
    }

    @Test
    @DisplayName("a PROTECT with no ward here, or a stance for nobody, is dropped")
    void invalidStancesDropped() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1, 10, 1);
        engine.combat().setStances(List.of(
                new StanceChoice("skeleton", Stance.PROTECT, "nobody"),
                new StanceChoice("fighter", Stance.FLEE, ""),
                new StanceChoice("ghost", Stance.HOLD, "")), true);
        var set = engine.log().events().stream().filter(Event.StanceSet.class::isInstance)
                .map(Event.StanceSet.class::cast).reduce((a, b) -> b).orElseThrow();
        assertTrue(set.choices().isEmpty(), set.toString());
        assertEquals(Stance.PRESS, engine.combat().stanceOf("skeleton"));
    }

    @Test
    @DisplayName("stances and a flight replay identically, the stance read back, never asked")
    void stanceReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fightWith(log, "skeleton", 6, 8, 20, 20, 1, 10, 1);
        theirTurn(engine, Stance.FLEE);
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("the stance tool names every hostile once, from closed enums")
    void schema() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1, 10, 1);
        var tools = ToolSchema.forStances(engine);
        assertEquals(1, tools.size());
        var items = tools.get(0).path("function").path("parameters").path("properties")
                .path("stances").path("items").path("properties");
        assertEquals("skeleton", items.path("monster").path("enum").get(0).asText());
        assertEquals(5, items.path("stance").path("enum").size());
        assertEquals("none", items.path("protect").path("enum").get(0).asText());
    }

    /** A tools model that answers with one call, after {@code delayMs}. */
    private record Answering(String arguments, long delayMs) implements DmClient {
        @Override
        public TurnResult streamTurn(List<ChatMessage> conversation, JsonNode tools,
                                     DmListener listener) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new TurnResult("", List.of(new ToolCall("1", "set_stances", arguments)));
        }

        @Override
        public String modelId() {
            return "answering";
        }

        @Override
        public long ping() {
            return 0;
        }
    }

    private static DmService service(GameEngine engine, DmClient tools) {
        var content = new ContentLoader();
        var dm = new DmService(tools, tools, engine, content.prompt("dm-tools"),
                content.prompt("dm"), content.prompt("dm-reconcile"));
        dm.stances(content.prompt("dm-stance"));
        return dm;
    }

    @Test
    @DisplayName("the model's stances come back read against the enums")
    void modelAnswers() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1, 10, 1);
        var dm = service(engine, new Answering(
                "{\"stances\":[{\"monster\":\"skeleton\",\"stance\":\"fall_back\","
                        + "\"protect\":\"none\"}]}", 0));
        var chosen = dm.chooseStances(Duration.ofSeconds(5)).orElseThrow();
        assertEquals(List.of(new StanceChoice("skeleton", Stance.FALL_BACK, "")), chosen);
    }

    @Test
    @DisplayName("a call past its deadline, or an unreadable one, leaves the role defaults")
    void missDegrades() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1, 10, 1);
        var slow = service(engine, new Answering(
                "{\"stances\":[{\"monster\":\"skeleton\",\"stance\":\"flee\","
                        + "\"protect\":\"none\"}]}", 2_000));
        long began = System.nanoTime();
        assertTrue(slow.chooseStances(Duration.ofMillis(100)).isEmpty());
        assertTrue((System.nanoTime() - began) / 1_000_000 < 1_000, "it did not wait the call out");

        var garbled = service(engine, new Answering("{\"stances\":[{\"stance\":\"dance\"}]}", 0));
        assertTrue(garbled.chooseStances(Duration.ofSeconds(5)).isEmpty());
    }

    @Test
    void followingAFugitiveLeavesTheDoorwayFree() {
        var engine = fightWith(new EventLog(), "skeleton", 6, 8, 20, 20, 1);
        theirTurn(engine, Stance.FLEE);
        engine.crossExit("door-north");
        var hero = find(engine, "fighter");
        var foe = find(engine, "skeleton");
        assertEquals(hero.roomId(), foe.roomId());
        assertTrue(hero.distanceTo(foe) > 0);
        assertTrue(engine.combat().isActive(), "the fugitive alone starts a fight on first entry");
    }

    @Test void pursuitStartsOneFightWithTheSameWoundedCreatureAndReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        var engine = fightWith(log, "skeleton", 6, 6, 20, 20, 1, 14, 1, 20, 20, 1);
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        theirTurn(engine, Stance.FLEE);
        var fugitive = find(engine, "skeleton");
        assertTrue(fugitive.hp() > 0 && fugitive.hp() < fugitive.maxHp());
        engine.crossExit("door-north");
        assertEquals(fugitive, find(engine, "skeleton"));
        assertTrue(engine.combat().isActive());
        assertEquals(2, log.events().stream().filter(Event.CombatStarted.class::isInstance).count());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), result::firstDivergence);
    }

    @Test void aWaryOccupantIsStillWaryOnReturn() {
        var content = new ContentLoader();
        var engine = new GameEngine(content, new EventLog(), new ScriptedDiceRoller(10),
                Rooms.authored(content, "chapel", "undercroft"));
        engine.start();
        engine.crossExit("door-north");
        assertTrue(engine.state().entitiesHere().stream().anyMatch(e -> !e.isPlayerControlled()));
        engine.crossExit("door-south");
        engine.crossExit("door-north");
        assertFalse(engine.combat().isActive());
    }

    @Test void followBothOfSnikkitsEscapesAndTheTwoOtherRecordedSurvivors() {
        // Replaying preserves the original decisions. Try the live crossing at the same instant.
        var corwin = Path.of("../docs/evidence/m6/20261224-203643-17ed2e34.jsonl");
        follow(corwin, 567, 582, 3); // Brakk and an ALERT patrol also join.
        follow(corwin, 607, 698, 1);
        var isolde = Path.of("../docs/evidence/m6/20261224-223250-48376849.jsonl");
        follow(isolde, 793, 830, 1);
        follow(isolde, 793, 854, 1); // A detour into the objective room changes nothing.
        var wren = Path.of("../docs/evidence/m6/20261224-233038-062422b4.jsonl");
        var replay = ReplayRunner.replay(wren);
        assertTrue(replay.matched(), replay::firstDivergence);
        follow(wren, 635, 667, 1);
        follow(wren, 635, 888, 0); // Pock died in the entrance in the original run.
    }

    private static void follow(Path session, int flight, int crossing, int enemies) {
        var events = EventLog.load(session).events();
        var fled = assertInstanceOf(Event.Fled.class, events.get(flight - 1));
        var move = assertInstanceOf(Event.PartyMoved.class, events.get(crossing - 1));
        var log = new EventLog();
        events.subList(0, crossing - 1).forEach(log::append);
        var layout = assertInstanceOf(Event.SiteLaidOut.class, log.delveEvents().getFirst());
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(10),
                Rooms.site(layout.seed(), layout.rooms()),
                new ScriptedClockDraw(dm.model.ConsequenceId.PATROL_ARRIVES));
        var foe = find(engine, fled.entityId());
        assertEquals(move.toRoomId(), foe.roomId());
        engine.crossExit(move.throughExitId());
        assertEquals(foe, find(engine, fled.entityId()));
        if (enemies == 0) {
            assertFalse(foe.isAlive());
            assertFalse(engine.combat().isActive());
            return;
        }
        assertEquals(1, log.events().stream().skip(crossing - 1)
                .filter(Event.CombatStarted.class::isInstance).count(), foe.name());
        var order = engine.combat().view().order();
        assertEquals(enemies, order.stream().filter(c -> !c.isPlayerControlled()).count());
        assertEquals(1, order.stream().filter(c -> c.entityId().equals(foe.id())).count());
    }

    @Test
    void alarmDuringFlightAddsOnlyThePatrolToInitiativeAndReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(20, 20, 1, 10, 1),
                Rooms.authored(content, "crypt", "gallery"),
                new ScriptedClockDraw(dm.model.ConsequenceId.PATROL_ARRIVES));
        engine.start();
        for (int i = 0; i < 2; i++) {
            engine.crossExit("door-north");
            engine.crossExit("door-south");
        }
        engine.spawnSkeleton(6, 8);
        engine.combat().start(new CombatSink.Buffer());
        assertEquals(5, engine.state().clock(ClockId.ALERT).filled());
        theirTurn(engine, Stance.FLEE);
        assertEquals("gallery", find(engine, "skeleton").roomId());
        assertEquals(List.of("fighter", "skeleton-2"), engine.combat().view().order().stream()
                .map(dm.model.Combatant::entityId).toList());
        assertEquals("fighter", engine.combat().activeId());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        assertEquals("skeleton-2", engine.combat().activeId());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), result.firstDivergence());
    }

    @Test
    void noiseCannotImmediatelyRecallTheFugitive() {
        var content = new ContentLoader();
        var engine = new GameEngine(content, new EventLog(), new ScriptedDiceRoller(20, 20, 1),
                Rooms.authored(content, "crypt", "gallery"),
                new ScriptedClockDraw(dm.model.ConsequenceId.DRAWN_BY_THE_NOISE));
        engine.start();
        for (int i = 0; i < 4; i++) engine.tickClock(ClockId.ALERT);
        engine.spawnSkeleton(6, 8);
        engine.combat().start(new CombatSink.Buffer());
        theirTurn(engine, Stance.FLEE);
        assertEquals("gallery", find(engine, "skeleton").roomId());
        assertFalse(engine.combat().isActive());
    }
}
