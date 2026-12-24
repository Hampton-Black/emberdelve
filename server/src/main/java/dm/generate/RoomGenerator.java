package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.model.Entity;
import dm.model.FloorType;
import dm.model.LightingPreset;
import dm.model.Square;
import dm.model.WallType;
import dm.region.Encounter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * The whole deterministic half of generation, behind one call.
 *
 * <p>An illegal arrangement is reseeded rather than repaired. Repair means writing a second
 * placer that undoes the first one's decisions, and the two would disagree the moment either
 * changed; a fresh seed is a handful of microseconds and cannot introduce a case the validator
 * has not already seen.
 */
public final class RoomGenerator {

    private static final Logger log = LoggerFactory.getLogger(RoomGenerator.class);

    /** A kit that cannot produce a legal room in this many tries is a broken kit, not bad luck. */
    private static final int MAX_ATTEMPTS = 50;

    private final ContentLoader content;

    public RoomGenerator(ContentLoader content) {
        this.content = content;
    }

    /** Record the actual opponent along with the floor. Replay needs neither a kit nor a stat draw. */
    public record Clearing(RoomDefinition room, Entity opponent) {}

    public Clearing clearing(long seed, Encounter encounter, boolean camping) {
        var random = new GenRandom(seed);
        var shape = new RoomShape(random.between(8, 10), random.between(7, 9),
                FloorType.GRASS, WallType.THICKET, camping ? LightingPreset.MOONLIT : LightingPreset.DAYLIGHT);
        var start = new Square(random.between(2, shape.width() - 3), 1);
        var violations = SpatialValidator.check(shape, List.of(), start);
        if (!violations.isEmpty()) throw new IllegalStateException(violations.toString());
        var hero = new RoomDefinition.Point(start.x(), start.y());
        var foe = new RoomDefinition.Point(random.between(1, shape.width() - 2), shape.height() - 2);
        var room = new RoomDefinition("clearing", "Woodland Clearing", shape.width(), shape.height(),
                shape.floorType(), shape.wallType(), shape.lighting(), List.of(), List.of(),
                new RoomDefinition.StartPositions(List.of(hero), foe),
                new RoomDefinition.DmNotes("A clearing ringed by rock and tangled trees.",
                        "Leaves rustle overhead.", null, null, null));
        String kind = encounter.name().toLowerCase(java.util.Locale.ROOT);
        return new Clearing(room, content.entity(kind).spawn(kind, room.roomId(), foe.x(), foe.y()));
    }

    public GeneratedRoom generate(String kitId, long seed) {
        var kit = content.kit(kitId);

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long attemptSeed = seed + attempt;
            var random = new GenRandom(attemptSeed);
            var shape = ShapeGenerator.generate(random, kit);

            var partyStart = new Square(shape.width() / 2, 0);
            var props = PropPlacer.place(random, kit, shape, partyStart);

            var violations = SpatialValidator.check(shape, props, partyStart);
            if (!violations.isEmpty()) {
                log.debug("seed {} rejected: {}", attemptSeed, violations);
                continue;
            }

            var skeletonSpawn = spawnAwayFrom(shape, props, partyStart);
            if (skeletonSpawn == null) {
                continue;
            }
            // The fold still opens in WorldState.EMPTY's room ("crypt"). A generated session
            // is one room in that world; naming it generated-{seed} would fail the engine's
            // entrance assertion and look up a room the map does not hold.
            return new GeneratedRoom(
                    kitId, shape, props, partyStart, skeletonSpawn);
        }
        throw new IllegalStateException(
                "Kit '" + kitId + "' produced no legal room in " + MAX_ATTEMPTS + " attempts");
    }

    /** The far half of the room, so a hostile does not arrive in the player's lap. */
    private static Square spawnAwayFrom(RoomShape shape, List<dm.model.Prop> props,
                                        Square partyStart) {
        for (int row = shape.height() - 1; row >= shape.height() / 2; row--) {
            for (int column = 0; column < shape.width(); column++) {
                // Copied into finals: a for-loop variable is not effectively final and cannot
                // be captured by the lambda below.
                final int x = column;
                final int y = row;

                var square = new Square(x, y);
                if (square.equals(partyStart)) {
                    continue;
                }
                boolean occupied = props.stream().anyMatch(p -> p.x() == x && p.y() == y);
                if (!occupied) {
                    return square;
                }
            }
        }
        return null;
    }
}
