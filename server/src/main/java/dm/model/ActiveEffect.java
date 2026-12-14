package dm.model;

import java.util.Optional;

/**
 * One effect on one creature: a condition is an effect, never a boolean on a creature (M5 spec §3
 * item 9). Carries everything the fold needs, because the fold has no {@code ContentLoader}.
 *
 * @param instanceId     unique in the session, so an {@link Event.EffectEnded} names exactly one
 * @param sourceId       who caused it; the holder itself for Dodge and Disengage
 * @param concentrationOf the effect it ends with, once spells arrive (phase 3b); empty until then
 * @param lastRound      the round at whose end of the holder's turn it runs out; 0 for none
 * @param saveEnds       the save its holder repeats at the end of each of its turns, if any
 */
public record ActiveEffect(String instanceId, String sourceId, String holderId, EffectKind kind,
                           EffectDuration duration, Optional<String> concentrationOf,
                           int lastRound, Optional<SaveEnds> saveEnds) {

    public ActiveEffect {
        concentrationOf = concentrationOf == null ? Optional.empty() : concentrationOf;
        saveEnds = saveEnds == null ? Optional.empty() : saveEnds;
    }

    /** Phase 1's shape: no round limit, no save. */
    public ActiveEffect(String instanceId, String sourceId, String holderId, EffectKind kind,
                        EffectDuration duration, Optional<String> concentrationOf) {
        this(instanceId, sourceId, holderId, kind, duration, concentrationOf, 0,
                Optional.empty());
    }
}
