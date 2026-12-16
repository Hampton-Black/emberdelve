package dm.model;

/**
 * What an {@link ActiveEffect} is: phase 1's three (M5 spec §15c P1-Q2), and since phase 2 the
 * nine conditions of §3 item 9, read from SRD 5.2.1's rules glossary. What each one does lives in
 * {@code CombatEngine}; here is only the name and a line.
 */
public enum EffectKind {
    /** On the ground. Its own attacks at disadvantage, melee attacks against it at advantage. */
    PRONE,
    /** Attacks against it at disadvantage; DEX saves at advantage. */
    DODGING,
    /** Leaving a foe's reach provokes nothing. */
    DISENGAGED,
    /** Attacks against it at advantage, its own at disadvantage. */
    BLINDED,
    /** Its attacks at disadvantage; it cannot willingly move closer to the source. */
    FRIGHTENED,
    /** Speed 0; its attacks at disadvantage against anyone but the grappler. */
    GRAPPLED,
    /** No action, bonus action or reaction. */
    INCAPACITATED,
    /** Incapacitated, speed 0, fails STR and DEX saves; attacks against it at advantage, and a
     *  hit from within 5 feet is a critical hit. */
    PARALYZED,
    /** Its attacks at disadvantage. */
    POISONED,
    /** Speed 0; attacks against it at advantage, its own at disadvantage; DEX saves at
     *  disadvantage. */
    RESTRAINED,
    /** Incapacitated and prone, speed 0, fails STR and DEX saves; attacks against it at
     *  advantage, a hit from within 5 feet is a critical hit. Still prone when it ends. */
    UNCONSCIOUS,
    /** Steady Aim: advantage on its next attack this turn. Spent by that attack. */
    AIMING,
    /** Steady Aim: speed 0 until the end of the turn. */
    STEADIED,
    /** Vex: advantage on the holder's next attack against the effect's source. */
    VEXING,
    /** Shield of Faith: +2 AC, while its caster concentrates. */
    WARDED,
    /** Guiding Bolt: the next attack against it has advantage. Spent by that attack. */
    LIT,
    /** Ray of Frost: speed 10 feet less until the start of the caster's next turn. */
    CHILLED,
    /** Shield: +5 AC until the start of the holder's next turn. */
    SHIELDED,
    /** Turn Undead: flees its turner; its fear and incapacity end with this, on any damage. */
    TURNED,
    /** A gray ooze's pseudopod: -1 AC each, never below 10. For the fight. */
    CORRODED,
    /** Corrosive Form: the holder's melee weapon, -1 to hit each, to -4. For the fight. */
    DULLED,
    /** A giant spider's web: marks the restraint it brings, which an Escape tears free of. */
    WEBBED;

    /** Dodge, Disengage and Steady Aim are things a creature does, not conditions put on it. */
    public boolean isCondition() {
        return this != DODGING && this != DISENGAGED && this != AIMING && this != STEADIED
                && this != VEXING && this != WARDED && this != LIT && this != CHILLED
                && this != SHIELDED && this != TURNED && this != CORRODED && this != DULLED
                && this != WEBBED;
    }

    /** As the narrator says it: "Roderick is paralyzed". */
    public String word() {
        return this == PRONE ? "knocked prone" : name().toLowerCase(java.util.Locale.ROOT);
    }
}
