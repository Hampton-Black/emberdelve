package dm.generate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dm.ai.DmClient;
import dm.content.ContentLoader;
import dm.content.RoomDefinition;
import dm.model.Direction;
import dm.model.Objective;
import dm.region.Region;
import dm.region.RegionGenerator;
import dm.wire.Json;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The dress pass over a whole site, with no network in it (M1 spec §8).
 *
 * <p>The model writes words for what the generator already decided: every secret, fire and sign
 * it is asked for must come back, an id it was not given is dropped, and a call that fails twice
 * fails the site rather than letting the placeholder reach a narrator.
 */
class SiteDresserTest {

    private static final ContentLoader CONTENT = new ContentLoader();
    static final String SITE_PROMPT = CONTENT.prompt("dress-site");
    static final String ROOM_PROMPT = CONTENT.prompt("dress-room");
    static final SiteDressing SITE = new SiteDressing("The Drowned Chantry",
            "Monks sealed their abbot below the chapel. The river found him first.",
            "The reliquary holds the abbot's finger, and the monks never came back for it.");

    @Test void followOnlyThePaintFromEverySurveyedEntranceToTheRealEquipmentChest() {
        var generator = new RegionGenerator(CONTENT);
        var directions = EnumSet.noneOf(Direction.class);
        var lengths = new HashSet<Integer>();
        var mine = new SiteDressing("Abandoned Mine", "The crew left their supplies here.", "");
        for (int seed = 1; seed <= 60; seed++) {
            var region = generator.generate(seed);
            var rooms = region.site(Region.Place.ABANDONED_MINE).rooms();
            var seen = new HashSet<String>();
            var room = rooms.getFirst();
            while (true) {
                assertTrue(seen.add(room.roomId()), "no loops");
                var mark = WhiteMarks.in(rooms, room).orElseThrow();
                String prompt = SiteDresser.describeRoom(() -> rooms, room, mine);
                assertTrue(prompt.contains("Fixed detail on " + mark.propId() + ". " + mark.description()));
                assertFalse(prompt.contains("Nell"), "the dresser cannot explain the clue");
                assertFalse(room.prop(mark.propId()).hidden());
                if (mark.propId().equals(Objective.EQUIPMENT.id)) {
                    assertTrue(room.prop(mark.propId()).actions().contains("take"));
                    break;
                }
                var exit = room.exits().stream().filter(e -> e.id().equals(mark.propId())).findFirst().orElseThrow();
                assertFalse(exit.wayOut());
                directions.add(exit.direction());
                assertTrue(mark.description().contains(exit.direction().lowerName()));
                room = rooms.stream().filter(r -> r.roomId().equals(exit.toRoomId())).findFirst().orElseThrow();
            }
            lengths.add(seen.size() - 1);
            for (var site : region.sites()) {
                for (var other : site.rooms()) {
                    if (site.place() == Region.Place.ABANDONED_MINE && seen.contains(other.roomId())) continue;
                    assertTrue(WhiteMarks.in(site.rooms(), other).isEmpty());
                }
            }
        }
        assertEquals(Set.of(1, 2), lengths);
        assertEquals(EnumSet.allOf(Direction.class), directions);
    }

    /** A site with at least one door that has danger behind it. */
    static SiteGenerator.GeneratedSite siteWithSigns() {
        var generator = new SiteGenerator(CONTENT);
        for (long seed = 1; seed < 200; seed++) {
            var site = generator.generate(seed);
            boolean signs = site.rooms().stream()
                    .anyMatch(r -> !SiteDresser.dangers(site, r).isEmpty());
            boolean fires = site.rooms().stream().anyMatch(r -> r.fires() != null);
            if (signs && fires) {
                return site;
            }
        }
        throw new AssertionError("no seed under 200 has a sign and a fire");
    }

