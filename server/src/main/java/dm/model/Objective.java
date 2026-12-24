package dm.model;

import dm.content.RoomDefinition;

import java.util.List;

/** The three prizes that count at a way out. All use the existing takeable chest. */
public enum Objective {
    RELIQUARY("reliquary", "reliquary"),
    EQUIPMENT("equipment-cache", "equipment cache"),
    WARD("ward", "ward");

    public final String id;
    public final String label;

    Objective(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public static boolean isObjective(String id) {
        for (var prize : values()) {
            if (prize.id.equals(id)) return true;
        }
        return false;
    }

    /** Read the recorded layout. Authored and single-room sessions default to the reliquary. */
    public static Objective of(List<RoomDefinition> rooms) {
        for (var room : rooms) {
            if (room.role() != RoomRole.OBJECTIVE) continue;
            for (var prop : room.props()) {
                for (var prize : values()) {
                    if (prize.id.equals(prop.id())) return prize;
                }
            }
        }
        return RELIQUARY;
    }
}
