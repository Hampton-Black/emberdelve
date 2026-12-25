package dm.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * A piece of set dressing on the grid.
 *
 * <p>{@code id} and {@code hidden} are additions to the M0 plan's original record: without an id
 * the {@code reveal_prop} tool has nothing to address, and without the flag there is nothing to
 * reveal. See the M0 amendments in docs/milestones/m0-build-plan.md.
 *
 * <p>{@code actions} names what a click on this prop may do. Empty means scenery — drawn, not
 * addressable. The client does not invent legality (invariant #1).
 *
 * <p>{@code appearance} is a closed kit look. The server ships it; the client never chooses it.
 * The DM reads {@code description}, not this name.
 */
public record Prop(
        String id,
        PropType type,
        int x,
        int y,
        int rotation,
        boolean hidden,
        List<String> actions,
        String appearance,
        /** Surface detail on a visible door or chest. Never a separate pick target. */
        @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean whiteMarks
) {
    public Prop {
        actions = actions == null ? List.of() : List.copyOf(actions);
        appearance = appearance == null ? "" : appearance;
    }

    public Prop(String id, PropType type, int x, int y, int rotation, boolean hidden) {
        this(id, type, x, y, rotation, hidden, List.of(), "");
    }

    public Prop(String id, PropType type, int x, int y, int rotation, boolean hidden,
                List<String> actions) {
        this(id, type, x, y, rotation, hidden, actions, "");
    }

    public Prop(String id, PropType type, int x, int y, int rotation, boolean hidden,
                List<String> actions, String appearance) {
        this(id, type, x, y, rotation, hidden, actions, appearance, false);
    }

    public Prop revealed() {
        return new Prop(id, type, x, y, rotation, false, actions, appearance, whiteMarks);
    }
}
