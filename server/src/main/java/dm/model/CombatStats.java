package dm.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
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
 */
public record CombatStats(
        Map<Ability, Integer> abilities,
        int proficiency,
        Set<Ability> saveProficiencies,
        DamageType damageType,
        Map<DamageType, Defense> defenses
) {
    /** A creature with no stat block: every modifier 0, no proficiency, takes everything. */
    public static final CombatStats NONE = new CombatStats(
            Map.of(), 0, Set.of(), DamageType.BLUDGEONING, Map.of());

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
