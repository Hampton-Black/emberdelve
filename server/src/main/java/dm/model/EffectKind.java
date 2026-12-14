package dm.model;

/**
 * What an {@link ActiveEffect} is. Phase 1's closed three (M5 spec §15c P1-Q2); phase 2 grows the
 * list and adds the interpreter that reads it.
 */
public enum EffectKind {
    /** On the ground. Its own attacks at disadvantage, melee attacks against it at advantage. */
    PRONE,
    /** Attacks against it at disadvantage; DEX saves at advantage. */
    DODGING,
    /** Leaving a foe's reach provokes nothing. */
    DISENGAGED
}
