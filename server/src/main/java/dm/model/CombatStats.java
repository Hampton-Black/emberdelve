package dm.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The part of a stat block the phase 1 rules read: ability modifiers, proficiency, which saves a
 * creature is proficient in, what its one attack deals, and how it takes each damage type.
 *
 * <p>On the entity rather than the content definition because the fold has no
 * {@code ContentLoader} (M5 spec §5a): a shove's DC and a save's modifier are read from the
 * entity the log spawned, so a content edit after a session was recorded changes nothing about
 * how that session replays.
 *
 * @param onHit what the creature's attack does to a creature it hits, after the damage: the
 *              first trigger (M5 spec §4), and the ghoul's paralysis. Empty for most.
 * @param conditionImmunities conditions that never land on it (an undead is never poisoned)
 */
public record CombatStats(
        Map<Ability, Integer> abilities,
        int proficiency,
        Set<Ability> saveProficiencies,
        DamageType damageType,
        Map<DamageType, Defense> defenses,
        List<Effect> onHit,
        Set<EffectKind> conditionImmunities,
        /** Class features (M5 phase 3a). Empty for every monster. */
        Set<Feature> features,
        /** The wielded weapon's mastery, for a hero with Weapon Mastery (M5 phase 3a). */
        java.util.Optional<Mastery> mastery,
        /** A ranged weapon, if it carries one (M5 phase 3a). */
        java.util.Optional<RangedAttack> ranged,
        /** What it casts, and with what (M5 phase 3b). Empty for every martial creature. */
        java.util.Optional<Spellcasting> spellcasting
) {
    /** A creature with no stat block: every modifier 0, no proficiency, takes everything. */
    public static final CombatStats NONE = new CombatStats(
            Map.of(), 0, Set.of(), DamageType.BLUDGEONING, Map.of());

    /** Phase 1's shape: an attack with nothing riding on it. */
    public CombatStats(Map<Ability, Integer> abilities, int proficiency,
                       Set<Ability> saveProficiencies, DamageType damageType,
                       Map<DamageType, Defense> defenses) {
        this(abilities, proficiency, saveProficiencies, damageType, defenses, List.of(),
                Set.of());
    }

    /** Phase 2's shape: no class features. */
    public CombatStats(Map<Ability, Integer> abilities, int proficiency,
                       Set<Ability> saveProficiencies, DamageType damageType,
                       Map<DamageType, Defense> defenses, List<Effect> onHit,
                       Set<EffectKind> conditionImmunities) {
        this(abilities, proficiency, saveProficiencies, damageType, defenses, onHit,
                conditionImmunities, Set.of(), java.util.Optional.empty(),
                java.util.Optional.empty());
    }

    /** Phase 3a's shape: no spells. */
    public CombatStats(Map<Ability, Integer> abilities, int proficiency,
                       Set<Ability> saveProficiencies, DamageType damageType,
                       Map<DamageType, Defense> defenses, List<Effect> onHit,
                       Set<EffectKind> conditionImmunities, Set<Feature> features,
                       java.util.Optional<Mastery> mastery,
                       java.util.Optional<RangedAttack> ranged) {
        this(abilities, proficiency, saveProficiencies, damageType, defenses, onHit,
                conditionImmunities, features, mastery, ranged, java.util.Optional.empty());
    }

    public CombatStats {
        var orderedAbilities = new EnumMap<Ability, Integer>(Ability.class);
        if (abilities != null) {
            orderedAbilities.putAll(abilities);
        }
        abilities = Collections.unmodifiableMap(orderedAbilities);
        var saves = EnumSet.noneOf(Ability.class);
        if (saveProficiencies != null) {
            saves.addAll(saveProficiencies);
        }
        saveProficiencies = Collections.unmodifiableSet(saves);
        damageType = damageType == null ? DamageType.BLUDGEONING : damageType;
        var orderedDefenses = new EnumMap<DamageType, Defense>(DamageType.class);
        if (defenses != null) {
            orderedDefenses.putAll(defenses);
        }
        defenses = Collections.unmodifiableMap(orderedDefenses);
        onHit = onHit == null ? List.of() : List.copyOf(onHit);
        var immune = EnumSet.noneOf(EffectKind.class);
        if (conditionImmunities != null) {
            immune.addAll(conditionImmunities);
        }
        conditionImmunities = Collections.unmodifiableSet(immune);
        var has = EnumSet.noneOf(Feature.class);
        if (features != null) {
            has.addAll(features);
        }
        features = Collections.unmodifiableSet(has);
        mastery = mastery == null ? java.util.Optional.empty() : mastery;
        ranged = ranged == null ? java.util.Optional.empty() : ranged;
        spellcasting = spellcasting == null ? java.util.Optional.empty() : spellcasting;
    }

    /** Proficiency plus the casting ability's modifier: a spell attack's bonus. */
    public int spellAttackBonus() {
        return spellcasting.map(c -> proficiency + modifier(c.ability())).orElse(0);
    }

    /** 8 + proficiency + the casting ability's modifier. */
    public int spellSaveDc() {
        return 8 + spellAttackBonus();
    }

    public boolean has(Feature feature) {
        return features.contains(feature);
    }

    /** The same stat block, with {@code effects} riding on its attack. */
    public CombatStats withOnHit(List<Effect> effects) {
        return new CombatStats(abilities, proficiency, saveProficiencies, damageType, defenses,
                effects, conditionImmunities, features, mastery, ranged);
    }

    public int modifier(Ability ability) {
        return abilities.getOrDefault(ability, 0);
    }

    /** The modifier on a saving throw: the ability, plus proficiency where it applies. */
    public int saveModifier(Ability ability) {
        return modifier(ability) + (saveProficiencies.contains(ability) ? proficiency : 0);
    }

    /** What lands after the creature's defense against {@code type}. */
    public int damageTaken(DamageType type, int rolled) {
        var defense = defenses.get(type);
        return defense == null ? rolled : defense.apply(rolled);
    }
}
