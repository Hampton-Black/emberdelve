package dm.engine;

import dm.content.ContentLoader;
import dm.model.Advantage;
import dm.model.CombatVerb;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.Feature;
import dm.model.Outcome;
import dm.model.TurnAction;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import dm.state.WorldState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 3a (m5c.17): the level 3 Fighter (Champion) and Rogue (Thief) features, from SRD
 * 5.2.1. The hero stands at (6,5) beside a skeleton on (6,6). The fighter's initiative is rolled
 * with advantage (Remarkable Athlete), so it takes two dice; the rogue's takes one.
 */
class ClassFeaturesTest {

    private static GameEngine fight(EventLog log, String pregen, Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.usePregen(pregen);
        engine.start();
        engine.spawnSkeleton(6, 6);
        var hero = engine.state().find(pregen).orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), pregen, hero.x(), hero.y(), 6, 5, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals(pregen, engine.combat().activeId());
        return engine;
    }

    private static GameEngine fight(String pregen, Integer... faces) {
        return fight(new EventLog(), pregen, faces);
    }

    private static Event.AttackResolved lastAttack(GameEngine engine) {
        return engine.state() == null ? null : engine.log().events().stream()
                .filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast)
                .reduce((a, b) -> b).orElseThrow();
    }

    // ---- Fighter (Champion) ----

    @Test
    @DisplayName("Remarkable Athlete: the fighter's initiative is rolled with advantage")
    void initiativeWithAdvantage() {
        // The SRD skeleton's 12 is 15 with its DEX.
        var engine = fight("fighter", 3, 17, 12);
        var started = engine.log().events().stream()
                .filter(Event.CombatStarted.class::isInstance)
                .map(Event.CombatStarted.class::cast).findFirst().orElseThrow();
        var fighterRoll = started.initiative().getFirst();
        assertEquals(Advantage.ADVANTAGE, fighterRoll.request().advantage());
        assertEquals(List.of(17, 3), fighterRoll.faces(), "the higher kept, the other shown");
        assertEquals("fighter", started.order().getFirst().entityId(), "18 beats 15");
    }

    @Test
    @DisplayName("Improved Critical: a natural 19 is a critical hit, and it doubles the dice")
    void nineteenCrits() {
        // Initiative 20/20, 1; attack 19; damage 2d8: 2 and 2.
        var engine = fight("fighter", 20, 20, 1, 19, 2, 2);
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        var attack = lastAttack(engine);
        assertEquals(Outcome.CRIT, attack.attack().outcome());
        assertEquals("2d8", attack.damage().orElseThrow().request().dice());
        assertEquals(7, attack.damageDealt(), "2 + 2 + STR 3");
    }

    @Test
    @DisplayName("Second Wind: a bonus action, 1d10 + 3 back, two uses, shipped as a count")
    void secondWind() {
        var log = new EventLog();
        var engine = fight(log, "fighter", 20, 20, 1, 6, 1);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntitySpawned(Instant.now(), fighter.withHp(18)));
        assertEquals(2, engine.combat().view().featureUses().get(Feature.SECOND_WIND));
        assertTrue(engine.combat().view().actions().contains(CombatVerb.SECOND_WIND));

        var sink = new CombatSink.Buffer();
        engine.combat().secondWind("fighter", sink);
        assertEquals(27, engine.state().find("fighter").orElseThrow().hp(), "18 + 6 + 3");
        assertEquals(1, engine.combat().view().featureUses().get(Feature.SECOND_WIND));
        assertFalse(engine.combat().view().bonusActionAvailable());
        assertTrue(engine.combat().view().actionAvailable(), "the action is still open");
        assertFalse(engine.combat().view().actions().contains(CombatVerb.SECOND_WIND),
                "the bonus action is spent");
        assertEquals("You catch your second wind. You are now barely marked.",
                sink.collectedBeats().getLast());
        assertThrows(IllegalArgumentException.class,
                () -> engine.combat().secondWind("fighter", new CombatSink.Buffer()));
    }

    @Test
    @DisplayName("Action Surge: offered once the action is spent, and it gives the action back")
    void actionSurge() {
        // Initiative 20/20, 1; the first swing misses on a 2, the surged one hits on 15 for 1+3.
        var engine = fight("fighter", 20, 20, 1, 2, 15, 1);
        assertFalse(engine.combat().view().actions().contains(CombatVerb.ACTION_SURGE),
                "not while the action is still open");
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        assertTrue(engine.combat().view().actions().contains(CombatVerb.ACTION_SURGE));

        engine.combat().actionSurge("fighter", new CombatSink.Buffer());
        assertTrue(engine.combat().view().actionAvailable());
        assertEquals(0, engine.combat().view().featureUses().get(Feature.ACTION_SURGE));
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        assertEquals(4, lastAttack(engine).damageDealt());
        assertFalse(engine.combat().view().actions().contains(CombatVerb.ACTION_SURGE),
                "one use");
    }

    @Test
    @DisplayName("M4's rest regains one Second Wind and the Action Surge")
    void restRecharges() {
        var fighter = new ContentLoader().entity("fighter").spawn("fighter", "crypt", 1, 1);
        var events = List.<Event>of(
                new Event.PartySpawned(Instant.now(), List.of(fighter)),
                new Event.FeatureUsed(Instant.now(), "fighter", Feature.SECOND_WIND,
                        Optional.empty(), 0),
                new Event.FeatureUsed(Instant.now(), "fighter", Feature.SECOND_WIND,
                        Optional.empty(), 0),
                new Event.FeatureUsed(Instant.now(), "fighter", Feature.ACTION_SURGE,
                        Optional.empty(), 0));
        var spent = WorldState.fold(events);
        assertEquals(0, spent.featureUses("fighter", Feature.SECOND_WIND));
        assertEquals(0, spent.featureUses("fighter", Feature.ACTION_SURGE));

        var rested = new java.util.ArrayList<>(events);
        rested.add(new Event.Rested(Instant.now(), "fighter", 28));
        var after = WorldState.fold(rested);
        assertEquals(1, after.featureUses("fighter", Feature.SECOND_WIND), "a rest regains one");
        assertEquals(1, after.featureUses("fighter", Feature.ACTION_SURGE));
    }

    // ---- Rogue (Thief) ----

    @Test
    @DisplayName("Steady Aim: before moving, advantage on the next attack and speed 0")
    void steadyAimAndSneakAttack() {
        // Initiative 20, 1; attack with advantage 15 and 3; shortsword 4; Sneak Attack 3 and 3.
        var engine = fight("rogue", 20, 1, 15, 3, 4, 3, 3);
        assertTrue(engine.combat().view().actions().contains(CombatVerb.STEADY_AIM));

        engine.combat().steadyAim("rogue", new CombatSink.Buffer());
        assertTrue(engine.combat().view().legalMoves().isEmpty(), "speed 0");
        assertTrue(engine.combat().has("rogue", EffectKind.AIMING));

        var sink = new CombatSink.Buffer();
        engine.combat().attack("rogue", "skeleton", sink);
        var attack = lastAttack(engine);
        assertEquals(Advantage.ADVANTAGE, attack.attack().request().advantage());
        assertEquals("2d6", attack.bonusDice().orElseThrow().request().dice());
        assertEquals(13, attack.damageDealt(), "4 + DEX 3, and 6 of Sneak Attack");
        assertFalse(engine.combat().has("rogue", EffectKind.AIMING), "spent by the attack");
        assertTrue(sink.collectedBeats().getFirst().contains("finds the gap"),
                sink.collectedBeats().toString());
    }

    @Test
    @DisplayName("No Sneak Attack without advantage when no ally stands beside the target")
    void noSneakAlone() {
        var engine = fight("rogue", 20, 1, 15, 1);
        engine.combat().attack("rogue", "skeleton", new CombatSink.Buffer());
        var attack = lastAttack(engine);
        assertTrue(attack.hit());
        assertTrue(attack.bonusDice().isEmpty());
        assertEquals(4, attack.damageDealt());
    }

    @Test
    @DisplayName("Steady Aim is not offered once the rogue has moved this turn")
    void steadyAimNeedsStillness() {
        var engine = fight("rogue", 20, 1);
        engine.combat().moveTo("rogue", 5, 5, new CombatSink.Buffer());
        assertFalse(engine.combat().view().actions().contains(CombatVerb.STEADY_AIM));
        assertThrows(IllegalArgumentException.class,
                () -> engine.combat().steadyAim("rogue", new CombatSink.Buffer()));
    }

    @Test
    @DisplayName("Cunning Action: Dash as the bonus action leaves the action open")
    void cunningDash() {
        var engine = fight("rogue", 20, 1);
        int before = engine.combat().view().movementRemaining();
        engine.combat().cunningAction("rogue", TurnAction.DASH, new CombatSink.Buffer());
        assertEquals(before * 2, engine.combat().view().movementRemaining());
        assertTrue(engine.combat().view().actionAvailable());
        assertFalse(engine.combat().view().bonusActionAvailable());
        assertFalse(engine.combat().view().actions().contains(CombatVerb.CUNNING_DISENGAGE));
    }

    @Test
    @DisplayName("the fighter has no Cunning Action, and the rogue no Second Wind")
    void featuresAreTheClass() {
        var fighter = fight("fighter", 20, 20, 1);
        assertFalse(fighter.combat().view().actions().contains(CombatVerb.CUNNING_DASH));
        assertThrows(IllegalArgumentException.class, () -> fighter.combat()
                .cunningAction("fighter", TurnAction.DASH, new CombatSink.Buffer()));
        var rogue = fight("rogue", 20, 1);
        assertFalse(rogue.combat().view().actions().contains(CombatVerb.SECOND_WIND));
        assertTrue(rogue.combat().view().featureUses().isEmpty(), "nothing counted");
    }

    @Test
    @DisplayName("features replay from the log: Steady Aim, Sneak Attack, Cunning Action")
    void rogueFeaturesReplay(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fight(log, "rogue", 20, 1, 15, 3, 1, 1, 1);
        engine.combat().steadyAim("rogue", new CombatSink.Buffer());
        engine.combat().attack("rogue", "skeleton", new CombatSink.Buffer());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("features replay from the log: Second Wind and Action Surge")
    void fighterFeaturesReplay(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fight(log, "fighter", 20, 20, 1, 2, 5, 15, 1);
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        engine.combat().secondWind("fighter", new CombatSink.Buffer());
        engine.combat().actionSurge("fighter", new CombatSink.Buffer());
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
