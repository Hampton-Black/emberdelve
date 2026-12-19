package dm.sim;

import dm.ai.Config;
import dm.ai.DmService;
import dm.ai.VeniceDmClient;
import dm.content.ContentLoader;
import dm.decide.Decision;
import dm.decide.DecisionClient;
import dm.decide.DecisionRequest;
import dm.decide.JevClient;
import dm.decide.JevStances;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.RandomDiceRoller;
import dm.engine.Site;
import dm.generate.SiteGenerator;
import dm.model.Entity;
import dm.model.Event;
import dm.model.Stance;
import dm.model.StanceChoice;
import dm.state.EventLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The stance trial (Jev spec §5): generated-site fights through the real {@link GameEngine}, a
 * scripted fighter, and before every enemy round one picker's stances played and the others asked
 * on the same board and only recorded. {@code cd server && ./gradlew stanceTrial}.
 *
 * <pre>
 *   --play roles|jev|llm   who decides what is played (default jev)
 *   --shadow jev,llm       who else is asked each round, not played (default llm)
 *   --sites N              generated sites 1..N, every room with occupants (default 5)
 *   --deadline MS          each picker's deadline, as in play (default 1500)
 *   --floor X              Jev's confidence floor (default JEV_MIN_CONFIDENCE or 0.2)
 *   --dice SEED            the dice seed for fight 1; fight k uses SEED + k (default 1)
 *   --saved [DIR]          no new fights: ask Jev about every enemy round in the saved sessions
 *                          (default sessions/; see {@link dm.decide.SavedStances})
 *   --fake-jev             a scripted Jev that always says press at 0.9: no key, no network
 * </pre>
 *
 * Keys come from the repo's {@code .env} like the server's: {@code JEV_API_KEY} for jev,
 * {@code VENICE_API_KEY} and {@code DM_MODEL_TOOLS} for llm. Writes
 * {@code docs/evidence/jev-stance-trial.md} and prints it.
 */
public final class StanceTrial {

    private static final Path REPORT = Path.of("../docs/evidence/jev-stance-trial.md");
    private static final int MAX_TURNS = 2_000;
    /** TypeSafe's published input price, USD per million tokens (Zapier, 2026). Output is free. */
    private static final double JEV_USD_PER_MILLION = 0.042;

    private static final CombatSink QUIET = new CombatSink.Buffer();

    /** What one picker said for one enemy round. */
    record Asked(Optional<List<StanceChoice>> choices, long millis, String miss,
                 double minConfidence, int inputTokens) {
    }

    interface Picker {
        String name();

        Asked ask(GameEngine engine, Duration deadline);
    }

    public static void main(String[] args) throws IOException {
        var opts = Opts.parse(args);
        var config = Config.load();
        if (opts.saved != null) {
            DecisionClient client = opts.fakeJev ? new FakeJev()
                    : JevClient.from(config, Duration.ofSeconds(10)).orElseThrow(() ->
                            new IllegalStateException("--saved needs JEV_API_KEY in .env "
                                    + "(or --fake-jev)"));
            dm.decide.SavedStances.run(Path.of(opts.saved), client, opts.raw);
            return;
        }
        var content = new ContentLoader();
        var deadline = Duration.ofMillis(opts.deadlineMs);
        double floor = opts.floor != null ? opts.floor
                : Double.parseDouble(config.get("JEV_MIN_CONFIDENCE", "0.2"));

        var factories = new LinkedHashMap<String, java.util.function.Function<GameEngine, Picker>>();
        for (var name : opts.all()) {
            factories.put(name, picker(name, config, content, floor, opts.fakeJev));
        }

        var stats = new LinkedHashMap<String, PickerStats>();
        opts.all().forEach(n -> stats.put(n, new PickerStats()));
        var outcome = new Outcomes();
        var generator = new SiteGenerator(content);
        int fight = 0;
        long began = System.nanoTime();
        for (long seed = 1; seed <= opts.sites; seed++) {
            var site = generator.generate(seed);
            for (var room : site.rooms()) {
                if (room.occupants().isEmpty()) {
                    continue;
                }
                fight++;
                var log = new EventLog();
                var engine = new GameEngine(content, log,
                        RandomDiceRoller.seeded(opts.dice + fight), site.toRooms());
                engine.useSite(Site.undressed(site.toRooms()));
                engine.start();
                stage(engine, room);
                var pickers = new LinkedHashMap<String, Picker>();
                factories.forEach((n, f) -> pickers.put(n, f.apply(engine)));
                runFight(engine, pickers, opts.play, deadline, stats, outcome);
                System.out.printf(Locale.ROOT, "site %d %s: hero %s%n", seed, room.roomId(),
                        outcome.lastLine);
            }
        }
        long seconds = (System.nanoTime() - began) / 1_000_000_000;
        String report = report(opts, floor, fight, seconds, stats, outcome);
        System.out.println(report);
        Files.writeString(REPORT, report);
    }

