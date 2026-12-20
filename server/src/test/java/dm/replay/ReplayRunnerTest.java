package dm.replay;

import dm.ai.DmClient;
import dm.ai.ToolDispatcher;
import dm.content.ContentLoader;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedClockDraw;
import dm.engine.ScriptedDiceRoller;
import dm.model.ConsequenceId;
import dm.model.Event;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The point of the whole batch: a session that happened, re-run against the engine, offline.
 *
 * <p>No Venice, no key, no network. The model's decisions are fixed inputs read from the file,
 * so what is under test is the engine's response to them — which means a change that alters how
 * a fight resolves fails here, against a real fight, rather than in play three weeks later.
 */
class ReplayRunnerTest {

    private static final Path SESSION =
            Path.of("src/test/resources/sessions/crypt-fight.jsonl");

    @Test
    void playedTwoDelvesKeepTheWoundAndBothCaches() {
        var file = Path.of("src/test/resources/sessions/two-delves.jsonl");
        var result = ReplayRunner.replay(file);
        assertTrue(result.matched(), result.firstDivergence());

        var log = EventLog.load(file);
        assertEquals(2, log.state().delveNumber());
        assertEquals(2, log.state().loot());
        assertEquals(1, log.state().takenProps().size());
        assertEquals(21, log.state().find("fighter").orElseThrow().hp());
        assertTrue(log.state().find("rat").isEmpty());
        assertEquals(1, log.events().stream().filter(Event.PartySpawned.class::isInstance).count());
        assertEquals(1, log.events().stream().filter(Event.ConsumablesGranted.class::isInstance).count());
        assertEquals(2, log.events().stream().filter(Event.DelveEnded.class::isInstance).count());
        assertEquals(2, log.events().stream().filter(Event.SiteLeft.class::isInstance).count());
    }

    @Test
    void tiledEntranceIsAnArtSampleFromThePreviousSchema() {
        var file = Path.of("src/test/resources/sessions/tiled-entrance.jsonl");
        var error = assertThrows(IllegalStateException.class, () -> ReplayRunner.replay(file));
        assertTrue(error.getMessage().contains("written at schema 10"));
    }

    @Test
    @DisplayName("a recorded fight replays to the same events it produced the first time")
    void recordedSessionReplays() throws Exception {
        var result = ReplayRunner.replay(SESSION);

        assertTrue(result.matched(),
                "divergence at: " + result.firstDivergence());
        assertTrue(result.compared() >= 11,
                "the fixture must cover a skeleton turn, not a one-swing kill; compared="
                        + result.compared());
        String jsonl = Files.readString(SESSION);
        assertTrue(jsonl.contains("\"type\":\"turn_advanced\""),
                "the fixture must contain a turn_advanced");
        assertTrue(jsonl.contains("\"killed\":true"),
                "the fixture must keep a killing blow");
    }

