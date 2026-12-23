package dm.region;

import dm.content.ContentLoader;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.generate.SiteGenerator;
import dm.model.Event;
import dm.model.Exit;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static dm.region.Region.Place.*;
import static org.junit.jupiter.api.Assertions.*;

class RegionReplayTest {
    private final ContentLoader content = new ContentLoader();
    private final SiteGenerator sites = new SiteGenerator(content);

    private GameEngine boot(EventLog log, int seed) {
        var first = Site.undressed(sites.generate(seed).toRooms());
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, seed, "none", "none"));
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(1), first.rooms());
        engine.useSite(first);
        engine.startInRegion();
        return engine;
    }

    private void leave(GameEngine engine) {
        engine.crossExit(engine.room().exits().stream().filter(Exit::wayOut).findFirst().orElseThrow().id());
    }

    @Test
    void twentyRecordedRegionsKeepTheirSurveyAndAllThreeSiteLayouts(@TempDir Path dir) {
        for (int seed = 1; seed <= 20; seed++) {
            try (var writer = SessionWriter.open(dir)) {
                var log = new EventLog(writer);
                var engine = boot(log, seed);
                var vale = engine.state().region().orElseThrow();
                assertEquals(RegionDumper.dump(new RegionGenerator(content).generate(seed)), RegionDumper.dump(vale));
                assertEquals(vale.site(DROWNED_ABBEY).rooms(), engine.rooms().structureOnly());
                for (var place : java.util.List.of(ABANDONED_MINE, ANCIENT_PRISON)) {
                    leave(engine);
                    engine.descend(Site.undressed(vale.site(place).toRooms()));
                    assertSame(vale, engine.state().region().orElseThrow());
                }
                var loaded = EventLog.load(writer.path());
                assertEquals(1, loaded.events().stream().filter(Event.RegionLaidOut.class::isInstance).count());
                assertEquals(vale, loaded.state().region().orElseThrow());
                assertEquals(3, loaded.state().delveNumber());
                var replay = ReplayRunner.replay(writer.path());
                assertTrue(replay.matched(), "seed " + seed + " " + replay.firstDivergence());
            }
        }
    }

    @Test
    void theRecordedMapWinsEvenIfItsSeedWouldGiveADifferentOne(@TempDir Path dir) {
        try (var writer = SessionWriter.open(dir)) {
            var log = new EventLog(writer);
            var r = new RegionGenerator(content).generate(7);
            var recorded = new Region(1234, r.lore(), r.land(), r.sites(), r.dam(), r.camp(),
                    r.opening(), r.roads(), r.survey(), r.choice());
            log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 1234, "none", "none"));
            log.append(new Event.RegionLaidOut(Instant.now(), recorded));
            var abbey = Site.undressed(r.site(DROWNED_ABBEY).toRooms());
            var engine = new GameEngine(content, log, new ScriptedDiceRoller(1), abbey.rooms());
            engine.useSite(abbey);
            engine.start();
            assertEquals(recorded, EventLog.load(writer.path()).state().region().orElseThrow());
            assertTrue(ReplayRunner.replay(writer.path()).matched());
        }
    }

    @Test
    void aDifferentLayoutCannotMasqueradeAsTheSurveyedMine() {
        var log = new EventLog();
        var engine = boot(log, 7);
        var mine = engine.state().region().orElseThrow().site(ABANDONED_MINE);
        leave(engine);
        var before = engine.rooms();
        var wrong = Site.undressed(Rooms.site(mine.seed(), before.structureOnly()));
        assertThrows(IllegalStateException.class, () -> engine.descend(wrong));
        assertSame(before, engine.rooms());
        assertEquals(1, engine.state().delveNumber());
    }

    @Test
    void changingHeroKeepsTheValeAndStartingAgainWithAnotherSeedReplacesIt() {
        var log = new EventLog();
        var engine = boot(log, 7);
        var old = engine.state().region().orElseThrow();
        engine.choosePregen("wizard");
        assertEquals(old, engine.state().region().orElseThrow());
        assertEquals(1, log.events().stream().filter(Event.RegionLaidOut.class::isInstance).count());
        engine.restart(Site.undressed(sites.generate(9).toRooms()));
        assertEquals(9, engine.state().region().orElseThrow().seed());
        assertEquals(1, log.events().stream().filter(Event.RegionLaidOut.class::isInstance).count());
    }
}
