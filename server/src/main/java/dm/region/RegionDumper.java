package dm.region;

import dm.region.Geography.*;
import dm.region.Region.*;

import java.util.List;
import java.util.stream.Collectors;

import static dm.region.Geography.Position.ground;
import static dm.region.Region.Place.*;

/** Keyless inspection of one accepted Vale. The survey is deliberately printed before any spoilers. */
public final class RegionDumper {
    private RegionDumper() {}

    public static String dump(Region region) {
        var out = new StringBuilder();
        var map = region.survey();
        out.append("The Drowned Vale · seed ").append(region.seed()).append(" · 37 hexes · ")
                .append(Hex.MILES_ACROSS).append(" miles across each\n\n");
        out.append(region.lore().brief()).append("\n\nPRE-FLOOD SURVEY\n");
        map.sites().forEach(s -> out.append(s.place()).append(" ").append(s.hex()).append("\n"));
        out.append("Local");
        map.local().forEach(t -> out.append("  ").append(t.hex()).append(" ").append(t.terrain()));
        out.append("\n");
        map.roads().forEach(road -> out.append(road.purpose()).append("  ").append(path(road.course())).append("\n"));

        out.append("\nSERVER ONLY · TODAY\n");
        out.append("    q increases right, r increases down and left. Start at (0,0).\n");
        out.append("    . grass   * woods   ^ hills   # mountain   ~ water   : exposed shore   | river\n");
        out.append("    S start   A abbey   M mine   P prison   D dam   B bridge   X broken   F ford\n\n");
        var land = region.land();
        for (int row = -Hex.RINGS; row <= Hex.RINGS; row++) {
            out.append("r=%2d  ".formatted(row)).append("  ".repeat(Math.abs(row)));
            for (var h : Hex.region()) {
                if (h.r() != row) continue;
                out.append(terrain(land.tile(h))).append(mark(region, h)).append("  ");
            }
            out.append("\n");
        }
        var opening = region.opening();
        out.append("\nSafe start · no services · today's water 0 · old high-water mark ")
                .append(land.highWaterMark()).append("\n");
        out.append("Woods ").append(opening.woods().elevation()).append(" → crest ")
                .append(opening.crest().elevation()).append(" (bend ").append(opening.crest().across())
                .append(") → crossroads ").append(opening.crossroads().elevation())
                .append(" · ").append(opening.view()).append(" ").append(opening.focus()).append("\n");
        out.append("Reservoir ").append(opening.reservoir()).append(" · exposed shore ")
                .append(opening.shore()).append(" · dam ").append(region.dam()).append("\n");
        out.append("River ").append(land.river()).append("  (L/R face downstream)\n");
        for (var link : land.links()) {
            if (link.kind() == Kind.LAND) continue;
            out.append(link.kind()).append("  ").append(link.a()).append(" ↔ ").append(link.b());
            if (link.kind() == Kind.HIDDEN_CUT) out.append("  (ivy on the ridge / gap above the bank)");
            out.append("\n");
        }
        out.append("\nOLD ROADS · condition on each stretch today\n");
        for (var road : region.roads()) {
            var course = road.course();
            out.append(road.purpose()).append("  ").append(course.getFirst());
            for (int i = 1; i < course.size(); i++) {
                var a = course.get(i - 1);
                var b = course.get(i);
                out.append(" —").append(region.condition(road, a, b)).append("— ").append(b);
            }
            out.append("\n");
        }
        var choice = region.choice();
        var alt = choice.alternative();
        out.append("\nFORK ").append(choice.fork()).append(" · ").append(choice.cue()).append(" · ")
                .append(switch (choice.cue()) {
                    case SURVEY -> "both roads on the old survey";
                    case SIGNPOST -> "a carved fingerpost at the split";
                    case MILESTONES -> "a line of milestones leading onto the flats";
                }).append("\n");
        out.append("Shore  ").append(path(choice.shore())).append("\n");
        out.append(choice.alternativeName(land)).append("  ").append(path(alt)).append("\n");
        out.append("\nSITES · shortest steps from home, including shortcuts\n");
        var home = RegionRules.distances(land, ground(Hex.START), true);
        for (var site : region.sites()) {
            out.append(site.place()).append(" ").append(site.entrance()).append("  ")
                    .append(home.get(site.entrance())).append(" steps · seed ").append(site.seed())
                    .append(" · ").append(site.sign().observation()).append(" (")
                    .append(site.sign().roomId()).append(", ").append(site.sign().kind()).append(")\n");
        }
        var abbey = region.site(DROWNED_ABBEY).entrance();
        var mine = region.site(ABANDONED_MINE).entrance();
        int extra = RegionRules.detour(land, ground(Hex.START), mine, abbey);
        out.append("Abbey ").append(home.get(abbey)).append(" · via mine ").append(home.get(abbey) + extra)
                .append(" (+").append(extra).append(") · small cache outside / main cache inside\n");
        return out.toString();
    }

    private static String path(List<Position> course) {
        return course.stream().map(Position::toString).collect(Collectors.joining(" → "));
    }

    private static char terrain(Tile tile) {
        return switch (tile.terrain()) {
            case GRASS -> '.';
            case WOODS -> '*';
            case HILLS -> '^';
            case MOUNTAIN -> '#';
            case DEEP_WATER -> '~';
            case EXPOSED_SHORE -> ':';
            case RIVER -> '|';
        };
    }

    private static char mark(Region region, Hex hex) {
        if (hex.equals(Hex.START)) return 'S';
        if (hex.equals(region.dam())) return 'D';
        for (var site : region.sites()) {
            if (hex.equals(site.entrance().hex())) return switch (site.place()) {
                case DROWNED_ABBEY -> 'A';
                case ABANDONED_MINE -> 'M';
                case ANCIENT_PRISON -> 'P';
            };
        }
        for (var link : region.land().links()) {
            if (link.steps() == 0 && link.a().hex().equals(hex)) return switch (link.kind()) {
                case BRIDGE -> 'B';
                case BROKEN_BRIDGE -> 'X';
                case FORD -> 'F';
                default -> throw new IllegalArgumentException("Expected a crossing");
            };
        }
        return ' ';
    }
}
