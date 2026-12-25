package dm.woodland;

import com.fasterxml.jackson.databind.JsonNode;
import dm.ai.DmClient;
import dm.ai.DmService;
import dm.content.ContentLoader;
import dm.engine.*;
import dm.model.*;
import dm.region.*;
import dm.replay.ReplayRunner;
import dm.state.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static dm.region.Region.Place.*;
import static dm.woodland.Woodland.Place.*;
import static org.junit.jupiter.api.Assertions.*;

class WatchLoopTest {
    @TempDir Path directory;
    private static final Region VALE = new RegionGenerator(new ContentLoader()).generate(6);
    private static final Woodland LAND = RegionTerrain.build(VALE, 96);

    private RegionRun run(SessionWriter writer, int... faces) {
        return new RegionRun(VALE, LAND, new ScriptedDiceRoller(Arrays.stream(faces).boxed().toList()),
                writer, "fighter");
    }

    private static void replay(RegionRun r, Path path) {
        var loaded = EventLog.load(path).state();
        var travel = loaded.travel().orElseThrow();
        assertTrue(travel.walk().matches(r.walk()));
        assertEquals(r.travel().ending(), travel.ending());
        assertEquals(r.travel().completed(), travel.completed());
        assertEquals(r.engine.state().clocks(), loaded.clocks());
        assertEquals(r.engine.state().consumables(), loaded.consumables());
        var result = ReplayRunner.replay(path);
        assertTrue(result.matched(), result::firstDivergence);
    }

    @Test void previewAndStopAreFreeAndTheWatchKeepsTheUnfinishedDistance() {
        try (var writer = SessionWriter.open(directory)) {
            var r = run(writer, 6);
            assertThrows(IllegalArgumentException.class, () -> r.enter(DROWNED_ABBEY));
            int start = r.log.events().size();
            assertThrows(IllegalStateException.class, r.engine::start);
            assertThrows(IllegalStateException.class, r.engine::startInRegion);
            r.order("followPreview", "ORE_CARTS", -1);
            assertEquals(start, r.log.events().size());
            r.order("follow", "ORE_CARTS", -1);
            for (int i = 0; i < 60; i++) r.advance();
            r.order("stop", null, -1);
            assertEquals(120, r.walk().spent());
            assertEquals(0, r.travel().watches());
            r.order("follow", "ORE_CARTS", -1);
            for (int i = 0; i < 36; i++) r.advance();
            assertEquals(192, r.walk().spent());
            assertEquals(1, r.travel().watches());
            assertEquals(1, r.engine.state().clock(ClockId.WATCH).filled());
            replay(r, writer.path());
        }
    }

    @Test void directRecoveryNeedsNoChecksAndTheContractProtectsTheUnopenedRecords() {
        try (var writer = SessionWriter.open(directory)) {
            var r = RegionRun.scripted(VALE, LAND, writer, RegionEnding.WON);
            assertTrue(r.log.events().stream().anyMatch(e -> e instanceof Event.ReactionRolled m
                    && m.reaction() == Encounter.Reaction.WARY && m.roll().faces().equals(List.of(3, 4))));
            assertThrows(IllegalArgumentException.class, () -> r.enter(DROWNED_ABBEY));
            assertTrue(r.walk().read().isEmpty());
            assertEquals(RegionEnding.WON, r.travel().ending().orElseThrow());
            assertFalse(r.engine.canDescend());
            assertThrows(IllegalArgumentException.class, r::camp);
            var events = r.log.events();
            assertTrue(events.stream().noneMatch(Event.CheckResolved.class::isInstance));
            var prose = events.stream().filter(Event.NarrationLogged.class::isInstance)
                    .map(Event.NarrationLogged.class::cast).map(Event.NarrationLogged::text).toList();
            assertTrue(prose.stream().anyMatch(line -> line.contains("knocks")));
            assertTrue(prose.getLast().contains("contract is fulfilled"));
            String opening = Walk.opening();
            String journey = String.join(" ", prose);
            assertTrue(journey.startsWith(opening));
            assertFalse(journey.substring(opening.length()).matches("(?is).*(miners|forty-three|flood|crew|Nell|prison).*"));
            replay(r, writer.path());
        }
    }

