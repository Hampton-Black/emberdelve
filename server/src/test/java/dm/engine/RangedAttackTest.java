package dm.engine;

import dm.content.ContentLoader;
import dm.model.Advantage;
import dm.model.CombatStats;
import dm.model.CombatVerb;
import dm.model.EffectDuration;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.RangedAttack;
import dm.model.Square;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 3a (m5c.19): ranged attacks and line of sight. The rogue's shortbow (80/320 ft) in the
 * crypt, whose west pillar stands on (3,4).
 */
class RangedAttackTest {

    private static GameEngine fight(EventLog log, int rx, int ry, int sx, int sy,
                                    Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.usePregen("rogue");
        engine.start();
        engine.spawnSkeleton(sx, sy);
        var rogue = engine.state().find("rogue").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "rogue", rogue.x(), rogue.y(), rx, ry, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("rogue", engine.combat().activeId());
        return engine;
    }

    private static GameEngine fight(int rx, int ry, int sx, int sy, Integer... faces) {
        return fight(new EventLog(), rx, ry, sx, sy, faces);
    }

    private static Event.AttackResolved lastAttack(GameEngine engine) {
        return engine.log().events().stream().filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast).reduce((a, b) -> b).orElseThrow();
    }

    @Test
    @DisplayName("a foe across the room is a ranged target, not a melee one")
    void shootAcrossTheRoom() {
        // Initiative 20, 1; the shot 15 hits AC 12; shortbow 2 + DEX 3.
        var engine = fight(6, 1, 6, 6, 20, 1, 15, 2);
        var view = engine.combat().view();
        assertTrue(view.legalTargets().isEmpty());
        assertEquals(java.util.List.of("skeleton"), view.rangedTargets());
        assertTrue(view.actions().contains(CombatVerb.SHOOT));
        assertFalse(view.actions().contains(CombatVerb.ATTACK));

        var sink = new CombatSink.Buffer();
        engine.combat().shoot("rogue", "skeleton", sink);
        var attack = lastAttack(engine);
        assertTrue(attack.ranged());
        assertEquals(Advantage.NORMAL, attack.attack().request().advantage());
        assertEquals(5, attack.damageDealt());
        assertTrue(sink.collectedBeats().getFirst().startsWith("You shoot Vessk for 5 damage."),
                sink.collectedBeats().toString());
        assertTrue(engine.combat().has("rogue", EffectKind.VEXING), "the shortbow vexes too");
    }

    @Test
    @DisplayName("a pillar between the two blocks the shot")
    void pillarBlocks() {
        var engine = fight(3, 1, 3, 7, 20, 1);
        assertTrue(engine.combat().view().rangedTargets().isEmpty());
        assertFalse(engine.combat().view().actions().contains(CombatVerb.SHOOT));
        assertThrows(IllegalArgumentException.class,
                () -> engine.combat().shoot("rogue", "skeleton", new CombatSink.Buffer()));
    }

    @Test
    @DisplayName("shooting with a hostile beside you has disadvantage")
    void pressedShotHasDisadvantage() {
        var engine = fight(6, 5, 6, 6, 20, 1, 15, 3, 2);
        assertTrue(engine.combat().view().rangedTargets().contains("skeleton"),
                "allowed, at a cost");
        engine.combat().shoot("rogue", "skeleton", new CombatSink.Buffer());
        assertEquals(Advantage.DISADVANTAGE, lastAttack(engine).attack().request().advantage());
    }

    @Test
    @DisplayName("a prone creature is easier to hit beside it and harder from afar")
    void proneIsRangeAware() {
        var log = new EventLog();
        var engine = fight(log, 6, 1, 6, 6, 20, 1);
        log.append(new Event.EffectApplied(Instant.now(), new dm.model.ActiveEffect("effect-x",
                "rogue", "skeleton", EffectKind.PRONE, EffectDuration.UNTIL_REMOVED,
                Optional.empty(), 0, Optional.empty())));
        var rogue = engine.state().find("rogue").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(Advantage.DISADVANTAGE, engine.combat().rangedAdvantage(rogue, skeleton));
        var beside = rogue.movedTo(6, 5);
        assertEquals(Advantage.ADVANTAGE, engine.combat().advantageFor(beside, skeleton));
    }

    @Test
    @DisplayName("beyond normal range the shot has disadvantage; beyond long range it is not offered")
    void rangeBands() {
        var log = new EventLog();
        var engine = fight(log, 6, 1, 6, 6, 20, 1);
        var rogue = engine.state().find("rogue").orElseThrow();
        var s = rogue.stats();
        var shortRanged = new CombatStats(s.abilities(), s.proficiency(), s.saveProficiencies(),
                s.damageType(), s.defenses(), s.onHit(), s.conditionImmunities(), s.features(),
                s.mastery(), Optional.of(new RangedAttack("sling", "1d4",
                        dm.model.DamageType.BLUDGEONING, 5, 3, 2, 6, Optional.empty())));
        log.append(new Event.EntitySpawned(Instant.now(), rogue.withStats(shortRanged)));
        var near = engine.state().find("rogue").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(Advantage.DISADVANTAGE, engine.combat().rangedAdvantage(near, skeleton),
                "5 squares is past normal range 2");
        assertTrue(engine.combat().view().rangedTargets().contains("skeleton"), "inside long 6");

        var longer = new CombatStats(s.abilities(), s.proficiency(), s.saveProficiencies(),
                s.damageType(), s.defenses(), s.onHit(), s.conditionImmunities(), s.features(),
                s.mastery(), Optional.of(new RangedAttack("sling", "1d4",
                        dm.model.DamageType.BLUDGEONING, 5, 3, 2, 4, Optional.empty())));
        log.append(new Event.EntitySpawned(Instant.now(), rogue.withStats(longer)));
        assertTrue(engine.combat().view().rangedTargets().isEmpty(), "past long range 4");
    }

    @Test
    @DisplayName("the fighter carries no ranged weapon")
    void fighterHasNoBow() {
        var engine = new GameEngine(new ContentLoader(), new EventLog(),
                new ScriptedDiceRoller(20, 20, 1));
        engine.start();
        engine.spawnSkeleton(6, 6);
        engine.combat().start(new CombatSink.Buffer());
        assertTrue(engine.combat().view().rangedTargets().isEmpty());
    }

    @Test
    @DisplayName("a shot replays as a shot")
    void shotReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fight(log, 6, 1, 6, 6, 20, 1, 15, 2);
        engine.combat().shoot("rogue", "skeleton", new CombatSink.Buffer());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    // ---- The line itself ----

    private static boolean clear(int x0, int y0, int x1, int y1, Set<Square> walls) {
        return LineOfSight.clear(new Square(x0, y0), new Square(x1, y1),
                (x, y) -> walls.contains(new Square(x, y)));
    }

    @Test
    @DisplayName("line of sight: a blocker on the line stops it, one beside the line does not")
    void lineThroughAndBeside() {
        assertFalse(clear(0, 0, 4, 0, Set.of(new Square(2, 0))));
        assertTrue(clear(0, 0, 4, 0, Set.of(new Square(2, 1))));
        assertFalse(clear(0, 0, 4, 2, Set.of(new Square(2, 1))), "the line runs through (2,1)");
        assertTrue(clear(0, 0, 0, 0, Set.of()));
        assertTrue(clear(0, 0, 1, 1, Set.of()), "adjacent is always in sight");
    }

    @Test
    @DisplayName("line of sight: a corner is a gap unless both squares beside it block")
    void corners() {
        assertTrue(clear(0, 0, 2, 2, Set.of(new Square(1, 0))), "one side of the corner");
        assertTrue(clear(0, 0, 2, 2, Set.of(new Square(0, 1))));
        assertFalse(clear(0, 0, 2, 2, Set.of(new Square(1, 1))), "straight through the middle");
        assertFalse(clear(0, 0, 1, 1, Set.of(new Square(1, 0), new Square(0, 1))),
                "both sides of the corner close it");
        assertTrue(clear(3, 3, 0, 0, Set.of(new Square(2, 3))), "symmetric");
    }

    @Test
    void steadyAimCancelsBothProneAndAdjacentDisadvantage() {
        var log = new EventLog();
        var engine = fight(log, 6, 5, 6, 6, 20, 1, 14, 1);
        log.append(new Event.EffectApplied(Instant.now(), new dm.model.ActiveEffect("effect-x",
                "skeleton", "rogue", EffectKind.PRONE, EffectDuration.UNTIL_REMOVED,
                Optional.empty(), 0, Optional.empty())));
        var sink = new CombatSink.Buffer();
        engine.combat().steadyAim("rogue", sink);
        engine.combat().shoot("rogue", "skeleton", sink);
        assertEquals(Advantage.NORMAL, lastAttack(engine).attack().request().advantage());
    }
}
