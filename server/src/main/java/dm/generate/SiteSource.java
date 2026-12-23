package dm.generate;

import dm.content.ContentLoader;
import dm.engine.Rooms;
import dm.engine.Site;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Where each delve's site comes from (M1 spec §9): the authored five, or a generated site laid
 * out and dressed before it is played.
 *
 * <p>A generated site takes the dress pass's time to make, so the next one can be started early
 * — when a delve ends, while the ending page is being read — and {@link #take()} waits only for
 * whatever is left of it.
 */
public final class SiteSource {

    private static final Logger log = LoggerFactory.getLogger(SiteSource.class);
    private static final ExecutorService MAKERS = Executors.newVirtualThreadPerTaskExecutor();

    private final Supplier<Site> make;
    private final boolean generated;
    private CompletableFuture<Site> next;

    private SiteSource(Supplier<Site> make, boolean generated) {
        this.make = make;
        this.generated = generated;
    }

    /** The authored five, every delve. */
    public static SiteSource authored(ContentLoader content, String... roomIds) {
        return new SiteSource(() -> Site.authored(Rooms.authored(content, roomIds)), false);
    }

    /**
     * A generated site per delve, on the seed {@code seeds} gives. With no dresser the site is
     * played undressed — only for a keyless server, which has no narrator to read the placeholder.
     */
    public static SiteSource generated(ContentLoader content, SiteDresser dresser,
                                       LongSupplier seeds) {
        return generated(content, dresser, seeds, Optional::empty);
    }

    public static SiteSource generated(ContentLoader content, SiteDresser dresser,
                                       LongSupplier seeds, Supplier<Optional<SiteDressing>> premise) {
        var generator = new SiteGenerator(content);
        return new SiteSource(() -> {
            long seed = seeds.getAsLong();
            var site = generator.generate(seed);
            log.info("laid out site, seed {}", seed);
            if (dresser == null) {
                log.info("undressed (no key):\n{}", SiteDumper.dump(site));
                return Site.undressed(site.toRooms());
            }
            long began = System.nanoTime();
            var dressed = premise.get().map(fixed -> dresser.dress(site, fixed))
                    .orElseGet(() -> dresser.dress(site));
            log.info("dressed site {} as \"{}\" in {}ms", seed, dressed.site().name(),
                    (System.nanoTime() - began) / 1_000_000);
            return Site.dressed(site.toRooms(), dressed.site(), dressed.rooms());
        }, true);
    }

    /** Whether each delve is a new site. */
    public boolean generated() {
        return generated;
    }

    /** Start making the next site now, if it is not already being made. */
    public synchronized void prefetch() {
        if (next == null) {
            next = CompletableFuture.supplyAsync(make, MAKERS);
        }
    }

    /**
     * The next site, made now or finished from a {@link #prefetch()}. A dress pass that failed
     * throws {@link SiteDresser.DressFailed}, and the next call starts a fresh one.
     */
    public Site take() {
        CompletableFuture<Site> making;
        synchronized (this) {
            prefetch();
            making = next;
            next = null;
        }
        try {
            return making.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw e;
        }
    }
}
