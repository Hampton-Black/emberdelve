package dm.ai;

import dm.ScriptedDmClient;
import dm.content.ContentLoader;
import dm.engine.GameEngine;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.model.Diff;
import dm.model.Ending;
import dm.model.Event;
import dm.model.NarrationSegment;
import dm.model.RegionEnding;
import dm.model.RollResult;
import dm.region.Region;
import dm.state.EventLog;
import dm.wire.Json;
import dm.woodland.WatchLoop;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Inspect what the DM would see at the problem turns in the two played expeditions. */
class ContinuityTest {
    private static final ContentLoader CONTENT = new ContentLoader();
    private static final List<Event> WREN = expedition("20261224-233038-062422b4");
    private static final List<Event> CORWIN = expedition("20261224-203643-17ed2e34");

    private static List<Event> expedition(String name) {
        return EventLog.load(Path.of("../docs/evidence/m6/" + name + ".jsonl")).events();
    }

    private static GameEngine through(List<Event> events, int line) {
        var log = new EventLog();
        events.subList(0, line).forEach(log::append);
        var layout = assertInstanceOf(Event.SiteLaidOut.class, log.delveEvents().getFirst());
        return new GameEngine(CONTENT, log, new ScriptedDiceRoller(10),
                Rooms.site(layout.seed(), layout.rooms()));
    }

    private static DmService dm(GameEngine engine, ScriptedDmClient prose) {
        return new DmService(new ScriptedDmClient(), prose, engine, CONTENT.prompt("dm-tools"),
                CONTENT.prompt("dm"), CONTENT.prompt("dm-reconcile"));
    }

    private static String section(String prompt, String heading) {
        int start = prompt.indexOf("## " + heading);
        assertTrue(start >= 0, "missing " + heading);
        int end = prompt.indexOf("\n## ", start);
        return prompt.substring(start, end < 0 ? prompt.length() : end);
    }

    private static final class Listener implements TurnSink {
        final List<String> voices = new ArrayList<>();
        @Override public void narration(NarrationSegment s) { voices.add(s.speakerId()); }
        @Override public void diffs(List<Diff> diffs) {}
        @Override public void roll(RollResult roll) {}
        @Override public void complete() {}
        @Override public void error(Throwable error) { fail(error); }
    }

    @Test void corwinIsTheOnlyTravellerAndTheSignDoesNotRevealTheDungeon() {
        var engine = through(CORWIN, 1399);
        var prose = new ScriptedDmClient("You find tracks.");
        dm(engine, prose);
        var sign = engine.state().travel().orElseThrow().warning().orElseThrow().encounter().sign;
        var observation = new WatchLoop.Observation(WatchLoop.Activity.TRAVEL, List.of(sign), WatchLoop.Delivery.NARRATE);
        engine.road().narrate(observation, ignored -> {});
        var prompt = prose.conversations().getFirst();
        assertEquals(2, prompt.size());
        assertEquals(sign, prompt.getLast().content());
        String context = prompt.getFirst().content();
        assertTrue(context.contains("“you” means Corwin, the only party member"), context);
        assertTrue(context.contains("on the road"));
        assertFalse(context.toLowerCase().contains("wolf"));
        assertFalse(context.contains("## Room"));
        assertFalse(context.contains(engine.state().region().orElseThrow().lore().history()));
    }

    @Test void corwinsMineMarksNorthTwiceAndLeavesTheWestBranchAlone() {
        // 418 is the oilcloth note. Use the original survey and dressings, including
        // the return from the hoard. None of those old descriptions mentioned paint.
        for (int line : List.of(486, 508, 525, 582, 705, 713, 728, 733)) {
            var engine = through(CORWIN, line);
            var marked = new ArrayList<String>();
            for (var room : engine.scene().rooms()) {
                for (var prop : room.props()) {
                    if (Json.MAPPER.valueToTree(prop).path("whiteMarks").asBoolean()) {
                        assertTrue(room.visited());
                        if (room.roomId().equals(engine.state().roomId())) marked.add(prop.id());
                    }
                }
            }
            var expected = switch (line) {
                case 486, 508, 705, 733 -> List.of("door-north");
                case 713 -> List.of("equipment-cache");
                default -> List.of();
            };
            assertEquals(expected, marked, "line " + line);
            var service = dm(engine, new ScriptedDmClient());
            for (var prose : List.of(true, false)) {
                String room = service.worldState(prose);
                assertEquals(!expected.isEmpty(), room.contains("two white stripes"), "line " + line);
                if (!expected.isEmpty()) assertTrue(room.contains("Nell’s note"), "line " + line);
                if (line == 508) {
                    assertTrue(room.contains("north doorway"));
                    assertTrue(room.contains("A sign of what is beyond"));
                    assertFalse(room.contains("Cracked Coin Coffin"));
                }
                if (line == 733) assertTrue(room.contains("already recovered"));
            }
        }
    }

    @Test void avoidingTheTrailDuringCampDoesNotSendCorwinWalking() {
        var engine = through(CORWIN, 821);
        var prose = new ScriptedDmClient();
        dm(engine, prose);
        var camp = assertInstanceOf(Event.TravelOrdered.class, CORWIN.get(821));
        engine.road().act(camp.request());
        assertEquals(1, prose.conversations().size(), "recovery is read directly");
        for (var chat : prose.conversations()) {
            assertTrue(chat.getFirst().content().contains("staying in camp"));
            assertFalse(chat.getLast().content().contains("You leave the trail"));
        }
    }

