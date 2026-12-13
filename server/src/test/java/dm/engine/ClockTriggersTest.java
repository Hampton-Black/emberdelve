package dm.engine;

import dm.content.ContentLoader;
import dm.model.ClockId;
import dm.model.ConsequenceId;
import dm.model.Diff;
import dm.model.Difficulty;
import dm.model.Event;
import dm.model.LightingPreset;
import dm.model.Mode;
import dm.model.Skill;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Slices 3–7 of emberdelve-4h9.3: tick sites, ALERT fill, and the draw filter.
 */
class ClockTriggersTest {

    private static final ContentLoader CONTENT = new ContentLoader();

    private static GameEngine started(ClockDraw draw) {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10, 10, 10, 10),
                Rooms.authored(CONTENT, "crypt", "gallery"), draw);
        engine.start();
        return engine;
    }

    private static GameEngine started() {
        return started(ClockDraw.random());
    }

    private static List<ConsequenceId> fired(GameEngine engine) {
        return engine.log().events().stream()
                .filter(Event.ConsequenceFired.class::isInstance)
                .map(Event.ConsequenceFired.class::cast)
                .map(Event.ConsequenceFired::id)
                .toList();
    }

    @Test
    @DisplayName("crossExit ticks both clocks after the party has arrived")
    void crossingTicksBoth() {
        var engine = started();

        engine.crossExit("door-north");

        assertEquals("gallery", engine.state().roomId());
        assertEquals(1, engine.state().clock(ClockId.LIGHT).filled());
        assertEquals(1, engine.state().clock(ClockId.ALERT).filled());
        assertTrue(fired(engine).isEmpty(), "segment 1 is quiet");
    }

    @Test
    @DisplayName("two crossings reach segment 2 and fire both clocks' signs")
    void twoCrossingsFireSegmentTwoSigns() {
        var engine = started();

        engine.crossExit("door-north");
        engine.crossExit("door-south");

        assertEquals(2, engine.state().clock(ClockId.LIGHT).filled());
        assertEquals(2, engine.state().clock(ClockId.ALERT).filled());
        assertEquals(List.of(ConsequenceId.LIGHT_LOW, ConsequenceId.SOMETHING_STIRRED),
                fired(engine));
    }

    @Test
    @DisplayName("a natural 1 ticks LIGHT; an ordinary fail ticks nothing")
    void naturalOneTicksLightAndOrdinaryFailDoesNot() {
        var nat1 = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(1),
                Rooms.authored(CONTENT, "crypt", "gallery"));
        nat1.start();
        nat1.rollCheck("fighter", Skill.ATHLETICS, Difficulty.MEDIUM);

        assertEquals(1, nat1.state().clock(ClockId.LIGHT).filled());
        assertEquals(0, nat1.state().clock(ClockId.ALERT).filled());
        assertEquals(1, nat1.consecutiveFailedChecks(), "momentum still counts the fail");

        var ordinary = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(5),
                Rooms.authored(CONTENT, "crypt", "gallery"));
        ordinary.start();
        ordinary.rollCheck("fighter", Skill.ATHLETICS, Difficulty.MEDIUM);

        assertEquals(0, ordinary.state().clock(ClockId.LIGHT).filled(),
                "ADR-0013: the model picked the DC, so the fail does not spend light");
        assertEquals(1, ordinary.consecutiveFailedChecks());
    }

    @Test
    @DisplayName("starting a fight ticks ALERT once")
    void fightStartTicksAlert() {
        var engine = started();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(new CombatSink.Buffer());

        assertEquals(0, engine.state().clock(ClockId.LIGHT).filled());
        assertEquals(1, engine.state().clock(ClockId.ALERT).filled());
    }

    @Test
    @DisplayName("the rest hook ticks both clocks")
    void restTickAdvancesBoth() {
        var engine = started();
        engine.restTick();
        assertEquals(1, engine.state().clock(ClockId.LIGHT).filled());
        assertEquals(1, engine.state().clock(ClockId.ALERT).filled());
    }

    @Test
    @DisplayName("ALERT fill drawing IT_PASSES_BY resets, moves crypt fires, and ratchets")
    void alertFillPassesByAndMovesCryptFires() {
        var engine = started(new ScriptedClockDraw(ConsequenceId.IT_PASSES_BY,
                ConsequenceId.IT_PASSES_BY));

        List<Diff> first = List.of();
        for (int i = 0; i < 6; i++) {
            first = engine.tickClock(ClockId.ALERT);
        }

        assertEquals(0, engine.state().clock(ClockId.ALERT).filled());
        assertEquals(ConsequenceId.IT_PASSES_BY, fired(engine).getLast());
        assertTrue(first.stream().anyMatch(d -> d instanceof Diff.RoomLightingChanged change
                && change.roomId().equals("crypt")
                && change.lighting() == LightingPreset.DARK), first.toString());

        var lighting = engine.log().events().stream()
                .filter(Event.RoomLightingChanged.class::isInstance)
                .map(Event.RoomLightingChanged.class::cast)
                .toList();
        assertEquals(1, lighting.size());
        assertEquals("crypt", lighting.getFirst().roomId());
        assertEquals(LightingPreset.BRAZIERLIT, lighting.getFirst().from());
        assertEquals(LightingPreset.DARK, lighting.getFirst().to());
        assertEquals(LightingPreset.DARK,
                engine.scene().currentRoom().lighting());

        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.ALERT);
        }
        assertEquals(1, engine.log().events().stream()
                .filter(Event.RoomLightingChanged.class::isInstance)
                .count(), "a moved room stays moved");
    }

    @Test
    @DisplayName("a room without fires never emits RoomLightingChanged")
    void galleryFillDoesNotMoveFires() {
        var engine = started(new ScriptedClockDraw(ConsequenceId.IT_PASSES_BY));
        engine.crossExit("door-north");
        assertEquals("gallery", engine.state().roomId());

        for (int i = 0; i < 5; i++) {
            engine.tickClock(ClockId.ALERT);
        }

        assertTrue(engine.log().events().stream()
                .noneMatch(Event.RoomLightingChanged.class::isInstance));
        assertEquals(LightingPreset.DIM, engine.scene().currentRoom().lighting(),
                "gallery stays as authored");
    }

    private static List<Event.RoomLightingChanged> lightingEvents(GameEngine engine) {
        return engine.log().events().stream()
                .filter(Event.RoomLightingChanged.class::isInstance)
                .map(Event.RoomLightingChanged.class::cast)
                .toList();
    }

    @Test
    @DisplayName("LIGHT_OUT takes the crypt's braziers with it, and a relit torch does not bring them back")
    void lightOutDarkensRoomFires() {
        var engine = started(new ScriptedClockDraw(ConsequenceId.IT_PASSES_BY));

        List<Diff> diffs = List.of();
        for (int i = 0; i < 6; i++) {
            diffs = engine.tickClock(ClockId.LIGHT);
        }

        assertTrue(fired(engine).contains(ConsequenceId.LIGHT_OUT));
        assertTrue(diffs.stream().anyMatch(d -> d instanceof Diff.RoomLightingChanged change
                && change.roomId().equals("crypt")
                && change.lighting() == LightingPreset.DARK), diffs.toString());
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting());

        engine.useItem("fighter", dm.model.Consumable.TORCH);
        assertEquals(0, engine.state().clock(ClockId.LIGHT).filled(), "the torch is relit");
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting(),
                "only ALERT moves a room's fires");
        assertEquals(1, lightingEvents(engine).size());
    }

    @Test
    @DisplayName("a dark room flares to its to when ALERT fills, dead torch or not")
    void alertFillAfterLightOutFlaresChapel() {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10, 10, 10, 10),
                Rooms.authored(CONTENT, "crypt", "gallery", "chapel"),
                new ScriptedClockDraw(ConsequenceId.IT_PASSES_BY, ConsequenceId.IT_PASSES_BY));
        engine.start();
        engine.crossExit("door-north");
        engine.crossExit("door-north");
        assertEquals("chapel", engine.state().roomId());
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting(),
                "the chapel's sconces are cold until ALERT lights them");

        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.LIGHT);
        }
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting());

        while (!fired(engine).contains(ConsequenceId.IT_PASSES_BY)) {
            engine.tickClock(ClockId.ALERT);
        }
        assertEquals(LightingPreset.TORCHLIT, engine.scene().currentRoom().lighting(),
                "the patrol bringing fire");
        var events = lightingEvents(engine);
        assertEquals(1, events.size(), "already dark: the dead torch had nothing to put out");
        assertEquals(LightingPreset.DARK, events.getLast().from());
    }

    @Test
    @DisplayName("an ALERT fill on the torch's own tick does not relight the room it just darkened")
    void simultaneousFillLeavesTheRoomDark() {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10, 10, 10, 10),
                Rooms.authored(CONTENT, "crypt", "gallery", "chapel"),
                new ScriptedClockDraw(ConsequenceId.IT_PASSES_BY, ConsequenceId.IT_PASSES_BY));
        engine.start();
        engine.crossExit("door-north");
        engine.crossExit("door-north");
        // Lockstep, as play is: both clocks at 5, so LIGHT's fill ticks ALERT into its fill.
        while (engine.state().clock(ClockId.LIGHT).filled() < 5) {
            engine.tickClock(ClockId.LIGHT);
        }
        while (engine.state().clock(ClockId.ALERT).filled() < 5) {
            engine.tickClock(ClockId.ALERT);
        }

        engine.tickClock(ClockId.LIGHT);

        assertTrue(fired(engine).contains(ConsequenceId.IT_PASSES_BY), "ALERT filled on the same tick");
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting());

        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.ALERT);
        }
        assertEquals(LightingPreset.TORCHLIT, engine.scene().currentRoom().lighting(),
                "the next fill brings the fire");
    }

    @Test
    @DisplayName("LIGHT_OUT darkens a room without a fires object too, and ALERT never relights it")
    void lightOutDarkensRoomWithoutFires() {
        var engine = started(new ScriptedClockDraw(ConsequenceId.IT_PASSES_BY));
        engine.crossExit("door-north");

        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.LIGHT);
        }

        assertTrue(fired(engine).contains(ConsequenceId.LIGHT_OUT));
        assertEquals(1, lightingEvents(engine).size());
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting(),
                "the gallery's sconces go with the torch");

        while (fired(engine).stream().noneMatch(ConsequenceId.IT_PASSES_BY::equals)) {
            engine.tickClock(ClockId.ALERT);
        }
        assertEquals(LightingPreset.DARK, engine.scene().currentRoom().lighting(),
                "no fires object, so no ALERT move to bring fire back");
    }

    @Test
    @DisplayName("SOMETHING_WANDERS_IN spawns a wary skeleton and does not start a fight")
    void somethingWandersIn() {
        var engine = started(new ScriptedClockDraw(ConsequenceId.SOMETHING_WANDERS_IN));
        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.ALERT);
        }

        assertTrue(engine.state().find("skeleton").isPresent());
        assertTrue(engine.state().find("skeleton").orElseThrow().isAlive());
        assertEquals("crypt", engine.state().find("skeleton").orElseThrow().roomId());
        assertEquals(Mode.EXPLORATION, engine.state().mode());
        assertFalse(engine.combat().isActive());
        assertEquals(ConsequenceId.SOMETHING_WANDERS_IN, fired(engine).getLast());
    }

    @Test
    @DisplayName("PATROL_ARRIVES spawns and starts combat")
    void patrolArrives() {
        var engine = started(new ScriptedClockDraw(ConsequenceId.PATROL_ARRIVES));
        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.ALERT);
        }

        assertTrue(engine.state().find("skeleton").isPresent());
        assertTrue(engine.combat().isActive());
        assertEquals(Mode.COMBAT, engine.state().mode());
        assertEquals(ConsequenceId.PATROL_ARRIVES, fired(engine).getLast());
    }

    @Test
    @DisplayName("DRAWN_BY_THE_NOISE is dropped from the draw when nobody is elsewhere")
    void drawnByTheNoiseDropsWhenNobodyIsElsewhere() {
        var seen = new java.util.ArrayList<List<ConsequenceId>>();
        ClockDraw capture = options -> {
            seen.add(List.copyOf(options));
            return ConsequenceId.IT_PASSES_BY;
        };
        var engine = started(capture);
        for (int i = 0; i < 6; i++) {
            engine.tickClock(ClockId.ALERT);
        }

        assertFalse(seen.isEmpty());
        assertFalse(seen.getLast().contains(ConsequenceId.DRAWN_BY_THE_NOISE),
                "logging a draw that did nothing is a log that lies: " + seen.getLast());
        assertEquals(ConsequenceId.IT_PASSES_BY, fired(engine).getLast());
        assertTrue(engine.state().find("skeleton").isEmpty());
        assertFalse(engine.combat().isActive());
    }
}
