package dm.sim;

import dm.content.ContentLoader;
import dm.engine.GameEngine;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.generate.SiteGenerator;
import dm.model.Consumable;
import dm.model.Difficulty;
import dm.model.Event;
import dm.model.Exit;
import dm.model.PartyLight;
import dm.model.Skill;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** M6 phase 0. Exercise the handoff on different layouts, with no model or map. */
class DelveTransitionTest {
    @Test
    void everyPregenCrossesTwentyPairsOfGeneratedSites(@TempDir Path dir) {
        var content = new ContentLoader();
        var generator = new SiteGenerator(content);
        for (int seed = 1; seed <= 20; seed++) {
            var first = Site.undressed(generator.generate(seed).toRooms());
            var second = Site.undressed(generator.generate(seed + 20).toRooms());
            for (var kind : GameEngine.PREGENS) {
                try (var writer = SessionWriter.open(dir)) {
                    var log = new EventLog(writer);
                    log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION,
                            seed, "none", "none"));
                    var engine = new GameEngine(content, log, new ScriptedDiceRoller(1), first.rooms());
                    engine.useSite(first);
                    engine.usePregen(kind);
                    engine.start();
                    engine.useItem(kind, Consumable.POTION);
                    // Two natural ones burn LIGHT without a room crossing.
                    engine.rollCheck(kind, Skill.PERCEPTION, Difficulty.MEDIUM);
                    engine.rollCheck(kind, Skill.PERCEPTION, Difficulty.MEDIUM);
                    engine.crossExit(engine.room().exits().stream().filter(Exit::wayOut)
                            .findFirst().orElseThrow().id());
                    engine.descend(second);

                    var scene = engine.scene();
                    var landing = second.rooms().first().startPositions().party().getFirst();
                    var hero = engine.state().find(kind).orElseThrow();
                    assertEquals(landing.x(), hero.x());
                    assertEquals(landing.y(), hero.y());
                    assertEquals(1, scene.potions());
                    assertEquals(PartyLight.LOW, scene.partyLight());
                    assertEquals(0, engine.consecutiveFailedChecks());
                    assertNull(scene.ending());
                    assertEquals(2, scene.delveNumber());
                    var replay = ReplayRunner.replay(writer.path(), content);
                    assertTrue(replay.matched(), kind + " seed " + seed + ": " + replay.firstDivergence());
                }
            }
        }
    }
}
