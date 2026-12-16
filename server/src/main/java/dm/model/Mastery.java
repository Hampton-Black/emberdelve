package dm.model;

/**
 * A weapon's mastery property (SRD 5.2.1), used by a hero whose class has Weapon Mastery (M5 spec
 * §3 item 17). Closed, and grown as the kits need: the fighter's battleaxe topples and the rogue's
 * shortsword and shortbow vex. Sap, Push, Graze, Slow, Cleave and Nick arrive with a weapon that
 * has them.
 */
public enum Mastery {
    /** On a hit: a CON save against 8 + attack ability + proficiency, or prone. */
    TOPPLE,
    /** On a hit that deals damage: advantage on the next attack against that creature before the
     *  end of the attacker's next turn. */
    VEX
}
