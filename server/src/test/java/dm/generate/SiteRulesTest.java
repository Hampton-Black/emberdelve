package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.content.RoomDefinition.Occupant;
import dm.content.RoomDefinition.PropDefinition;
import dm.model.Disposition;
import dm.model.Exit;
import dm.model.LightingPreset;
import dm.model.PropType;
import dm.model.RoomRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M1 spec §5a, run against the authored site: it passes, and one test per rule breaks it.
 */
class SiteRulesTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    private static final List<String> SITE =
            List.of("crypt", "gallery", "chapel", "undercroft", "vault");

    private static List<RoomDefinition> authored() {
        return SITE.stream().map(CONTENT::room).toList();
    }

    /** The authored site with one room changed. */
    private static List<RoomDefinition> with(String roomId, UnaryOperator<RoomDefinition> change) {
        return authored().stream()
                .map(r -> r.roomId().equals(roomId) ? change.apply(r) : r)
                .toList();
    }

    private static RoomDefinition copy(RoomDefinition r, List<PropDefinition> props,
                                       List<Exit> exits, LightingPreset lighting,
                                       RoomDefinition.Fires fires, List<Occupant> occupants,
                                       RoomRole role) {
        return new RoomDefinition(r.roomId(), r.name(), r.width(), r.height(), r.floorType(),
                r.wallType(), lighting, props, exits, r.startPositions(), r.dmNotes(), fires,
                occupants, role);
    }

    private static RoomDefinition role(RoomDefinition r, RoomRole role) {
        return r.withRole(role);
    }

    private static RoomDefinition props(RoomDefinition r, UnaryOperator<List<PropDefinition>> f) {
        return copy(r, f.apply(new ArrayList<>(r.props())), r.exits(), r.lighting(), r.fires(),
                r.occupants(), r.role());
    }

    private static RoomDefinition occupants(RoomDefinition r, List<Occupant> occupants) {
        return copy(r, r.props(), r.exits(), r.lighting(), r.fires(), occupants, r.role());
    }

    private static RoomDefinition exits(RoomDefinition r, List<Exit> exits) {
        return copy(r, r.props(), exits, r.lighting(), r.fires(), r.occupants(), r.role());
    }

    private static PropDefinition withHost(PropDefinition p, String host) {
        return new PropDefinition(p.id(), p.type(), p.x(), p.y(), p.rotation(), p.hidden(),
                p.description(), p.revealHint(), p.contains(), p.actions(), p.appearance(), host);
    }

    private static PropDefinition movedTo(PropDefinition p, int x, int y) {
        return new PropDefinition(p.id(), p.type(), x, y, p.rotation(), p.hidden(),
                p.description(), p.revealHint(), p.contains(), p.actions(), p.appearance(),
                p.host());
    }

    private static Occupant skeleton(int x, int y) {
        return new Occupant("skeleton", x, y, Disposition.WARY);
    }

    private static Occupant brute(int x, int y) {
        return new Occupant("brute", x, y, Disposition.HOSTILE);
    }

    private static void assertViolates(List<RoomDefinition> site, String fragment) {
        var violations = SiteRules.check(site);
        assertTrue(violations.stream().anyMatch(v -> v.contains(fragment)),
                "expected a violation mentioning '" + fragment + "', got " + violations);
    }

    @Test
    @DisplayName("the authored five-room site passes SiteRules")
    void authoredSitePasses() {
        assertEquals(List.of(), SiteRules.check(authored()));
    }

    @Test
    @DisplayName("every authored room file carries its role")
    void authoredRoles() {
        assertEquals(List.of(RoomRole.ENTRANCE, RoomRole.PASSAGE, RoomRole.OBJECTIVE,
                RoomRole.DEPTH, RoomRole.HOARD), authored().stream().map(RoomDefinition::role)
                .toList());
    }

    // ---- Topology ----

    @Test
    void fiveRooms() {
        var four = new ArrayList<>(authored().subList(0, 4));
        assertViolates(four, "5 rooms, not 4");
    }

    @Test
    void exitsAreReciprocated() {
        assertViolates(with("vault", v -> exits(v, List.of())), "has no door back");
    }

    @Test
    void exactlyOneWayOut() {
        var crypt = CONTENT.room("crypt");
        var noWayOut = crypt.exits().stream().filter(e -> !e.wayOut()).toList();
        assertViolates(with("crypt", c -> exits(c, noWayOut)), "exactly one way out, not 0");
    }

    @Test
    void theWayOutIsOnTheEntrance() {
        assertViolates(with("vault", v -> {
            var out = new ArrayList<>(v.exits());
            out.add(new Exit("stair", 9, 4, dm.model.Direction.EAST, "", true));
            return exits(v, out);
        }), "not the entrance");
    }

    @Test
    void aSiteIsATree() {
        // A door from the vault back to the gallery, answered: a second path.
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "vault" -> {
                var out = new ArrayList<>(r.exits());
                out.add(new Exit("door-west", 0, 3, dm.model.Direction.WEST, "gallery", false));
                yield exits(r, out);
            }
            case "gallery" -> {
                var out = new ArrayList<>(r.exits());
                out.add(new Exit("door-east", 9, 6, dm.model.Direction.EAST, "vault", false));
                yield exits(r, out);
            }
            default -> r;
        }).toList();
        assertViolates(site, "A site is a tree");
    }

    @Test
    void everyRoomIsReachable() {
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "undercroft" -> exits(r, r.exits().stream()
                    .filter(e -> !e.toRoomId().equals("vault")).toList());
            case "vault" -> exits(r, List.of());
            default -> r;
        }).toList();
        assertViolates(site, "vault cannot be reached");
    }

    // ---- Roles ----

    @Test
    void everyRoomHasARole() {
        assertViolates(with("gallery", g -> role(g, null)), "gallery has no role");
    }

    @Test
    void exactlyOneObjective() {
        assertViolates(with("gallery", g -> role(g, RoomRole.OBJECTIVE)),
                "exactly one OBJECTIVE, not 2");
    }

    @Test
    void exactlyOneEntrance() {
        assertViolates(with("crypt", c -> role(c, RoomRole.PASSAGE)), "exactly one ENTRANCE");
    }

    @Test
    void exactlyOneHoard() {
        assertViolates(with("vault", v -> role(v, RoomRole.DEPTH)), "exactly one HOARD, not 0");
    }

    @Test
    void objectiveWithinTwoCrossings() {
        // Swap the objective one room deeper.
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "chapel" -> role(r, RoomRole.DEPTH);
            case "undercroft" -> role(r, RoomRole.OBJECTIVE);
            default -> r;
        }).toList();
        assertViolates(site, "3 crossings from the entrance");
    }

    @Test
    void hoardAtMaximumDepth() {
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "undercroft" -> role(r, RoomRole.HOARD);
            case "vault" -> role(r, RoomRole.DEPTH);
            default -> r;
        }).toList();
        assertViolates(site, "the deepest room is 4");
    }

    @Test
    void hoardIsNotOnTheWayToTheObjective() {
        // A two-room spine where the hoard is the passage: entrance → hoard → objective.
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "gallery" -> role(r, RoomRole.HOARD);
            case "chapel" -> role(r, RoomRole.OBJECTIVE);
            case "vault" -> role(r, RoomRole.DEPTH);
            default -> r;
        }).toList();
        assertViolates(site, "on the way to the objective");
    }

    // ---- Contents ----

    @Test
    void everyRoomHasSomethingToFind() {
        assertViolates(with("gallery", g -> props(g, ps -> {
            ps.removeIf(PropDefinition::hidden);
            return ps;
        })), "gallery has nothing to find");
    }

    @Test
    void aSecretNamesItsHost() {
        assertViolates(with("vault", v -> props(v, ps -> ps.stream()
                .map(p -> p.hidden() ? withHost(p, null) : p).toList())), "names no host");
    }

    @Test
    void theHostExists() {
        assertViolates(with("vault", v -> props(v, ps -> ps.stream()
                .map(p -> p.hidden() ? withHost(p, "throne") : p).toList())), "is not there");
    }

    @Test
    void theHostIsSolidAndSearchable() {
        // The vault's candles are SCENERY: you can stand on them, and nobody searches them.
        assertViolates(with("vault", v -> props(v, ps -> ps.stream()
                .map(p -> p.hidden() ? withHost(p, "candles") : p).toList())),
                "not something solid");
    }

    @Test
    void theHostIsVisible() {
        assertViolates(with("vault", v -> props(v, ps -> {
            var out = new ArrayList<>(ps.stream()
                    .map(p -> p.hidden() ? withHost(p, "second-niche") : p).toList());
            out.add(new PropDefinition("second-niche", PropType.ALCOVE, 0, 4, 90, true,
                    "d", "h", null, null, null, "gold-chest"));
            return out;
        })), "is itself hidden");
    }

    @Test
    void theHostIsWithinTwoSquares() {
        assertViolates(with("vault", v -> props(v, ps -> ps.stream()
                .map(p -> p.hidden() ? movedTo(p, 0, 1) : p).toList())), "squares from its host");
    }

    @Test
    void theReliquaryIsOnlyInTheObjective() {
        assertViolates(with("gallery", g -> props(g, ps -> {
            ps.add(new PropDefinition("reliquary", PropType.CONTAINER, 6, 6, 0, false,
                    "d", null, null, List.of("take"), "chest"));
            return ps;
        })), "which is not the OBJECTIVE");
    }

    @Test
    void theObjectiveHoldsTheReliquary() {
        assertViolates(with("chapel", c -> props(c, ps -> {
            ps.removeIf(p -> p.id().equals("reliquary"));
            return ps;
        })), "has no reliquary");
    }

    @Test
    void theHoardHasAGreedPrize() {
        assertViolates(with("vault", v -> props(v, ps -> ps.stream()
                .map(p -> p.id().equals("gold-chest")
                        ? new PropDefinition(p.id(), p.type(), p.x(), p.y(), p.rotation(),
                        p.hidden(), p.description(), p.revealHint(), p.contains(), List.of(),
                        p.appearance(), p.host())
                        : p).toList())), "no greed prize");
    }

    // ---- What lies in an alcove (§7f) ------------------------------------------------------

    /** A cache in the vault niche, at (0,5). Each argument is the one way it can be wrong. */
    private static PropDefinition cache(String id, PropType type, int x, boolean hidden,
                                        List<String> actions, String appearance) {
        return new PropDefinition(id, type, x, 5, 0, hidden, "d", null, null, actions,
                appearance, "niche");
    }

    private static PropDefinition cache() {
        return cache("cache", PropType.SCENERY, 0, true, List.of("take"), "coin_bag");
    }

    private static List<RoomDefinition> vaultWith(PropDefinition... added) {
        return with("vault", v -> props(v, ps -> {
            ps.addAll(List.of(added));
            return ps;
        }));
    }

    @Test
    void anAlcoveMayHoldACache() {
        assertEquals(List.of(), SiteRules.check(vaultWith(cache())));
    }

    @Test
    void aCacheIsHidden() {
        assertViolates(vaultWith(cache("cache", PropType.SCENERY, 0, false, List.of("take"),
                "coin_bag")), "but is not hidden");
    }

    @Test
    void aCacheCanBeTaken() {
        assertViolates(vaultWith(cache("cache", PropType.SCENERY, 0, true, List.of(),
                "coin_bag")), "cannot be taken");
    }

    @Test
    void aCacheIsNotSolid() {
        assertViolates(vaultWith(cache("cache", PropType.CONTAINER, 0, true, List.of("take"),
                "bag")), "is a solid CONTAINER");
    }

    @Test
    void aCacheIsOnItsAlcovesSquare() {
        assertViolates(vaultWith(cache("cache", PropType.SCENERY, 1, true, List.of("take"),
                "coin_bag")), "is not on niche's square");
    }

    @Test
    void anAlcoveHoldsAtMostOneThing() {
        assertViolates(vaultWith(cache(), cache("purse", PropType.SCENERY, 0, true,
                List.of("take"), "coin_bag")), "holds 2 things");
    }

    @Test
    void noBruteInTheObjective() {
        assertViolates(with("chapel", c -> occupants(c, List.of(brute(7, 8)))),
                "brute waits in the objective room");
    }

    @Test
    void noBrutePlusSkeletons() {
        assertViolates(with("vault", v -> occupants(v, List.of(brute(7, 4), skeleton(6, 4)))),
                "holds a brute and others");
    }

    @Test
    void theObjectiveMayHoldSkeletons() {
        var site = with("chapel", c -> occupants(c, List.of(skeleton(7, 8))));
        assertEquals(List.of(), SiteRules.check(site), "mobs in the objective are allowed");
    }

    // ---- Fires and budget ----

    @Test
    void firesOnlyGoDark() {
        assertViolates(with("chapel", c -> copy(c, c.props(), c.exits(), LightingPreset.DARK,
                new RoomDefinition.Fires("cold", LightingPreset.TORCHLIT, "caught"),
                c.occupants(), c.role())), "fires only ever go DARK");
    }

    @Test
    void atMostThreeSkeletons() {
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "undercroft" -> occupants(r, List.of(skeleton(4, 5), skeleton(6, 5)));
            case "chapel" -> occupants(r, List.of(skeleton(7, 8), skeleton(6, 8)));
            default -> r;
        }).toList();
        assertViolates(site, "4.0 skeletons' worth placed");
    }

    @Test
    void atMostThreeOccupiedRooms() {
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "undercroft" -> occupants(r, List.of(skeleton(4, 5)));
            case "chapel" -> occupants(r, List.of(skeleton(7, 8)));
            case "gallery" -> occupants(r, List.of(skeleton(5, 8)));
            default -> r;
        }).toList();
        assertViolates(site, "4 rooms hold occupants");
    }

    @Test
    void theBruteIsTheHoards() {
        var site = authored().stream().map(r -> switch (r.roomId()) {
            case "undercroft" -> occupants(r, List.of(brute(5, 5)));
            default -> r;
        }).toList();
        assertViolates(site, "which is not the hoard");
    }
}
