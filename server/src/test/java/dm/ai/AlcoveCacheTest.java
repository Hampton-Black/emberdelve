package dm.ai;

import dm.content.ContentLoader;
import dm.engine.ClockDraw;
import dm.engine.GameEngine;
import dm.engine.NameDraw;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.generate.SiteDresser;
import dm.generate.SiteGenerator;
import dm.model.Diff;
import dm.model.Ending;
import dm.model.Event;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * emberdelve-0sg, M1 spec §7f: a generated alcove holds a cache. It is found with the alcove,
 * taken with {@code take_prop}, counted on the ending ledger, and the log replays.
 */
class AlcoveCacheTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    private static final ClockDraw QUIET = options -> dm.model.ConsequenceId.IT_PASSES_BY;
    private static final long SEED = 7;

    private static GameEngine play(EventLog log) {
        var site = new SiteGenerator(CONTENT).generate(SEED);
        var client = new dm.generate.SiteDresserTestAccess(site).client();
        var dressed = new SiteDresser(client, CONTENT.prompt("dress-site"),
                CONTENT.prompt("dress-room")).dress(site);
        var engine = new GameEngine(CONTENT, log, new ScriptedDiceRoller(10), site.toRooms(),
                QUIET, NameDraw.seeded(site.seed()));
        engine.useSite(Site.dressed(site.toRooms(), dressed.site(), dressed.rooms()));
        engine.start();
        return engine;
    }

    private static List<String> enumOf(GameEngine engine, String tool) {
        var out = new java.util.ArrayList<String>();
        ToolSchema.forTurn(engine).findParents("name").stream()
                .filter(n -> n.path("name").asText().equals(tool))
                .findFirst()
                .ifPresent(n -> n.path("parameters").path("properties").path("prop_id")
                        .path("enum").forEach(v -> out.add(v.asText())));
        return out;
    }

    @Test
    @DisplayName("the cache is never searched for alone: reveal_prop names the alcove, not the cache")
    void revealPropNamesOnlyTheAlcove() {
        var engine = play(new EventLog());
        var reveal = enumOf(engine, ToolSchema.REVEAL_PROP);
        assertTrue(reveal.contains("alcove"), reveal.toString());
        assertFalse(reveal.contains("cache"), reveal.toString());
        assertFalse(enumOf(engine, ToolSchema.TAKE_PROP).contains("cache"),
                "nothing hidden can be taken");

        var refused = new ToolDispatcher(engine).dispatch(new DmClient.ToolCall(
                "1", ToolSchema.REVEAL_PROP, "{\"prop_id\":\"cache\"}"));
        assertFalse(refused.ok(), "revealing the cache on its own is refused");
    }

    @Test
    @DisplayName("revealing the alcove reveals what lies in it, and take_prop then offers it")
    void revealingTheAlcoveFindsTheCache() {
        var log = new EventLog();
        var engine = play(log);
        assertThrows(IllegalArgumentException.class, () -> engine.takeProp("cache"),
                "the cache cannot be taken before it is found");

        var diffs = engine.revealProp("alcove");
        var revealed = diffs.stream().filter(Diff.PropRevealed.class::isInstance)
                .map(d -> ((Diff.PropRevealed) d).prop().id()).toList();
        assertEquals(List.of("alcove", "cache"), revealed);
        assertEquals(List.of("alcove", "cache"), log.events().stream()
                .filter(Event.PropRevealed.class::isInstance)
                .map(e -> ((Event.PropRevealed) e).propId()).toList());
        assertTrue(enumOf(engine, ToolSchema.TAKE_PROP).contains("cache"));

        engine.takeProp("cache");
        assertTrue(engine.state().takenHere().contains("cache"));
        assertFalse(enumOf(engine, ToolSchema.TAKE_PROP).contains("cache"));
    }

    @Test
    @DisplayName("the narrator is told what lies in the alcove with the alcove, not as a secret of its own")
    void narratorIsToldTheCacheWithTheAlcove() {
        var engine = play(new EventLog());
        var dm = new DmService(new dm.ScriptedDmClient(), new dm.ScriptedDmClient(), engine,
                CONTENT.prompt("dm-tools"), CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
        var before = dm.worldState(true);
        var hidden = before.substring(before.indexOf("## Hidden"));
        assertFalse(hidden.lines().anyMatch(l -> l.startsWith("- `cache`")), hidden);
        assertTrue(hidden.contains("In it, `cache`, which can be taken: The cache, worn."), hidden);

        engine.revealProp("alcove");
        var after = dm.worldState(true);
        var seen = after.substring(after.indexOf("## What the player can see"));
        assertTrue(seen.contains("- `cache`"), seen);
    }

    @Test
    @DisplayName("the ending ledger counts loot taken of loot in the site, the hoard's prize included")
    void ledgerCountsLoot() {
        var engine = play(new EventLog());
        engine.revealProp("alcove");
        engine.takeProp("cache");
        var wayOut = engine.room().exits().stream().filter(e -> e.wayOut())
                .findFirst().orElseThrow();
        engine.crossExit(wayOut.id());

        var report = engine.scene().ending();
        assertEquals(Ending.EXTRACTED_WITHOUT, report.ending());
        assertEquals(1, report.lootTaken());
        // Five alcoves with a cache each, and the hoard's gold chest.
        assertEquals(6, report.lootInSite());
    }

    @Test
    @DisplayName("a session that finds and takes a cache replays with no model")
    void replays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, SEED,
                "none", "none"));
        var engine = play(log);
        engine.revealProp("alcove");
        engine.takeProp("cache");
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
