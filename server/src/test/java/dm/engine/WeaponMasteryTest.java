package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.Advantage;
import dm.model.EffectKind;
import dm.model.Event;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 3a (m5c.18): weapon mastery, SRD 5.2.1. The fighter's battleaxe topples; the rogue's
 * shortsword vexes. Same ground as {@link ClassFeaturesTest}.
 */
class WeaponMasteryTest {

    private static GameEngine fight(String pregen, Integer... faces) {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.usePregen(pregen);
        engine.start();
        engine.spawnSkeleton(6, 6);
        var hero = engine.state().find(pregen).orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), pregen, hero.x(), hero.y(), 6, 5, 0));
        engine.combat().start(new CombatSink.Buffer());
        return engine;
    }

    private static <E extends Event> E last(GameEngine engine, Class<E> type) {
        return engine.log().events().stream().filter(type::isInstance).map(type::cast)
                .reduce((a, b) -> b).orElseThrow();
    }

    @Test
    @DisplayName("Topple: a hit forces a CON save against 8 + STR + proficiency, or prone")
    void toppleKnocksDown() {
        // Initiative 20/20, 1; attack 15; damage 1 (+3 leaves the skeleton on 2); CON save 2.
        var engine = fight("fighter", 20, 20, 1, 15, 1, 2);
        var sink = new CombatSink.Buffer();
        engine.combat().attack("fighter", "skeleton", sink);
        var save = last(engine, Event.SaveMade.class);
        assertEquals(Ability.CON, save.ability());
        assertEquals(13, save.dc(), "8 + STR 3 + proficiency 2");
        assertFalse(save.saved());
        assertTrue(engine.combat().has("skeleton", EffectKind.PRONE));
        assertEquals(1, sink.conditionsLanded(), "a topple is narrated");
    }

    @Test
    @DisplayName("Topple is not rolled against a creature already down")
    void toppleSkipsTheProne() {
        var engine = fight("fighter", 20, 20, 1, 15, 1, 2, 15, 1);
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        long saves = engine.log().events().stream().filter(Event.SaveMade.class::isInstance)
                .count();
        engine.combat().actionSurge("fighter", new CombatSink.Buffer());
        engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer());
        assertEquals(saves, engine.log().events().stream()
                .filter(Event.SaveMade.class::isInstance).count());
    }

    @Test
    @DisplayName("Vex: a hit gives advantage on the next attack at that creature, into next turn")
    void vexCarriesToTheNextTurn() {
        // Initiative 20, 1; attack 15, damage 1 (skeleton on 2). Next turn: advantage 15/15,
        // damage 1, and the advantage brings Sneak Attack, 1 and 1.
        var engine = fight("rogue", 20, 1, 15, 1, 15, 15, 1, 1, 1);
        engine.combat().attack("rogue", "skeleton", new CombatSink.Buffer());
        assertTrue(engine.combat().has("rogue", EffectKind.VEXING));
        var rogue = engine.state().find("rogue").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(Advantage.ADVANTAGE, engine.combat().advantageFor(rogue, skeleton));

        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        engine.combat().endTurn("skeleton", new CombatSink.Buffer());
        assertTrue(engine.combat().has("rogue", EffectKind.VEXING), "it lasts into the next turn");

        engine.combat().attack("rogue", "skeleton", new CombatSink.Buffer());
        var attack = last(engine, Event.AttackResolved.class);
        assertEquals(Advantage.ADVANTAGE, attack.attack().request().advantage());
        assertTrue(attack.sneakAttack().isPresent(), "advantage is what Sneak Attack wants");
        assertFalse(engine.combat().has("rogue", EffectKind.VEXING), "spent by the attack");
    }

    @Test
    @DisplayName("Vex runs out at the end of the rogue's next turn if it is never used")
    void vexRunsOut() {
        var engine = fight("rogue", 20, 1, 15, 1);
        engine.combat().attack("rogue", "skeleton", new CombatSink.Buffer());
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        engine.combat().endTurn("skeleton", new CombatSink.Buffer());
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        assertFalse(engine.combat().has("rogue", EffectKind.VEXING));
    }
}