    @Test void safeNightsKeepLightAndTheDeadlineRaisesOnlyTheAbbey() {
        try (var writer = SessionWriter.open(directory)) {
            var r = run(writer, 6);
            for (int i = 0; i < 6; i++) r.camp();
            assertEquals(12, r.travel().watches());
            assertEquals(1, r.log.events().stream().filter(e -> e instanceof Event.ConsequenceFired f
                    && f.id() == ConsequenceId.ABBEY_STIRS).count());
            assertTrue(r.log.events().stream().noneMatch(e -> e instanceof Event.EncounterChecked c && c.roll().isPresent()));
            r.mine();
            r.enter(ABANDONED_MINE);
            assertEquals(0, r.engine.state().clock(ClockId.ALERT).filled());
            int before = r.travel().watches();
            r.leave();
            assertEquals(before + 1, r.travel().watches());
            r.abbey();
            r.enter(DROWNED_ABBEY);
            assertEquals(2, r.engine.state().clock(ClockId.ALERT).filled());
            r.leave();
            assertTrue(r.travel().outdoors());
            replay(r, writer.path());
        }
    }

    @Test void turnBackAfterTheSignAndThereIsNoMeeting() {
        try (var writer = SessionWriter.open(directory)) {
            var vale = new RegionGenerator(new ContentLoader()).generate(1);
            var r = new RegionRun(vale, RegionTerrain.build(vale, 96),
                    new ScriptedDiceRoller(6, 1, 6), writer, "fighter");
            r.order("follow", "ORE_CARTS", -1);
            r.finish();
            assertTrue(r.travel().warning().isPresent());
            assertNotEquals(r.land.places().get(MINE), r.walk().at());
            int warned = r.travel().watches();
            assertTrue(r.log.events().stream().noneMatch(Event.ReactionRolled.class::isInstance));
            r.order("follow", "RETRACE", r.land.start());
            r.finish();
            assertTrue(r.travel().watches() > warned);
            assertTrue(r.travel().warning().isEmpty());
            assertTrue(r.log.events().stream().anyMatch(Event.EncounterAvoided.class::isInstance));
            assertTrue(r.log.events().stream().noneMatch(Event.ReactionRolled.class::isInstance));
            replay(r, writer.path());
        }
    }

    @Test void aWarningOnLeavingTheMineCanAlsoBeAvoidedByRetracing() {
        try (var writer = SessionWriter.open(directory)) {
            var r = run(writer, 1, 6, 6);
            r.mine();
            r.enter(ABANDONED_MINE);
            r.leave();
            assertTrue(r.travel().warning().isPresent());
            r.order("follow", "RETRACE", LAND.start());
            r.finish();
            assertTrue(r.log.events().stream().anyMatch(Event.EncounterAvoided.class::isInstance));
            assertTrue(r.log.events().stream().noneMatch(Event.ReactionRolled.class::isInstance));
            replay(r, writer.path());
        }
    }

    @Test void aFightOnTheExitWatchKeepsTheMinesReportAndCostsNoExtraWatch() {
        try (var writer = SessionWriter.open(directory)) {
            var road = new ScriptedDiceRoller(1, 1, 1, 6);
            var hit = new ScriptedDiceRoller(20);
            var r = new RegionRun(VALE, LAND, req -> switch (req.purpose()) {
                case ENCOUNTER, REACTION -> road.roll(req);
                default -> hit.roll(req);
            }, writer, "fighter");
            r.mine();
            int arrival = r.travel().watches();
            r.enter(ABANDONED_MINE);
            r.leave();
            assertTrue(r.travel().warning().isPresent());
            r.enter(ABANDONED_MINE);
            var door = r.engine.room().exits().stream().filter(Exit::wayOut).findFirst().orElseThrow();
            var diffs = r.engine.crossExit(door.id());
            var report = assertInstanceOf(Diff.DelveEnded.class, diffs.getFirst()).ending();
            assertEquals(5, report.roomsInSite());
            assertEquals(0, report.fights());
            assertTrue(r.engine.combat().isActive());
            assertEquals(WatchLoop.CampStage.NONE, r.travel().clearing().orElseThrow().camp());
            r.fight();
            assertTrue(r.travel().atEntrance(ABANDONED_MINE));
            assertEquals(arrival + 2, r.travel().watches());
            assertEquals(2, r.engine.state().delveNumber());
            replay(r, writer.path());
        }
    }

