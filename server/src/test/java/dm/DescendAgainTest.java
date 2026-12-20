package dm;

import dm.content.ContentLoader;
import dm.engine.GameEngine;
import dm.engine.ScriptedDiceRoller;
import dm.generate.SiteDresser;
import dm.generate.SiteSource;
import dm.model.ClockId;
import dm.model.Consumable;
import dm.model.Event;
import dm.model.Exit;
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
 * A fresh seed for each site. An extraction keeps the session and a failed dress
 * pass leaves the previous ending in place.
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
    void extractionContinuesWithTheSameWoundedHero() throws Exception {
        var seeds = new AtomicLong(40);
        var sites = SiteSource.generated(CONTENT, null, seeds::incrementAndGet);
        var log = new EventLog();
        var engine = boot(sites, log);
        engine.choosePregen("rogue");
        engine.useItem("rogue", Consumable.POTION);
        var rogue = engine.state().find("rogue").orElseThrow();
        log.append(new Event.EntitySpawned(Instant.now(), rogue.withHp(7)));
        engine.tickClock(ClockId.LIGHT);
        engine.crossExit(engine.room().exits().stream().filter(Exit::wayOut)
                .findFirst().orElseThrow().id());

        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        restart(WsHandler.forTest(engine, null, outbound::add, sites));
        await(outbound, ServerMessage.Scene.class);
        assertEquals("rogue", engine.pregen());
        assertEquals(7, engine.state().find("rogue").orElseThrow().hp());
        assertEquals(1, engine.scene().potions());
        assertEquals(1, engine.state().clock(ClockId.LIGHT).filled());
        assertEquals(42, engine.rooms().seed());
        assertNull(engine.scene().ending());
        assertEquals(2, log.events().stream().filter(Event.SiteLaidOut.class::isInstance).count());
        assertEquals(1, log.events().stream().filter(Event.PartySpawned.class::isInstance).count());
        await(outbound, ServerMessage.NarrationEnd.class);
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

        engine.crossExit(engine.room().exits().stream().filter(Exit::wayOut)
                .findFirst().orElseThrow().id());
        var before = log.events();
        var failing = SiteSource.generated(CONTENT, new SiteDresser(new ScriptedDmClient(),
                CONTENT.prompt("dress-site"), CONTENT.prompt("dress-room")),
                seeds::incrementAndGet);
        var outbound = new CopyOnWriteArrayList<ServerMessage>();
        restart(WsHandler.forTest(engine, null, outbound::add, failing));

        var error = await(outbound, ServerMessage.Error.class);
        assertTrue(error.message().contains("DESCEND AGAIN"));
        assertEquals(41, engine.rooms().seed(), "the site is unchanged");
        assertEquals(before, log.events(), "a failed dressing cannot start the next delve");
        assertTrue(engine.canDescend());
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
