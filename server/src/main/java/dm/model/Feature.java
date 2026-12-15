package dm.model;

/**
 * A class feature a pregen's stat block carries, or a monster's trait (M5 phase 3a, spec §3 items
 * 13 and 16, §8). Closed,
 * like every enum the engine reads: a feature is a rule in the engine, never a string in content.
 * Transcribed from SRD 5.2.1 at level 3.
 */
public enum Feature {
    /** Fighter. Bonus action: regain 1d10 + fighter level. Two uses; a rest regains one. */
    SECOND_WIND(2, 1),
    /** Fighter. One more action this turn. One use; a rest regains it. */
    ACTION_SURGE(1, 1),
    /** Champion. A weapon attack crits on a natural 19 or 20. */
    IMPROVED_CRITICAL(0, 0),
    /** Champion. Advantage on initiative and on Athletics checks. */
    REMARKABLE_ATHLETE(0, 0),
    /**
     * Rogue. Once a turn, 2d6 more on a hit with advantage, or with an ally beside the target
     * and no disadvantage. Every rogue weapon here is finesse or ranged.
     */
    SNEAK_ATTACK(0, 0),
    /** Rogue. Dash or Disengage as a bonus action. Hide waits on stealth rules. */
    CUNNING_ACTION(0, 0),
    /** Rogue. Bonus action, before moving: advantage on the next attack this turn; speed 0. */
    STEADY_AIM(0, 0),
    /** Cleric. Two uses a delve; a rest regains one. Spent through Turn Undead or Preserve Life. */
    CHANNEL_DIVINITY(2, 1),
    /**
     * Cleric, Channel Divinity, an action: each Undead within 30 feet makes a WIS save or is
     * frightened and incapacitated for a minute, fleeing; it ends early on any damage.
     */
    TURN_UNDEAD(0, 0),
    /**
     * Life Domain, Channel Divinity, an action: up to 15 hit points shared among bloodied
     * creatures within 30 feet, none above half its maximum. Alone, that is the cleric.
     */
    PRESERVE_LIFE(0, 0),
    /** Life Domain. A slot's healing restores 2 + the slot's level more. */
    DISCIPLE_OF_LIFE(0, 0),
    /** Evoker. A damaging cantrip that misses, or is saved against, still deals half. */
    POTENT_CANTRIP(0, 0),
    /**
     * Wizard. Once a delve, on a rest: slots back whose levels add up to 2 at most (half the
     * wizard's level, rounded up), the highest spent first.
     */
    ARCANE_RECOVERY(1, 0),
    // ---- Monster traits (SRD 5.2.1) ----

    /**
     * Zombie. Dropped to 0 by damage that is neither radiant nor from a critical hit, it makes a
     * CON save (DC 5 + the damage taken) and drops to 1 instead on a success.
     */
    UNDEAD_FORTITUDE(0, 0),
    /** Goblin. Disengage as a bonus action. Hide waits on stealth rules, as Cunning Action's does. */
    NIMBLE_ESCAPE(0, 0),
    /** Hobgoblin. Advantage on an attack while an ally that can act stands beside the target. */
    PACK_TACTICS(0, 0),
    /** Goblin. 1d4 more damage on a hit whose attack roll had advantage. */
    ADVANTAGE_DIE(0, 0),
    /** Owlbear. Its Attack is two attacks, each against whoever it can still reach. */
    MULTIATTACK(0, 0),
    /** Giant bat. Flies: its path passes over furniture, though it cannot stop on any. */
    FLIES(0, 0),
    /**
     * Gray ooze. A melee weapon that damages it takes a cumulative -1 to hit, to -4 (SRD's -5
     * destroys the weapon, and a hero here has one). Its pseudopod's armor rider is its onHit.
     */
    CORROSIVE_FORM(0, 0),
    /**
     * Giant spider. Web, an action at one creature within 60 feet in sight: DEX save DC 13 or
     * restrained until it tears free. One use, recharged on a 5 or 6 at the start of its turn.
     */
    WEB(1, 0),
    /** Skeleton, zombie, ghoul: Undead, which is what Turn Undead turns. A type, kept as a trait. */
    UNDEAD(0, 0);

    private final int uses;
    private final int restRegains;

    Feature(int uses, int restRegains) {
        this.uses = uses;
        this.restRegains = restRegains;
    }

    /** Uses a delve starts with; 0 for a feature that is not counted. */
    public int uses() {
        return uses;
    }

    public boolean isCounted() {
        return uses > 0;
    }

    /** The counted pool a use comes out of: Channel Divinity's options spend Channel Divinity. */
    public Feature pool() {
        return this == TURN_UNDEAD || this == PRESERVE_LIFE ? CHANNEL_DIVINITY : this;
    }

    /** What M4's rest gives back: SRD's short rest, which the rest stands in for (spec §7). */
    public int restRegains() {
        return restRegains;
    }
}
