package dm.woodland;

import dm.content.ContentLoader;
import dm.engine.*;
import dm.model.*;
import dm.region.RegionGenerator;
import dm.replay.ReplayRunner;
import dm.state.SessionWriter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static dm.region.Region.Place.*;

/** Reproducible trials with independent road and combat dice, so waiting at home cannot reroll a fight. */
public final class RegionHarness {
    private RegionHarness() {}

    private enum Route { DIRECT, MINE, LATE }

    /** One warning and a hostile reaction. Win initiative, then play with ordinary combat dice. */
    public static GameEngine clearing(SessionWriter writer, boolean campAtSign) {
        var region = new RegionGenerator(new ContentLoader()).generate(1);
        var low = new ScriptedDiceRoller(1);
        var high = new ScriptedDiceRoller(20);
        var combat = RandomDiceRoller.seeded(123);
        var first = new java.util.concurrent.atomic.AtomicBoolean(true);
        var run = new RegionRun(region, RegionTerrain.build(region, 96), request -> switch (request.purpose()) {
            case ENCOUNTER -> (first.getAndSet(false) ? low : high).roll(request);
            case REACTION -> low.roll(request);
            case INITIATIVE -> (request.actorId().equals("fighter") ? high : low).roll(request);
            default -> combat.roll(request);
        }, writer, "fighter");
        run.approachFight(campAtSign);
        return run.engine;
    }

    public static Map<String,Object> afterFight(GameEngine engine) {
        var t = engine.state().travel().orElseThrow();
        if (t.ending().isPresent()) return Map.of("land", Map.of(), "ending", t.ending().get());
        if (!t.outdoors()) throw new IllegalStateException("Still in the clearing");
        var hero = engine.state().find(t.walk().party().getFirst().entityId()).orElseThrow();
        int stationary = t.watches() - t.walk().spent() / t.watchCost();
        var data = new LinkedHashMap<>(Walk.initial(t.walk(), stationary > 0 ? "Dawn on the cart road" : "Back on the cart road",
                "%s has %d/%d HP. Press M to check the survey.".formatted(hero.name(), hero.hp(), hero.maxHp())));
        data.put("hero", hero.toView());
        data.put("stationaryWatches", stationary);
        return data;
    }

    private record Result(int seed, Route route, boolean lost, int arrival, int delves, int camps,
                          int safeNights, int campFights, int roadFights, int siteFights, int outdoorDamage) {}

    /** Print the evidence beside the narration, which the mechanical replay deliberately skips. */
    public static void record() {
        var region = new RegionGenerator(new ContentLoader()).generate(6);
        var land = RegionTerrain.build(region, 96);
        for (var ending : RegionEnding.values()) {
            try (var writer = SessionWriter.open(Path.of("sessions"))) {
                var r = RegionRun.scripted(region, land, writer, ending);
                if (r.travel().ending().orElseThrow() != ending) throw new IllegalStateException("Wrong ending");
                for (var e : r.log.events()) {
                    switch (e) {
                        case Event.NarrationLogged line -> System.out.println("  " + line.text());
                        case Event.WatchSpent _, Event.HexRevealed _, Event.SignShown _,
                             Event.ReactionRolled _, Event.EncounterAvoided _, Event.SiteChosen _,
                             Event.RelicHint _, Event.RegionEnded _ -> System.out.println(e);
                        default -> { }
                    }
                }
                var replay = ReplayRunner.replay(writer.path());
                if (!replay.matched()) throw new IllegalStateException(replay.firstDivergence());
                System.out.printf("%s · %d events matched · %s%n", ending, replay.compared(), writer.path());
            }
        }
    }

    public static void run(boolean quick) throws IOException {
        var generator = new RegionGenerator(new ContentLoader());
        int samples = quick ? 1 : 10;
        var results = new ArrayList<Result>();
        for (int seed = 1; seed <= 20; seed++) {
            var region = generator.generate(seed);
            var land = RegionTerrain.build(region, 96);
            for (int draw = 0; draw < samples; draw++) {
                for (var route : Route.values()) {
                    long dice = seed * 1000L + draw;
                    var road = RandomDiceRoller.seeded(dice);
                    var combat = RandomDiceRoller.seeded(10_000_000 + dice);
                    var r = new RegionRun(region, land, request -> switch (request.purpose()) {
                        case ENCOUNTER, REACTION -> road.roll(request);
                        default -> combat.roll(request);
                    }, null, "fighter");
                    results.add(play(r, seed, route));
                }
            }
            System.out.println("Vale " + seed + " finished");
        }
        String report = report(results);
        System.out.println(report);
        if (!quick) Files.writeString(Path.of("../docs/evidence/m6/phase-3-harness.md"), report);
    }

