package dm.model;

/** Closed set. The tileset defines the enum — the model can never name a prop that has no mesh. */
public enum PropType {
    SARCOPHAGUS,
    BRAZIER,
    PILLAR,
    RUBBLE,
    ALCOVE,
    DOOR,
    CONTAINER,
    STATUE,
    FURNITURE,
    REMAINS,
    SCENERY;

    /**
     * Whether a creature can stand on this prop's square. Derived from the type rather than
     * authored per prop: the tileset already decides whether a thing is a solid object or a
     * feature of a wall, and a per-prop flag would only be a chance to disagree with the mesh.
     * Appearance never changes this — a barrel and a chest are both {@link #CONTAINER}.
     */
    /**
     * Whether this prop stops a line of sight across its square (M5 phase 3a). Only what stands
     * taller than a person: a pillar or a statue. A sarcophagus, a brazier or a heap of rubble is
     * cover at most, and cover is phase 5.
     */
    public boolean blocksSight() {
        return this == PILLAR || this == STATUE;
    }

    public boolean blocksMovement() {
        return switch (this) {
            case SARCOPHAGUS, BRAZIER, PILLAR, RUBBLE, CONTAINER, STATUE, FURNITURE, REMAINS -> true;
            // The alcove is a recess, the door is a slab in a wall face, and scenery is dress
            // that does not occupy the square. Standing there is legal.
            case ALCOVE, DOOR, SCENERY -> false;
        };
    }
}
