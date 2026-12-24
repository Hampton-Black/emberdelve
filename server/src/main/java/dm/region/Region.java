package dm.region;

import dm.content.RoomDefinition;
import dm.engine.Rooms;
import dm.model.Objective;
import dm.generate.SiteDressing;
import dm.region.Geography.Position;
import dm.region.Geography.Tile;

import java.util.List;

/** The accepted Vale, including facts the party has yet to learn. Only Survey is player geography. */
public record Region(long seed, Lore lore, Geography land, List<Site> sites, Hex dam, Camp camp,
                     Opening opening, List<Road> roads, Survey survey, Choice choice) {
    public Region {
        sites = List.copyOf(sites);
        roads = List.copyOf(roads);
    }

    public enum Place {
        DROWNED_ABBEY("Drowned Abbey", Objective.RELIQUARY),
        ABANDONED_MINE("Abandoned Mine", Objective.EQUIPMENT),
        ANCIENT_PRISON("Ancient Prison", Objective.WARD);

        public final String title;
        public final Objective objective;
        Place(String title, Objective objective) {
            this.title = title;
            this.objective = objective;
        }
    }

    /** Authored once. The order's brief and the abbey's public premise are safe for the opening. */
    public record Lore(String id, SiteDressing abbey, String brief, String history, List<Premise> premises) {
        public Lore {
            premises = List.copyOf(premises);
        }
    }

    public record Premise(Place place, boolean required, String objective) {}

    public record Site(Place place, Position entrance, long seed, List<RoomDefinition> rooms,
                       Sign sign) {
        public Site {
            rooms = List.copyOf(rooms);
        }

        /** Use the very layout that justified the sign, even after a generator change. */
        public Rooms toRooms() {
            return Rooms.site(seed, rooms);
        }
    }

    public Site site(Place place) {
        return sites.stream().filter(s -> s.place == place).findFirst().orElseThrow();
    }

    /** Phase 0 can still draw a separate delve. A recorded site must keep its surveyed occupants. */
    public void verifyLayout(Rooms rooms) {
        for (var site : sites) {
            if (site.seed == rooms.seed() && !site.rooms.equals(rooms.structureOnly())) {
                throw new IllegalStateException("The site changed after the survey " + site.place);
            }
        }
    }

    /** The room is provenance for replay. Only the observation can be shown on approach. */
    public record Sign(String roomId, String kind, String observation) {
        static Sign from(List<RoomDefinition> rooms) {
            Sign heavyTracks = null;
            for (var room : rooms) {
                for (var occupant : room.occupants()) {
                    if (occupant.kind().equals("brute")) {
                        heavyTracks = new Sign(room.roomId(), "brute",
                                "Splinters of bone lie in a pair of enormous footprints.");
                        continue;
                    }
                    String observation = switch (occupant.kind()) {
                        case "wolf" -> "Large paw prints cross the muddy path.";
                        case "bat" -> "Black droppings fleck the stone below the lintel.";
                        case "rat" -> "Long incisors have scored the door frame.";
                        case "goblin" -> "Small boot prints crowd the verge.";
                        case "hobgoblin" -> "A heavy, hobnailed tread cuts across the dust.";
                        case "skeleton" -> "Bare toe bones have scratched the stone.";
                        case "zombie" -> "One bare foot dragged through the mud. The air reeks of rot.";
                        default -> throw new IllegalArgumentException("No sign for " + occupant.kind());
                    };
                    return new Sign(room.roomId(), occupant.kind(), observation);
                }
            }
            if (heavyTracks != null) return heavyTracks;
            throw new IllegalArgumentException("No occupants to leave a sign");
        }
    }

    /** Reserve a clearing outside the entrance. Quantities and collection belong to play. */
    public enum Share { SMALL, MAIN }
    public record Camp(Position clearing, Share outside, Share underground) {}

    /** In hundredths of the local width along and across the direction of the reservoir. */
    public record Point(int along, int across, int elevation) {}
    public enum View { BELL_TOWER, SLUICES, MILESTONES }
    public record Opening(Point woods, Point crest, Point crossroads, Hex reservoir,
                          Hex shore, View view, Hex focus) {}

    /** A pre-flood course. The trade road's first and last points continue beyond the rim. */
    public enum Purpose { TRADE, PILGRIMAGE, ORE_CARTS, HIGH_ROAD, BRIDGE_ROAD }
    public record Road(Purpose purpose, List<Position> course) {
        public Road {
            course = List.copyOf(course);
        }
    }

    public enum Condition { SOUND, OVERGROWN, SUBMERGED, SILTED, BROKEN, BEYOND }

    public Condition condition(Road road, Position from, Position to) {
        if (!from.hex().inside() || !to.hex().inside()) return Condition.BEYOND;
        if (land.tile(from.hex()).terrain() == Geography.Terrain.DEEP_WATER
                || land.tile(to.hex()).terrain() == Geography.Terrain.DEEP_WATER) return Condition.SUBMERGED;
        var link = land.link(from, to).orElseThrow();
        if (link.kind() == Geography.Kind.BROKEN_BRIDGE) return Condition.BROKEN;
        if (land.tile(to.hex()).terrain() == Geography.Terrain.EXPOSED_SHORE
                || land.tile(from.hex()).terrain() == Geography.Terrain.EXPOSED_SHORE) return Condition.SILTED;
        return road.purpose == Purpose.ORE_CARTS ? Condition.OVERGROWN : Condition.SOUND;
    }

    /** What was mapped before the dam. No current road conditions, occupants or on-foot finds. */
    public record Survey(List<Tile> local, List<Road> roads, List<KnownSite> sites) {
        public Survey {
            local = List.copyOf(local);
            roads = List.copyOf(roads);
            sites = List.copyOf(sites);
        }
    }
    public record KnownSite(Place place, Hex hex) {}

    /** Two complete, non-secret walks. The cue is available at the fork without a roll. */
    public enum Cue { SURVEY, SIGNPOST, MILESTONES }
    public record Choice(Position fork, Cue cue, List<Position> shore, List<Position> alternative) {
        public Choice {
            shore = List.copyOf(shore);
            alternative = List.copyOf(alternative);
        }

        public String alternativeName(Geography land) {
            for (int i = 1; i < alternative.size(); i++) {
                var link = land.link(alternative.get(i - 1), alternative.get(i)).orElseThrow();
                if (link.kind() == Geography.Kind.FORD) return "Upstream ford";
                if (link.kind() == Geography.Kind.BRIDGE) return "Bridge";
            }
            return "High road";
        }
    }
}
