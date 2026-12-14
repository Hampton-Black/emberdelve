package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.Advantage;
import dm.model.Event;
import dm.model.RollPurpose;
import dm.model.ShoveMode;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 2 (spec §16a): saving throws, the effect interpreter, the nine conditions, Grapple and
 * the ghoul. Same ground as {@link CombatPhaseOneTest}: fighter at (6,5), skeleton on the lid
 * square (6,6), initiative 20 / 1 puts the fighter first.
 */
class CombatPhaseTwoTest {

    private static GameEngine fight(Integer... faces) {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId());
        return engine;
    }

    // ---- m5c.9: saving throws ----

    @Test
    @DisplayName("a save on each of the six abilities adds that ability's save modifier and names it")
    void everyAbilitySaves() {
        var engine = fight(20, 1, 10, 10, 10, 10, 10, 10);
        var fighter = engine.state().find("fighter").orElseThrow();
        for (var ability : Ability.values()) {
            var sink = new CombatSink.Buffer();
            var save = engine.combat().savingThrow(fighter, ability, 12, "skeleton", sink);
            assertEquals(RollPurpose.SAVE, save.request().purpose());
            assertEquals(ability, save.request().ability().orElseThrow());
            assertEquals(10 + fighter.stats().saveModifier(ability), save.total(), ability.name());
            assertEquals(List.of(save), sink.collectedRolls());
        }
    }

    @Test
    @DisplayName("a dodging creature has advantage on a DEX save and on no other")
    void dodgeGivesAdvantageOnDexOnly() {
        var engine = fight(20, 1, 3, 15, 3, 15);
        engine.combat().dodge("fighter", new CombatSink.Buffer());
        var fighter = engine.state().find("fighter").orElseThrow();
        var dex = engine.combat().savingThrow(fighter, Ability.DEX, 12, "skeleton",
                new CombatSink.Buffer());
        var str = engine.combat().savingThrow(fighter, Ability.STR, 12, "skeleton",
                new CombatSink.Buffer());
        assertEquals(Advantage.ADVANTAGE, dex.request().advantage());
        assertEquals(Advantage.NORMAL, str.request().advantage());
    }

    @Test
    @DisplayName("a shove's save names the ability the target chose")
    void shoveSaveNamesTheAbility() {
        var engine = fight(20, 1, 2);
        engine.combat().shove("fighter", "skeleton", ShoveMode.KNOCK_DOWN,
                new CombatSink.Buffer());
        var shoved = engine.log().events().stream()
                .filter(Event.Shoved.class::isInstance).map(Event.Shoved.class::cast)
                .findFirst().orElseThrow();
        assertEquals(shoved.saveAbility(), shoved.save().request().ability().orElseThrow());
        assertEquals(Ability.DEX, shoved.saveAbility(), "the skeleton's DEX beats its STR");
    }
}
