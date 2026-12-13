package dm.generate;

import dm.content.ContentLoader;

/**
 * A whole generated site as text: what {@code --dump <seed>} prints, with no key and no server.
 * M1 spec §9. The mush check (§10) reads twenty of these before any session is played.
 */
public final class SiteDumper {

    private SiteDumper() {
    }

    public static String dump(ContentLoader content, long seed) {
        var layout = LayoutGenerator.generate(seed);
        return "site, seed " + seed + "\n" + layout.dump();
    }
}
