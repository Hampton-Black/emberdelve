package dm.model;

/**
 * What the combat bar can offer the active combatant. {@link CombatView#actions()} lists the ones
 * open right now, decided by the server; the client lights those and dims the rest.
 */
public enum CombatVerb { ATTACK, SHOVE, DASH, DISENGAGE, DODGE, POTION, STAND, GRAPPLE, ESCAPE,
    RELEASE }