    @Test void campChecksOnceAndTheMeetingRollPrecedesItsProse() {
        for (int die : List.of(1, 3, 6)) {
            try (var writer = SessionWriter.open(directory)) {
                var r = run(writer, 1, die, die);
                r.mine();
                int start = r.log.events().size();
                r.camp();
                var night = r.log.events().subList(start, r.log.events().size());
                assertEquals(1, night.stream().filter(Event.EncounterChecked.class::isInstance).count());
                var roll = night.stream().filter(Event.ReactionRolled.class::isInstance)
                        .map(Event.ReactionRolled.class::cast).findFirst().orElseThrow();
                assertTrue(roll.camping());
                assertEquals(List.of(die, die), roll.roll().faces());
                assertEquals(switch (die) {
                    case 1 -> Encounter.Reaction.HOSTILE;
                    case 3 -> Encounter.Reaction.WARY;
                    default -> Encounter.Reaction.FRIENDLY;
                }, roll.reaction());
                var sign = night.stream().filter(Event.SignShown.class::isInstance).findFirst().orElseThrow();
                assertTrue(night.indexOf(sign) < night.indexOf(roll));
                assertEquals(1, night.subList(night.indexOf(sign), night.indexOf(roll))
                        .stream().filter(Event.WatchSpent.class::isInstance).count());
                assertTrue(night.subList(night.indexOf(roll), night.size()).stream()
                        .anyMatch(e -> e instanceof Event.NarrationLogged n && n.text().startsWith(roll.encounter().subject)));
                assertEquals(die == 1, r.engine.combat().isActive());
                assertEquals(die != 1, night.stream().anyMatch(Event.Camped.class::isInstance));
                replay(r, writer.path());
            }
        }
    }

    @Test void thePlayedCartRoadFightAndTheNextThreeStepsReplay() {
        var file = Path.of("../docs/evidence/m6/cart-road.jsonl");
        var replay = ReplayRunner.replay(file);
        assertTrue(replay.matched(), replay::firstDivergence);
        assertEquals(630, replay.compared());
        var state = EventLog.load(file).state();
        var t = state.travel().orElseThrow();
        assertTrue(t.outdoors());
        assertEquals(3, t.watches());
        assertEquals(291, t.walk().steps());
        assertEquals(20, state.find("fighter").orElseThrow().hp());
        assertTrue(state.find("wolf").isEmpty());
    }

    @Test void thePlayedNightRestoresActionSurgeAndHitPointsOnlyAtDawn() {
        var file = Path.of("../docs/evidence/m6/cart-camp.jsonl");
        var replay = ReplayRunner.replay(file);
        assertTrue(replay.matched(), replay::firstDivergence);
        assertEquals(446, replay.compared());
        var night = EventLog.load(file);
        var before = new EventLog();
        night.events().stream().takeWhile(e -> !(e instanceof Event.Camped)).forEach(before::append);
        assertFalse(before.state().combat().isPresent());
        assertEquals(12, before.state().find("fighter").orElseThrow().hp());
        assertEquals(0, before.state().featureUses("fighter", Feature.ACTION_SURGE));
        assertEquals(28, night.state().find("fighter").orElseThrow().hp());
        assertEquals(1, night.state().featureUses("fighter", Feature.ACTION_SURGE));
        assertEquals(4, night.state().travel().orElseThrow().watches());
        assertEquals(192, night.state().travel().orElseThrow().walk().steps());
    }

