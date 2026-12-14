package dm.engine;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Picks a display name for a creature as it is minted (emberdelve-5yj, M1 spec §7d). The name is
 * recorded in {@code EntitySpawned} like everything else about the entity, so replay feeds the
 * recorded name back rather than drawing again.
 */
@FunctionalInterface
public interface NameDraw {

    /** {@code options} is never empty: names of this kind nobody in the site is using yet. */
    String pick(String entityId, List<String> options);

    /** The same names for the same site on the same build: a generated site's names are seeded. */
    static NameDraw seeded(long seed) {
        return (entityId, options) -> options.get(
                Math.floorMod(java.util.Objects.hash(seed, entityId), options.size()));
    }

    static NameDraw random() {
        return (entityId, options) -> options.get(ThreadLocalRandom.current().nextInt(options.size()));
    }
}
