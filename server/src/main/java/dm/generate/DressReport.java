package dm.generate;

import dm.content.RoomDefinition;

/**
 * A dressed site as a page to read (M1 spec §10, the mush check): the site call's words, then
 * every room's, set beside what the generator actually placed — so a sign can be checked against
 * what stands behind its door, and a hint against its host.
 */
public final class DressReport {

    public static String render(SiteGenerator.GeneratedSite site, SiteDresser.DressedSite dressed) {
        var sb = new StringBuilder();
        var s = dressed.site();
        sb.append("# ").append(s.name()).append("  (seed ").append(site.seed()).append(")\n\n");
        sb.append(s.premise()).append("\n\n");
        sb.append("**Why the reliquary is here:** ").append(s.whyTheReliquary()).append("\n\n");

        for (var room : site.rooms()) {
            var d = dressed.rooms().get(room.roomId());
            sb.append("## ").append(d.name()).append("  (`").append(room.roomId()).append("`, ")
                    .append(room.role().name().toLowerCase()).append(", ")
                    .append(site.kits().get(room.roomId())).append(" kit, holds ")
                    .append(holds(room)).append(")\n\n");
            sb.append(d.overview()).append("\n\n");
            sb.append("*").append(d.sensory()).append("*\n\n");
            if (d.firesLit() != null) {
                sb.append("- **Fires lit:** ").append(d.firesLit()).append("\n");
                sb.append("- **Fires out:** ").append(d.firesMoved()).append("\n");
            }
            for (var prop : room.props()) {
                var words = d.propDescriptions().get(prop.id());
                if (room.isHeld(prop)) {
                    sb.append("- **In `").append(prop.host()).append("`, `").append(prop.id())
                            .append("`:** ")
                            .append(words == null ? "*(not described)*" : words).append("\n");
                } else if (prop.hidden()) {
                    sb.append("- **Secret `").append(prop.id()).append("`** behind `")
                            .append(prop.host()).append("`. Hint: ")
                            .append(d.revealHints().get(prop.id())).append(" Found: ")
                            .append(words).append("\n");
                } else {
                    sb.append("- `").append(prop.id()).append("`: ")
                            .append(words == null ? "*(not described)*" : words).append("\n");
                }
            }
            for (var exit : room.exits()) {
                if (exit.wayOut()) {
                    continue;
                }
                var sign = d.exitSigns().get(exit.id());
                sb.append("- **Door `").append(exit.id()).append("`** to `")
                        .append(exit.toRoomId()).append("` (holds ")
                        .append(holds(site.room(exit.toRoomId()))).append("): ")
                        .append(sign == null ? "no sign" : "sign: " + sign).append("\n");
            }
            sb.append("\n");
        }
        sb.append("## The layout\n\n```\n").append(SiteDumper.dump(site)).append("```\n");
        return sb.toString();
    }

    private static String holds(RoomDefinition room) {
        return switch (Danger.of(room)) {
            case NOTHING -> "nothing";
            case BRUTE -> "the brute";
            case MOBS -> room.occupants().size() + " skeleton" + (room.occupants().size() == 1 ? "" : "s");
        };
    }

    private DressReport() {
    }
}
