package dm.model;

/** When an effect ends without anyone ending it. The engine appends the {@link Event.EffectEnded}. */
public enum EffectDuration {
    /** Dodge: until the start of the holder's next turn. */
    UNTIL_HOLDER_TURN_START,
    /** Disengage: until the end of the holder's current turn. */
    UNTIL_HOLDER_TURN_END,
    /** Prone: until the holder stands, or the fight ends. */
    UNTIL_REMOVED
}
