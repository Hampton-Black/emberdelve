package dm.content;

import dm.generate.Dressing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The seam between a room's structure and its words.
 *
 * <p>M3 §5a split a room three ways — structure, dressing, secrets. M1 §8b amended it: for a
 * generated room the secrets, fire lines, door copy and door signs are model-written, so they are
 * dressing and they fold. The split survives as a lifetime rule — anything a model wrote is
 * recorded — and an authored room, whose words are all on disk, is extracted into the same record
 * so both kinds of room go through one compose path.
 */
public final class Dressings {

    private Dressings() {
    }

    /** The dressing an authored room was written with. */
    public static Dressing of(RoomDefinition room) {
        var descriptions = new LinkedHashMap<String, String>();
        var hints = new LinkedHashMap<String, String>();
        for (var prop : room.props()) {
            if (prop.description() != null && !prop.description().isBlank()) {
                descriptions.put(prop.id(), prop.description());
            }
            if (prop.hidden() && prop.revealHint() != null && !prop.revealHint().isBlank()) {
                hints.put(prop.id(), prop.revealHint());
            }
        }
        var fires = room.fires();
        return new Dressing(
                room.name(),
                room.dmNotes().overview(),
                room.dmNotes().sensory(),
                Map.copyOf(descriptions),
                Map.copyOf(hints),
                fires == null ? null : fires.lit(),
                fires == null ? null : fires.moved(),
                room.dmNotes().theDoor(),
                room.dmNotes().exitSigns());
    }

    /**
     * The room with everything {@link #of} would extract taken out: its structure, as
     * {@code SiteLaidOut} records it. {@code applyTo(stripped(room), of(room))} is the room, and
     * the authored sarcophagus notes — crypt-only stage direction no model ever writes — stay.
     */
    public static RoomDefinition stripped(RoomDefinition room) {
        List<RoomDefinition.PropDefinition> props = room.props().stream()
                .map(p -> new RoomDefinition.PropDefinition(
                        p.id(), p.type(), p.x(), p.y(), p.rotation(), p.hidden(), "",
                        null, p.contains(), p.actions(), p.appearance(), p.host()))
                .toList();
        var fires = room.fires() == null ? null
                : new RoomDefinition.Fires(null, room.fires().to(), null);
        return new RoomDefinition(room.roomId(), null, room.width(), room.height(),
                room.floorType(), room.wallType(), room.lighting(), props, room.exits(),
                room.startPositions(),
                new RoomDefinition.DmNotes(null, null, room.dmNotes().theSarcophagus(),
                        room.dmNotes().theSarcophagusOpened(), null, null),
                fires, room.occupants(), room.role());
    }

    /**
     * The same room wearing different words.
     *
     * <p>A prop the dressing skipped gets an empty description rather than keeping the one it
     * had. Holding the old text would mean a room that is half one dressing and half another, and
     * {@code DmService.worldState} already omits the description tail when it is blank.
     *
     * <p>The fields M1 added are applied only where the dressing says something: a null hint,
     * fire line or door note leaves the room's own, so a dressing recorded before they existed
     * still composes.
     */
    public static RoomDefinition applyTo(RoomDefinition room, Dressing dressing) {
        var hints = dressing.revealHints();
        List<RoomDefinition.PropDefinition> props = room.props().stream()
                .map(p -> new RoomDefinition.PropDefinition(
                        p.id(), p.type(), p.x(), p.y(), p.rotation(), p.hidden(),
                        dressing.propDescriptions().getOrDefault(p.id(), ""),
                        hints != null && hints.containsKey(p.id()) ? hints.get(p.id())
                                : p.revealHint(),
                        p.contains(), p.actions(), p.appearance(), p.host()))
                .toList();

        var fires = room.fires();
        if (fires != null) {
            fires = new RoomDefinition.Fires(
                    dressing.firesLit() != null ? dressing.firesLit() : fires.lit(),
                    fires.to(),
                    dressing.firesMoved() != null ? dressing.firesMoved() : fires.moved());
        }

        return new RoomDefinition(
                room.roomId(),
                dressing.name(),
                room.width(),
                room.height(),
                room.floorType(),
                room.wallType(),
                room.lighting(),
                props,
                room.exits(),
                room.startPositions(),
                new RoomDefinition.DmNotes(
                        dressing.overview(),
                        dressing.sensory(),
                        room.dmNotes().theSarcophagus(),
                        room.dmNotes().theSarcophagusOpened(),
                        dressing.theDoor() != null ? dressing.theDoor() : room.dmNotes().theDoor(),
                        dressing.exitSigns() != null ? dressing.exitSigns()
                                : room.dmNotes().exitSigns()),
                fires,
                room.occupants(),
                room.role());
    }
}
