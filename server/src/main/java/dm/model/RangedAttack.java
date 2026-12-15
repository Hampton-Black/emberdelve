package dm.model;

import java.util.Optional;

/**
 * A creature's ranged weapon (M5 phase 3a), already resolved to numbers: the rogue's shortbow.
 * Ranges are in squares of 5 feet. Beyond {@code normalSquares} the attack has disadvantage;
 * beyond {@code longSquares} it cannot be made.
 */
public record RangedAttack(String weapon, String damageDice, DamageType damageType, int toHit,
                           int damageModifier, int normalSquares, int longSquares,
                           Optional<Mastery> mastery) {
    public RangedAttack {
        if (weapon == null || damageDice == null || damageType == null) {
            throw new IllegalArgumentException("a ranged attack needs a weapon, dice and a type");
        }
        if (normalSquares < 1 || longSquares < normalSquares) {
            throw new IllegalArgumentException("ranges must be 1 <= normal <= long");
        }
        mastery = mastery == null ? Optional.empty() : mastery;
    }
}
