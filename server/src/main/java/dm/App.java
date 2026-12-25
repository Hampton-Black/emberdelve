package dm;

import dm.ai.Config;
import dm.ai.TtsClient;
import dm.ai.DmService;
import dm.ai.VeniceDmClient;
import dm.decide.JevClient;
import dm.decide.JevStances;
import dm.content.ContentLoader;
import dm.engine.DiceRoller;
import dm.engine.GameEngine;
import dm.engine.RandomDiceRoller;
import dm.engine.ScriptedDiceRoller;
import dm.replay.ReplayRunner;
import dm.engine.Site;
import dm.generate.SiteDresser;
import dm.generate.SiteGenerator;
import dm.generate.SiteSource;
import dm.model.Entity;
import dm.model.Event;
import dm.state.EventLog;
import dm.state.SessionWriter;
import dm.state.WorldState;
import dm.wire.Json;
import io.javalin.Javalin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.function.LongSupplier;
import java.time.Instant;
import java.util.List;

public final class App {

    private static final Logger log = LoggerFactory.getLogger(App.class);

    /**
     * Rolls the §2 acceptance script needs to land the same way every run: a strong athletics
     * check to shift the lid, a found alcove, then a fight the fighter wins on the fourth swing.
     */
    private static final List<Integer> DEMO_SCRIPT =
            List.of(17, 14, 12, 8, 19, 6, 15, 11, 20, 5, 13, 9);

