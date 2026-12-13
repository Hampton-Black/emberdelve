package dm.engine;

import dm.content.Dressings;
import dm.content.RoomDefinition;
import dm.generate.Dressing;
import dm.generate.SiteDressing;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * One delve's site, ready to play: its rooms as structure, where each room's words come from, and
 * the site call's words when there was one (M1 spec §8).
 *
 * <p>The authored site's words are its content files and it has no site dressing. A generated
 * site's words are the dress pass's, made before the site is played — a site is never handed to
 * the engine half-dressed, which is what keeps the placeholder from ever being read aloud.
 */
public record Site(Rooms rooms, Function<RoomDefinition, Dressing> dresser,
                   Optional<SiteDressing> dressing) {

    /** Rooms whose words are their own content files. */
    public static Site authored(Rooms rooms) {
        return new Site(rooms, Dressings::of, Optional.empty());
    }

    /** A generated site with the dress pass's words, keyed by room id. */
    public static Site dressed(Rooms rooms, SiteDressing site, Map<String, Dressing> byRoom) {
        var copy = Map.copyOf(byRoom);
        return new Site(rooms, room -> {
            var dressing = copy.get(room.roomId());
            if (dressing == null) {
                throw new IllegalStateException("The dress pass did not dress " + room.roomId());
            }
            return dressing;
        }, Optional.of(site));
    }

    /**
     * A generated site with no words, for a keyless server: there is no narrator to read the
     * placeholder aloud, and layout can still be walked.
     */
    public static Site undressed(Rooms rooms) {
        // Named by id so a keyless table has something to put on the lintel other than "null".
        return new Site(rooms, room -> new Dressing(room.roomId(), "", "", Map.of()),
                Optional.empty());
    }
}
