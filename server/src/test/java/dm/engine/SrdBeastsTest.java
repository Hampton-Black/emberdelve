package dm.engine;

import dm.content.ContentLoader;
import dm.model.CombatVerb;
import dm.model.DamageType;
import dm.model.Defense;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.Feature;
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
 * M5 phase 3b (m5c.25): the rest of the roster, transcribed from SRD 5.2.1. The fighter (AC 17,
 * 28 hp, Remarkable Athlete: initiative and Athletics with advantage) stands on (6,5); the beast
 * spawns beside it on (6,6). Every beast here sorts after "fighter", so the fighter's two
 * initiative dice come first.
 */
class SrdBeastsTest {

    private static GameEngine fightWith(EventLog log, String kind, Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.start();
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter", fighter.x(), fighter.y(), 6, 5,
                0));
        engine.spawnHostile(kind, 6, 6);
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId());
        return engine;
    }

    private static GameEngine fightWith(String kind, Integer... faces) {
        return fightWith(new EventLog(), kind, faces);
    }

    /** The fighter ends its turn and the beast takes its own. */
    private static void theirTurn(GameEngine engine) {
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
    }

    private static int hp(GameEngine engine, String id) {
        return engine.state().find(id).orElseThrow().hp();
    }

    private static long attacksBy(GameEngine engine, String id) {
        return engine.log().events().stream()
                .filter(e -> e instanceof Event.AttackResolved a && a.actorId().equals(id))
                .count();
    }

    @Test
    @DisplayName("the stat blocks are the SRD's")
    void statBlocks() {
        var content = new ContentLoader();
        var rat = content.entity("rat");
        assertEquals(13, rat.ac());
        assertEquals(7, rat.maxHp());
        assertEquals(5, rat.attackBonus());
        assertTrue(rat.stats().has(Feature.PACK_TACTICS));

        var wolf = content.entity("wolf");
        assertEquals(12, wolf.ac());
        assertEquals(11, wolf.maxHp());
        assertEquals(40, wolf.speedFeet());
        assertTrue(wolf.stats().has(Feature.PACK_TACTICS));

        var bat = content.entity("bat");
        assertEquals(22, bat.maxHp());
        assertEquals(60, bat.speedFeet(), "its fly speed");
        assertTrue(bat.stats().has(Feature.FLIES));

        var ooze = content.entity("ooze");
        assertEquals(9, ooze.ac());
        assertEquals(10, ooze.speedFeet());
        assertEquals(Defense.RESISTANT, ooze.defenses().get(DamageType.FIRE));
        assertTrue(ooze.conditionImmunities().contains(EffectKind.PRONE));

        var spider = content.entity("spider");
        assertEquals(14, spider.ac());
        assertEquals(26, spider.maxHp());
        assertTrue(spider.stats().has(Feature.WEB));

        var owlbear = content.entity("owlbear");
        assertEquals(59, owlbear.maxHp());
        assertEquals(7, owlbear.attackBonus());
        assertEquals("2d8", owlbear.damageDice());
        assertTrue(owlbear.stats().has(Feature.MULTIATTACK));
    }

    @Test
    @DisplayName("a wolf's bite knocks its target prone")
    void wolfKnocksProne() {
        // Wolf's bite: 15 + 4 hits AC 17; 1d6 rolls 3, +2.
        var engine = fightWith("wolf", 20, 20, 1, 15, 3);
        theirTurn(engine);
        assertEquals(23, hp(engine, "fighter"));
        assertTrue(engine.combat().has("fighter", EffectKind.PRONE));
    }

    @Test
    @DisplayName("an owlbear's Attack is two Rends")
    void owlbearMultiattack() {
        // Each Rend: 10 + 7 hits AC 17; 2d8 rolls 1 and 1, +5 = 7.
        var engine = fightWith("owlbear", 20, 20, 1, 10, 1, 1, 10, 1, 1);
        theirTurn(engine);
        assertEquals(2, attacksBy(engine, "owlbear"));
        assertEquals(14, hp(engine, "fighter"));
    }

    @Test
    @DisplayName("a gray ooze eats armor, and a blade that cuts it dulls")
    void oozeCorrodes() {
        // Longsword: 10 + 5 hits AC 9, 1d8 rolls 5, +3, and its Sap gives the ooze disadvantage.
        // Pseudopod: 15 and 15, + 3 hits AC 17, 2d8 rolls 1 and 1, +1. The fighter's next swing:
        // 10 + 5 - 1.
        var engine = fightWith("ooze", 20, 20, 1, 10, 5, 15, 15, 1, 1, 10, 5);
        var sink = new CombatSink.Buffer();
        engine.combat().attack("fighter", "ooze", sink);
        assertEquals(14, hp(engine, "ooze"));
        assertEquals(1, engine.combat().count("fighter", EffectKind.DULLED));
        assertTrue(sink.collectedBeats().stream().anyMatch(b -> b.contains("pits and dulls")),
                sink.collectedBeats().toString());
        theirTurn(engine);
        assertEquals(25, hp(engine, "fighter"));
        assertEquals(1, engine.combat().count("fighter", EffectKind.CORRODED));
        engine.combat().attack("fighter", "ooze", new CombatSink.Buffer());
        var swing = engine.log().events().stream().filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast).reduce((a, b) -> b).orElseThrow();
        assertEquals(4, swing.attack().request().modifier(), "+5, dulled by 1");
        // The pseudopod's next attack is against AC 16.
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        var pseudopod = engine.log().events().stream()
                .filter(e -> e instanceof Event.AttackResolved a && a.actorId().equals("ooze"))
                .map(Event.AttackResolved.class::cast).reduce((a, b) -> b).orElseThrow();
        assertEquals(16, pseudopod.attack().request().dc().orElseThrow());
    }

    @Test
    @DisplayName("a giant spider webs, the fighter tears free, and its bite carries poison")
    void spiderWebsAndBites(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        // Web: the fighter's DEX save rolls 2 and fails DC 13. Escape: Athletics with advantage,
        // 15 and 15, +5. Recharge die: 2, so no web. Bite: 15 + 5 hits; 1d8 rolls 4, +3; poison
        // 2d6 rolls 3 and 3.
        var engine = fightWith(log, "spider", 20, 20, 1, 2, 15, 15, 2, 15, 4, 3, 3);
        theirTurn(engine);
        assertTrue(engine.combat().has("fighter", EffectKind.RESTRAINED));
        assertEquals(0, engine.state().featureUses("spider", Feature.WEB));
        assertEquals(28, hp(engine, "fighter"), "the web is its action");
        assertTrue(engine.combat().view().actions().contains(CombatVerb.ESCAPE));

        engine.combat().escape("fighter", new CombatSink.Buffer());
        assertFalse(engine.combat().has("fighter", EffectKind.RESTRAINED));
        assertFalse(engine.combat().has("fighter", EffectKind.WEBBED));

        var sink = new CombatSink.Buffer();
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(sink, () -> { });
        assertTrue(engine.log().events().stream().anyMatch(e ->
                e instanceof Event.Recharged r && !r.recharged()));
        assertEquals(28 - 7 - 6, hp(engine, "fighter"));
        assertTrue(sink.collectedBeats().stream()
                        .anyMatch(b -> b.startsWith("The poison burns you for 6 more.")),
                sink.collectedBeats().toString());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("an owlbear's two Rends replay as one Attack")
    void multiattackReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fightWith(log, "owlbear", 20, 20, 1, 10, 1, 1, 10, 1, 1, 10, 5);
        theirTurn(engine);
        engine.combat().attack("fighter", "owlbear", new CombatSink.Buffer());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("a giant bat comes down only on open floor")
    void batLandsOnFloor() {
        var engine = fightWith("bat", 1, 20, 20);
        var bat = engine.state().find("bat").orElseThrow();
        var room = engine.room();
        for (var square : engine.combat().reachable(bat).keySet()) {
            assertFalse(GameEngine.obstructs(room, engine.state().takenIn(room.roomId()),
                    square.x(), square.y()), "landed on furniture at " + square);
        }
    }

    @Test
    void disablingReactionsStopThePathEvenBeforeItsFirstStepAndReplay(@TempDir Path dir) {
        for (String foe : java.util.List.of("wolf", "ghoul")) {
            for (int y : new int[]{2, 8}) {
                var writer = SessionWriter.open(dir);
                var log = new EventLog(writer);
                log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                        "none", "none"));
                var engine = fightWith(log, foe, 20, 20, 1, 18, 2, 1);
                var sink = new CombatSink.Buffer();
                engine.combat().moveTo("fighter", 6, y, sink);
                var fighter = engine.state().find("fighter").orElseThrow();
                assertTrue(fighter.isAdjacentTo(engine.state().find(foe).orElseThrow()));
                assertEquals(y == 2 ? 6 : 4, engine.combat().view().movementRemaining());
                assertTrue(engine.combat().has("fighter",
                        foe.equals("wolf") ? EffectKind.PRONE : EffectKind.PARALYZED));
                assertTrue(engine.combat().view().legalMoves().isEmpty());
                writer.close();
                var result = ReplayRunner.replay(writer.path());
                assertTrue(result.matched(), result.firstDivergence());
            }
        }
    }

    @Test
    void knockDownHonoursImmunityAndOnlyAnnouncesANewCondition() {
        for (String foe : java.util.List.of("ooze", "wolf")) {
            var engine = fightWith(foe, 20, 20, 1, 1);
            var sink = new CombatSink.Buffer();
            engine.combat().shove("fighter", foe, dm.model.ShoveMode.KNOCK_DOWN, sink);
            boolean knockedDown = foe.equals("wolf");
            assertEquals(knockedDown, engine.combat().has(foe, EffectKind.PRONE));
            assertEquals(knockedDown ? 1 : 0, sink.conditionsLanded());
            assertEquals(knockedDown, engine.log().events().stream()
                    .filter(Event.Shoved.class::isInstance).map(Event.Shoved.class::cast)
                    .findFirst().orElseThrow().succeeded());
        }
    }
}
