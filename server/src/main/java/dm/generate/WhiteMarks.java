package dm.generate;

import dm.content.RoomDefinition;
import dm.model.Objective;
import dm.model.RoomRole;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/** Paint on an existing prop. Only the entrance side of a crossing points towards the cache. */
public record WhiteMarks(String propId, String description) {
    public static Optional<WhiteMarks> in(List<RoomDefinition> site, RoomDefinition room) {
        var cache = site.stream().filter(r -> r.role() == RoomRole.OBJECTIVE)
                .filter(r -> r.props().stream().anyMatch(p -> Objective.EQUIPMENT.id.equals(p.id())))
                .findFirst().orElse(null);
        if (cache == null) return Optional.empty();
        if (room.roomId().equals(cache.roomId())) {
            return Optional.of(new WhiteMarks(Objective.EQUIPMENT.id,
                    "The lid bears two white stripes."));
        }

        var byId = new LinkedHashMap<String, RoomDefinition>();
        site.forEach(r -> byId.put(r.roomId(), r));
        var path = SiteRules.pathTo(site.getFirst(), cache.roomId(), byId);
        int step = path.indexOf(room.roomId());
        if (step < 0) return Optional.empty();
        var next = path.get(step + 1);
        var door = room.exits().stream().filter(e -> !e.wayOut() && next.equals(e.toRoomId()))
                .findFirst().orElseThrow();
        return Optional.of(new WhiteMarks(door.id(), "The paving just inside the "
                + door.direction().lowerName() + " doorway bears two white stripes."));
    }
}
