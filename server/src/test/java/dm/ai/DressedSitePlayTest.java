package dm.ai;

import dm.ScriptedDmClient;
import dm.content.ContentLoader;
import dm.engine.ClockDraw;
import dm.engine.GameEngine;
import dm.engine.NameDraw;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.generate.SiteDresser;
import dm.generate.SiteGenerator;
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

/**
 * A dressed generated site, played (M1 spec §8): the site call's words reach the narrator, a sign
 * stands on a door while the room behind holds something, and the log replays with no model.
 */
class DressedSitePlayTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    private static final ClockDraw QUIET = options -> dm.model.ConsequenceId.IT_PASSES_BY;

    /** A site whose entrance has a door with danger behind it. */
    private static SiteGenerator.GeneratedSite site() {
        var generator = new SiteGenerator(CONTENT);
        for (long seed = 1; seed < 500; seed++) {
            var site = generator.generate(seed);
            if (!SiteDresser.dangers(site, site.rooms().getFirst()).isEmpty()) {
                return site;
            }
        }
        throw new AssertionError("no seed under 500 has danger beside the entrance");
    }

    private static GameEngine play(SiteGenerator.GeneratedSite site, EventLog log) {
        var client = new dm.generate.SiteDresserTestAccess(site).client();
        var dressed = new SiteDresser(client, CONTENT.prompt("dress-site"),
                CONTENT.prompt("dress-room")).dress(site);
        var engine = new GameEngine(CONTENT, log, new ScriptedDiceRoller(10), site.toRooms(),
                QUIET, NameDraw.seeded(site.seed()));
        engine.useSite(Site.dressed(site.toRooms(), dressed.site(), dressed.rooms()));
        return engine;
    }

    private static DmService dm(GameEngine engine) {
        return new DmService(new ScriptedDmClient(), new ScriptedDmClient(), engine,
                CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
    }

    @Test
    void valePremiseReachesBothModelsWithoutTheHiddenHistory() {
        var site = site();
        var client = new dm.generate.SiteDresserTestAccess(site).client(CONTENT.drownedVale().abbey());
        var dresser = new SiteDresser(client, CONTENT.prompt("dress-site"), CONTENT.prompt("dress-room"));
        var source = dm.generate.SiteSource.generated(CONTENT, dresser, site::seed,
                () -> java.util.Optional.of(CONTENT.drownedVale().abbey()));
        var first = source.take();
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10), first.rooms());
        engine.useSite(first);
        engine.startInRegion();
        var service = dm(engine);
        for (boolean prose : new boolean[]{true, false}) {
            var prompt = service.worldState(prose);
            assertTrue(prompt.contains(CONTENT.drownedVale().brief()));
            assertTrue(prompt.contains("## The site: Drowned Abbey"));
            assertFalse(prompt.contains("Ancient Prison"));
            assertFalse(prompt.contains("forty-three"));
            assertFalse(prompt.contains("sluices"));
            assertFalse(prompt.contains("imitates human voices"));
            for (var hidden : engine.state().region().orElseThrow().sites()) {
                assertFalse(prompt.contains(hidden.sign().observation()));
            }
        }
    }

    @Test
    @DisplayName("the narrator is told the site, and a sign stands on the door until the room behind is empty")
    void siteAndSignsReachTheNarrator() {
        var site = site();
        var engine = play(site, new EventLog());
        engine.start();

        assertEquals(1, engine.log().events().stream()
                .filter(Event.SiteDressed.class::isInstance).count());
        var said = dm(engine).worldState(true);
        assertTrue(said.contains("## The site: The Drowned Chantry"), said);
        assertTrue(said.contains("A sign of what is beyond: A scrape of bone"), said);
        assertFalse(said.contains("placeholder"));

        // Walk into the room behind without releasing what is in it, and back: visited and empty,
        // so the door is only a door now.
        var entrance = site.rooms().getFirst();
        var exitId = SiteDresser.dangers(site, entrance).keySet().iterator().next();
        var behind = entrance.exits().stream().filter(e -> e.id().equals(exitId))
                .findFirst().orElseThrow().toRoomId();
        engine.crossExit(exitId, false);
        var back = engine.room().exits().stream()
                .filter(e -> entrance.roomId().equals(e.toRoomId()))
                .findFirst().orElseThrow();
        engine.crossExit(back.id(), false);
        assertTrue(engine.state().hasVisited(behind));

        var after = dm(engine).worldState(true);
        long signsBefore = said.lines().filter(l -> l.contains("A sign of what is beyond")).count();
        long signsAfter = after.lines().filter(l -> l.contains("A sign of what is beyond")).count();
        assertEquals(signsBefore - 1, signsAfter, after);
    }

    @Test
    @DisplayName("a dressed site replays from its log with no model in the path")
    void replaysWithNoModel(@TempDir Path dir) {
        var site = site();
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, site.seed(),
                "none", "none"));
        var engine = play(site, log);
        engine.start();
        var entrance = site.rooms().getFirst();
        engine.crossExit(entrance.exits().stream().filter(e -> !e.wayOut())
                .findFirst().orElseThrow().id());
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    @DisplayName("a first arrival is not told the party has been here before; a return is")
    void firstVisitIsNotAReturn() {
        var site = site();
        var engine = play(site, new EventLog());
        engine.start();
        var dm = dm(engine);
        String before = "The party has been in this room before.";
        assertFalse(dm.worldState(true).contains(before), "the entrance, just arrived");

        var entrance = site.rooms().getFirst();
        var exitId = SiteDresser.dangers(site, entrance).keySet().iterator().next();
        engine.crossExit(exitId, false);
        assertFalse(dm.worldState(true).contains(before), "first time through this door");

        var back = engine.room().exits().stream()
                .filter(e -> entrance.roomId().equals(e.toRoomId()))
                .findFirst().orElseThrow();
        engine.crossExit(back.id(), false);
        assertTrue(dm.worldState(true).contains(before), "back in the entrance");
    }
}
