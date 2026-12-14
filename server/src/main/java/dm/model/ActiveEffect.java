package dm.model;

import java.util.Optional;

/**
 * One effect on one creature: a condition is an effect, never a boolean on a creature (M5 spec §3
 * item 9). Carries everything the fold needs, because the fold has no {@code ContentLoader}.
 *
 * @param instanceId     unique in the session, so an {@link Event.EffectEnded} names exactly one
 * @param sourceId       who caused it; the holder itself for Dodge and Disengage
 * @param concentrationOf the effect it ends with, once spells arrive (phase 2); empty until then
 */
public record ActiveEffect(String instanceId, String sourceId, String holderId, EffectKind kind,
                           EffectDuration duration, Optional<String> concentrationOf) {

    public ActiveEffect {
        concentrationOf = concentrationOf == null ? Optional.empty() : concentrationOf;
    }
}
