package dm.content;

import dm.model.Ability;
import dm.model.DamageType;
import dm.model.Mastery;
import dm.model.RangedAttack;

import java.util.Optional;

/**
 * A ranged weapon as content: a hero's derives its numbers from {@code ability} and proficiency,
 * a monster's carries a flat {@code toHit} and {@code damageModifier}, as melee does.
 */
public record RangedDefinition(String weapon, String damageDice, DamageType damageType,
                               Ability ability, Integer toHit, Integer damageModifier,
                               int normalFeet, int longFeet, Mastery mastery) {

    RangedAttack resolve(java.util.Map<Ability, Integer> abilities, int proficiency) {
        int hit = ability != null ? abilities.getOrDefault(ability, 0) + proficiency
                : (toHit == null ? 0 : toHit);
        int bonus = ability != null ? abilities.getOrDefault(ability, 0)
                : (damageModifier == null ? 0 : damageModifier);
        return new RangedAttack(weapon, damageDice, damageType, hit, bonus, normalFeet / 5,
                longFeet / 5, Optional.ofNullable(mastery));
    }
}