    /** Everything a room call asks for, answered. */
    static ObjectNode goodRoomReply(SiteGenerator.GeneratedSite site, RoomDefinition room) {
        var node = Json.MAPPER.createObjectNode();
        node.put("name", "Room " + room.roomId());
        node.put("overview", "A room that was built for something and is now for nothing.");
        node.put("sensory", "Dust, and water somewhere.");
        var props = node.putObject("props");
        room.props().stream().filter(p -> !p.hidden() || room.isHeld(p))
                .forEach(p -> props.put(p.id(), "The " + p.id() + ", worn."));
        var secrets = node.putObject("secrets");
        room.props().stream().filter(RoomDefinition.PropDefinition::hidden)
                .filter(p -> !room.isHeld(p)).forEach(p -> {
            var secret = secrets.putObject(p.id());
            secret.put("revealHint", "Cold air comes from behind the " + p.host() + ".");
            secret.put("description", "A shallow alcove, cut and forgotten.");
        });
        if (room.fires() != null) {
            var fires = node.putObject("fires");
            fires.put("lit", "The torches gutter in their brackets.");
            fires.put("moved", "Every torch has gone out at once.");
        }
        var signs = node.putObject("signs");
        SiteDresser.dangers(site, room).keySet()
                .forEach(id -> signs.put(id, "A scrape of bone on stone beyond."));
        return node;
    }

    static String siteReply() {
        return """
                {"name": "%s", "premise": "%s", "whyTheReliquary": "%s"}
                """.formatted(SITE.name(), SITE.premise(), SITE.whyTheReliquary());
    }

    /**
     * A client that answers the site call with {@link #SITE} and each room call with whatever
     * {@code roomReply} makes of the room the call is about — found by asking which room's
     * description the call carries.
     */
    static class SiteClient implements DmClient {
        final SiteGenerator.GeneratedSite site;
        final SiteDressing expectedPremise;
        final Function<RoomDefinition, String> roomReply;
        final AtomicInteger siteCalls = new AtomicInteger();
        final AtomicInteger roomCalls = new AtomicInteger();

        SiteClient(SiteGenerator.GeneratedSite site, Function<RoomDefinition, String> roomReply) {
            this(site, roomReply, SITE);
        }

        SiteClient(SiteGenerator.GeneratedSite site, Function<RoomDefinition, String> roomReply,
                   SiteDressing expectedPremise) {
            this.site = site;
            this.roomReply = roomReply;
            this.expectedPremise = expectedPremise;
        }

        @Override
        public TurnResult streamTurn(List<ChatMessage> conversation, JsonNode tools,
                                     DmListener listener) {
            var system = conversation.getFirst().content();
            var user = conversation.get(1).content();
            if (system.equals(SITE_PROMPT)) {
                siteCalls.incrementAndGet();
                return new TurnResult(siteReply(), List.of());
            }
            roomCalls.incrementAndGet();
            var room = site.rooms().stream()
                    .filter(r -> SiteDresser.describeRoom(site, r, expectedPremise).equals(user))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("a room call for no room:\n" + user));
            return new TurnResult(roomReply.apply(room), List.of());
        }

        @Override
        public String modelId() {
            return "scripted";
        }

