package dm.model;

import java.util.Optional;

/** What someone is trying to do, not a notation string to be parsed. */
public record RollRequest(
        String dice,
        int modifier,
        Advantage advantage,
        RollPurpose purpose,
        String actorId,
        Optional<String> targetId,
        Optional<Integer> dc,

        /**
         * Which skill, on a skill check. Without it the event log records that <em>something</em>
         * was tested but not what, and the dice tray can only say "SKILL CHECK 22 vs DC 15".
         */
        Optional<Skill> skill,

        /**
         * Which ability, on a saving throw — the tray reads "DEX SAVE", not "SAVING THROW", and
         * the log records what was tested (M5 phase 2, schema 7).
         */
        Optional<Ability> ability
) {
    /** The target's AC rides in the {@code dc} slot so the roller can resolve the outcome itself. */
    /** The same roll, with advantage or disadvantage: a feature's, decided by the engine. */
    public RollRequest withAdvantage(Advantage next) {
        return new RollRequest(dice, modifier, next, purpose, actorId, targetId, dc, skill,
                ability);
    }

    public static RollRequest attack(String actorId, String targetId, int toHit, int targetAc) {
        return attack(actorId, targetId, toHit, targetAc, Advantage.NORMAL);
    }

    /** Two d20s, one kept, when {@code advantage} is not {@code NORMAL}. Kept die first. */
    public static RollRequest attack(String actorId, String targetId, int toHit, int targetAc,
                                     Advantage advantage) {
        return new RollRequest("1d20", toHit, advantage, RollPurpose.ATTACK,
                actorId, Optional.of(targetId), Optional.of(targetAc), Optional.empty(), Optional.empty());
    }

    /**
     * A saving throw. {@code actorId} is who rolls it — the creature saving — and
     * {@code sourceId} who forced it, so the tray can name both.
     */
    public static RollRequest save(String actorId, String sourceId, Ability ability, int modifier,
                                   int dc, Advantage advantage) {
        return new RollRequest("1d20", modifier, advantage, RollPurpose.SAVE,
                actorId, Optional.of(sourceId), Optional.of(dc), Optional.empty(),
                Optional.of(ability));
    }

    public static RollRequest damage(String actorId, String dice, int modifier) {
        return new RollRequest(dice, modifier, Advantage.NORMAL, RollPurpose.DAMAGE,
                actorId, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    public static RollRequest skillCheck(String actorId, Skill skill, int modifier,
                                         Difficulty difficulty) {
        return new RollRequest("1d20", modifier, Advantage.NORMAL, RollPurpose.SKILL_CHECK,
                actorId, Optional.empty(), Optional.of(difficulty.dc()), Optional.of(skill),
                Optional.empty());
    }

    /**
     * An ability check with no skill to name it: a grappled creature's DEX check to escape, which
     * stands for Acrobatics until the skill list grows (M5 spec §16b).
     */
    public static RollRequest abilityCheck(String actorId, String targetId, Ability ability,
                                           int modifier, int dc) {
        return new RollRequest("1d20", modifier, Advantage.NORMAL, RollPurpose.SKILL_CHECK,
                actorId, Optional.of(targetId), Optional.of(dc), Optional.empty(),
                Optional.of(ability));
    }

    /** A skill check made against a creature: Athletics to break a grapple. */
    public static RollRequest contest(String actorId, String targetId, Skill skill, int modifier,
                                      int dc) {
        return new RollRequest("1d20", modifier, Advantage.NORMAL, RollPurpose.SKILL_CHECK,
                actorId, Optional.of(targetId), Optional.of(dc), Optional.of(skill),
                Optional.empty());
    }

    public static RollRequest encounter(String actorId) {
        return new RollRequest("1d6", 0, Advantage.NORMAL, RollPurpose.ENCOUNTER, actorId,
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    public static RollRequest reaction(String actorId) {
        return new RollRequest("2d6", 0, Advantage.NORMAL, RollPurpose.REACTION, actorId,
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    public static RollRequest initiative(String actorId, int modifier) {
        return new RollRequest("1d20", modifier, Advantage.NORMAL, RollPurpose.INITIATIVE,
                actorId, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }
}
