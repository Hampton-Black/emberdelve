package dm.model;

/** How a creature takes one damage type. Absent from the map means it takes it as rolled. */
public enum Defense {
    /** Double. */
    VULNERABLE,
    /** Half, rounded down. */
    RESISTANT,
    /** None. */
    IMMUNE;

    public int apply(int rolled) {
        return switch (this) {
            case VULNERABLE -> rolled * 2;
            case RESISTANT -> rolled / 2;
            case IMMUNE -> 0;
        };
    }
}