    /** The party into {@code room} at its arrival square, its occupants spawned, the fight on. */
    private static void stage(GameEngine engine, dm.content.RoomDefinition room) {
        var hero = engine.state().find("fighter").orElseThrow();
        var start = room.startPositions().party().getFirst();
        if (!hero.roomId().equals(room.roomId())) {
            engine.log().append(new Event.PartyMoved(Instant.now(), List.of(hero.id()),
                    hero.roomId(), room.roomId(), "", start.x(), start.y()));
        }
        boolean already = engine.state().entitiesHere().stream()
                .anyMatch(e -> e.isAlive() && !e.isPlayerControlled());
        if (!already) {
            for (var o : room.occupants()) {
                engine.spawnHostile(o.kind(), o.x(), o.y());
            }
        }
        if (!engine.combat().isActive()) {
            engine.combat().start(QUIET);
        }
    }

    private static void runFight(GameEngine engine, Map<String, Picker> pickers, String play,
                                 Duration deadline, Map<String, PickerStats> stats,
                                 Outcomes outcome) {
        var combat = engine.combat();
        String heroId = "fighter";
        int maxHp = engine.state().find(heroId).map(Entity::maxHp).orElse(1);
        int turns = 0;
        int enemyRounds = 0;
        while (combat.isActive()) {
            if (++turns > MAX_TURNS) {
                throw new IllegalStateException("fight did not end");
            }
            if (heroId.equals(combat.activeId())) {
                HeroPolicy.FIGHTER.takeTurn(combat, engine.log(), heroId, QUIET);
                if (combat.isActive() && heroId.equals(combat.activeId())) {
                    combat.endTurn(heroId, QUIET);
                }
                continue;
            }
            enemyRounds++;
            var hostiles = dm.decide.StanceQuestions.hostiles(engine.state()).stream()
                    .map(Entity::id).toList();
            var answers = new LinkedHashMap<String, Asked>();
            pickers.forEach((name, p) -> answers.put(name, p.ask(engine, deadline)));
            var played = answers.get(play);
            combat.setStances(played.choices().orElse(List.of()), played.choices().isPresent());
            var playedMap = stanceMap(played.choices(), hostiles);
            answers.forEach((name, a) -> stats.get(name).add(a, stanceMap(a.choices(), hostiles),
                    playedMap));
            combat.runAutomaticTurns(QUIET, () -> { });
        }
        int hp = engine.state().find(heroId).map(Entity::hp).orElse(0);
        long fled = engine.log().events().stream().filter(Event.Fled.class::isInstance).count();
        outcome.add(hp, maxHp, enemyRounds, fled);
    }

    /** Every hostile's stance for the round, PRESS where nothing was chosen: what is played. */
    private static Map<String, String> stanceMap(Optional<List<StanceChoice>> choices,
                                                 List<String> hostiles) {
        var map = new LinkedHashMap<String, String>();
        hostiles.forEach(id -> map.put(id, "press"));
        choices.orElse(List.of()).forEach(c -> map.put(c.entityId(),
                c.stance() == Stance.PROTECT ? "protect:" + c.protectId()
                        : c.stance().name().toLowerCase(Locale.ROOT)));
        return map;
    }

