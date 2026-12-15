package dm.model;

/**
 * What the combat bar can offer the active combatant. {@link CombatView#actions()} lists the ones
 * open right now, decided by the server; the client lights those and dims the rest.
 */
public enum CombatVerb { ATTACK, SHOVE, DASH, DISENGAGE, DODGE, POTION, STAND, GRAPPLE, ESCAPE,
    RELEASE,
    /** M5 phase 3a: class features, offered only to a hero who has them and can use them now. */
    SECOND_WIND, ACTION_SURGE, STEADY_AIM, CUNNING_DASH, CUNNING_DISENGAGE,
    /** A ranged attack, at a creature in {@code CombatView.rangedTargets}. */
    SHOOT,
    /** A spell, at a creature in one of {@code CombatView.spells} (phase 3b). */
    CAST,
    /** The cleric's Channel Divinity, each offered only when it would do something. */
    TURN_UNDEAD, PRESERVE_LIFE }
