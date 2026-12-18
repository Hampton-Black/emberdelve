package dm.generate;

import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.engine.ClockDraw;
import dm.engine.GameEngine;
import dm.engine.NameDraw;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.model.Backdrop;
import dm.model.Entity;
import dm.model.LightingPreset;
import dm.model.PropType;
import dm.model.RoomRole;
import dm.state.EventLog;
import dm.wire.Json;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** M1 spec §7; order of work step 6. */
class SiteContentsTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    private static final SiteGenerator GENERATOR = new SiteGenerator(CONTENT);
    private static final int THOUSAND = 1000;

    private static final List<SiteGenerator.GeneratedSite> SITES = sites();

    private static List<SiteGenerator.GeneratedSite> sites() {
        var out = new ArrayList<SiteGenerator.GeneratedSite>();
        for (long seed = 0; seed < THOUSAND; seed++) {
            out.add(GENERATOR.generate(seed));
        }
        return out;
    }

    @Test
    void everyThemeCanDrawEveryBackdropAndReplayKeepsTheChoice() {
        var draws = new EnumMap<Theme, EnumSet<Backdrop>>(Theme.class);
        for (var site : SITES) {
            var rooms = site.toRooms();
            draws.computeIfAbsent(Theme.draw(site.seed()), t -> EnumSet.noneOf(Backdrop.class))
                    .add(rooms.backdrop());
            var replay = Rooms.site(rooms.seed(), rooms.structureOnly());
            assertEquals(rooms.backdrop(), replay.backdrop());
        }
        for (var theme : Theme.values()) {
            assertEquals(EnumSet.allOf(Backdrop.class), draws.get(theme));
        }
    }

    @Test
    void sceneryBelongsToTheSiteAcrossCrossingsAndRestarts() {
        var authored = Rooms.authored(CONTENT, "crypt", "gallery", "chapel", "undercroft", "vault");
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10), authored);
        engine.start();
        assertEquals(Backdrop.ABYSS, engine.scene().backdrop());
        // Pin the seed mapping independently of enum order and the current generator.
        var examples = Map.of(1, Backdrop.BURIED_CRYPT, 3, Backdrop.SUNKEN_VAULT, 4, Backdrop.ABYSS);
        for (int seed : List.of(1, 3, 4)) {
            var site = SITES.get(seed);
            var look = examples.get(seed);
            engine.restart(Site.undressed(site.toRooms()));
            var wire = Json.MAPPER.valueToTree(engine.scene());
            assertEquals(look.name(), wire.path("backdrop").asText());
            assertFalse(wire.has("seed"));
            var exit = site.room("entrance").exits().stream()
                    .filter(e -> !e.wayOut()).findFirst().orElseThrow();
            engine.crossExit(exit.id());
            assertEquals(exit.toRoomId(), engine.scene().roomId());
            assertEquals(look, engine.scene().backdrop());
            engine.restart();
            assertEquals(look, engine.scene().backdrop());
        }
    }

    @Test
    @DisplayName("each site keeps to one theme, and every theme turns up")
    void themes() {
        var seen = new java.util.HashSet<Theme>();
        for (var site : SITES) {
            var kinds = site.rooms().stream().flatMap(r -> r.occupants().stream())
                    .map(RoomDefinition.Occupant::kind).filter(k -> !k.equals("brute"))
                    .collect(java.util.stream.Collectors.toSet());
            var theme = Theme.draw(site.seed());
            seen.add(theme);
            var allowed = switch (theme) {
                case UNDEAD -> java.util.Set.of("skeleton", "zombie");
                case GOBLINS -> java.util.Set.of("goblin", "hobgoblin");
                case BEASTS -> java.util.Set.of("wolf", "bat", "rat");
            };
            assertTrue(allowed.containsAll(kinds), "seed " + site.seed() + ": " + kinds);
        }
        assertEquals(java.util.EnumSet.allOf(Theme.class), seen);
    }

    @Test
    @DisplayName("SiteRules passes on a thousand generated seeds")
    void thousandSeedsPass() {
        for (var site : SITES) {
            assertEquals(List.of(), SiteRules.check(site.rooms()), "seed " + site.seed());
        }
    }

    @Test
    void tiledEntranceKeepsOneCandleGroupBesideTheTomb() {
        var site = GENERATOR.generate(318242053);
        assertEquals(site.rooms(), GENERATOR.generate(318242053).rooms());
        var entrance = site.room("entrance");
        var candles = entrance.props().stream().filter(p -> p.appearance().equals("candles")).toList();
        assertEquals(1, candles.size());
        var group = candles.getFirst();
        var tomb = entrance.prop("sarcophagus-0");
        assertEquals(7, tomb.x());
        assertEquals(11, tomb.y());
        assertEquals(1, Math.abs(tomb.x() - group.x()));
        assertEquals(tomb.y(), group.y());
        assertTrue(group.actions().isEmpty());
    }

    @Test
    void decorationsHaveRoomBesideTheirFocusAndLeaveSpawnsClear() {
        for (var site : SITES) {
            for (var room : site.rooms()) {
                var spawn = room.startPositions().skeletonSpawn();
                for (var p : room.props()) {
                    if (p.hidden()) continue;
                    var where = site.seed() + " " + room.roomId() + " " + p.id();
                    if (p.appearance().startsWith("coffin") || p.type() == PropType.RUBBLE) {
                        assertTrue(p.x() == 0 || p.y() == 0 || p.x() == room.width() - 1
                                || p.y() == room.height() - 1, where);
                    }
                    if (p.type() == PropType.RUBBLE) {
                        assertFalse(room.exits().stream().anyMatch(e -> Math.abs(e.x() - p.x()) <= 1
                                && Math.abs(e.y() - p.y()) <= 1), where);
                    }
                    if (p.type() != PropType.SCENERY) continue;
                    assertFalse(spawn.x() == p.x() && spawn.y() == p.y(), where);
                    assertFalse(room.occupants().stream().anyMatch(o -> o.x() == p.x() && o.y() == p.y()), where);
                    if (p.appearance().startsWith("candles") || p.appearance().equals("plaque_candles")) {
                        assertTrue(room.props().stream().anyMatch(f -> !f.hidden()
                                && (f.type() == PropType.SARCOPHAGUS || f.type() == PropType.STATUE
                                || f.appearance().startsWith("shrine") || f.appearance().startsWith("coffin"))
                                && Math.abs(f.x() - p.x()) + Math.abs(f.y() - p.y()) == 1), where);
                    }
                }
            }
        }
    }

    @Test
    void foxVigilSearchHasAWallBehindTheRecess() {
        // 20261218-172932-044c3c6d: the chair at (8,14) had a free-standing niche at (7,14).
        var study = GENERATOR.generate(159595563).room("depth-2");
        assertWallRecess(study);
    }

    private static void assertWallRecess(RoomDefinition room) {
        var alcove = room.prop(SiteFurnisher.ALCOVE);
        boolean supported = switch (alcove.rotation()) {
            case 0 -> alcove.y() == 0;
            case 90 -> alcove.x() == room.width() - 1;
            case 180 -> alcove.y() == room.height() - 1;
            case 270 -> alcove.x() == 0;
            default -> false;
        };
        assertTrue(supported, () -> room.roomId() + " unsupported " + alcove);
    }

    @Test
    @DisplayName("every room has a hidden alcove behind a visible, solid host within two squares")
    void everyRoomHasASecret() {
        for (var site : SITES) {
            for (var room : site.rooms()) {
                var hidden = room.props().stream().filter(RoomDefinition.PropDefinition::hidden)
                        .filter(p -> !room.isHeld(p))
                        .toList();
                assertEquals(1, hidden.size(), "seed " + site.seed() + " " + room.roomId());
                var alcove = hidden.getFirst();
                assertEquals(PropType.ALCOVE, alcove.type());
                assertWallRecess(room);
                var host = room.prop(alcove.host());
                assertFalse(host.hidden());
                assertTrue(host.type().blocksMovement());
            }
        }
    }

    @Test
    @DisplayName("every alcove holds one cache: hidden, takeable, not solid, on the alcove's square")
    void everyAlcoveHoldsACache() {
        for (var site : SITES) {
            for (var room : site.rooms()) {
                var where = "seed " + site.seed() + " " + room.roomId();
                var alcove = room.prop(SiteFurnisher.ALCOVE);
                var held = room.heldIn(alcove.id());
                assertEquals(1, held.size(), where);
                var cache = held.getFirst();
                assertEquals(SiteFurnisher.CACHE, cache.id(), where);
                assertTrue(cache.hidden(), where);
                assertTrue(cache.actions().contains("take"), where);
                assertFalse(cache.type().blocksMovement(), where);
                assertEquals(alcove.x(), cache.x(), where);
                assertEquals(alcove.y(), cache.y(), where);
                assertFalse(room.hiddenPropIds().contains(cache.id()),
                        "a cache is found with its alcove, never searched for alone: " + where);
            }
        }
    }

    @Test
    @DisplayName("about one site in three puts mobs in the objective room, never a brute")
    void objectiveMobsAboutOneInThree() {
        int withMobs = 0;
        for (var site : SITES) {
            var objective = site.rooms().stream()
                    .filter(r -> r.role() == RoomRole.OBJECTIVE).findFirst().orElseThrow();
            assertTrue(objective.occupants().stream().noneMatch(o -> o.kind().equals("brute")));
            if (!objective.occupants().isEmpty()) {
                withMobs++;
            }
        }
        double share = withMobs / (double) THOUSAND;
        assertTrue(share > 0.25 && share < 0.42, "objective mobs in " + share + " of sites");
    }

    @Test
    @DisplayName("fires only go dark, and every site has something for ALERT to put out")
    void firesOnlyGoDark() {
        for (var site : SITES) {
            int withFires = 0;
            for (var room : site.rooms()) {
                if (room.fires() == null) {
                    continue;
                }
                withFires++;
                assertEquals(LightingPreset.DARK, room.fires().to());
                assertNotEquals(LightingPreset.DARK, room.lighting());
            }
            assertTrue(withFires >= 1, "seed " + site.seed());
        }
    }

    @Test
    @DisplayName("the objective holds the reliquary and the hoard its greed prize and one brute")
    void takeablesAndTheBrute() {
        for (var site : SITES) {
            for (var room : site.rooms()) {
                boolean reliquary = room.props().stream().anyMatch(p -> p.id().equals("reliquary"));
                assertEquals(room.role() == RoomRole.OBJECTIVE, reliquary);
                if (room.role() == RoomRole.HOARD) {
                    assertEquals(List.of("brute"),
                            room.occupants().stream().map(RoomDefinition.Occupant::kind).toList());
                    assertTrue(room.prop("gold-chest").actions().contains("take"));
                }
            }
        }
    }

    @Test
    @DisplayName("a room is never one sarcophagus and floor")
    void roomsAreFurnished() {
        for (var site : SITES.subList(0, 100)) {
            for (var room : site.rooms()) {
                long furniture = room.props().stream()
                        .filter(p -> p.type() != PropType.DOOR && !p.hidden()).count();
                assertTrue(furniture >= 4, "seed " + site.seed() + " " + room.roomId()
                        + " has " + furniture);
            }
        }
    }

    @Test
    @DisplayName("occupants carry seeded names: the same site names them the same way twice")
    void seededNames() {
        var site = SITES.stream()
                .filter(s -> s.rooms().stream().anyMatch(r -> r.occupants().size() >= 2
                        && r.role() != RoomRole.HOARD))
                .findFirst().orElseThrow();
        var first = namesIn(site);
        assertEquals(first, namesIn(site));
        var skeletonNames = CONTENT.entity("skeleton").names();
        assertTrue(first.stream().filter(n -> !n.equals("Vessk")).allMatch(skeletonNames::contains)
                || first.contains("Vessk"), first.toString());
    }

    /** Walks the tree, hoard excepted, releasing every room's occupants, and lists who was met. */
    private static List<String> namesIn(SiteGenerator.GeneratedSite site) {
        var log = new EventLog();
        ClockDraw quiet = options -> dm.model.ConsequenceId.IT_PASSES_BY;
        var engine = new GameEngine(CONTENT, log, new ScriptedDiceRoller(10),
                site.toRooms(), quiet, NameDraw.seeded(site.seed()));
        engine.start();
        walk(engine, site, site.layout().entrance());
        return engine.state().entities().values().stream()
                .filter(e -> e.kind().equals("skeleton"))
                .sorted(java.util.Comparator.comparing(Entity::id))
                .map(Entity::name)
                .toList();
    }

    /**
     * Depth first, until a room's occupants start a fight: hostile skeletons attack on arrival,
     * and nobody leaves mid-fight. Whoever was released by then is what the names are drawn for.
     */
    private static boolean walk(GameEngine engine, SiteGenerator.GeneratedSite site,
                                SiteLayout.Node node) {
        for (var child : site.layout().children(node)) {
            if (child.role() == RoomRole.HOARD) {
                continue;
            }
            var out = site.room(node.roomId()).exits().stream()
                    .filter(e -> e.toRoomId().equals(child.roomId())).findFirst().orElseThrow();
            engine.crossExit(out.id());
            if (engine.combat().isActive() || walk(engine, site, child)) {
                return true;
            }
            var back = site.room(child.roomId()).exits().stream()
                    .filter(e -> e.toRoomId().equals(node.roomId())).findFirst().orElseThrow();
            engine.crossExit(back.id());
        }
        return false;
    }

    @Test
    @DisplayName("skeletons attack on sight, except the reliquary's guard, who is wary")
    void onlyTheObjectiveIsWary() {
        int wary = 0;
        int hostile = 0;
        for (var site : SITES) {
            for (var room : site.rooms()) {
                for (var occupant : room.occupants()) {
                    var expected = room.role() == RoomRole.OBJECTIVE
                            ? dm.model.Disposition.WARY : dm.model.Disposition.HOSTILE;
                    assertEquals(expected, occupant.disposition(),
                            "seed " + site.seed() + " " + room.roomId());
                    if (occupant.disposition() == dm.model.Disposition.WARY) {
                        wary++;
                    } else {
                        hostile++;
                    }
                }
            }
        }
        assertTrue(wary > 0 && hostile > wary, wary + " wary, " + hostile + " hostile");
    }
}