    private static java.util.function.Function<GameEngine, Picker> picker(
            String name, Config config, ContentLoader content, double floor, boolean fakeJev) {
        return switch (name) {
            case "roles" -> engine -> new Picker() {
                public String name() {
                    return "roles";
                }

                public Asked ask(GameEngine e, Duration d) {
                    return new Asked(Optional.empty(), 0, "", Double.NaN, 0);
                }
            };
            case "jev" -> {
                DecisionClient client = fakeJev ? new FakeJev()
                        : JevClient.from(config, Duration.ofSeconds(5)).orElseThrow(() ->
                                new IllegalStateException("--play/--shadow jev needs JEV_API_KEY "
                                        + "in .env (or --fake-jev)"));
                var jev = new JevStances(client, floor);
                yield engine -> new Picker() {
                    public String name() {
                        return "jev";
                    }

                    public Asked ask(GameEngine e, Duration d) {
                        var out = jev.chooseDetailed(e, d).orElseThrow();
                        String miss = out.miss();
                        if (miss.isEmpty() && out.played().isEmpty()) {
                            miss = "low confidence";
                        }
                        return new Asked(out.played(), out.millis(), miss,
                                out.reading().map(r -> r.minConfidence()).orElse(Double.NaN),
                                out.decision().map(Decision::inputTokens).orElse(0));
                    }
                };
            }
            case "llm" -> {
                if (!config.has("VENICE_API_KEY")) {
                    throw new IllegalStateException("--play/--shadow llm needs VENICE_API_KEY");
                }
                String model = config.get("DM_MODEL_TOOLS", "claude-haiku-5-5");
                var client = new VeniceDmClient(config, model, Duration.ofSeconds(20),
                        config.get("DM_REASONING_EFFORT_TOOLS").orElse(null));
                yield engine -> {
                    var dm = new DmService(client, client, engine, content.prompt("dm-tools"),
                            content.prompt("dm"), content.prompt("dm-reconcile"));
                    dm.stances(content.prompt("dm-stance"));
                    return new Picker() {
                        public String name() {
                            return "llm";
                        }

                        public Asked ask(GameEngine e, Duration d) {
                            long t = System.nanoTime();
                            var chosen = dm.chooseStances(d);
                            long ms = (System.nanoTime() - t) / 1_000_000;
                            return new Asked(chosen, ms, chosen.isPresent() ? "" : "miss",
                                    Double.NaN, 0);
                        }
                    };
                };
            }
            default -> throw new IllegalArgumentException("unknown picker " + name
                    + " (roles, jev, llm)");
        };
    }

    /** {@code --fake-jev}: every monster presses at 0.9, in about 120 ms. */
    static final class FakeJev implements DecisionClient {
        @Override
        public Decision decide(DecisionRequest request) {
            try {
                Thread.sleep(120);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            var body = dm.wire.Json.MAPPER.createObjectNode();
            body.put("model", "fake-jev");
            var answers = body.putObject("answers");
            request.questions().keySet().forEach(k -> answers.putObject(k).put("type", "choice")
                    .put("choice", "press").put("confidence", 0.9).putObject("probabilities"));
            body.putObject("usage").put("input_tokens", 600);
            return Decision.parse(body.toString(), 120);
        }

        @Override
        public String modelId() {
            return "fake-jev";
        }
    }

    static final class PickerStats {
        final List<Long> millis = new ArrayList<>();
        final Map<String, Integer> misses = new LinkedHashMap<>();
        final Map<String, Integer> mix = new LinkedHashMap<>();
        final List<Double> confidence = new ArrayList<>();
        int rounds;
        int monsterRounds;
        int agreed;
        long tokens;

        void add(Asked a, Map<String, String> mine, Map<String, String> played) {
            rounds++;
            millis.add(a.millis());
            if (!a.miss().isEmpty()) {
                misses.merge(a.miss().startsWith("failed") ? "failed" : a.miss(), 1, Integer::sum);
            }
            if (!Double.isNaN(a.minConfidence())) {
                confidence.add(a.minConfidence());
            }
            tokens += a.inputTokens();
            mine.forEach((id, stance) -> {
                monsterRounds++;
                mix.merge(stance.startsWith("protect:") ? "protect" : stance, 1, Integer::sum);
                if (stance.equals(played.get(id))) {
                    agreed++;
                }
            });
        }

        long percentile(double p) {
            if (millis.isEmpty()) {
                return 0;
            }
            var sorted = millis.stream().sorted().toList();
            return sorted.get(Math.min(sorted.size() - 1, (int) Math.ceil(p * sorted.size()) - 1));
        }
    }

    static final class Outcomes {
        int fights;
        int dropped;
        double hpFraction;
        int rounds;
        long fled;
        String lastLine = "";

        void add(int hp, int maxHp, int enemyRounds, long fledHere) {
            fights++;
            if (hp <= 0) {
                dropped++;
            }
            hpFraction += Math.max(0, hp) / (double) maxHp;
            rounds += enemyRounds;
            fled += fledHere;
            lastLine = hp <= 0 ? "dropped" : hp + " of " + maxHp + " hp";
        }
    }

