package dm;

import dm.ai.BenchClient;
import dm.ai.Config;
import dm.ai.DmService;
import dm.ai.TurnSink;
import dm.content.ContentLoader;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.NameDraw;
import dm.engine.Rooms;
import dm.engine.ScriptedDiceRoller;
import dm.engine.Site;
import dm.model.Diff;
import dm.model.Entity;
import dm.model.Event;
import dm.model.NarrationSegment;
import dm.model.Outcome;
import dm.model.RollResult;
import dm.model.Square;
import dm.state.EventLog;
import dm.state.SessionWriter;
import dm.wire.Json;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Throwaway harness (prose-thread benchmark, 2026-12-15): one long scripted delve through the
 * authored five and back out, against a given tools/prose pair. Fights are played by a dumb
 * auto-fighter so the session never stalls; the typed turns plant and call back threads.
 */
public final class Bench {

    static final List<String> TURNS = List.of(
            // crypt
            "I look around the crypt carefully, taking in everything.",
            "I inspect the sarcophagus, and the face someone scratched off its lid.",
            "I count the tally marks on the east pillar.",
            "I search the walls for anything hidden.",
            "@door-north",
            // gallery
            "I walk the length of the gallery, studying the carvings on the pillars.",
            "Those little robed figures all walk south, back toward the crypt. Does that mean anything?",
            "I search low along the walls, at knee height, for anything hidden.",
            "@door-north",
            // chapel
            "What is this place? I look around.",
            "I open the reliquary.",
            "I sit in the chair facing the shrine, the way someone once did. Does anything here remind me of the crypt?",
            "I search behind the shrine.",
            "@door-north",
            // undercroft
            "I look around.",
            "I drag the bookcase further from the wall.",
            "I try to read the grave-lists. Is there any name I've come across before?",
            "@door-north",
            // vault
            "I look around the vault.",
            "I open the gold-bound chest.",
            "I check behind the chest.",
            "That ring of dust. Something sat there. Could it be whatever is missing from the empty niches I keep finding?",
            // back out
            "@door-south",
            "@door-south",
            "@door-south",
            "@door-south",
            "Back in the crypt, I look at the sarcophagus and the tally one last time. Has anything changed since I first came through?",
            "Before I climb out, I think over everything strange I've seen down here. What do I make of this place?",
            "@stair-south");

