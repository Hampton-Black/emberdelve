package dm.content;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dm.model.Appearances;
import dm.model.Disposition;
import dm.model.Exit;
import dm.model.FloorType;
import dm.model.LightingPreset;
import dm.model.RoomRole;
import dm.model.Prop;
import dm.model.PropType;
import dm.model.WallType;

import java.util.List;
import java.util.Optional;

/**
 * A hand-authored room as it appears on disk. Carries more than the client needs — the
 * prose fields exist for the DM prompt, not for the renderer.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RoomDefinition(
        String roomId,
        String name,
        int width,
        int height,
        FloorType floorType,
        WallType wallType,
        LightingPreset lighting,
        List<PropDefinition> props,
        List<Exit> exits,
        StartPositions startPositions,
        DmNotes dmNotes,
        Fires fires,
        List<Occupant> occupants,
        /**
         * The room's job in the site (M1 spec §4a). Nullable: the single {@code --generate} room
         * has none. Authored room files must carry one, and {@code SiteRules} reports a missing
         * role (§16 Q5).
         */
        RoomRole role
) {

    /**
     * Defensive, and null-tolerant because a room file written before exits existed omits the
     * key entirely and Jackson hands us null rather than an empty list.
     */
    public RoomDefinition {
        exits = exits == null ? List.of() : List.copyOf(exits);
        occupants = occupants == null ? List.of() : List.copyOf(occupants);
    }

    public RoomDefinition(
            String roomId, String name, int width, int height,
            FloorType floorType, WallType wallType, LightingPreset lighting,
            List<PropDefinition> props, List<Exit> exits,
            StartPositions startPositions, DmNotes dmNotes) {
        this(roomId, name, width, height, floorType, wallType, lighting, props, exits,
                startPositions, dmNotes, null, List.of());
    }

    public RoomDefinition(
            String roomId, String name, int width, int height,
            FloorType floorType, WallType wallType, LightingPreset lighting,
            List<PropDefinition> props, List<Exit> exits,
            StartPositions startPositions, DmNotes dmNotes, Fires fires) {
        this(roomId, name, width, height, floorType, wallType, lighting, props, exits,
                startPositions, dmNotes, fires, List.of());
    }

    public RoomDefinition(
            String roomId, String name, int width, int height,
            FloorType floorType, WallType wallType, LightingPreset lighting,
            List<PropDefinition> props, List<Exit> exits,
            StartPositions startPositions, DmNotes dmNotes, Fires fires,
            List<Occupant> occupants) {
        this(roomId, name, width, height, floorType, wallType, lighting, props, exits,
                startPositions, dmNotes, fires, occupants, null);
    }

    /** The same room with a different job. */
    public RoomDefinition withRole(RoomRole newRole) {
        return new RoomDefinition(roomId, name, width, height, floorType, wallType, lighting,
                props, exits, startPositions, dmNotes, fires, occupants, newRole);
    }

    /**
     * A room's own fires, and the one step they ever take. Null when the room never moves.
     * Spec §7c.
     */
    public record Fires(String lit, LightingPreset to, String moved) {
    }

    /**
     * An authored encounter waiting in the room. Released once, on first visit.
     * Disposition is fire-time, not a field on the entity. Spec §6d / §14.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Occupant(String kind, int x, int y, Disposition disposition) {
        public Occupant {
            if (kind == null || !(kind.equals("brute") || dm.generate.Theme.KINDS.contains(kind))) {
                throw new IllegalArgumentException(
                        "occupant kind must be the brute or a theme's kind, got '" + kind + "'");
            }
            if (disposition == null) {
                throw new IllegalArgumentException("occupant needs a disposition");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PropDefinition(
            String id,
            PropType type,
            int x,
            int y,
            int rotation,
            boolean hidden,
            String description,
            String revealHint,
            String contains,
            java.util.List<String> actions,
            String appearance,
            /**
             * For a hidden prop: the id of the visible, solid prop a player would search to find
             * it (M1 spec §7b, §16 Q1). Recorded rather than read out of the hint, so a test can
             * count whether the board says what the hint says. Null on everything else.
             */
            String host
    ) {
        public PropDefinition(String id, PropType type, int x, int y, int rotation,
                              boolean hidden, String description, String revealHint,
                              String contains, java.util.List<String> actions,
                              String appearance) {
            this(id, type, x, y, rotation, hidden, description, revealHint, contains, actions,
                    appearance, null);
        }

        public PropDefinition {
            actions = actions == null ? java.util.List.of() : java.util.List.copyOf(actions);
            appearance = appearance == null ? "" : appearance;
            if (!appearance.isEmpty() && !Appearances.isKnown(type, appearance)) {
                throw new IllegalArgumentException(
                        id + " appearance '" + appearance + "' is not a look of " + type);
            }
            if (appearance.isEmpty() && Appearances.requiresAppearance(type)) {
                throw new IllegalArgumentException(id + " of type " + type + " needs an appearance");
            }
        }

        public Prop toProp() {
            return new Prop(id, type, x, y, rotation, hidden, actions, appearance);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StartPositions(List<Point> party, Point skeletonSpawn) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Point(int x, int y) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    /**
     * @param theSarcophagus       while Vessk is still inside it
     * @param theSarcophagusOpened once he is out — see the swap in {@code DmService.worldState}
     */
    public record DmNotes(String overview, String sensory, String theSarcophagus,
                          String theSarcophagusOpened, String theDoor,
                          /** Keyed by exit id: a sign of the danger behind that door (M1 §8c). */
                          java.util.Map<String, String> exitSigns) {

        public DmNotes {
            exitSigns = exitSigns == null ? java.util.Map.of() : java.util.Map.copyOf(exitSigns);
        }

        public DmNotes(String overview, String sensory, String theSarcophagus,
                       String theSarcophagusOpened, String theDoor) {
            this(overview, sensory, theSarcophagus, theSarcophagusOpened, theDoor, null);
        }
    }

    public List<Prop> toProps() {
        return props.stream().map(PropDefinition::toProp).toList();
    }

    public PropDefinition prop(String id) {
        return props.stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such prop: " + id));
    }

    /** The exit standing on this square, if one does. */
    public Optional<Exit> exitAt(int x, int y) {
        return exits.stream().filter(e -> e.x() == x && e.y() == y).findFirst();
    }

    /**
     * Whether a solid prop stands on this square.
     *
     * <p>Terrain belongs to the room, not to combat: walking into the sarcophagus is impossible
     * whether or not anyone has rolled initiative, and a rule that only existed inside
     * {@code CombatEngine} would let the player stroll through it between fights.
     */
    /** Whether a prop on (x, y) stops a line of sight through it. */
    public boolean blocksSight(int x, int y) {
        return props.stream()
                .anyMatch(p -> p.x() == x && p.y() == y && p.type().blocksSight());
    }

    public boolean isObstructed(int x, int y) {
        return props.stream()
                .anyMatch(p -> p.x() == x && p.y() == y && p.type().blocksMovement());
    }

    /**
     * The ids the {@code reveal_prop} tool is allowed to name right now — a closed set. A prop
     * held in an alcove is not one of them: it is found with the alcove, never on its own
     * (M1 §7f).
     */
    public List<String> hiddenPropIds() {
        return props.stream()
                .filter(PropDefinition::hidden)
                .filter(p -> !isHeld(p))
                .map(PropDefinition::id)
                .toList();
    }

    /**
     * Whether this prop sits inside one of this room's alcoves: its {@code host} names an
     * {@code ALCOVE} here. An alcove's own host is the visible thing a player searches; a held
     * prop's host is the alcove it lies in (M1 §7f).
     */
    public boolean isHeld(PropDefinition prop) {
        var host = prop.host();
        return host != null && !host.isBlank() && props.stream()
                .anyMatch(p -> p.id().equals(host) && p.type() == PropType.ALCOVE);
    }

    /** The props lying inside this alcove, revealed when it is (M1 §7f). */
    public List<PropDefinition> heldIn(String alcoveId) {
        return props.stream()
                .filter(p -> alcoveId.equals(p.host()) && isHeld(p))
                .toList();
    }
}
