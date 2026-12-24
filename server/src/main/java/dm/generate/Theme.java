package dm.generate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Who lives in a generated site (playtest 2026-12-16). One theme a site, drawn from the seed on
 * a stream of its own, so every other choice a seed makes is unchanged.
 *
 * <p>The budget is still counted in skeletons: a {@code slot} is one SRD skeleton, CR 1/4. Each
 * slot becomes a creature of the theme worth the same: a zombie, goblin, wolf or giant bat is one
 * slot, and a hobgoblin (CR 1/2) is two. A giant rat (CR 1/8) also takes a whole slot: two to a
 * slot put four in a room, and four rats with Pack Tactics took the cleric in 96% of delves on
 * the one site that drew them (quick harness, 2026-12-16). The hoard keeps its
 * brute whatever the theme. The ghoul, ooze, spider, ogre and owlbear are not drawn: each is worth
 * several slots against one level 3 hero.
 */
public enum Theme {
    UNDEAD, GOBLINS, BEASTS;

    /** Kinds a theme may place, and the only non-brute kinds {@link SiteRules} accepts. */
    public static final Set<String> KINDS =
            Set.of("skeleton", "zombie", "goblin", "hobgoblin", "wolf", "bat", "rat");

    private static final double HOBGOBLIN_CHANCE = 0.5;

    public static Theme draw(long seed) {
        var random = new GenRandom(seed * 104_729 + 17);
        return random.pick(List.of(values()));
    }

    /** The occupants of one room worth {@code slots} skeletons, in placement order. */
    public List<String> fill(GenRandom random, int slots) {
        var out = new ArrayList<String>();
        switch (this) {
            case UNDEAD -> {
                for (int i = 0; i < slots; i++) {
                    out.add(random.chance(0.5) ? "skeleton" : "zombie");
                }
            }
            case GOBLINS -> {
                int left = slots;
                if (left >= 2 && random.chance(HOBGOBLIN_CHANCE)) {
                    out.add("hobgoblin");
                    left -= 2;
                }
                for (int i = 0; i < left; i++) {
                    out.add("goblin");
                }
            }
            case BEASTS -> {
                // One kind a room: a pack, a roost or a nest.
                var kind = random.pick(List.of("wolf", "bat", "rat"));
                for (int i = 0; i < slots; i++) {
                    out.add(kind);
                }
            }
        }
        return out;
    }

    /** "2 skeletons", "1 hobgoblin and 2 goblins": the words the dress pass is given. */
    public static String describe(List<dm.content.RoomDefinition.Occupant> occupants) {
        var counts = new java.util.LinkedHashMap<String, Integer>();
        occupants.forEach(o -> counts.merge(o.kind(), 1, Integer::sum));
        var parts = new ArrayList<String>();
        counts.forEach((kind, n) -> parts.add(n + " " + noun(kind, n)));
        return String.join(" and ", parts);
    }

    /** The same creature names for dressing a site and announcing its defenders. */
    public static String noun(String kind, int n) {
        var one = switch (kind) {
            case "bat" -> "giant bat";
            case "rat" -> "giant rat";
            default -> kind;
        };
        return n == 1 ? one : one.equals("wolf") ? "wolves" : one + "s";
    }

    /** What a kind costs against the skeleton budget, in half-slots. */
    public static int halfSlots(String kind) {
        return switch (kind) {
            case "hobgoblin" -> 4;
            default -> 2;
        };
    }
}
