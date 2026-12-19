package dm.decide;

import dm.engine.CombatSink;
import dm.model.Event;
import dm.model.Phase;
import dm.model.Stance;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** The stance pass on a decision model: played, logged, replayed, and missed safely. */
class JevStancesTest {

    private static final Duration DEADLINE = Duration.ofMillis(1500);

    @Test
    @DisplayName("confident picks are played and the call is logged with every confidence")
    void picksPlayed() {
        var engine = StanceQuestionsTest.twoSkeletons(new EventLog());
        var jev = new JevStances(ScriptedDecisionClient.everyChoice("hold", 0.8), 0.5);
        var chosen = jev.choose(engine, DEADLINE).orElseThrow();
        assertEquals(2, chosen.size());
        assertTrue(chosen.stream().allMatch(c -> c.stance() == Stance.HOLD));

        var logged = engine.log().events().stream().filter(Event.ToolCallIssued.class::isInstance)
                .map(Event.ToolCallIssued.class::cast).reduce((a, b) -> b).orElseThrow();
        assertEquals(Phase.STANCE, logged.phase());
        assertEquals(JevStances.LOGGED_NAME, logged.name());
        assertTrue(logged.accepted());
        assertTrue(logged.argumentsJson().contains("\"confidence\":0.8"), logged.argumentsJson());
        assertTrue(logged.message().contains("2 of 2 picked"), logged.message());
    }

    @Test
    @DisplayName("every pick under the floor is a miss: monsters play their roles")
    void allWeak() {
        var engine = StanceQuestionsTest.twoSkeletons(new EventLog());
        var jev = new JevStances(ScriptedDecisionClient.everyChoice("flee", 0.2), 0.5);
        assertTrue(jev.choose(engine, DEADLINE).isEmpty());
    }

    @Test
    @DisplayName("a late answer misses the deadline, and a failed call is a miss, not a crash")
    void missesSafely() {
        var engine = StanceQuestionsTest.twoSkeletons(new EventLog());
        var slow = new ScriptedDecisionClient(r -> "{}", 400);
        var outcome = new JevStances(slow, 0.5).chooseDetailed(engine, Duration.ofMillis(50))
                .orElseThrow();
        assertEquals("deadline", outcome.miss());
        assertTrue(outcome.played().isEmpty());

        var broken = new ScriptedDecisionClient(r -> {
            throw new DecisionClient.DecisionFailed("jev answered 500: boom");
        }, 0);
        var failed = new JevStances(broken, 0.5).chooseDetailed(engine, DEADLINE).orElseThrow();
        assertTrue(failed.miss().contains("boom"), failed.miss());
        assertFalse(engine.log().events().stream().anyMatch(Event.ToolCallIssued.class::isInstance),
                "a miss logs no call; the StanceSet the caller records says defaults were played");
    }

    @Test
    @DisplayName("a round played on Jev's picks replays identically, Jev never asked")
    void replays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = StanceQuestionsTest.twoSkeletons(log);
        var jev = new JevStances(ScriptedDecisionClient.everyChoice("hold", 0.9), 0.5);
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        var chosen = jev.choose(engine, DEADLINE);
        engine.combat().setStances(chosen.orElseThrow(), true);
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
