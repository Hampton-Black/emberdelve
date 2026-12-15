package dm.model;

/**
 * What a monster means to do this round (M5 spec §8), chosen per monster by the tools model once
 * per enemy round. Closed; the engine picks every square, target and roll inside it. With no
 * stance, a monster presses: its role's default.
 */
public enum Stance {
    /** Its role's default: close and fight. */
    PRESS,
    /** Stand its ground: fight whatever it can reach from where it is, and do not move. */
    HOLD,
    /** Stand by an ally and fight from there. */
    PROTECT,
    /** Withdraw out of reach, Disengaging if it must; a bow still shoots. */
    FALL_BACK,
    /** Make for a door and leave the fight through it. */
    FLEE
}
