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
    @DisplayName("a recorded fight replays to the same events it produced the first time")
    void recordedSessionReplays() throws Exception {
        var result = ReplayRunner.replay(SESSION);

        assertTrue(result.matched(),
                "divergence at: " + result.firstDivergence());
        assertTrue(result.compared() >= 11,
                "the fixture must cover a goblin turn, not a one-swing kill; compared="
                        + result.compared());
        String jsonl = Files.readString(SESSION);
        assertTrue(jsonl.contains("\"type\":\"turn_advanced\""),
                "the fixture must contain a turn_advanced");
        assertTrue(jsonl.contains("\"killed\":true"),
                "the fixture must keep a killing blow");
    }

    @Test
    @DisplayName("a fight the goblin won initiative in replays without a false divergence")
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
    @DisplayName("a fight that lasts past the first swing replays, goblin turn included")
    void aFightThatLastsPastTheFirstSwingReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, "none", "none"));
        // Fighter init 1, skeleton 20 — skeleton first. Skeleton hits (19) for 4. Fighter hits (14) for 4.
        var engine = new GameEngine(new ContentLoader(), log,
                new ScriptedDiceRoller(1, 20, 19, 4, 14, 4));
        var sink = new CombatSink.Buffer();
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(sink);
        engine.combat().runAutomaticTurns(sink, () -> {});
        engine.combat().attack("fighter", "goblin", sink);
        writer.close();

        assertTrue(log.events().stream().anyMatch(Event.TurnAdvanced.class::isInstance),
                "setup: the goblin's turn must advance");
        assertTrue(log.events().stream().anyMatch(e ->
                e instanceof Event.AttackResolved a && a.killed()));

        var result = ReplayRunner.replay(writer.path());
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
        assertEquals("crypt", replayed.find("goblin").orElseThrow().roomId());
        assertTrue(replayed.revealedHere().contains("alcove"));
    }

    @Test
    @DisplayName("the M4 gate session replays identically up to the torch taking the gallery's sconces")
    void theM4GateSessionReplays() throws Exception {
        var session = Path.of("../docs/evidence/session-m4-delve.jsonl");

        var result = ReplayRunner.replay(session);

        // emberdelve-4f9, widened in play on 2026-12-13: a dead torch now darkens the room it dies
        // in whether or not that room has a fires object. This session's torch died in the DIM
        // gallery, which kept its sconces under the old rule. Everything before must still match,
        // and the divergence must be exactly that event. emberdelve-dv3 replaces this guard.
        assertFalse(result.matched(), "the session predates the widened emberdelve-4f9");
        assertEquals(89, result.compared(), result.firstDivergence());
        assertTrue(result.firstDivergence().contains("produced RoomLightingChanged")
                        && result.firstDivergence().contains("roomId=gallery, from=DIM, to=DARK"),
                result.firstDivergence());
        String jsonl = Files.readString(session);
        assertTrue(jsonl.contains("\"objective_taken\""),
                "the gate session took the reliquary");
        assertTrue(jsonl.contains("\"PARTY_LOST\""),
                "the gate session lost the delve");
    }

    @Test
    @DisplayName("the M4 extract session replays identically up to the torch taking the crypt's fires")
    void theM4ExtractSessionReplays() throws Exception {
        var session = Path.of("../docs/evidence/session-m4-extract.jsonl");

        var result = ReplayRunner.replay(session);

        // emberdelve-4f9 changed the rule this session was played under, on the strength of this
        // session: LIGHT_OUT now takes the crypt's braziers dark at once, where in play they went
        // dark on the ALERT fill that came after. Everything before that must still match,
        // and the divergence must be exactly that event and nothing else. A new extract session
        // played under the new rule replaces this one; until then this is the guard.
        assertFalse(result.matched(), "the session predates emberdelve-4f9");
        assertEquals(68, result.compared(), result.firstDivergence());
        assertTrue(result.firstDivergence().contains(
                        "produced RoomLightingChanged") && result.firstDivergence().contains(
                        "roomId=crypt, from=BRAZIERLIT, to=DARK"),
                result.firstDivergence());
        String jsonl = Files.readString(session);
        assertTrue(jsonl.contains("\"objective_taken\""),
                "the extract session took the reliquary");
        assertTrue(jsonl.contains("\"EXTRACTED_WITH_OBJECTIVE\""),
                "the extract session left with it");
    }

    @Test
    @DisplayName("the M3 gate session is refused at schema 3, never upgraded")
    void theM3GateSessionIsRefusedAtSchema3() {
        var session = Path.of("../docs/evidence/session-m3-traversal.jsonl");

        var thrown = assertThrows(IllegalStateException.class, () -> EventLog.load(session));
        assertTrue(thrown.getMessage().contains("schema"), thrown.getMessage());
        assertTrue(Files.exists(session), "the file stays on disk as historical evidence");
    }

    @Test
    @DisplayName("an ALERT fill that spawns a goblin replays without double-spawning")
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
}