    private static String report(Opts opts, double floor, int fights, long seconds,
                                 Map<String, PickerStats> stats, Outcomes o) {
        var out = new StringBuilder();
        out.append("# Stance trial: Jev against the tools model\n\n");
        out.append(String.format(Locale.ROOT, "Generated by `cd server && ./gradlew stanceTrial "
                        + "--args='%s'` on %s in %ds. Spec: `docs/specs/2026-12-18-jev-decision-"
                        + "trial-design.md` §5. %d fights in generated sites 1 to %d, every room "
                        + "with occupants, the scripted fighter from full health, real dice.%s\n\n",
                opts.raw, LocalDate.now(), seconds, fights, opts.sites,
                opts.fakeJev ? " **Jev was faked (`--fake-jev`): these are not Jev's numbers.**"
                        : ""));
        out.append(String.format(Locale.ROOT, "Played: **%s**. Asked alongside, not played: %s. "
                        + "Deadline %d ms; Jev's confidence floor %.2f.\n\n", opts.play,
                opts.shadow.isEmpty() ? "nobody" : String.join(", ", opts.shadow),
                opts.deadlineMs, floor));
        out.append("## Fights, as played\n\n");
        out.append("| Fights | Hero dropped | Mean hero hp left | Enemy rounds | Monsters fled |\n");
        out.append("|---|---|---|---|---|\n");
        out.append(String.format(Locale.ROOT, "| %d | %.1f%% | %.0f%% | %d | %d |\n\n", o.fights,
                100.0 * o.dropped / Math.max(1, o.fights), 100 * o.hpFraction / Math.max(1, o.fights),
                o.rounds, o.fled));
        out.append("## Each picker, on the same boards\n\n");
        out.append("| Picker | Calls | p50 ms | p95 ms | Max ms | Misses | Lowest confidence, "
                + "mean | Agrees with played | press / hold / protect / fall back / flee |\n");
        out.append("|---|---|---|---|---|---|---|---|---|\n");
        stats.forEach((name, s) -> {
            double conf = s.confidence.stream().mapToDouble(d -> d).average().orElse(Double.NaN);
            out.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %d | %s | %s | %.0f%% | %s |\n",
                    name, s.rounds, s.percentile(0.5), s.percentile(0.95), s.percentile(1.0),
                    s.misses.isEmpty() ? "0" : s.misses.toString(),
                    Double.isNaN(conf) ? "–" : String.format(Locale.ROOT, "%.2f", conf),
                    100.0 * s.agreed / Math.max(1, s.monsterRounds), mix(s)));
        });
        var jev = stats.get("jev");
        if (jev != null && jev.tokens > 0) {
            out.append(String.format(Locale.ROOT, "\nJev read %,d input tokens, about $%.4f at "
                            + "$%.3f per million (TypeSafe's published price; check the "
                            + "dashboard).\n", jev.tokens,
                    jev.tokens * JEV_USD_PER_MILLION / 1_000_000, JEV_USD_PER_MILLION));
        }
        out.append("\nA miss plays every monster's role (press), as a missed stance call does in "
                + "play. Agreement counts monster-rounds where a picker's stance, ward included, "
                + "matched what was played; the played picker agrees with itself.\n");
        return out.toString();
    }

    private static String mix(PickerStats s) {
        var keys = List.of("press", "hold", "protect", "fall_back", "flee");
        var parts = new ArrayList<String>();
        for (var k : keys) {
            parts.add(String.format(Locale.ROOT, "%.0f%%",
                    100.0 * s.mix.getOrDefault(k, 0) / Math.max(1, s.monsterRounds)));
        }
        return String.join(" / ", parts);
    }

    static final class Opts {
        String play = "jev";
        List<String> shadow = List.of("llm");
        int sites = 5;
        int deadlineMs = 1500;
        Double floor;
        long dice = 1;
        boolean fakeJev;
        String saved;
        String raw = "";

        List<String> all() {
            var all = new ArrayList<String>();
            all.add(play);
            shadow.stream().filter(s -> !s.equals(play)).forEach(all::add);
            return all;
        }

        static Opts parse(String[] args) {
            var o = new Opts();
            o.raw = String.join(" ", args);
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--play" -> o.play = args[++i];
                    case "--shadow" -> o.shadow = args[++i].isBlank() || args[i].equals("none")
                            ? List.of() : List.of(args[i].split(","));
                    case "--sites" -> o.sites = Integer.parseInt(args[++i]);
                    case "--deadline" -> o.deadlineMs = Integer.parseInt(args[++i]);
                    case "--floor" -> o.floor = Double.parseDouble(args[++i]);
                    case "--dice" -> o.dice = Long.parseLong(args[++i]);
                    case "--saved" -> o.saved = i + 1 < args.length
                            && !args[i + 1].startsWith("--") ? args[++i] : "sessions";
                    case "--fake-jev" -> o.fakeJev = true;
                    default -> throw new IllegalArgumentException("unknown option " + args[i]);
                }
            }
            return o;
        }
    }

    private StanceTrial() {
    }
}
