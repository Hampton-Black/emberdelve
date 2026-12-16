package dm.engine;

import dm.content.ContentLoader;
import dm.model.Advantage;
import dm.model.DamageType;
import dm.model.Defense;
import dm.model.EffectDuration;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.Feature;
import dm.model.Outcome;
import dm.model.TurnAction;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 3a (m5c.20): the SRD skeleton and the humanoid roster, transcribed from SRD 5.2.1, with
 * the traits the engine reads. The fighter stands on (6,5); a monster spawns beside it on (6,6).
 */
class MonsterRosterTest {

    private static GameEngine fightWith(EventLog log, String kind, Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.start();
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter", fighter.x(), fighter.y(), 6, 5,
                0));
        engine.spawnHostile(kind, 6, 6);
        engine.combat().start(new CombatSink.Buffer());
        return engine;
    }

    private static GameEngine fightWith(String kind, Integer... faces) {
        return fightWith(new EventLog(), kind, faces);
    }

    private static Event.AttackResolved lastAttack(GameEngine engine) {
        return engine.log().events().stream().filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast).reduce((a, b) -> b).orElseThrow();
    }

    @Test
    @DisplayName("the stat blocks are the SRD's")
    void statBlocks() {
        var content = new ContentLoader();
        var skeleton = content.entity("skeleton");
        assertEquals(14, skeleton.ac());
        assertEquals(13, skeleton.maxHp());
        assertEquals(5, skeleton.attackBonus());
        assertEquals("1d6", skeleton.damageDice());
        assertEquals(3, skeleton.damageBonus());
        assertEquals(Defense.VULNERABLE, skeleton.defenses().get(DamageType.BLUDGEONING));
        assertTrue(skeleton.conditionImmunities().contains(EffectKind.POISONED));
        assertEquals(64, skeleton.stats().ranged().orElseThrow().longSquares(),
                "a shortbow: 320 ft");

        var zombie = content.entity("zombie");
        assertEquals(8, zombie.ac());
        assertEquals(15, zombie.maxHp());
        assertEquals(20, zombie.speedFeet());
        assertEquals(0, zombie.stats().saveModifier(dm.model.Ability.WIS), "-2, proficient");
        assertTrue(zombie.stats().has(Feature.UNDEAD_FORTITUDE));

        var goblin = content.entity("goblin");
        assertEquals(15, goblin.ac());
        assertEquals(10, goblin.maxHp());
        assertTrue(goblin.stats().has(Feature.NIMBLE_ESCAPE));

        var hobgoblin = content.entity("hobgoblin");
        assertEquals(18, hobgoblin.ac());
        assertEquals(11, hobgoblin.maxHp());
        assertEquals("2d10", hobgoblin.damageDice());
        assertTrue(hobgoblin.stats().has(Feature.PACK_TACTICS));

        var ogre = content.entity("ogre");
        assertEquals(11, ogre.ac());
        assertEquals(68, ogre.maxHp());
        assertEquals(6, ogre.attackBonus());
        assertEquals("2d8", ogre.damageDice());
        assertEquals(40, ogre.speedFeet());
    }

    @Test
    @DisplayName("Undead Fortitude: a zombie dropped to 0 saves to stand at 1, and replays")
    void undeadFortitudeHolds(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        // Initiative 20/20, 1. Hit 15, 8: 11 of 15. Topple: CON 20 resists.
        // Action Surge; hit 15, 8: 11 more, lethal. Fortitude DC 16: 15 + CON 3 = 18 holds.
        // Topple again: 20 resists.
        var engine = fightWith(log, "zombie", 20, 20, 1, 15, 8, 20, 15, 8, 15, 20);
        var sink = new CombatSink.Buffer();
        engine.combat().attack("fighter", "zombie", sink);
        engine.combat().actionSurge("fighter", sink);
        engine.combat().attack("fighter", "zombie", sink);

        var attack = lastAttack(engine);
        var save = attack.fortitude().orElseThrow();
        assertEquals(16, save.request().dc().orElseThrow(), "DC 5 + the 11 it took");
        assertEquals(Outcome.SUCCESS, save.outcome());
        assertFalse(attack.killed());
        assertEquals(1, engine.state().find("zombie").orElseThrow().hp());
        assertTrue(sink.collectedBeats().stream()
                        .anyMatch(b -> b.contains("should have fallen, and does not")),
                sink.collectedBeats().toString());

        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("Undead Fortitude: a failed save, or a critical hit, puts the zombie down")
    void undeadFortitudeFails() {
        var failed = fightWith("zombie", 20, 20, 1, 15, 8, 20, 15, 8, 2);
        failed.combat().attack("fighter", "zombie", new CombatSink.Buffer());
        failed.combat().actionSurge("fighter", new CombatSink.Buffer());
        failed.combat().attack("fighter", "zombie", new CombatSink.Buffer());
        assertTrue(lastAttack(failed).killed());

        // A natural 20 on the second swing: no save at all.
        var crit = fightWith("zombie", 20, 20, 1, 15, 8, 20, 20, 8, 8);
        crit.combat().attack("fighter", "zombie", new CombatSink.Buffer());
        crit.combat().actionSurge("fighter", new CombatSink.Buffer());
        crit.combat().attack("fighter", "zombie", new CombatSink.Buffer());
        assertTrue(lastAttack(crit).fortitude().isEmpty());
        assertTrue(lastAttack(crit).killed());
    }

    @Test
    @DisplayName("Pack Tactics: advantage while an ally stands beside the target")
    void packTactics() {
        var engine = fightWith("hobgoblin", 20, 20, 1);
        var hobgoblin = engine.state().find("hobgoblin").orElseThrow();
        var fighter = engine.state().find("fighter").orElseThrow();
        assertEquals(Advantage.NORMAL, engine.combat().advantageFor(hobgoblin, fighter));
        engine.spawnHostile("skeleton", 5, 5);
        assertEquals(Advantage.ADVANTAGE, engine.combat().advantageFor(hobgoblin, fighter));
    }

    @Test
    @DisplayName("a goblin's hit with advantage adds a d4")
    void goblinAdvantageDie() {
        // Initiative 1/1 and 20: the goblin first. The fighter is prone: advantage 15/15 hits
        // AC 17 at +4; 3 + 2 on the scimitar and 4 on the d4.
        var log = new EventLog();
        var engine = fightWith(log, "goblin", 1, 1, 20, 15, 15, 3, 4);
        assertEquals("goblin", engine.combat().activeId());
        log.append(new Event.EffectApplied(Instant.now(), new dm.model.ActiveEffect("effect-x",
                "goblin", "fighter", EffectKind.PRONE, EffectDuration.UNTIL_REMOVED,
                Optional.empty(), 0, Optional.empty())));
        engine.combat().attack("goblin", "fighter", new CombatSink.Buffer());
        var attack = lastAttack(engine);
        assertEquals(Advantage.ADVANTAGE, attack.attack().request().advantage());
        assertEquals("1d4", attack.bonusDice().orElseThrow().request().dice());
        assertEquals(9, attack.damageDealt());
    }

    @Test
    @DisplayName("Nimble Escape: a goblin may Disengage as a bonus action, and nothing else")
    void nimbleEscape() {
        var engine = fightWith("goblin", 1, 1, 20);
        assertEquals("goblin", engine.combat().activeId());
        assertThrows(IllegalArgumentException.class, () -> engine.combat()
                .cunningAction("goblin", TurnAction.DASH, new CombatSink.Buffer()));
        engine.combat().cunningAction("goblin", TurnAction.DISENGAGE, new CombatSink.Buffer());
        assertTrue(engine.combat().has("goblin", EffectKind.DISENGAGED));
    }
}
