package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.Event;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** M5 phase 3a (m5c.16): the hero is picked from level 3 pregens on the title screen. */
class PregenTest {

    @Test
    @DisplayName("the fighter is a level 3 Champion: chain mail and Defense for AC 17, 28 hp")
    void fighterAtLevelThree() {
        var fighter = new ContentLoader().entity("fighter").spawn("fighter", "crypt", 0, 0);
        assertEquals(17, fighter.ac());
        assertEquals(28, fighter.maxHp(), "10 + 2 CON, then 6 + 2 twice");
        assertEquals(5, fighter.toHit(), "STR +3, proficiency +2");
    }

    @Test
    @DisplayName("the rogue is a level 3 Thief: leather for AC 14, 24 hp, finesse with DEX")
    void rogueAtLevelThree() {
        var rogue = new ContentLoader().entity("rogue").spawn("rogue", "crypt", 0, 0);
        assertEquals(14, rogue.ac(), "leather 11 + DEX 3");
        assertEquals(24, rogue.maxHp(), "8 + 2 CON, then 5 + 2 twice");
        assertEquals(5, rogue.toHit(), "DEX +3, proficiency +2");
        assertEquals("1d6", rogue.damageDice());
        assertEquals(5, rogue.stats().saveModifier(Ability.DEX));
    }

    @Test
    @DisplayName("picking a pregen lays the same site out again with that hero in it")
    void choosingRestartsAroundTheHero() {
        var engine = new GameEngine(new ContentLoader(), new EventLog(), new ScriptedDiceRoller(10));
        engine.start();
        String room = engine.state().roomId();
        engine.choosePregen("rogue");
        assertEquals("rogue", engine.pregen());
        var party = engine.state().party();
        assertEquals(1, party.size());
        var hero = engine.state().find(party.getFirst().entityId()).orElseThrow();
        assertEquals("rogue", hero.kind());
        assertEquals("Wren", hero.name());
        assertEquals(room, engine.state().roomId());
        assertThrows(IllegalArgumentException.class, () -> engine.choosePregen("bard"));
    }

    @Test
    @DisplayName("a rogue's session replays as a rogue's")
    void rogueReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(10));
        engine.usePregen("rogue");
        engine.start();
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    void descendingAgainRestoresTheDefaultForAClickOutsideTheCards() {
        var engine = new GameEngine(new ContentLoader(), new EventLog(), new ScriptedDiceRoller(10));
        engine.start();
        engine.choosePregen("wizard");
        engine.restart();
        assertEquals("fighter", engine.pregen());
        assertEquals("fighter", engine.state().party().getFirst().entityId());
    }
}
