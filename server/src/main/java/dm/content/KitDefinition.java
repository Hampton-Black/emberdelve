package dm.content;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dm.model.FloorType;
import dm.model.LightingPreset;
import dm.model.PropType;
import dm.model.WallType;

import java.util.List;

/**
 * A generator kit as it appears on disk: the closed set of tiles and props a generated room
 * may draw from.
 *
 * <p>This is the first real content-as-data schema in the project and its shape is meant to
 * outlive M1 — the rules engine will load monsters and spells the same way. It is deliberately
 * a palette and not a template: the kit says what <em>may</em> appear and in what quantity,
 * and the generator decides what does.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KitDefinition(
        String kitId,
        List<FloorType> floors,
        List<WallType> walls,
        List<LightingPreset> lightings,
        IntRange size,
        List<PropEntry> props
) {

    /** Inclusive on both ends. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IntRange(int min, int max) {
    }

    /**
     * How many of a prop type a room may hold.
     *
     * <p>{@code minCount} holds for furniture while the room has a free square for it. For edge
     * clutter (rubble, scenery, coffins, candle groups) it is a target: the placer leaves a piece
     * out rather than stand it in the aisle ({@code PropPlacer.mayFallShort}).
     *
     * @param unique whether a room may hold at most one, regardless of {@code maxCount} — a
     *               chamber with three sarcophagi reads as a warehouse, not a crypt
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PropEntry(PropType type, int minCount, int maxCount, boolean unique,
                            List<String> appearances) {

        /**
         * The kit's appearance layer (M1 spec §7a): which looks of this type the kit draws from,
         * out of the closed {@code Appearances} set, so a model never chooses a mesh. Empty means
         * the type's default look.
         */
        public PropEntry {
            appearances = appearances == null ? List.of() : List.copyOf(appearances);
            for (var look : appearances) {
                if (!dm.model.Appearances.isKnown(type, look)) {
                    throw new IllegalArgumentException(
                            "kit appearance '" + look + "' is not a look of " + type);
                }
            }
        }

        public PropEntry(PropType type, int minCount, int maxCount, boolean unique) {
            this(type, minCount, maxCount, unique, List.of());
        }
    }
}
