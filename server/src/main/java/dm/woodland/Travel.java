package dm.woodland;

import dm.model.Event;
import dm.model.PropRef;
import dm.model.RegionEnding;
import dm.region.Hex;
import dm.region.Region;
import dm.region.Region.Place;

import java.util.*;

/** The part of the expedition that outlives a delve. Set only by WorldState.apply. */
public record Travel(Walk.State walk, int watches, int origin, Optional<Event.SignShown> warning,
                     Set<Hex> revealed, Optional<Event.SiteChosen> entry, Optional<Event.ClearingEntered> clearing,
                     Set<Place> completed,
                     Map<Place, Set<PropRef>> taken, Optional<RegionEnding> ending) {

    public static Travel begin(Walk.Change start) {
        if (!(start instanceof Walk.Started)) throw new IllegalStateException("Missing terrain");
        var walk = Walk.fold(null, start);
        return new Travel(walk, 0, walk.at(), Optional.empty(), Set.of(), Optional.empty(), Optional.empty(),
                Set.of(), Map.of(), Optional.empty());
    }

    public Travel apply(Event event) {
        return switch (event) {
            case Event.OnFoot e -> new Travel(Walk.fold(walk, e.change()), watches, origin,
                    warning, revealed, entry, clearing, completed, taken, ending);
            case Event.HexRevealed e -> new Travel(walk, watches, origin, warning,
                    including(revealed, e.hex()), entry, clearing, completed, taken, ending);
            case Event.WatchSpent e -> new Travel(walk, watches + 1,
                    e.activity() == WatchLoop.Activity.TRAVEL ? walk.at() : origin,
                    Optional.empty(), revealed, entry, clearing, completed, taken, ending);
            case Event.SignShown e -> new Travel(walk, watches, origin, Optional.of(e), revealed,
                    entry, clearing, completed, taken, ending);
            case Event.SiteChosen e -> new Travel(walk, watches, origin, warning, revealed,
                    Optional.of(e), clearing, completed, taken, ending);
            case Event.ClearingEntered e -> new Travel(walk, watches, origin, warning, revealed,
                    entry, Optional.of(e), completed, taken, ending);
            case Event.ClearingLeft ignored -> new Travel(walk, watches, origin, warning, revealed,
                    entry, Optional.empty(), completed, taken, ending);
            case Event.RegionEnded e -> new Travel(walk, watches, origin, warning, revealed,
                    entry, clearing, completed, taken, Optional.of(e.ending()));
            default -> throw new IllegalArgumentException("Not a travel event " + event);
        };
    }

    public Travel leave(boolean holding, Set<PropRef> prizes) {
        var place = inside().orElseThrow();
        var bySite = new EnumMap<Place, Set<PropRef>>(Place.class);
        bySite.putAll(taken);
        bySite.put(place, Set.copyOf(prizes));
        return new Travel(walk, watches, origin, warning, revealed, Optional.empty(), clearing,
                holding ? including(completed, place) : completed, Map.copyOf(bySite), ending);
    }

    public Set<PropRef> takenHere() {
        return taken.getOrDefault(inside().orElseThrow(), Set.of());
    }

    private static <T> Set<T> including(Set<T> before, T item) {
        var next = new HashSet<>(before);
        next.add(item);
        return Set.copyOf(next);
    }

    public Optional<Place> inside() {
        return entry.map(Event.SiteChosen::place);
    }

    /** Reading the note under the flap and taking the supplies are separate actions. */
    public boolean readNellsNote() {
        return walk.read().contains(Woodland.Place.BUNDLE);
    }

    public boolean outdoors() {
        return entry.isEmpty() && clearing.isEmpty() && ending.isEmpty();
    }

    public int watchCost() {
        return 2 * walk.land().scale();
    }

    public Hex hex(int cell) {
        var land = walk.land();
        return land.region().chart().districts().stream().min(Comparator.comparingInt(d -> {
            int dx = land.x(cell) - land.x(d.centre()), dz = land.z(cell) - land.z(d.centre());
            return dx * dx + dz * dz;
        })).orElseThrow().hex();
    }

    static Woodland.Place landmark(Region.Place place) {
        return switch (place) {
            case DROWNED_ABBEY -> Woodland.Place.ABBEY;
            case ABANDONED_MINE -> Woodland.Place.MINE;
            case ANCIENT_PRISON -> Woodland.Place.DOOR;
        };
    }

    /** A sighting from the crest is not an approach. The sealed door also needs identification. */
    public boolean atEntrance(Region.Place place) {
        var mark = landmark(place);
        return outdoors() && walk.route().isEmpty() && walk.found().contains(mark)
                && (mark != Woodland.Place.DOOR || walk.read().contains(mark))
                && Trails.atWaypoint(walk.land(), walk.at(), walk.target(mark), walk.paths());
    }
}