    @Test void hostileRoadMeetingHasASolidEdgeAndReturnsToTheSameStep() {
        try (var writer = SessionWriter.open(directory)) {
            var vale = new RegionGenerator(new ContentLoader()).generate(1);
            var road = new ScriptedDiceRoller(1, 1, 1, 6, 6, 6);
            var hit = new ScriptedDiceRoller(20);
            var r = new RegionRun(vale, RegionTerrain.build(vale, 96), req -> switch (req.purpose()) {
                case ENCOUNTER, REACTION -> road.roll(req);
                default -> hit.roll(req);
            }, writer, "fighter");
            r.approachFight(false);
            var here = r.walk();
            var scene = r.engine.scene();
            assertTrue(here.route().isEmpty());
            assertEquals(1, scene.rooms().size());
            var room = scene.currentRoom();
            assertEquals(FloorType.GRASS, room.floorType());
            assertEquals(WallType.THICKET, room.wallType());
            assertEquals(LightingPreset.DAYLIGHT, room.lighting());
            assertTrue(room.exits().isEmpty());
            assertTrue(room.props().isEmpty());
            assertEquals(2, scene.entities().size());
            assertThrows(IllegalArgumentException.class, r::camp);
            assertThrows(IllegalArgumentException.class, () -> r.order("stop", null, -1));
            assertThrows(IllegalArgumentException.class, () -> r.engine.crossExit("path"));
            assertThrows(IllegalStateException.class, r.engine.road()::wonFight);
            var sink = new CombatSink.Buffer();
            r.engine.combat().runAutomaticTurns(sink, () -> {});
            assertEquals(r.actor, r.engine.combat().activeId());
            for (var p : List.of(new Square(-1, 1), new Square(1, -1),
                    new Square(room.width(), 1), new Square(1, room.height()))) {
                assertThrows(IllegalArgumentException.class, () -> r.engine.combat().moveTo(r.actor, p.x(), p.y(), sink));
            }
            var clocks = r.engine.state().clocks();
            r.fight();
            assertTrue(r.travel().outdoors());
            assertFalse(r.engine.canRest(), "On the road the party must camp");
            assertEquals(here, r.walk());
            var returned = RegionHarness.afterFight(r.engine);
            assertEquals(here.at(), ((Walk.View) returned.get("view")).at());
            assertEquals(0, returned.get("stationaryWatches"));
            assertEquals(clocks, r.log.state().clocks());
            assertEquals(0, r.log.state().delveNumber());
            assertEquals(1, r.log.state().entities().size());
            assertTrue(r.log.events().stream().noneMatch(Event.DelveEnded.class::isInstance));
            var remaining = r.log.state().find(r.actor).orElseThrow().hp();
            r.mine();
            r.enter(ABANDONED_MINE);
            assertEquals(remaining, r.log.state().find(r.actor).orElseThrow().hp());
            replay(r, writer.path());
        }
    }

    @Test void anInterruptedNightRecoversOnlyAfterTheLastFight() {
        for (boolean priorWarning : List.of(false, true)) {
            try (var writer = SessionWriter.open(directory)) {
                var road = new ScriptedDiceRoller(1, 1, 1, 1, 1, 1);
                var hit = new ScriptedDiceRoller(20);
                var r = new RegionRun(VALE, LAND, req -> switch (req.purpose()) {
                    case ENCOUNTER, REACTION -> road.roll(req);
                    default -> hit.roll(req);
                }, writer, "fighter");
                r.mine();
                if (priorWarning) {
                    r.enter(ABANDONED_MINE);
                    r.leave();
                    assertTrue(r.travel().warning().isPresent());
                }
                var written = new ArrayList<String>();
                r.engine.road().narrateWith((observation, sink) -> {
                    // A provider can describe a warning or threat, never decide when dawn comes.
                    assertFalse(String.join(" ", observation.facts()).contains("restores your strength"));
                    observation.facts().forEach(fact -> sink.accept(NarrationSegment.narrator(fact)));
                });
                r.engine.road().onNarration(line -> written.add(line.text()));
                int before = r.travel().watches();
                r.camp();
                assertTrue(r.engine.combat().isActive());
                assertEquals(LightingPreset.MOONLIT, r.engine.room().lighting());
                assertEquals(before + (priorWarning ? 1 : 2), r.travel().watches());
                assertTrue(r.log.events().stream().noneMatch(Event.Camped.class::isInstance));
                assertFalse(written.contains("Your night in camp restores your strength."));
                r.fight();
                assertTrue(r.travel().outdoors());
                assertEquals("Your night in camp restores your strength.", written.getLast());
                assertEquals(1, Collections.frequency(written, written.getLast()));
                assertEquals(before + 2, r.travel().watches());
                assertEquals(priorWarning ? 2 : 1, r.log.events().stream().filter(Event.ClearingLeft.class::isInstance).count());
                assertEquals(1, r.log.events().stream().filter(Event.Camped.class::isInstance).count());
                var hero = r.log.state().find(r.actor).orElseThrow();
                assertEquals(hero.maxHp(), hero.hp());
                var returned = RegionHarness.afterFight(r.engine);
                assertEquals(hero.toView(), returned.get("hero"));
                assertEquals(priorWarning ? 3 : 2, returned.get("stationaryWatches"));
                replay(r, writer.path());
            }
        }
    }