    private static Result play(RegionRun r, int seed, Route route) {
        if (route == Route.LATE) {
            while (r.travel().watches() < Clock.DEADLINE) r.camp();
        } else if (route == Route.MINE) {
            r.mine();
            if (!r.lost()) r.bundle();
            if (!r.lost()) r.delve(ABANDONED_MINE);
            r.fight(); // The watch on leaving the mine can bring a meeting.
            if (!r.lost()) {
                r.camp();
                r.fight();
            }
        }
        int arrival = -1;
        if (!r.lost()) r.abbey();
        if (!r.lost()) {
            arrival = r.travel().watches();
            r.delve(DROWNED_ABBEY);
        }
        if (r.travel().ending().isEmpty()) throw new IllegalStateException("No ending");
        int camps = 0, safeNights = 0, campFights = 0, roadFights = 0, siteFights = 0;
        boolean inClearing = false;
        int outdoorDamage = 0;
        for (var e : r.log.events()) {
            if (e instanceof Event.ClearingEntered fight) {
                inClearing = true;
                // A meeting in the first watch came from tracks seen before making camp.
                if (fight.camp() == WatchLoop.CampStage.SECOND_WATCH) campFights++;
                else roadFights++;
            }
            if (e instanceof Event.ClearingLeft) inClearing = false;
            if (inClearing && e instanceof Event.AttackResolved hit && hit.targetId().equals(r.actor)) {
                outdoorDamage += hit.damageDealt();
            }
            if (e instanceof Event.CombatStarted && !inClearing) siteFights++;
            if (e instanceof Event.EncounterChecked c && c.camping()) {
                if (c.hex().equals(dm.region.Hex.START)) safeNights++;
                else camps++;
            }
            if (e instanceof Event.EncounterChecked check && check.hex().equals(dm.region.Hex.START)
                    && check.roll().isPresent()) {
                throw new IllegalStateException("Encounter roll on safe ground");
            }
        }
        return new Result(seed, route, r.lost(), arrival, r.engine.state().delveNumber(),
                camps, safeNights, campFights, roadFights, siteFights, outdoorDamage);
    }

    private static String report(List<Result> results) {
        var out = new StringBuilder("""
                # Road fights in the Drowned Vale

                Run `cd server && ./gradlew sim --args='--region'`. The full run takes ten dice
                streams per route on each of seeds 1–20, at 96 squares across a hex. The fighter
                follows the pilgrim road via the dam and takes only the objective branch underground.
                On an uncharted stretch the pilot aims up to eight visible squares ahead.
                The mine route takes both shares, leaves the mine and camps there before retracing
                to the fork. The late control camps at the safe start until the deadline, then
                repeats the direct route with the same combat dice.

                The M5 fighter policy plays every fight, including each clearing. The pilot
                leaves wary guards alone and continues after signs. The check that produced
                a warning determines whether the fight belongs to the road or the camp.
                Outdoor damage sums hits against the fighter before recovery. The late control
                is excluded from the combined row.

                """);
        out.append("WATCH fills after ").append(Clock.DEADLINE).append(" watches. A late party without the ward starts the abbey at ALERT 2.\n");
        out.append("The start was safe across all ").append(results.stream().mapToInt(Result::safeNights).sum())
                .append(" nights there. No encounter die was rolled.\n\n");
        out.append("""
                Targets recorded on `emberdelve-m6o.3` before the run were under 25% lost,
                at least 90% direct and 10–70% via the mine arriving before the deadline,
                1.35–1.50 delves per run and 1–12% of nights away from home starting a fight.

                | Route | Runs | Lost | Early arrivals | Delves/run | Camp fights/nights away | Road fights | Site fights | Outdoor damage |
                |---|---:|---:|---:|---:|---:|---:|---:|---:|
                """);
        for (Route route : Route.values()) row(out, route.name(), results.stream().filter(r -> r.route == route).toList());
        row(out, "Combined", results.stream().filter(r -> r.route != Route.LATE).toList());
        out.append("\n## Arrival watches and losses by seed\n\n");
        out.append("| Seed | Direct watch | Mine watch | Direct losses | Mine losses | Late losses |\n|---|---:|---:|---:|---:|---:|\n");
        for (int seed = 1; seed <= 20; seed++) {
            int id = seed;
            var runs = results.stream().filter(r -> r.seed == id).toList();
            out.append("| ").append(seed);
            for (var route : List.of(Route.DIRECT, Route.MINE)) {
                var times = runs.stream().filter(r -> r.route == route && r.arrival >= 0)
                        .map(Result::arrival).distinct().sorted().toList();
                out.append(" | ").append(times.isEmpty() ? "—" : times.toString().replaceAll("[\\[\\]]", ""));
            }
            for (var route : Route.values()) {
                out.append(" | ").append(runs.stream().filter(r -> r.route == route && r.lost).count());
            }
            out.append(" |\n");
        }
        return out.toString();
    }

    private static void row(StringBuilder out, String route, List<Result> runs) {
        int n = runs.size();
        long lost = runs.stream().filter(Result::lost).count();
        long early = runs.stream().filter(r -> r.arrival >= 0 && r.arrival < Clock.DEADLINE).count();
        int nights = runs.stream().mapToInt(Result::camps).sum();
        int fights = runs.stream().mapToInt(Result::campFights).sum();
        out.append(String.format(Locale.ROOT,
                "| %s | %d | %d (%.1f%%) | %d (%.1f%%) | %.2f | %s | %d | %d | %d |%n",
                route, n, lost, 100.0 * lost / n, early, 100.0 * early / n,
                runs.stream().mapToInt(Result::delves).average().orElseThrow(),
                nights == 0 ? "—" : String.format(Locale.ROOT, "%d/%d (%.1f%%)", fights, nights, 100.0 * fights / nights),
                runs.stream().mapToInt(Result::roadFights).sum(), runs.stream().mapToInt(Result::siteFights).sum(),
                runs.stream().mapToInt(Result::outdoorDamage).sum()));
    }
}
