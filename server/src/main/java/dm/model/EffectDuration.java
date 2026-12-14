package dm.model;

/** When an effect ends without anyone ending it. The engine appends the {@link Event.EffectEnded}. */
public enum EffectDuration {
    /** Dodge: until the start of the holder's next turn. */
    UNTIL_HOLDER_TURN_START,
    /** Disengage: until the end of the holder's current turn. */
    UNTIL_HOLDER_TURN_END,
    /** Prone: until the holder stands, or the fight ends. */
    UNTIL_REMOVED,
    /**
     * Content only: "until the end of its next turn" (the ghoul's paralysis). The engine resolves
     * it, when the effect lands, to {@code UNTIL_REMOVED} with the round it runs out in, so no
     * applied effect ever carries it.
     */
    UNTIL_HOLDER_NEXT_TURN_END
}