    @Test void dyingAtCampEndsOnlyTheRegionAndNeverHealsTheParty() {
        try (var writer = SessionWriter.open(directory)) {
            var low = new ScriptedDiceRoller(1);
            var high = new ScriptedDiceRoller(20);
            var r = new RegionRun(VALE, LAND, req -> (req.actorId().equals("fighter") ? low : high).roll(req),
                    writer, "fighter");
            r.mine();
            r.camp();
            r.fight();
            assertTrue(r.lost());
            assertEquals(RegionEnding.LOST, RegionHarness.afterFight(r.engine).get("ending"));
            assertThrows(IllegalStateException.class, r.engine.road()::wonFight);
            assertFalse(r.log.state().find(r.actor).orElseThrow().isAlive());
            assertFalse(r.engine.combat().isActive());
            assertTrue(r.log.events().stream().noneMatch(e -> e instanceof Event.Camped
                    || e instanceof Event.ClearingLeft || e instanceof Event.DelveEnded));
            assertThrows(IllegalArgumentException.class, r::camp);
            replay(r, writer.path());
        }
    }

    @Test void noToolsOrHiddenHistoryOnTheRoadAndTheQuietWatchCallsNoModel() {
        var r = run(null, 6);
        var prompts = new ArrayList<String>();
        var heard = new ArrayList<NarrationSegment>();
        r.engine.road().onNarration(heard::add);
        new DmService(null, new DmClient() {
            @Override public TurnResult streamTurn(List<ChatMessage> messages, JsonNode tools, DmListener sink) {
                assertNull(tools);
                String fact = messages.getLast().content();
                prompts.add(fact);
                sink.onTextDelta(fact);
                return new TurnResult(fact, List.of());
            }
            @Override public String modelId() { return "script"; }
            @Override public long ping() { throw new AssertionError(); }
        }, r.engine, "", "", "");
        r.camp();
        assertTrue(prompts.isEmpty());
        assertEquals(List.of("The first watch in camp passes quietly.", "Your night in camp restores your strength."),
                heard.stream().map(NarrationSegment::text).toList());
        r.mine();
        assertTrue(prompts.stream().anyMatch(s -> s.contains("Abandoned Mine")));
        assertFalse(String.join(" ", prompts).matches("(?is).*(miners|prison|sluices|Nell|ward).*"));
    }

    @Test void theLongRestRenewsSlotsUsesAndHitPointsWithoutReprovisioning() {
        var r = new RegionRun(VALE, LAND, new ScriptedDiceRoller(6), null, "wizard");
        var before = r.log.state();
        var now = java.time.Instant.now();
        r.log.append(new Event.SpellCast(now, r.actor, r.actor, Spell.MAGIC_MISSILE,
                1, List.of(), 1, -4, false));
        r.log.append(new Event.FeatureUsed(now, r.actor, Feature.ARCANE_RECOVERY, Optional.empty(), 0));
        r.log.append(new Event.ClockTicked(now, ClockId.LIGHT, 4));
        r.log.append(new Event.ItemUsed(now, r.actor, Consumable.TORCH, 1));
        assertNotEquals(before.spellSlots(), r.log.state().spellSlots());
        assertNotEquals(before.featureUses(), r.log.state().featureUses());
        assertNotEquals(before.entities(), r.log.state().entities());
        r.camp();
        assertEquals(before.spellSlots(), r.log.state().spellSlots());
        assertEquals(before.featureUses(), r.log.state().featureUses());
        assertEquals(before.entities(), r.log.state().entities());
        assertEquals(4, r.log.state().clock(ClockId.LIGHT).filled());
        assertEquals(1, r.log.state().consumableCount(Consumable.TORCH));
    }

