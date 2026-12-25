package dm;

import dm.engine.GameEngine;
import dm.engine.Site;
import dm.generate.SiteDresser;
import dm.generate.SiteDressing;
import dm.model.Event;
import dm.region.Region;
import dm.region.RegionGenerator;
import dm.wire.ServerMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.EnumMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.LongSupplier;

/** Only the words for a surveyed layout can be prepared. Entry and all progress belong to the log. */
final class Expedition {
    private static final Logger log = LoggerFactory.getLogger(Expedition.class);

    @FunctionalInterface
    interface RoomPass {
        SiteDresser.DressedSite dress(SiteDresser.Layout layout, SiteDressing premise);
    }

    private final LongSupplier seeds;
    private final RoomPass dresser;
    private final String toolModel;
    private final String proseModel;
    private final EnumMap<Region.Place, Preparation> preparations = new EnumMap<>(Region.Place.class);

    Expedition(LongSupplier seeds, RoomPass dresser, String toolModel, String proseModel) {
        this.seeds = seeds;
        this.dresser = dresser;
        this.toolModel = toolModel;
        this.proseModel = proseModel;
    }

    void begin(GameEngine engine, String pregen) {
        clear();
        engine.usePregen(pregen.isBlank() ? "fighter" : pregen);
        var region = new RegionGenerator(engine.content()).generate(seeds.getAsLong());
        engine.log().append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION,
                region.seed(), toolModel, proseModel));
        engine.road().start(region, 96);
    }

    void clear() {
        preparations.values().forEach(job -> job.work().cancel(true));
        preparations.clear();
    }

    /** The socket owns the three slots. Workers only see the immutable survey and public premise. */
    private record Preparation(long started, FutureTask<Site> work) {}

    void sighted(Region region, Region.Place place) {
        if (dresser != null) preparations.computeIfAbsent(place, p -> start(region, p));
    }

    private Preparation start(Region region, Region.Place place) {
        var surveyed = region.site(place);
        var premise = premise(region, place);
        long started = System.nanoTime();
        log.info("DRESS place={} seed={} started", place, surveyed.seed());
        var work = new FutureTask<>(() -> {
            try {
                var words = dresser.dress(surveyed::rooms, premise);
                var site = Site.dressed(surveyed.toRooms(), words.site(), words.rooms());
                log.info("DRESS place={} seed={} total_ms={}", place, surveyed.seed(),
                        (System.nanoTime() - started) / 1_000_000);
                return site;
            } catch (RuntimeException failure) {
                log.warn("DRESS place={} seed={} failed after {} ms", place, surveyed.seed(),
                        (System.nanoTime() - started) / 1_000_000);
                throw failure;
            }
        });
        Thread.startVirtualThread(work);
        return new Preparation(started, work);
    }

    void enter(GameEngine engine, String actor, Region.Place place, long trace) {
        engine.requireEntrance(actor, place);
        var region = engine.state().region().orElseThrow();
        if (dresser == null) {
            log.info("CROSSING id={} place={} dress=off wait_ms=0", trace, place);
            engine.enterFromRoad(actor, place, Site.undressed(region.site(place).toRooms()));
            return;
        }
        long requested = System.nanoTime();
        var job = preparations.get(place);
        String status = job == null ? "cold" : switch (job.work().state()) {
            case SUCCESS -> "ready";
            case RUNNING -> "running";
            case FAILED, CANCELLED -> "failed";
        };
        if (job == null) {
            job = start(region, place);
            preparations.put(place, job);
        }
        Site site;
        try {
            site = job.work().get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SiteDresser.DressFailed("dressing interrupted");
        } catch (ExecutionException e) {
            // Report the failure at the door. Only an explicit second entry retries the pass.
            preparations.remove(place);
            if (e.getCause() instanceof RuntimeException failure) throw failure;
            throw new SiteDresser.DressFailed(String.valueOf(e.getCause()));
        } finally {
            log.info("CROSSING id={} place={} dress={} lead_ms={} wait_ms={}", trace, place, status,
                    Math.max(0, requested - job.started()) / 1_000_000, (System.nanoTime() - requested) / 1_000_000);
        }
        engine.enterFromRoad(actor, place, site);
    }

    private static SiteDressing premise(Region region, Region.Place place) {
        return switch (place) {
            case DROWNED_ABBEY -> region.lore().abbey();
            case ABANDONED_MINE, ANCIENT_PRISON -> new SiteDressing(place.title,
                    region.lore().premises().stream().filter(p -> p.place() == place)
                            .findFirst().orElseThrow().objective(), "");
        };
    }

    static ServerMessage.RegionOver report(GameEngine engine) {
        var state = engine.state();
        var t = state.travel().orElseThrow();
        return new ServerMessage.RegionOver(t.ending().orElseThrow(),
                t.completed().stream().sorted().map(p -> p.title).toList(), state.loot(), t.watches());
    }
}