    public static void main(String[] args) throws Exception {
        String tools = args[0], prose = args[1];
        String effort = args.length > 2 && !args[2].equals("-") ? args[2] : null;
        String toolsEffort = args.length > 3 && !args[3].equals("-") ? args[3] : null;
        Path out = Path.of(args[4]);

        var config = Config.load();
        var content = new ContentLoader();
        var writer = SessionWriter.open(out.toAbsolutePath().getParent().resolve("sessions"));
        var log = new EventLog(writer);
        var rooms = Rooms.authored(content, "crypt", "gallery", "chapel", "undercroft", "vault");
        var engine = new GameEngine(content, log,
                // Kind to the hero: the point is a long session, not a death in the undercroft.
                // The hero hits AC 14 on a 9; a skeleton needs a 12 against AC 17.
                new dm.engine.BenchDice(List.of(10, 11, 9, 10, 15, 11, 9, 10, 16, 10)),
                rooms, options -> options.get(0), NameDraw.seeded(1));
        engine.useSite(Site.authored(rooms));
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L, tools, prose));
        engine.start();

        var toolClient = new BenchClient(config, tools, Duration.ofSeconds(60), toolsEffort);
        var proseClient = new BenchClient(config, prose, Duration.ofSeconds(90), effort);
        var dm = new DmService(toolClient, proseClient, engine,
                content.prompt("dm-tools"), content.prompt("dm"), content.prompt("dm-reconcile"));

        var turns = new ArrayList<Map<String, Object>>();
        runTurn(turns, "(opening)", toolClient, proseClient, sink -> dm.openScene(sink, true));
        for (String t : TURNS) {
            if (t.startsWith("@")) {
                // A click on a door, exactly as WsHandler.enterExit plays it.
                String fromName = engine.room().name();
                var visitedBefore = java.util.Set.copyOf(engine.state().visitedRoomIds());
                engine.crossExit(t.substring(1));
                if (engine.state().ending().isPresent()) {
                    runTurn(turns, t, toolClient, proseClient, sink -> dm.narrateClose(List.of("The party left the site."), sink));
                    break;
                }
                dm.noteCrossing(fromName, engine.room().name(), visitedBefore.contains(engine.room().roomId()));
                runTurn(turns, t + " -> " + engine.room().roomId(), toolClient, proseClient, sink -> dm.narrateArrival(sink));
            } else {
                runTurn(turns, t, toolClient, proseClient, sink -> dm.handleFreeText("fighter", t, sink));
            }
            fight(turns, engine, dm, toolClient, proseClient);
            if (engine.state().ending().isPresent()) break;
        }
        writer.close();

        var result = new LinkedHashMap<String, Object>();
        result.put("tools", tools);
        result.put("prose", prose);
        result.put("proseEffort", effort);
        result.put("toolsEffort", toolsEffort);
        result.put("session", writer.path().toString());
        result.put("ending", engine.state().ending().map(String::valueOf).orElse("none"));
        result.put("turns", turns);
        result.put("toolCalls", toolClient.calls);
        result.put("proseCalls", proseClient.calls);
        Files.writeString(out, Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(result));
        System.exit(0);
    }

    /** Collects a combat action's beats the way WsHandler.Beats does, minus the socket. */
    static final class Beats implements CombatSink {
        final List<String> facts = new ArrayList<>();
        boolean dramatic;
        public void diffs(List<Diff> diffs) {
            for (Diff d : diffs) {
                if (d instanceof Diff.StatChanged s && "hp".equals(s.stat()) && s.to() <= 0) dramatic = true;
            }
        }
        public void roll(RollResult r) {
            if (r.outcome() == Outcome.CRIT || r.outcome() == Outcome.CRIT_FAIL) dramatic = true;
        }
        public void beat(String fact) { facts.add(fact); }
        public void conditionLanded() { dramatic = true; }
    }

    /** A dumb fighter: swing if something is in reach, else close on the nearest foe, end turn. */
    static void fight(List<Map<String, Object>> turns, GameEngine engine, DmService dm,
                      BenchClient tc, BenchClient pc) throws InterruptedException {
        int guard = 0;
        while (engine.combat().isActive() && guard++ < 40) {
            var view = engine.combat().view();
            int round = view.round();
            var beats = new Beats();
            if (engine.combat().isPlayerTurn()) {
                String me = view.activeId();
                if (!view.legalTargets().isEmpty() && view.actionAvailable()) {
                    engine.combat().attack(me, view.legalTargets().getFirst(), beats);
                } else if (!view.legalMoves().isEmpty() && view.movementRemaining() > 0) {
                    var foes = engine.state().entitiesHere().stream()
                            .filter(e -> e.isAlive() && !e.isPlayerControlled()).toList();
                    if (foes.isEmpty()) { engine.combat().endTurn(me, beats); }
                    else {
                        var safe = view.legalMoves().stream().filter(sq -> !view.provokingMoves().contains(sq)).toList();
                        Square best = (safe.isEmpty() ? view.legalMoves() : safe).stream()
                                .min(Comparator.comparingInt(s -> foes.stream()
                                        .mapToInt(f -> Math.max(Math.abs(f.x() - s.x()), Math.abs(f.y() - s.y())))
                                        .min().orElse(99)))
                                .orElseThrow();
                        engine.moveTo(me, best.x(), best.y(), beats);
                        var v2 = engine.combat().isActive() ? engine.combat().view() : null;
                        if (v2 != null && engine.combat().isPlayerTurn() && !v2.legalTargets().isEmpty() && v2.actionAvailable()) {
                            engine.combat().attack(me, v2.legalTargets().getFirst(), beats);
                        }
                        if (engine.combat().isActive() && engine.combat().isPlayerTurn()) engine.combat().endTurn(me, beats);
                    }
                } else {
                    engine.combat().endTurn(me, beats);
                }
                if (engine.combat().isActive() && engine.combat().isPlayerTurn()
                        && engine.combat().view().activeId().equals(me) && !beats.dramatic) {
                    engine.combat().endTurn(me, beats);
                }
                if (beats.dramatic || engine.state().ending().isPresent()) narrateBeats(turns, engine, dm, tc, pc, beats.facts, "(combat: hero)");
            } else {
                engine.combat().runAutomaticTurns(beats, () -> { });
                if (round == 1 || beats.dramatic || engine.state().ending().isPresent()) {
                    narrateBeats(turns, engine, dm, tc, pc, beats.facts, "(combat: foe)");
                }
            }
            if (engine.state().ending().isPresent()) return;
        }
    }

    static void narrateBeats(List<Map<String, Object>> turns, GameEngine engine, DmService dm,
                             BenchClient tc, BenchClient pc, List<String> facts, String label) throws InterruptedException {
        if (engine.state().ending().isPresent()) {
            runTurn(turns, label + " " + facts, tc, pc, sink -> dm.narrateClose(facts, sink));
        } else if (!facts.isEmpty()) {
            runTurn(turns, label + " " + facts, tc, pc, sink -> {
                if (!dm.narrateCombat(facts, sink)) sink.complete();
            });
        }
    }

    interface Action { void run(TurnSink sink); }

    static void runTurn(List<Map<String, Object>> turns, String input, BenchClient tc, BenchClient pc,
                        Action action) throws InterruptedException {
        int tBefore = tc.calls.size(), pBefore = pc.calls.size();
        var lines = new ArrayList<String>();
        var errors = new ArrayList<String>();
        var diffs = new ArrayList<String>();
        int[] rolls = {0};
        long start = System.nanoTime();
        long[] firstFeedback = {-1};
        var done = new CountDownLatch(1);
        TurnSink sink = new TurnSink() {
            public void narration(NarrationSegment s) { lines.add("[" + s.speakerId() + "] " + s.text().strip()); }
            public void diffs(List<Diff> d) {
                if (firstFeedback[0] < 0) firstFeedback[0] = (System.nanoTime() - start) / 1_000_000;
                d.forEach(x -> diffs.add(x.getClass().getSimpleName()));
            }
            public void roll(RollResult r) {
                if (firstFeedback[0] < 0) firstFeedback[0] = (System.nanoTime() - start) / 1_000_000;
                rolls[0]++;
            }
            public void complete() { done.countDown(); }
            public void error(Throwable e) { errors.add(String.valueOf(e.getMessage())); done.countDown(); }
        };
        Thread.ofVirtual().start(() -> {
            try { action.run(sink); } catch (Throwable e) { errors.add("THROWN " + e); done.countDown(); }
        });
        done.await(240, TimeUnit.SECONDS);
        var m = new LinkedHashMap<String, Object>();
        m.put("input", input);
        m.put("wallMs", (System.nanoTime() - start) / 1_000_000);
        m.put("firstFeedbackMs", firstFeedback[0]);
        m.put("narration", lines);
        m.put("rolls", rolls[0]);
        m.put("diffs", diffs);
        m.put("errors", errors);
        m.put("toolCallsIdx", List.of(tBefore, tc.calls.size()));
        m.put("proseCallsIdx", List.of(pBefore, pc.calls.size()));
        turns.add(m);
        System.err.println("turn done: " + input + " " + m.get("wallMs") + "ms errors=" + errors);
    }
}
