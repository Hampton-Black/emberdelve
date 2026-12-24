package dm.region;

/** The sign is public a watch before the meeting. Only the engine knows what made it. */
public enum Encounter {
    WOLF("Fresh paw prints cross the path.", "A wolf"),
    GOBLIN("Small boot prints lead away through the mud.", "A goblin"),
    BAT("A scatter of fresh droppings stains the rocks.", "A giant bat");

    public final String sign;
    public final String subject;

    Encounter(String sign, String subject) {
        this.sign = sign;
        this.subject = subject;
    }

    public static Encounter in(Geography.Terrain terrain) {
        return switch (terrain) {
            case GRASS, WOODS -> WOLF;
            case HILLS, MOUNTAIN -> BAT;
            case RIVER, EXPOSED_SHORE, DEEP_WATER -> GOBLIN;
        };
    }

    public enum Reaction {
        HOSTILE, WARY, FRIENDLY;

        public static Reaction of(int total) {
            return total <= 5 ? HOSTILE : total <= 8 ? WARY : FRIENDLY;
        }
    }
}
