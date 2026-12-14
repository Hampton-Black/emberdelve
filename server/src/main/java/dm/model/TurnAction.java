package dm.model;

/**
 * The actions that change nothing but the actor's own turn: what {@link Event.ActionTaken}
 * records. Attack and Shove have outcome events of their own.
 */
public enum TurnAction { DASH, DISENGAGE, DODGE }
