package dm;

import dm.content.ContentLoader;
import dm.engine.GameEngine;
import dm.engine.ScriptedDiceRoller;
import dm.generate.SiteDresser;
import dm.generate.SiteSource;
import dm.model.Event;
import dm.state.EventLog;
import dm.wire.Json;
import dm.wire.ServerMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DESCEND AGAIN on a generated site lays out a new one (M1 spec §9): a fresh seed, recorded as
 * the new session's seed, and a dress pass that fails says so rather than playing the placeholder.
 */
class DescendAgainTest {

    private static final ContentLoader CONTENT = new ContentLoader();

    private static GameEngine boot(SiteSource sites, EventLog log) {
        var first = sites.take();
        var engine = new GameEngine(CONTENT, log, new ScriptedDiceRoller(10), first.rooms());
        engine.useSite(first);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION,
                engine.rooms().seed(), "none", "none"));
        engine.start();
        return engine;
    }

    private static void restart(WsHandler handler) {
        handler.handleMessage(Json.MAPPER.createObjectNode().put("type", "restart"));
    }

    private static <T> T await(List<ServerMessage> outbound, Class<T> type) throws Exception {
        for (int i = 0; i < 200; i++) {
            for (var message : outbound) {
                if (type.isInstance(message)) {
                    return type.cast(message);
                }
            }
            Thread.sleep(25);
        }
        throw new AssertionError("no " + type.getSimpleName() + " in " + outbound);
    }

    @Test
    @DisplayName("DESCEND AGAIN draws a fresh seed and plays a different site")
    void freshSite() throws Exception {
        var seeds = new AtomicLong(40);
        var sites = SiteSource.generated(CONTENT, null, seeds::incrementAndGet);
        var log = new EventLog();
        var engine = boot(sites, log);
        assertEquals(41, engine.rooms().seed());
        var before = engine.rooms().structureOnly();

        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        restart(WsHandler.forTest(engine, null, outbound::add, sites));
        await(outbound, ServerMessage.Scene.class);

        assertEquals(42, engine.rooms().seed());
        assertNotEquals(before, engine.rooms().structureOnly());
        var started = log.events().stream().filter(Event.SessionStarted.class::isInstance)
                .map(Event.SessionStarted.class::cast).toList();
        assertEquals(1, started.size(), "the old session was cleared");
        assertEquals(42, started.getFirst().seed(), "SessionStarted carries the new site's seed");
        var laidOut = log.events().stream().filter(Event.SiteLaidOut.class::isInstance)
                .map(Event.SiteLaidOut.class::cast).toList();
        assertEquals(42, laidOut.getFirst().seed());
    }

    @Test
    @DisplayName("a pinned seed boots the same site every time")
    void pinnedSeed() {
        var a = SiteSource.generated(CONTENT, null, () -> 7L).take();
        var b = SiteSource.generated(CONTENT, null, () -> 7L).take();
        assertEquals(a.rooms().structureOnly(), b.rooms().structureOnly());
        assertEquals(7L, a.rooms().seed());
    }

    @Test
    @DisplayName("a dress pass that fails is an error toast, and the delve is not replaced")
    void dressFailureIsVisible() throws Exception {
        var seeds = new AtomicLong(40);
        var undressed = SiteSource.generated(CONTENT, null, seeds::incrementAndGet);
        var log = new EventLog();
        var engine = boot(undressed, log);

        var failing = SiteSource.generated(CONTENT, new SiteDresser(new ScriptedDmClient(),
                CONTENT.prompt("dress-site"), CONTENT.prompt("dress-room")),
                seeds::incrementAndGet);
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        restart(WsHandler.forTest(engine, null, outbound::add, failing));

        var error = await(outbound, ServerMessage.Error.class);
        assertTrue(error.message().contains("DESCEND AGAIN"));
        assertEquals(41, engine.rooms().seed(), "the site is unchanged");
        assertTrue(outbound.stream().noneMatch(ServerMessage.Scene.class::isInstance));
    }

    @Test
    @DisplayName("the authored site restarts in place, as it always has")
    void authoredRestartsInPlace() {
        var sites = SiteSource.authored(CONTENT, "crypt", "gallery", "chapel", "undercroft",
                "vault");
        assertFalse(sites.generated());
        var site = sites.take();
        assertEquals(0L, site.rooms().seed());
        assertTrue(site.dressing().isEmpty());
    }
}
