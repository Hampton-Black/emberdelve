package dm.content;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dm.model.Ability;
import dm.model.CombatStats;
import dm.model.DamageType;
import dm.model.Defense;
import dm.model.Entity;
import dm.model.Skill;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A stat block as it appears on disk.
 *
 * <p>A hero's attack is derived: {@code attackAbility} plus {@code proficiency} to hit, the
 * ability alone on damage, so a level-up moves both without anyone editing two numbers. A
 * monster's stays flat, as the SRD prints it (M5 spec §3 item 1). Exactly one of the two must be
 * present; {@link ContentLoader} refuses a file that gives both or neither.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EntityDefinition(
        String id,
        String kind,
        String name,
        int ac,
        int maxHp,
        Integer toHit,
        String damageDice,
        Integer damageModifier,
        int speedFeet,
        Map<Ability, Integer> abilityModifiers,
        Map<Skill, Integer> skillModifiers,
        boolean isPlayerControlled,
        String description,
        String voice,
        List<String> names,
        int proficiency,
        Ability attackAbility,
        Set<Ability> saveProficiencies,
        DamageType damageType,
        Map<DamageType, Defense> defenses,
        List<dm.model.Effect> onHit,
        Set<dm.model.EffectKind> conditionImmunities,
        /** Class features, by name: a pregen's (M5 phase 3a). */
        Set<dm.model.Feature> features,
        /** The weapon's mastery property, for a pregen with Weapon Mastery. */
        dm.model.Mastery mastery,
        /** A ranged weapon: the rogue's shortbow. */
        RangedDefinition ranged,
        /** A caster's ability, spells and slots (M5 phase 3b). */
        dm.model.Spellcasting spellcasting
) {
    public EntityDefinition {
        names = names == null ? List.of() : List.copyOf(names);
        abilityModifiers = abilityModifiers == null ? Map.of() : Map.copyOf(abilityModifiers);
        saveProficiencies = saveProficiencies == null ? Set.of() : Set.copyOf(saveProficiencies);
        defenses = defenses == null ? Map.of() : Map.copyOf(defenses);
        onHit = onHit == null ? List.of() : List.copyOf(onHit);
        conditionImmunities = conditionImmunities == null ? Set.of()
                : Set.copyOf(conditionImmunities);
        features = features == null ? Set.of() : Set.copyOf(features);
        boolean derived = attackAbility != null;
        boolean flat = toHit != null || damageModifier != null;
        if (derived == flat) {
            throw new IllegalArgumentException("Entity " + id + " needs either attackAbility or"
                    + " a flat toHit and damageModifier, and not both");
        }
        if (!derived && (toHit == null || damageModifier == null)) {
            throw new IllegalArgumentException(
                    "Entity " + id + " has a flat attack, so it needs both toHit and damageModifier");
        }
        if (damageType == null) {
            throw new IllegalArgumentException("Entity " + id + " names no damageType");
        }
    }

    /** The same stat block with no class features and no weapon mastery: what a rules test
     *  written before phase 3a fights with. */
    public EntityDefinition withoutFeatures() {
        return new EntityDefinition(id, kind, name, ac, maxHp, toHit, damageDice, damageModifier,
                speedFeet, abilityModifiers, skillModifiers, isPlayerControlled, description, voice,
                names, proficiency, attackAbility, saveProficiencies, damageType, defenses, onHit,
                conditionImmunities, Set.of(), null, ranged, spellcasting);
    }

    /**
     * The skeleton as M4 and phases 1 and 2 had it: AC 12, 6 hp, +3 for 1d4+1, no bow. Only
     * {@link ContentLoader#phaseTwo()} asks for it.
     */
    EntityDefinition atM4Numbers() {
        return new EntityDefinition(id, kind, name, 12, 6, 3, "1d4", 1, speedFeet,
                Map.of(Ability.STR, -1, Ability.DEX, 2, Ability.CON, 0, Ability.INT, 0,
                        Ability.WIS, -1, Ability.CHA, -1),
                Map.of(Skill.ATHLETICS, 1, Skill.PERCEPTION, 1, Skill.INVESTIGATION, 0,
                        Skill.STEALTH, 6, Skill.PERSUASION, -1),
                isPlayerControlled, description, voice, names, proficiency, attackAbility,
                saveProficiencies, damageType, defenses, onHit, Set.of(), features, mastery,
                null, null);
    }

    /** Instantiate at full health at the given square. */
    public Entity spawn(String entityId, String roomId, int x, int y) {
        return spawn(entityId, name, roomId, x, y);
    }

    /**
     * The same, under another display name. {@code names} is the pool a second creature of this
     * kind draws from, so two skeletons in one site are never both Vessk (emberdelve-5yj).
     */
    public Entity spawn(String entityId, String displayName, String roomId, int x, int y) {
        return new Entity(entityId, kind, displayName, ac, maxHp, maxHp, attackBonus(),
                damageDice, damageBonus(), speedFeet, ability(Ability.DEX), roomId, x, y,
                isPlayerControlled, skillModifiers == null ? Map.of() : skillModifiers, false,
                stats());
    }

    /** To hit: derived for a hero, flat for a monster. */
    public int attackBonus() {
        return attackAbility != null ? ability(attackAbility) + proficiency : toHit;
    }

    /** On damage: the attack ability for a hero, flat for a monster. */
    public int damageBonus() {
        return attackAbility != null ? ability(attackAbility) : damageModifier;
    }

    public CombatStats stats() {
        return new CombatStats(abilityModifiers, proficiency, saveProficiencies, damageType,
                defenses, onHit, conditionImmunities, features,
                java.util.Optional.ofNullable(mastery),
                java.util.Optional.ofNullable(ranged)
                        .map(r -> r.resolve(abilityModifiers, proficiency)),
                java.util.Optional.ofNullable(spellcasting));
    }

    private int ability(Ability ability) {
        return abilityModifiers.getOrDefault(ability, 0);
    }
}
