package dm.model;

/**
 * SRD damage types. Every attack in content names one, and a defense is keyed by one, so phase 2's
 * spells cannot arrive without saying what they deal (M5 spec §15b).
 */
public enum DamageType {
    ACID, BLUDGEONING, COLD, FIRE, FORCE, LIGHTNING, NECROTIC, PIERCING, POISON, PSYCHIC,
    RADIANT, SLASHING, THUNDER
}
