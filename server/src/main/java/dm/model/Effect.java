package dm.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.List;
import java.util.Optional;

/**
 * What a rule does to a creature, as data (M5 spec §4). The engine's interpreter is the only
 * thing that reads these; content carries them (a monster's attack riders, later a spell). The
 * vocabulary is closed: a type the loader does not know fails at boot, never mid-fight.
 *
 * <p>Phase 2 builds the two the effect engine needs — a condition and the save that gates it.
 * The rest of §4's list (damage outside an attack, heal, forced movement, modify, summon) arrives
 * with the first content that uses it, not before.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "effect")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Effect.ApplyCondition.class, name = "condition"),
        @JsonSubTypes.Type(value = Effect.Save.class, name = "save"),
        @JsonSubTypes.Type(value = Effect.Damage.class, name = "damage"),
})
public sealed interface Effect {

    /**
     * Put {@code kind} on the target.
     *
     * @param rounds   0 for no limit; otherwise it ends at the end of the holder's turn in the
     *                 round it has lasted that many rounds (one minute is ten)
     * @param saveEnds empty, or the save the holder repeats at the end of each of its turns
     */
    record ApplyCondition(EffectKind kind, EffectDuration duration, int rounds,
                          Optional<SaveEnds> saveEnds) implements Effect {
        public ApplyCondition {
            if (kind == null || duration == null) {
                throw new IllegalArgumentException("a condition needs a kind and a duration");
            }
            if (rounds < 0) {
                throw new IllegalArgumentException("rounds cannot be negative: " + rounds);
            }
            saveEnds = saveEnds == null ? Optional.empty() : saveEnds;
        }
    }

    /**
     * Damage outside the attack's own: a giant spider's poison riding on its bite (M5 phase 3b).
     * Its own roll and its own type, so a creature immune to poison takes none of it.
     */
    record Damage(String dice, DamageType damageType) implements Effect {
        public Damage {
            if (dice == null || damageType == null) {
                throw new IllegalArgumentException("damage needs dice and a type");
            }
        }
    }

    /** The target saves; {@code onFail} or {@code onSuccess} follows. */
    record Save(Ability ability, int dc, List<Effect> onFail, List<Effect> onSuccess)
            implements Effect {
        public Save {
            if (ability == null) {
                throw new IllegalArgumentException("a save needs an ability");
            }
            onFail = onFail == null ? List.of() : List.copyOf(onFail);
            onSuccess = onSuccess == null ? List.of() : List.copyOf(onSuccess);
        }
    }
}
