package dm.engine;

import dm.content.ContentLoader;
import dm.model.Diff;
import dm.model.Event;
import dm.model.Square;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 0: every action is declare → windows → resolve, and every window is opened. M5 spec
 * §9a. Phase 1 answers the leaves-reach window; {@link CombatPhaseOneTest} covers that. That the seam changes no number is proved
 * elsewhere — by the whole suite and its four replays passing unchanged.
 *
 * <p>Fighter at (6,5) beside the skeleton at (6,6), the crypt's lid square. Initiative 20 / 1 puts
 * the fighter first.
 */
class CombatSeamTest {

    private record Fixture(GameEngine engine, EventLog log, List<Window> opened) {
        CombatEngine combat() {
            return engine.combat();
        }
    }

    private static Fixture fighterBesideSkeleton(Integer... faces) {
        var log = new EventLog();
        var engine = new GameEngine(ContentLoader.phaseTwo(), log, new ScriptedDiceRoller(faces));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        var opened = new ArrayList<Window>();
        engine.combat().onWindow(opened::add);
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId(), "the script should put the fighter first");
        return new Fixture(engine, log, opened);
    }

    private static Event.AttackResolved lastAttack(EventLog log) {
        return log.events().stream()
                .filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast)
                .reduce((first, second) -> second)
                .orElseThrow();
    }

    @Test
    @DisplayName("a hit opens the attack-rolled window, then the damage-landing window")
    void hitOpensBothWindowsInOrder() {
        // attack 14 (+5 = 19 vs AC 12), damage 1 (+3 = 4): a hit that leaves the skeleton standing.
        var fixture = fighterBesideSkeleton(20, 1, 14, 1);

        fixture.combat().attack("fighter", "skeleton", new CombatSink.Buffer());

        var attack = lastAttack(fixture.log());
        assertEquals(List.of(
                new Window.AttackRolled("fighter", "skeleton", attack.attack()),
                new Window.DamageLanding("fighter", "skeleton", attack.damage().orElseThrow())),
                fixture.opened());
        assertFalse(attack.killed());
    }

    @Test
    @DisplayName("a miss opens only the attack-rolled window: no damage is rolled to land")
    void missOpensOnlyTheRollWindow() {
        // attack 2 (+5 = 7 vs AC 12).
        var fixture = fighterBesideSkeleton(20, 1, 2);

        fixture.combat().attack("fighter", "skeleton", new CombatSink.Buffer());

        assertEquals(List.of(new Window.AttackRolled("fighter", "skeleton",
                lastAttack(fixture.log()).attack())), fixture.opened());
    }

    @Test
    @DisplayName("a killing blow still opens both windows, and the kill is still one event")
    void killOpensBothWindows() {
        // attack 14, damage 4 (+3 = 7 against 6 hp).
        var fixture = fighterBesideSkeleton(20, 1, 14, 4);

        fixture.combat().attack("fighter", "skeleton", new CombatSink.Buffer());

        assertEquals(2, fixture.opened().size());
        assertInstanceOf(Window.AttackRolled.class, fixture.opened().get(0));
        assertInstanceOf(Window.DamageLanding.class, fixture.opened().get(1));
        assertEquals(1, fixture.log().events().stream()
                .filter(Event.AttackResolved.class::isInstance).count());
        assertTrue(lastAttack(fixture.log()).killed());
    }

    @Test
    @DisplayName("a move that steps out of a foe's reach opens leaves-reach once, on that step")
    void movingAwayOpensLeavesReach() {
        // Phase 1: the skeleton answers with an opportunity attack. 2 (+3 = 5 vs AC 16) misses.
        var fixture = fighterBesideSkeleton(20, 1, 2);

        var sink = new CombatSink.Buffer();
        fixture.combat().moveTo("fighter", 6, 2, sink);

        var leaves = fixture.opened().stream()
                .filter(Window.LeavesReach.class::isInstance)
                .map(Window.LeavesReach.class::cast)
                .toList();
        assertEquals(1, leaves.size());
        var window = leaves.getFirst();
        assertEquals("fighter", window.moverId());
        assertEquals("skeleton", window.reactorId());
        assertEquals(new Square(6, 5), window.from());
        assertEquals(2, Math.max(Math.abs(window.to().x() - 6), Math.abs(window.to().y() - 6)),
                "the first step out of reach lands two squares from the skeleton");
        // The reach was left from the start square, so the run is the opportunity attack and
        // then the whole move, which still resolves where it was declared.
        var events = fixture.log().events();
        var swing = (Event.AttackResolved) events.get(events.size() - 2);
        assertEquals(dm.model.Economy.REACTION, swing.economy());
        var moved = (Event.EntityMoved) events.getLast();
        assertEquals(new Square(6, 2), new Square(moved.x(), moved.y()));
        assertEquals(3, moved.movementSpent());
        var travel = sink.collectedDiffs().stream().filter(Diff.EntityMoved.class::isInstance)
                .map(Diff.EntityMoved.class::cast).findFirst().orElseThrow();
        assertEquals(1.0, travel.walk().secondsPerUnit());
        assertEquals(2, travel.walk().via().size());
        assertEquals(window.to(), travel.walk().via().getFirst());
    }

    @Test
    void monsterMovementIncludesItsPathAndPaceBeforeTheAttack() {
        var log = new EventLog();
        var engine = new GameEngine(ContentLoader.phaseTwo(), log, new ScriptedDiceRoller(1, 20, 2));
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(new CombatSink.Buffer());
        var sink = new CombatSink.Buffer();
        engine.combat().runAutomaticTurns(sink, () -> {});
        var move = sink.collectedDiffs().stream().filter(Diff.EntityMoved.class::isInstance)
                .map(Diff.EntityMoved.class::cast).findFirst().orElseThrow();
        assertEquals("skeleton", move.entityId());
        assertEquals(1.0, move.walk().secondsPerUnit());
        assertTrue(move.walk().via().size() >= 2);
        var here = new Square(move.fromX(), move.fromY());
        var steps = new ArrayList<>(move.walk().via());
        steps.add(new Square(move.x(), move.y()));
        for (var square : steps) {
            assertEquals(1, Math.max(Math.abs(here.x() - square.x()), Math.abs(here.y() - square.y())));
            here = square;
        }
        assertEquals("skeleton", lastAttack(log).actorId());
    }

    @Test
    @DisplayName("a move that stays in reach, or closes, opens no window")
    void stayingInReachOpensNothing() {
        var fixture = fighterBesideSkeleton(20, 1);

        fixture.combat().moveTo("fighter", 5, 5, new CombatSink.Buffer());

        assertEquals(List.of(), fixture.opened());
    }

    @Test
    @DisplayName("the skeleton's own turn walks through the same seam")
    void skeletonTurnUsesTheSeam() {
        // Skeleton first (1 / 20). It starts adjacent, so it swings without moving: attack 2 misses.
        var log = new EventLog();
        var engine = new GameEngine(ContentLoader.phaseTwo(), log, new ScriptedDiceRoller(1, 20, 2));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        var opened = new ArrayList<Window>();
        engine.combat().onWindow(opened::add);
        engine.combat().start(new CombatSink.Buffer());

        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });

        assertEquals(1, opened.size());
        var window = assertInstanceOf(Window.AttackRolled.class, opened.getFirst());
        assertEquals("skeleton", window.actorId());
        assertEquals("fighter", window.targetId());
    }

    @Test
    @DisplayName("an illegal move is refused before any window opens, in the same words as before")
    void declareRefusesBeforeWindows() {
        var fixture = fighterBesideSkeleton(20, 1);

        var refused = assertThrows(IllegalArgumentException.class, () ->
                fixture.combat().moveTo("fighter", 6, 5, new CombatSink.Buffer()));
        assertEquals("Roderick cannot reach (6,5) this turn", refused.getMessage());
        assertEquals(List.of(), fixture.opened());
    }
}