    public static void main(String[] args) {
        var cli = Args.parse(args);
        if (cli.dumpRegionSeed() != null) {
            var region = new dm.region.RegionGenerator(new ContentLoader()).generate(cli.dumpRegionSeed());
            System.out.print(dm.region.RegionDumper.dump(region));
            return;
        }
        if (cli.dumpSeed() != null) {
            // No key and no server: the site as text, for the mush check (M1 spec §9, §10).
            System.out.print(dm.generate.SiteDumper.dump(new ContentLoader(), cli.dumpSeed()));
            return;
        }
        if (cli.replay().isPresent()) {
            var result = ReplayRunner.replay(cli.replay().get());
            log.info("replayed {} events: {}", result.compared(),
                    result.matched() ? "identical" : result.firstDivergence());
            System.exit(result.matched() ? 0 : 1);
        }
        boolean demoMode = cli.demoMode();
        var config = Config.load();
        if (cli.measureDress() != null) {
            measureDress(config, new ContentLoader(), cli.measureDress());
            return;
        }

        DiceRoller dice = demoMode ? new ScriptedDiceRoller(DEMO_SCRIPT) : new RandomDiceRoller();

        var content = new ContentLoader();
        var writer = SessionWriter.open(Path.of("sessions"));
        var eventLog = new EventLog(writer);
        Runtime.getRuntime().addShutdownHook(new Thread(writer::close));

        GameEngine engine;
        SiteSource sites = null;
        Expedition expedition = null;
        var tools = config.orElse("DM_MODEL_TOOLS", "none");
        var prose = config.orElse("DM_MODEL_PROSE", "none");
        if (cli.site() == Args.SiteKind.REGION) {
            // The first PartySpawned is the hero picked at the title.
            engine = new GameEngine(content, eventLog, dice);
            var random = new SecureRandom();
            var rooms = dresser(config, content);
            expedition = new Expedition(() -> random.nextLong(1, 1_000_000_000L),
                    rooms == null ? null : rooms::dress, tools, prose);
        } else {
            sites = siteSource(cli, config, content, eventLog);
            var first = firstSite(sites, cli);
            engine = new GameEngine(content, eventLog, dice, first.rooms(),
                    dm.engine.ClockDraw.random(), cli.generateSeed() != null
                    ? dm.engine.NameDraw.seeded(cli.generateSeed()) : dm.engine.NameDraw.random());
            engine.useSite(first);
            eventLog.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION,
                    engine.rooms().seed(), tools, prose));
            if (sites.generated()) engine.startInRegion();
            else engine.start();
        }

        // Everything up to T5 runs without a key; only narration needs one.
        DmService dm = null;
        if (config.has("VENICE_API_KEY")) {
            // Two models, two jobs. The fast one decides mechanics and puts dice on the table;
            // the strong one writes, while those dice are still animating. See ai/DmService.
            // Deliberately does NOT fall back to DM_MODEL: the whole point is that the
            // mechanics model differs from the prose one, and inheriting a single DM_MODEL
            // would silently collapse the split back into one slow model doing both jobs.
            String toolModel = config.get("DM_MODEL_TOOLS", "qwen3-next-80b");
            String proseModel = config.get("DM_MODEL_PROSE",
                    config.get("DM_MODEL", "claude-opus-5"));

            // The mechanics call is on the critical path and must fail fast; the prose call
            // runs behind dice animation and can afford to wait.
            dm = new DmService(
                    // Reasoning models in this slot want their thinking off ("none"): measured on
                    // 2026-12-12, haiku-5-5 and deepseek-v4-1-flash took ~0.5s to a first tool
                    // call at none and 2s+ at their defaults. Unset leaves the model default.
                    new VeniceDmClient(config, toolModel, java.time.Duration.ofSeconds(20),
                            config.get("DM_REASONING_EFFORT_TOOLS").orElse(null)),
                    new VeniceDmClient(config, proseModel, java.time.Duration.ofSeconds(90),
                            config.get("DM_REASONING_EFFORT_PROSE").orElse(null)),
                    engine,
                    content.prompt("dm-tools"),
                    content.prompt("dm"),
                    content.prompt("dm-reconcile"));
            // The stance call (M5 spec §8). DM_STANCES=off leaves every monster on its role;
            // DM_STANCES=jev hands it to the decision model on trial (Jev spec §3).
            String stances = config.get("DM_STANCES", "on");
            if ("jev".equalsIgnoreCase(stances)) {
                var jev = JevClient.from(config, java.time.Duration.ofSeconds(5));
                if (jev.isPresent()) {
                    dm.stancesBy(new JevStances(jev.get(),
                            Double.parseDouble(config.get("JEV_MIN_CONFIDENCE", "0.2"))));
                    log.info("stance pass on Jev ({})", jev.get().modelId());
                } else {
                    log.error("DM_STANCES=jev but JEV_API_KEY is not set: the tools model keeps "
                            + "the stance pass");
                    dm.stances(content.prompt("dm-stance"));
                }
            } else if (!"off".equalsIgnoreCase(stances)) {
                dm.stances(content.prompt("dm-stance"));
            }
        } else {
            log.warn("VENICE_API_KEY not set — narration disabled. "
                    + "Copy .env.example to .env to enable the DM.");
        }

        var app = Javalin.create();

        app.get("/health", ctx -> ctx.result("ok"));

        // Speech is HTTP rather than websocket on purpose. A minute of narration is a few hundred
        // kilobytes, and pushing that down the same socket the diffs use would put it behind — or
        // in front of — a click-to-move that has a 100ms budget. It also lets the browser start
        // playing before the whole clip has arrived.
        TtsClient tts = null;
        if (config.has("ELEVENLABS_API_KEY")) {
            tts = new TtsClient(
                    config.require("ELEVENLABS_API_KEY"),
                    config.require("ELEVENLABS_VOICE_NARRATOR"),
                    config.get("ELEVENLABS_VOICE_SKELETON")
                            // The kind was called goblin until schema 4; an older .env still works.
                            .or(() -> config.get("ELEVENLABS_VOICE_GOBLIN"))
                            .orElseGet(() -> config.require("ELEVENLABS_VOICE_SKELETON")),
                    // Falls back to the speaker id: [[skeleton]] is attributed before reconcile
                    // has spawned the creature, and treating the unresolved id as a kind is
                    // what keeps the arrival line in the skeleton's voice.
                    id -> kindForVoice(engine.state(), id));
            final TtsClient voice = tts;

            app.post("/tts", ctx -> {
                var body = Json.MAPPER.readTree(ctx.body());
                var audio = voice.speak(
                        body.path("speakerId").asText("narrator"),
                        body.path("text").asText(""));

                if (audio.isEmpty()) {
                    // The client falls back to the browser's own voice on anything but a 200,
                    // so the status is the whole message. Nothing here is worth a body.
                    ctx.status(502);
                    return;
                }
                ctx.contentType("audio/mpeg").result(audio.get());
            });
        } else {
            log.warn("ELEVENLABS_API_KEY not set — narration falls back to the browser's own "
                    + "speech synthesis.");
        }

        var handler = new WsHandler(engine, dm, demoMode, tts != null, null,
                sites != null && sites.generated() ? sites : null, expedition);
        app.ws("/ws", handler::register);

        // Warm-check both endpoints off the startup path. A degraded Venice model looks exactly
        // like a slow app from the inside, and this turns an hour of debugging into one log line.
        if (dm != null) {
            dm.warmCheck();
        }

        // Loopback only. This is a local DM, not a network service — and it stays that way
        // until session scoping and auth exist, which is the multiplayer milestone's work.
        app.start("127.0.0.1", cli.port());
        log.info("Emberdelve on 127.0.0.1:{} — room '{}', {} entities, dm={}{}",
                cli.port(),
                expedition == null ? engine.room().name() : "Drowned Vale",
                engine.state().entities().size(),
                dm == null ? "disabled" : dm.modelId(),
                demoMode ? ", demo dice" : "");
    }

    private static final String[] AUTHORED_SITE =
            {"crypt", "gallery", "chapel", "undercroft", "vault"};
    /**
     * A room's dressing is a JSON object holding a sentence per prop, and a reasoning model spends
     * part of the ceiling thinking first. At the turn's 800 every room call was cut off mid-object
     * (Haiku 5.5, 2026-12-13: 20 of 20 sites failed).
     */
    private static final int DRESS_MAX_TOKENS = 4000;
    /** Seeds a generated boot tries before giving up, when no seed is pinned. */
    private static final int BOOT_TRIES = 3;

    /**
     * The dress pass's model. Its own slot, {@code DM_MODEL_DRESS}, because what it writes is what
     * the narrator treats as ground truth (M1 spec §8e) and a model that invents props can hold
     * the tools slot only because its prose is discarded. Unset, it falls back to the tools model
     * and that slot's reasoning effort — what the single-room dress pass has always used. A
     * candidate takes the slot on a played session (ADR-0008); {@code --measure-dress} is the
     * measurement before that.
     */
    static SiteDresser dresser(Config config, ContentLoader content) {
        if (!config.has("VENICE_API_KEY")) {
            return null;
        }
        String model = config.get("DM_MODEL_DRESS")
                .orElseGet(() -> config.get("DM_MODEL_TOOLS", "qwen3-next-80b"));
        String effort = config.get("DM_MODEL_DRESS").isPresent()
                ? config.get("DM_REASONING_EFFORT_DRESS").orElse(null)
                : config.get("DM_REASONING_EFFORT_TOOLS").orElse(null);
        // Off the play path, so it can wait: a room call that runs long is a slower DESCEND
        // AGAIN, not a stalled turn.
        return new SiteDresser(new VeniceDmClient(config, model, Duration.ofSeconds(60), effort,
                        DRESS_MAX_TOKENS),
                content.prompt("dress-site"), content.prompt("dress-room"));
    }

    private static SiteSource siteSource(Args cli, Config config, ContentLoader content, EventLog logbook) {
        if (cli.site() == Args.SiteKind.AUTHORED) {
            return SiteSource.authored(content, AUTHORED_SITE);
        }
        var dresser = dresser(config, content);
        if (dresser == null) {
            log.warn("VENICE_API_KEY not set — generated sites are played undressed.");
        }
        var random = new SecureRandom();
        LongSupplier seeds = cli.generateSeed() != null
                ? cli::generateSeed
                // Positive and short enough to type back into --generate or --dump.
                : () -> random.nextLong(1, 1_000_000_000L);
        // The first generated site is the abbey. Phase 0's DESCEND AGAIN still draws independent
        // delves after extraction. A loss starts another Vale.
        return SiteSource.generated(content, dresser, seeds, () ->
                logbook.state().ending().filter(e -> e != dm.model.Ending.PARTY_LOST).isPresent()
                        ? java.util.Optional.empty() : java.util.Optional.of(content.drownedVale().abbey()));
    }

    /** The site the process boots on. A dress pass that keeps failing stops the boot. */
    private static Site firstSite(SiteSource sites, Args cli) {
        int tries = cli.generateSeed() == null ? BOOT_TRIES : 1;
        for (int i = 1; ; i++) {
            try {
                return sites.take();
            } catch (SiteDresser.DressFailed e) {
                log.error("could not dress the site (try {} of {}): {}", i, tries, e.getMessage());
                if (i >= tries) {
                    System.exit(1);
                }
            }
        }
    }

    /**
     * {@code --measure-dress <n>}: dress seeds 1 to n with {@code DM_MODEL_DRESS} and print what
     * failed — the measurement m1s.7 asks for, run by whoever holds a key. Numbers, not a verdict:
     * a model takes the slot on a played session.
     */
    private static void measureDress(Config config, ContentLoader content, int count) {
        var dresser = dresser(config, content);
        if (dresser == null) {
            log.error("--measure-dress needs VENICE_API_KEY");
            System.exit(1);
        }
        var generator = new SiteGenerator(content);
        int failedSites = 0;
        long totalMs = 0;
        String model = config.get("DM_MODEL_DRESS")
                .orElseGet(() -> config.get("DM_MODEL_TOOLS", "qwen3-next-80b"));
        // Every dressed site as a page to read beside its layout: the numbers say whether a
        // model can do the job, the pages say whether it does it well.
        var out = Path.of("dress-samples", model.replaceAll("[^A-Za-z0-9._-]", "_"));
        try {
            java.nio.file.Files.createDirectories(out);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        System.out.println("model: " + model + "  (pages in server/" + out + ")");
        for (long seed = 1; seed <= count; seed++) {
            int triesBefore = dresser.failedTries();
            int droppedBefore = dresser.droppedIds();
            long began = System.nanoTime();
            String outcome;
            try {
                var site = generator.generate(seed);
                var dressed = dresser.dress(site);
                java.nio.file.Files.writeString(out.resolve("seed-" + seed + ".md"),
                        dm.generate.DressReport.render(site, dressed));
                outcome = "\"" + dressed.site().name() + "\"";
            } catch (SiteDresser.DressFailed e) {
                failedSites++;
                outcome = "FAILED: " + e.getMessage();
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            long ms = (System.nanoTime() - began) / 1_000_000;
            totalMs += ms;
            System.out.printf("seed %d  %6dms  failed tries %d  invented ids %d  %s%n", seed, ms,
                    dresser.failedTries() - triesBefore, dresser.droppedIds() - droppedBefore,
                    outcome);
        }
        System.out.printf("%d sites: %d failed, %d failed tries, %d invented ids, mean %dms%n",
                count, failedSites, dresser.failedTries(), dresser.droppedIds(),
                totalMs / Math.max(1, count));
    }

    /**
     * Kind for TTS. Falls back to the speaker id itself so a {@code [[skeleton]]} line that
     * arrives before reconcile has spawned the creature still gets the skeleton voice.
     */
    static String kindForVoice(WorldState state, String speakerId) {
        return state.find(speakerId).map(Entity::kind).orElse(speakerId);
    }

    private App() {
    }
}
