package dm.engine;

import dm.content.ContentLoader;
import dm.model.Economy;
import dm.model.Event;
import dm.model.Role;
import dm.model.TurnAction;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 4 (m5c.27): each monster fights by its role. The fighter (Remarkable Athlete, so two
 * initiative dice) stands on (6,5) of the crypt and wins initiative on 20s; every monster here
 * sorts after "fighter".
 */
class MonsterRolesTest {

    private static GameEngine fightWith(EventLog log, String[] kinds, int[][] at,
                                        Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.start();
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter", fighter.x(), fighter.y(), 6, 5,
                0));
        for (int i = 0; i < kinds.length; i++) {
            engine.spawnHostile(kinds[i], at[i][0], at[i][1]);
        }
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId());
        return engine;
    }

    private static void theirTurn(GameEngine engine) {
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
    }

    private static dm.model.Entity find(GameEngine engine, String id) {
        return engine.state().find(id).orElseThrow();
    }

    @Test
    @DisplayName("the roster's roles are the spec's table")
    void table() {
        assertEquals(Role.BRUTE, Role.of("skeleton"));
        assertEquals(Role.BRUTE, Role.of("ogre"));
        assertEquals(Role.SKIRMISHER, Role.of("goblin"));
        assertEquals(Role.CONTROLLER, Role.of("spider"));
        assertEquals(Role.CONTROLLER, Role.of("ghoul"));
        assertEquals(Role.RANGED, Role.of("hobgoblin"));
        assertEquals(Role.SWARM, Role.of("rat"));
        assertEquals(Role.SWARM, Role.of("wolf"));
    }

    @Test
    @DisplayName("a goblin stabs, then Nimble Escapes out of reach with no free swing at it")
    void goblinSkirmishes() {
        var engine = fightWith(new EventLog(), new String[] {"goblin"}, new int[][] {{6, 6}},
                20, 20, 1, 10, 1, 1);
        theirTurn(engine);
        var log = engine.log().events();
        assertTrue(log.stream().anyMatch(e -> e instanceof Event.AttackResolved a
                && a.actorId().equals("goblin")), "it swung");
        assertTrue(log.stream().anyMatch(e -> e instanceof Event.ActionTaken a
                && a.actorId().equals("goblin") && a.action() == TurnAction.DISENGAGE
                && a.economy() == Economy.BONUS_ACTION), "Nimble Escape");
        assertTrue(find(engine, "goblin").distanceTo(find(engine, "fighter")) > 1,
                "it ended out of reach");
        assertFalse(log.stream().anyMatch(e -> e instanceof Event.AttackResolved a
                && a.actorId().equals("fighter")), "no opportunity attack");
    }

    @Test
    @DisplayName("a hobgoblin out of reach keeps its distance and shoots")
    void hobgoblinShoots() {
        var engine = fightWith(new EventLog(), new String[] {"hobgoblin"},
                new int[][] {{6, 2}}, 20, 20, 1, 10, 1, 1);
        theirTurn(engine);
        assertTrue(engine.log().events().stream().anyMatch(e -> e instanceof Event.AttackResolved a
                && a.actorId().equals("hobgoblin") && a.ranged()), "a bow shot");
        assertTrue(find(engine, "hobgoblin").distanceTo(find(engine, "fighter")) >= 3,
                "it did not walk up to the sword");
    }

    @Test
    @DisplayName("a hobgoblin beside its foe uses the sword rather than walk off")
    void hobgoblinInReachSwings() {
        var engine = fightWith(new EventLog(), new String[] {"hobgoblin"},
                new int[][] {{6, 6}}, 20, 20, 1, 10, 1, 1);
        theirTurn(engine);
        assertTrue(engine.log().events().stream().anyMatch(e -> e instanceof Event.AttackResolved a
                && a.actorId().equals("hobgoblin") && !a.ranged()), "a melee swing");
        assertEquals(1, find(engine, "hobgoblin").distanceTo(find(engine, "fighter")));
    }

    @Test
    @DisplayName("two rats close on one hero from different sides")
    void ratsSurround() {
        var engine = fightWith(new EventLog(), new String[] {"rat", "rat"},
                new int[][] {{5, 2}, {6, 2}}, 20, 20, 2, 1, 1, 1, 1, 1);
        theirTurn(engine);
        var hero = find(engine, "fighter");
        var rats = engine.state().entitiesHere().stream()
                .filter(e -> e.kind().equals("rat")).toList();
        assertEquals(2, rats.size());
        for (var rat : rats) {
            assertTrue(rat.isAdjacentTo(hero), rat.id() + " reached the hero");
        }
        assertFalse(rats.get(0).isAdjacentTo(rats.get(1)), "they did not queue side by side");
    }

    @Test
    @DisplayName("a skirmish and a volley replay identically")
    void rolesReplay(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fightWith(log, new String[] {"goblin", "hobgoblin"},
                new int[][] {{6, 6}, {6, 2}}, 20, 20, 1, 1, 10, 1, 1);
        theirTurn(engine);
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
