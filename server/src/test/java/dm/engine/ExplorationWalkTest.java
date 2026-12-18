package dm.engine;

import dm.content.ContentLoader;
import dm.model.Diff;
import dm.model.Event;
import dm.model.Square;
import dm.state.EventLog;
import dm.wire.Json;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ExplorationWalkTest {
    @Test
    void speedChangesPresentationAndAnOpenDiagonalHasNoTurns() {
        var a = new Square(0, 0);
        var b = new Square(3, 4);
        var walk = ExplorationWalk.describe(30, a, b, 8, 8, Set.of());
        assertEquals(1.0, walk.secondsPerUnit());
        assertTrue(walk.via().isEmpty());
        assertEquals(0.5, ExplorationWalk.describe(60, a, b, 8, 8, Set.of()).secondsPerUnit());
        assertEquals(1.5, ExplorationWalk.describe(20, a, b, 8, 8, Set.of()).secondsPerUnit());
        assertTrue(ExplorationWalk.describe(30, a, a, 8, 8, Set.of()).via().isEmpty());
    }

    @Test
    void aPillarForcesADetourWithoutAddingAnyMovementRule() {
        var start = new Square(0, 1);
        var goal = new Square(4, 1);
        var wall = new Square(2, 1);
        var turns = ExplorationWalk.describe(30, start, goal, 5, 3, Set.of(wall)).via();
        assertFalse(turns.isEmpty());
        assertFalse(turns.contains(wall));
        assertTrue(turns.stream().anyMatch(p -> p.y() != 1));
        assertTrue(ExplorationWalk.describe(30, start, goal, 5, 3,
                Set.of(wall, new Square(2, 0), new Square(2, 2))).via().isEmpty());
    }

    @Test
    void displayedPositionOnlyAffectsTheAnimation() {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new RandomDiceRoller());
        engine.start();
        var hero = engine.state().find("fighter").orElseThrow();
        var sink = new CombatSink.Buffer();
        engine.moveTo(hero.id(), 2, 3, sink, Optional.of(new Square(2, 2)));
        var diff = assertInstanceOf(Diff.EntityMoved.class, sink.collectedDiffs().getFirst());
        assertEquals(hero.x(), diff.fromX());
        assertEquals(hero.y(), diff.fromY());
        assertEquals(List.of(), diff.walk().via());
        assertEquals(3, engine.state().find(hero.id()).orElseThrow().y());
        assertEquals(1., Json.MAPPER.valueToTree(diff).path("walk").path("secondsPerUnit").asDouble());
        var combat = new Diff.EntityMoved(hero.id(), 1, 1, 2, 2);
        assertFalse(Json.MAPPER.valueToTree(combat).has("walk"));
        var event = assertInstanceOf(Event.EntityMoved.class, log.events().getLast());
        assertEquals(0, event.movementSpent());
        assertEquals(hero.x(), event.fromX());
    }
}