    @Test void pockIsAliveOnlyInTheRoomHeFledTo() {
        var left = dm(through(WREN, 637), new ScriptedDmClient("\"Too slow!\" [[Pock]] \"Wait!\""));
        String room = left.worldState(true);
        assertFalse(section(room, "Entities present").contains("Pock"));
        assertFalse(section(room, "The fight").contains("Pock"));
        var listener = new Listener();
        assertTrue(left.narrateCombat(List.of("Snikkit taunts you."), listener));
        assertEquals(List.of("goblin", NarrationSegment.NARRATOR), listener.voices);

        var found = dm(through(WREN, 682), new ScriptedDmClient("[[Pock]] \"Back!\""));
        assertTrue(section(found.worldState(true), "Entities present").contains("Pock"));
        listener = new Listener();
        assertTrue(found.narrateCombat(List.of("Pock turns."), listener));
        assertEquals(List.of("goblin-2"), listener.voices);
    }

    @Test void wrenTakesTheCacheAndRestsAloneAfterKillingPock() {
        var engine = through(WREN, 707);
        var prose = new ScriptedDmClient("You lift the chest.", "You catch your breath.");
        var service = dm(engine, prose);
        engine.takeProp("equipment-cache");
        service.narrateTake(new Listener());
        engine.rest("rogue");
        service.narrateRest(new Listener());
        assertEquals(2, prose.conversations().size());
        for (var chat : prose.conversations()) {
            String room = chat.getFirst().content();
            assertTrue(section(room, "The party").contains("“you” means Wren, the only party member"));
            assertTrue(section(room, "The party").contains("held (equipment cache)"));
            assertTrue(section(room, "Entities present").contains("None."));
            assertTrue(section(room, "Dead").contains("Pock"));
            assertFalse(room.contains("You carry the reliquary"));
        }
    }

    @Test void onAnotherDelveTheMinePrizeIsAlreadyOut() {
        var engine = through(WREN, 909);
        engine.enterFromRoad("rogue", Region.Place.ABANDONED_MINE, Site.undressed(engine.rooms()));
        var party = DmService.theParty(engine.state());
        assertTrue(party.contains("already recovered (equipment cache)"), party);
        assertTrue(party.contains("Contract open"));
    }

    @Test void onlyRizzleCanFightBesideTattersBodyAndNeitherCanSpeakAfterwards() {
        var service = dm(through(WREN, 828), new ScriptedDmClient(
                "[[Tatter]] \"Here!\" [[Rizzle]] \"Come closer.\""));
        for (boolean prose : List.of(true, false)) {
            String room = service.worldState(prose);
            String living = section(room, "Entities present");
            assertTrue(living.contains("Rizzle"));
            assertFalse(living.contains("Tatter"));
            assertTrue(section(room, "The fight").contains("Living opponents (1): Rizzle"));
            assertTrue(section(room, "Dead").contains("Tatter"));
            assertFalse(section(room, "Dead").contains("scimitar"));
        }
        var mixed = new Listener();
        assertTrue(service.narrateCombat(List.of("Rizzle taunts you."), mixed));
        assertEquals(List.of(NarrationSegment.NARRATOR, "goblin-4"), mixed.voices);

        var after = dm(through(WREN, 873), new ScriptedDmClient(
                "[[Tatter]] \"Halt!\" [[goblin-4]] \"Wait!\""));
        String room = after.worldState(true);
        assertTrue(section(room, "Entities present").contains("None."));
        assertTrue(section(room, "Dead").contains("Rizzle"));
        assertTrue(section(room, "Dead").contains("Tatter"));
        var listener = new Listener();
        assertTrue(after.narrateCombat(List.of("You kill Rizzle."), listener));
        assertFalse(listener.voices.isEmpty());
        assertTrue(listener.voices.stream().allMatch(NarrationSegment.NARRATOR::equals));
    }

    @Test void theMineCacheAndItsOriginalDressingDisappearOnReturn() {
        var service = dm(through(WREN, 882), new ScriptedDmClient());
        for (boolean prose : List.of(false, true)) {
            var room = service.worldState(prose);
            assertFalse(room.contains("its lid shut"));
            assertFalse(room.contains("chest have stood untouched"));
            assertTrue(room.contains("Already taken from this room: equipment-cache"));
            assertTrue(section(room, "What the player can see").contains("brazier"));
            assertFalse(section(room, "What the player can see").contains("equipment-cache"));
        }
    }

    @Test void liftingTheReliquaryAndSearchingAgainLeaveTheContractOpen() {
        var engine = through(CORWIN, 2232);
        var prose = new ScriptedDmClient("You lift the reliquary.");
        var service = dm(engine, prose);
        engine.takeProp("reliquary");
        service.narrateTake(new Listener());
        String open = "Contract open. You carry the reliquary";
        assertTrue(prose.conversations().getFirst().getFirst().content().contains(open));
        var carrying = through(CORWIN, 2248);
        assertTrue(dm(carrying, prose).worldState(true).contains(open));
        assertTrue(dm(through(CORWIN, 2253), prose).worldState(false).contains(open));

        var now = Instant.now();
        carrying.log().append(new Event.DelveEnded(now, Ending.PARTY_LOST, ""));
        assertFalse(DmService.theParty(carrying.state()).contains("Contract open"));
        carrying.log().append(new Event.RegionEnded(now, RegionEnding.LOST));
        assertTrue(DmService.theParty(carrying.state()).contains("Contract failed"));
        String fulfilled = "Contract fulfilled";
        assertFalse(DmService.theParty(through(CORWIN, 2258).state()).contains(fulfilled));
        assertTrue(DmService.theParty(through(CORWIN, 2259).state()).contains(fulfilled));
    }
}