    @Test void bothCollectionOrdersAndEitherShareAloneReachTheAbbeyWithTheRightPack() {
        for (String order : List.of("outside", "main", "outside-main", "main-outside")) {
            try (var writer = SessionWriter.open(directory)) {
                var r = run(writer, 20);
                r.mine();
                if (order.startsWith("outside")) r.bundle();
                r.enter(ABANDONED_MINE);
                assertFalse(r.log.state().holdingObjective());
                int onEntry = order.startsWith("outside") ? 3 : 2;
                assertEquals(onEntry, r.log.state().consumableCount(Consumable.POTION));
                var path = r.reach(RoomRole.OBJECTIVE);
                r.engine.useItem(r.actor, Consumable.TORCH);
                r.engine.useItem(r.actor, Consumable.POTION);
                if (order.contains("main")) {
                    r.engine.takeProp("equipment-cache");
                    assertThrows(IllegalArgumentException.class, () -> r.engine.takeProp("equipment-cache"));
                    assertTrue(r.log.state().holdingObjective());
                    assertTrue(r.travel().completed().isEmpty());
                }
                assertEquals(0, r.log.state().loot());
                r.extract(path);
                assertEquals(order.contains("main"), r.travel().completed().contains(ABANDONED_MINE));
                assertEquals("equipment cache", r.engine.scene().ending().objectiveName());
                assertEquals(onEntry, r.engine.scene().ending().potionsBrought());
                assertEquals(onEntry, r.engine.scene().ending().torchesBrought());
                assertFalse(r.log.state().hasVisited(r.engine.rooms().all().stream()
                        .filter(room -> room.role() == RoomRole.HOARD).findFirst().orElseThrow().roomId()));
                if (order.equals("main-outside")) r.bundle();
                if (order.contains("outside")) {
                    r.order("walk", "BUNDLE", -1);
                    r.finish();
                    assertFalse(r.walk().canTake());
                    r.order("takeBundle", null, -1);
                }
                assertEquals(onEntry, r.engine.scene().ending().potionsBrought());
                assertEquals(onEntry, r.engine.scene().ending().torchesBrought());
                r.abbey();
                r.enter(DROWNED_ABBEY);
                int expected = 1 + (order.contains("outside") ? 1 : 0) + (order.contains("main") ? 2 : 0);
                assertEquals(expected, r.engine.scene().potions(), order);
                assertEquals(expected, r.engine.scene().torches(), order);
                assertFalse(r.log.state().holdingObjective());
                replay(r, writer.path());
            }
        }
    }

    @Test void aFatalFightEndsTheRegionAndNeverLeavesTheSite() {
        try (var writer = SessionWriter.open(directory)) {
            var r = RegionRun.scripted(VALE, LAND, writer, RegionEnding.LOST);
            assertTrue(r.lost());
            assertEquals(Ending.PARTY_LOST, r.log.state().ending().orElseThrow());
            assertTrue(r.log.events().stream().noneMatch(Event.SiteLeft.class::isInstance));
            assertThrows(IllegalArgumentException.class, r::camp);
            replay(r, writer.path());
        }
    }

    @Test void theDoorNeedsIdentificationAndTheExtractedWardCancelsOneLateSegment() {
        try (var writer = SessionWriter.open(directory)) {
            var r = run(writer, 20);
            int door = LAND.places().get(DOOR);
            var route = Trails.route(LAND, LAND.start(), door, Trails.reachable(LAND, false));
            for (int i = 0; i < route.size();) {
                int target = Math.min(i + 6, route.size() - 1);
                while (target > i && !r.walk().paths().get(route.get(target))) target--;
                r.walkTo(route.get(target));
                i = target + 1;
            }
            assertEquals("Sealed doorway", r.walk().label(DOOR));
            assertThrows(IllegalArgumentException.class, () -> r.enter(ANCIENT_PRISON));
            r.order("walk", "DOOR", -1);
            r.finish();
            assertEquals("Ancient Prison", r.walk().label(DOOR));
            r.delve(ANCIENT_PRISON);
            assertTrue(r.travel().completed().contains(ANCIENT_PRISON));
            r.walkTo(LAND.start());
            while (r.travel().watches() < Clock.DEADLINE) r.camp();
            r.abbey();
            r.enter(DROWNED_ABBEY);
            assertEquals(1, r.log.state().clock(ClockId.ALERT).filled());
            replay(r, writer.path());
        }
    }

    @Test void reenteringTheMineCannotReplenishTheCacheOrTurnLootIntoSupplies() {
        try (var writer = SessionWriter.open(directory)) {
            var r = run(writer, 20);
            r.mine();
            r.delve(ABANDONED_MINE);
            var contents = r.log.state().consumables();
            r.enter(ABANDONED_MINE);
            r.engine.revealProp("alcove");
            r.engine.takeProp("cache");
            assertEquals(1, r.log.state().loot());
            r.reach(RoomRole.OBJECTIVE);
            assertThrows(IllegalArgumentException.class, () -> r.engine.takeProp("equipment-cache"));
            assertEquals(contents, r.log.state().consumables());
            assertEquals(1, r.log.events().stream().filter(Event.EquipmentRecovered.class::isInstance).count());
            replay(r, writer.path());
        }
    }
}