        @Override
        public long ping() {
            return 0;
        }
    }

    @Test
    @DisplayName("one site call, then one call per room, and every room comes back dressed")
    void dressesEveryRoom() {
        var site = siteWithSigns();
        var client = new SiteClient(site, room -> goodRoomReply(site, room).toString());

        var dressed = new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site);

        assertEquals(1, client.siteCalls.get());
        assertEquals(5, client.roomCalls.get());
        assertEquals(SITE, dressed.site());
        assertEquals(5, dressed.rooms().size());
        for (var room : site.rooms()) {
            var dressing = dressed.rooms().get(room.roomId());
            assertEquals("Room " + room.roomId(), dressing.name());
            for (var secret : room.props().stream().filter(RoomDefinition.PropDefinition::hidden)
                    .filter(p -> !room.isHeld(p)).toList()) {
                assertTrue(dressing.revealHints().get(secret.id()).contains(secret.host()));
                assertFalse(dressing.propDescriptions().get(secret.id()).isBlank());
            }
            assertEquals(room.fires() != null, dressing.firesLit() != null);
            assertEquals(SiteDresser.dangers(site, room).keySet(), dressing.exitSigns().keySet());
            assertEquals(SiteDresser.DEFAULT_DOOR, dressing.theDoor());
        }
    }

    @Test
    @DisplayName("the room calls run at once, not one after another")
    void roomCallsAreParallel() {
        var site = siteWithSigns();
        var arrived = new CountDownLatch(5);
        var client = new SiteClient(site, room -> {
            arrived.countDown();
            try {
                // Sequential calls would never get all five here and the wait would time out.
                assertTrue(arrived.await(5, TimeUnit.SECONDS), "room calls ran one at a time");
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            return goodRoomReply(site, room).toString();
        });

        var dressed = new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site);
        assertEquals(5, dressed.rooms().size());
    }

    @Test
    @DisplayName("a room that leaves out a sign it was asked for is asked again")
    void missingSignIsRetried() {
        var site = siteWithSigns();
        var signed = site.rooms().stream()
                .filter(r -> !SiteDresser.dangers(site, r).isEmpty())
                .findFirst().orElseThrow();
        var firstTry = new AtomicInteger();
        var client = new SiteClient(site, room -> {
            var reply = goodRoomReply(site, room);
            if (room == signed && firstTry.getAndIncrement() == 0) {
                reply.remove("signs");
            }
            return reply.toString();
        });

        var dressed = new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site);

        assertEquals(6, client.roomCalls.get(), "five rooms and one retry");
        assertFalse(dressed.rooms().get(signed.roomId()).exitSigns().isEmpty());
    }

    @Test
    @DisplayName("a room that fails twice fails the site: no placeholder goes on to be played")
    void twoFailuresFailTheSite() {
        var site = siteWithSigns();
        var victim = site.rooms().getLast();
        var client = new SiteClient(site, room -> room == victim
                ? "I'm sorry, I can't describe that room."
                : goodRoomReply(site, room).toString());

        var failed = assertThrows(SiteDresser.DressFailed.class,
                () -> new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site));
        assertTrue(failed.getMessage().contains(victim.roomId()));
    }

    @Test
    @DisplayName("a site call with no premise fails the site")
    void siteCallMustHaveAPremise() {
        var site = siteWithSigns();
        DmClient client = new SiteClient(site, room -> goodRoomReply(site, room).toString()) {
            @Override
            public TurnResult streamTurn(List<ChatMessage> conversation, JsonNode tools,
                                         DmListener listener) {
                return new TurnResult("{\"name\": \"Somewhere\"}", List.of());
            }
        };
        assertThrows(SiteDresser.DressFailed.class,
                () -> new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site));
    }

    @Test
    @DisplayName("an id the generator never placed is dropped, and so is a sign for a safe door")
    void inventedIdsAreDropped() {
        var site = siteWithSigns();
        var client = new SiteClient(site, room -> {
            var reply = goodRoomReply(site, room);
            ((ObjectNode) reply.get("props")).put("silver-disc-0", "A small silver disc.");
            ((ObjectNode) reply.get("signs")).put("door-nowhere", "Breathing.");
            return reply.toString();
        });

        var dressed = new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site);
        for (var dressing : dressed.rooms().values()) {
            assertFalse(dressing.propDescriptions().containsKey("silver-disc-0"));
            assertFalse(dressing.exitSigns().containsKey("door-nowhere"));
        }
    }

    @Test
    @DisplayName("the room call is told the premise, every id, its secrets and its danger doors")
    void roomCallCarriesWhatTheModelNeeds() {
        var site = siteWithSigns();
        for (var room : site.rooms()) {
            var said = SiteDresser.describeRoom(site, room, SITE);
            assertTrue(said.contains(SITE.premise()));
            room.props().forEach(p -> assertTrue(said.contains(p.id()), p.id()));
            SiteDresser.dangers(site, room).keySet()
                    .forEach(id -> assertTrue(said.contains("- " + id + ": "), id));
            if (room.occupants().stream().noneMatch(o -> o.kind().contains("goblin"))) {
                assertFalse(said.contains(" goblin"), "only the figures the room holds");
            }
        }
    }

    @Test
    @DisplayName("the room prompt says every door is open and the figures are what the room holds")
    void roomPromptKeepsTheRules() {
        assertTrue(ROOM_PROMPT.contains("Every door here is open"));
        assertTrue(ROOM_PROMPT.contains("exactly what the room holds"));
        assertTrue(ROOM_PROMPT.contains("Never say a grid coordinate"));
        assertTrue(SITE_PROMPT.contains("skeletons"));
    }

    @Test
    @DisplayName("a seed always draws the same premise shape and name sounds, and seeds spread")
    void premiseIsDrawnFromTheSeed() {
        assertEquals(SiteDresser.draw(7), SiteDresser.draw(7));
        var shapes = new java.util.HashSet<String>();
        var firsts = new java.util.HashSet<String>();
        for (long seed = 1; seed <= 20; seed++) {
            var draw = SiteDresser.draw(seed);
            assertNotEquals(draw.first(), draw.second());
            shapes.add(draw.shape());
            firsts.add(draw.first());
        }
        assertTrue(shapes.size() >= 8, "20 seeds drew only " + shapes.size() + " shapes");
        assertTrue(firsts.size() >= 8, "20 seeds drew only " + firsts.size() + " first sounds");
    }

    @Test
    @DisplayName("the site call carries the drawn shape and sounds")
    void siteCallCarriesTheDraw() {
        var site = new SiteGenerator(CONTENT).generate(7);
        var draw = SiteDresser.draw(7);
        var said = SiteDresser.describeSite(site);
        assertTrue(said.contains(draw.shape()));
        assertTrue(said.contains(draw.first() + ", " + draw.second()));
    }

    @Test
    @DisplayName("a reply cut off mid-object says so, with its length and how it ends")
    void truncatedReplySaysSo() {
        var site = siteWithSigns();
        var client = new SiteClient(site, room -> {
            var full = goodRoomReply(site, room).toString();
            return full.substring(0, full.length() / 2);
        });
        var failed = assertThrows(SiteDresser.DressFailed.class,
                () -> new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site));
        assertTrue(failed.getMessage().contains("unparseable JSON ("), failed.getMessage());
        assertTrue(failed.getMessage().contains("chars, ends"), failed.getMessage());
    }

    @Test
    @DisplayName("a call the client reports as failed is a failure, not a parse error")
    void clientErrorIsReported() {
        var site = siteWithSigns();
        DmClient client = new SiteClient(site, room -> "") {
            @Override
            public TurnResult streamTurn(List<ChatMessage> conversation, JsonNode tools,
                                         DmListener listener) {
                listener.onError(new IllegalStateException("Model 'x' timed out after 60s."));
                return new TurnResult("{\"name\": ", List.of());
            }
        };
        var failed = assertThrows(SiteDresser.DressFailed.class,
                () -> new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site));
        assertTrue(failed.getMessage().contains("timed out"), failed.getMessage());
    }

    @Test
    @DisplayName("the report sets every room's words beside what is behind each door")
    void reportShowsWordsAndStructure() {
        var site = siteWithSigns();
        var client = new SiteClient(site, room -> goodRoomReply(site, room).toString());
        var dressed = new SiteDresser(client, SITE_PROMPT, ROOM_PROMPT).dress(site);

        var page = DressReport.render(site, dressed);
        assertTrue(page.startsWith("# " + SITE.name()));
        assertTrue(page.contains(SITE.whyTheReliquary()));
        for (var room : site.rooms()) {
            assertTrue(page.contains("(`" + room.roomId() + "`"), room.roomId());
        }
        assertTrue(page.contains("sign: A scrape of bone"));
        assertTrue(page.contains("## The layout"));
    }
}
