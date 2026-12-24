package dm.wire;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import dm.model.Diff;
import dm.model.NarrationSegment;
import dm.model.RollResult;
import dm.model.SceneState;

import java.util.List;

/**
 * Everything the server can say. These exist as records rather than ad-hoc maps because
 * Jackson needs the declared type to emit {@link Diff}'s {@code kind} discriminator —
 * a {@code Map<String, Object>} erases it and the client's tagged union stops working.
 *
 * <p>Mirrored by {@code ServerMessage} in {@code client/src/types.ts}. Keep the names in sync.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ServerMessage.Hello.class, name = "hello"),
        @JsonSubTypes.Type(value = ServerMessage.RegionTitle.class, name = "regionTitle"),
        @JsonSubTypes.Type(value = ServerMessage.Woodland.class, name = "woodland"),
        @JsonSubTypes.Type(value = ServerMessage.Journey.class, name = "journey"),
        @JsonSubTypes.Type(value = ServerMessage.RegionOver.class, name = "regionOver"),
        @JsonSubTypes.Type(value = ServerMessage.Scene.class, name = "scene"),
        @JsonSubTypes.Type(value = ServerMessage.Diffs.class, name = "diffs"),
        @JsonSubTypes.Type(value = ServerMessage.Narration.class, name = "narration"),
        @JsonSubTypes.Type(value = ServerMessage.NarrationEnd.class, name = "narrationEnd"),
        @JsonSubTypes.Type(value = ServerMessage.Roll.class, name = "roll"),
        @JsonSubTypes.Type(value = ServerMessage.Error.class, name = "error"),
        @JsonSubTypes.Type(value = ServerMessage.Footprints.class, name = "footprints"),
        @JsonSubTypes.Type(value = ServerMessage.ReactionResult.class, name = "reactionResult"),
        @JsonSubTypes.Type(value = ServerMessage.SaveGroup.class, name = "saveGroup"),
        @JsonSubTypes.Type(value = ServerMessage.ReactionPrompt.class, name = "reactionPrompt"),
})
public sealed interface ServerMessage {

    /**
     * @param voice whether this server can synthesise speech. The browser has its own speech
     *              synthesis to fall back on, and the difference is night and day, so it is
     *              worth the client knowing which one it is about to use.
     */
    record Hello(boolean demoMode, boolean voice, boolean dm) implements ServerMessage {}

    record RegionTitle() implements ServerMessage {}

    record Woodland(Object data) implements ServerMessage {}

    /** A road observation never ends a dungeon turn or hands over initiative. */
    record Journey(NarrationSegment segment, boolean journalOnly) implements ServerMessage {}

    record RegionOver(dm.model.RegionEnding ending, List<String> sites, int loot,
                      int watches) implements ServerMessage {}

    record Scene(SceneState scene) implements ServerMessage {}

    record Diffs(List<Diff> diffs) implements ServerMessage {}

    /** One speaker-attributed span of narration, emitted as soon as its sentence completes. */
    record Narration(NarrationSegment segment, boolean journalOnly) implements ServerMessage {
        public Narration(NarrationSegment segment) { this(segment, false); }
    }

    /** The DM's turn is over. Separate from {@link Narration} so "final" is never ambiguous. */
    record NarrationEnd() implements ServerMessage {}

    record Roll(RollResult result) implements ServerMessage {}

    record Error(String message) implements ServerMessage {}

    /**
     * A reaction the player can spend now (M5 spec §14 Q5): the enemy turn is held until it is
     * answered with {@code react}, or until {@code timeoutMs} passes, which declines.
     */
    record ReactionPrompt(String promptId, String reactorId, String attackerId, String spell,
                          RollResult attack, long timeoutMs) implements ServerMessage {}

    /** Final verdict for the die already thrown by the prompt. */
    record ReactionResult(String promptId, RollResult result) implements ServerMessage {}

    /** One simultaneous throw, retaining each saver's request, faces and verdict. */
    record SaveGroup(List<RollResult> results) implements ServerMessage {
        public SaveGroup {
            results = List.copyOf(results);
        }
    }

    /** Where a picked area spell can be aimed, and what each aim covers (M5 spec §10a). */
    record Footprints(String spell, List<dm.model.Footprint> footprints)
            implements ServerMessage {}
}
