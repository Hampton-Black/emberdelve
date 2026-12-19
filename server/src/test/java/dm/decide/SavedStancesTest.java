package dm.decide;

import dm.model.Event;
import dm.model.Stance;
import dm.model.StanceChoice;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Saved rounds asked again: the board must be the one the saved call was made on. */
class SavedStancesTest {

    @Test
    @DisplayName("a saved round asks exactly what play asked, not what the board became later")
    void sameQuestionAsInPlay() {
        var log = new EventLog();
        var engine = StanceQuestionsTest.twoSkeletons(log);
        var inPlay = StanceQuestions.request(engine.state(), engine.combat().view()).orElseThrow();
        var id = StanceQuestionsTest.hostileIds(engine).getFirst();
        log.append(new Event.StanceSet(Instant.now(), 1,
                List.of(new StanceChoice(id, Stance.HOLD, "")), true));
        var m = engine.state().find(id).orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), id, m.x(), m.y(), 6, 6, 0));

        var rounds = SavedStances.rounds("s", log.events());
        assertEquals(1, rounds.size());
        assertEquals(inPlay.toJson("m"), rounds.getFirst().asked().toJson("m"));
    }

    @Test
    @DisplayName("a pick under the floor reads as press; a monster nobody named pressed")
    void floors() {
        var log = new EventLog();
        var engine = StanceQuestionsTest.twoSkeletons(log);
        var id = StanceQuestionsTest.hostileIds(engine).getFirst();
        log.append(new Event.StanceSet(Instant.now(), 1,
                List.of(new StanceChoice(id, Stance.HOLD, "")), true));
        var round = SavedStances.rounds("s", log.events()).getFirst();
        var decision = ScriptedDecisionClient.everyChoice("flee", 0.3).decide(round.asked());

        var picks = SavedStances.picks(round, decision);
        assertEquals(List.of("hold", "press"), picks.stream().map(SavedStances.Pick::played)
                .toList());
        assertEquals("flee", picks.getFirst().jevAt(0.2));
        assertEquals("press", picks.getFirst().jevAt(0.5));
    }
}
