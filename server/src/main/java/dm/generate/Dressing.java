package dm.generate;

import java.util.Map;

/**
 * What the dress pass decided, after validation — or what an authored room was written with.
 *
 * <p>M1 spec §8b grew this additively: every field past {@code propDescriptions} is nullable,
 * and null means "this dressing says nothing about it", so an authored room extracted by
 * {@code Dressings.of} and a generated one dressed by a model go through one compose path. The
 * lifetime rule: anything a model wrote is recorded, so for a generated room the secrets, the
 * fire lines and the door signs are dressing, and they fold.
 *
 * @param propDescriptions keyed by prop id, and containing only ids the generator placed. A hidden
 *                         prop's entry is what the party finds once it is revealed
 * @param revealHints      keyed by hidden prop id: where a careful search would find it, naming
 *                         its host
 * @param firesLit         the room's fires while they burn
 * @param firesMoved       the room once ALERT has put them out
 * @param theDoor          what the narrator knows about this room's doors; every door is open
 * @param exitSigns        keyed by exit id: what is heard or seen at a door with danger behind it
 *                         (§8c). Printed only while that danger is unreleased or alive
 */
public record Dressing(
        String name,
        String overview,
        String sensory,
        Map<String, String> propDescriptions,
        Map<String, String> revealHints,
        String firesLit,
        String firesMoved,
        String theDoor,
        Map<String, String> exitSigns
) {

    public Dressing {
        propDescriptions = propDescriptions == null ? Map.of() : Map.copyOf(propDescriptions);
        revealHints = revealHints == null ? null : Map.copyOf(revealHints);
        exitSigns = exitSigns == null ? null : Map.copyOf(exitSigns);
    }

    public Dressing(String name, String overview, String sensory,
                    Map<String, String> propDescriptions) {
        this(name, overview, sensory, propDescriptions, null, null, null, null, null);
    }

    /** A dressing that says nothing: what a stripped room is composed with. */
    public static Dressing empty() {
        return new Dressing(null, null, null, Map.of());
    }
}