    @Test
    @DisplayName("a fight the skeleton won initiative in replays without a false divergence")
    void skeletonWonInitiativeReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        // livingEntities() is id order: fighter then skeleton. 1+1=2 vs 20+2=22 — skeleton first.
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(1, 20));
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(new CombatSink.Buffer());
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("a fight that lasts past the first swing replays, skeleton turn included")
    void aFightThatLastsPastTheFirstSwingReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        // Fighter init 1, skeleton 20 — skeleton first. Skeleton hits (19) for 4. Fighter hits (14) for 4.
        var engine = new GameEngine(ContentLoader.phaseTwo(), log,
                new ScriptedDiceRoller(1, 20, 19, 4, 14, 4));
        var sink = new CombatSink.Buffer();
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(sink);
        engine.combat().runAutomaticTurns(sink, () -> {});
        engine.combat().attack("fighter", "skeleton", sink);
        writer.close();

        assertTrue(log.events().stream().anyMatch(Event.TurnAdvanced.class::isInstance),
                "setup: the skeleton's turn must advance");
        assertTrue(log.events().stream().anyMatch(e ->
                e instanceof Event.AttackResolved a && a.killed()));

        var result = ReplayRunner.replay(writer.path(), ContentLoader.phaseTwo());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
        assertTrue(result.compared() >= 6, "compared=" + result.compared());
    }

    @Test
    @DisplayName("an asserted fact does not fail replay because of the id the dispatcher minted")
    void anAssertedFactDoesNotFailReplayBecauseOfItsMintedId(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(20));
        engine.start();
        var dispatched = new ToolDispatcher(engine).dispatch(new DmClient.ToolCall(
                "1", "assert_fact",
                "{\"text\":\"The air tastes of old iron.\",\"anchor\":\"ambient\"}"));
        assertTrue(dispatched.ok(), dispatched.message());
        assertTrue(log.events().stream().anyMatch(Event.FactAsserted.class::isInstance));
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("a session that walks between rooms replays into the same rooms")
    void aCrossingReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(10),
                dm.engine.Rooms.authored(content, "crypt", "gallery"));
        engine.start();
        engine.crossExit("door-north");
        engine.crossExit("door-south");
        writer.close();

        assertEquals("crypt", engine.state().roomId(), "setup: back where we started");

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("what you leave in a room is still there when the replay comes back")
    void replayKeepsWhatWasLeftBehind(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(10),
                dm.engine.Rooms.authored(content, "crypt", "gallery"));
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.revealProp("alcove");
        engine.crossExit("door-north");
        engine.crossExit("door-south");
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());

        // The replay's own fold, not the recording engine's: this is the gate's "as you left it"
        // criterion, asserted mechanically before anyone plays it.
        var replayed = EventLog.load(writer.path()).state();
        assertEquals("crypt", replayed.roomId());
        assertEquals("crypt", replayed.find("skeleton").orElseThrow().roomId());
        assertTrue(replayed.revealedHere().contains("alcove"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"session-m2-twenty-turns", "session-m3-traversal",
            "session-m4-delve", "session-m4-extract", "m1/20261213-214515-9529e6b9",
            "m1/20261213-223119-7249ca12", "m1/20261213-225833-5a19c35f",
            "m1/20261213-231059-48068866"})
    @DisplayName("an archived gate session is refused at the current schema, never upgraded")
    void archivedSessionsAreRefused(String name) {
        // Schema 4 renamed the mob kind from goblin to skeleton, which the M2 to M4 logs carry in
        // their entity ids; schema 6 (M5 phase 1) gave entities a stat block, which the M1 gate's
        // played sites do not have. They stay on disk as the evidence their gates cite.
        // emberdelve-dv3 records their replacements.
        var session = Path.of("../docs/evidence/archive/" + name + ".jsonl");

        var thrown = assertThrows(IllegalStateException.class, () -> EventLog.load(session));
        assertTrue(thrown.getMessage().contains("schema"), thrown.getMessage());
        assertTrue(Files.exists(session), "the file stays on disk as historical evidence");
    }

    @Test
    @DisplayName("an ALERT fill that spawns a skeleton replays without double-spawning")
    void alertFillSpawnsSkeletonReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(10),
                Rooms.authored(content, "crypt", "gallery"),
                new ScriptedClockDraw(ConsequenceId.SOMETHING_WANDERS_IN));
        engine.start();
        for (int i = 0; i < 3; i++) {
            engine.crossExit("door-north");
            engine.crossExit("door-south");
        }
        writer.close();

        assertTrue(log.events().stream().anyMatch(e ->
                e instanceof Event.ConsequenceFired f
                        && f.id() == ConsequenceId.SOMETHING_WANDERS_IN));
        assertTrue(log.events().stream().anyMatch(Event.EntitySpawned.class::isInstance));

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("an ALERT fill that starts a fight replays without double-starting combat")
    void alertFillStartsCombatReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(10, 10, 10, 10),
                Rooms.authored(content, "crypt", "gallery"),
                new ScriptedClockDraw(ConsequenceId.PATROL_ARRIVES));
        engine.start();
        for (int i = 0; i < 3; i++) {
            engine.crossExit("door-north");
            engine.crossExit("door-south");
        }
        writer.close();

        assertTrue(log.events().stream().anyMatch(e ->
                e instanceof Event.ConsequenceFired f
                        && f.id() == ConsequenceId.PATROL_ARRIVES));
        assertTrue(log.events().stream().anyMatch(Event.CombatStarted.class::isInstance));

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("running out of recorded dice is loud, not a fresh random roll")
    void exhaustedDiceThrow() {
        var roller = new ReplayDiceRoller(java.util.List.of());
        var thrown = assertThrows(IllegalStateException.class,
                () -> roller.roll(dm.model.RollRequest.initiative("fighter", 2)));
        assertTrue(thrown.getMessage().contains("recorded"));
    }

    @Test
    @DisplayName("the authored site writes its structure at session start, with no prose in it")
    void authoredSiteIsLaidOut() {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(10),
                Rooms.authored(new ContentLoader(), "crypt", "gallery", "chapel", "undercroft",
                        "vault"));
        engine.start();

        var laidOut = log.events().stream()
                .filter(Event.SiteLaidOut.class::isInstance)
                .map(Event.SiteLaidOut.class::cast)
                .toList();
        assertEquals(1, laidOut.size());
        assertEquals(Event.SiteLaidOut.class, log.events().getFirst().getClass(),
                "before the party is spawned or any room dressed");
        var rooms = laidOut.getFirst().rooms();
        assertEquals(java.util.List.of("crypt", "gallery", "chapel", "undercroft", "vault"),
                rooms.stream().map(dm.content.RoomDefinition::roomId).toList());
        assertEquals(dm.model.RoomRole.OBJECTIVE, rooms.get(2).role());
        assertNull(rooms.getFirst().name(), "the name is RoomDressed's");
        assertNull(rooms.getFirst().dmNotes().overview());
        assertTrue(rooms.getFirst().props().stream().allMatch(p -> p.description().isEmpty()));
    }

    @Test
    @DisplayName("replay builds its rooms from the log, not from today's content files")
    void replayReadsRoomsFromTheLog(@TempDir Path dir) throws Exception {
        // A site whose crypt is wider than the file on disk says: a fixture recorded against a
        // room that has since changed must still replay.
        var content = new ContentLoader();
        var crypt = content.room("crypt");
        var wider = new dm.content.RoomDefinition(crypt.roomId(), crypt.name(), crypt.width() + 2,
                crypt.height(), crypt.floorType(), crypt.wallType(), crypt.lighting(),
                crypt.props(), crypt.exits(), crypt.startPositions(), crypt.dmNotes(),
                crypt.fires(), crypt.occupants(), crypt.role());
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(10),
                Rooms.site(0L, java.util.List.of(wider, content.room("gallery"))));
        engine.start();
        engine.moveTo("fighter", 13, 2, new CombatSink.Buffer());
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("a log with no site_laid_out is refused")
    void noSiteIsRefused(@TempDir Path dir) throws Exception {
        var file = dir.resolve("no-site.jsonl");
        Files.writeString(file, "{\"type\":\"session_started\",\"at\":\"2026-12-13T00:00:00Z\","
                + "\"schemaVersion\":" + Event.SCHEMA_VERSION + ",\"seed\":0,"
                + "\"toolModel\":\"none\",\"proseModel\":\"none\"}\n");
        assertThrows(IllegalArgumentException.class, () -> ReplayRunner.replay(file));
    }
}
