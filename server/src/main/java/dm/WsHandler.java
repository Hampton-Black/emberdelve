package dm;

import com.fasterxml.jackson.databind.JsonNode;
import dm.ai.CombatIntroduction;
import dm.ai.DmService;
import dm.ai.TurnSink;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.model.Difficulty;
import dm.model.TurnAction;
import dm.model.Spell;
import dm.model.Square;
import dm.model.Entity;
import dm.model.Event;
import dm.model.RollPurpose;
import dm.model.Consumable;
import dm.model.ShoveMode;
import dm.model.Diff;
import dm.model.Ending;
import dm.model.Marker;
import dm.model.Outcome;
import dm.model.PartyMember;
import dm.model.Skill;
import dm.model.Stance;
import dm.model.Mode;
import dm.model.NarrationSegment;
import dm.wire.Json;
import dm.wire.ServerMessage;
import dm.region.Region;
import dm.woodland.Travel;
import dm.woodland.Walk;
import dm.woodland.WatchLoop.Delivery;
import dm.woodland.WatchLoop.Observation;
import io.javalin.websocket.WsConfig;
import io.javalin.websocket.WsContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * One session, one connection (M0). Everything the client is told goes through here.
 */
public final class WsHandler {

    private static final Logger log = LoggerFactory.getLogger(WsHandler.class);

    /** One virtual thread per turn, so a streaming DM call never blocks the socket. */
    private final ExecutorService turns = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * The pause between a creature closing the distance and swinging.
     *
     * <p>This is the server spending real time on pacing, which looks like a layering violation
     * and is not: the beat between "it reaches you" and "it hits you" is the DM's, not the
     * renderer's. The client also holds the reveal queue until the moving figure arrives.
     */
    private static final long BEAT_MS = 750;

    /** Monsters a debug spawn may place: those the generator does not (M5 spec §16 P2-Q4). */
    static final java.util.Set<String> DEBUG_ROSTER =
            java.util.Set.of("ghoul", "zombie", "goblin", "hobgoblin", "ogre",
                    "rat", "wolf", "bat", "ooze", "spider", "owlbear");

    /**
     * Whether an enemy turn is already running.
     *
     * <p>Two paths hand the fight over now — a player action, and a DM turn that called
     * {@code start_combat} — and on a quick turn both can be true at the same moment. Whoever
     * claims this owns the turn; the other returns.
     */
    private final AtomicBoolean automatic = new AtomicBoolean();

    private final GameEngine engine;
    private final DmService dm;
    private final boolean demoMode;
    private final boolean voice;
    private final Consumer<ServerMessage> testOutbound;
    /**
     * Where DESCEND AGAIN's next site comes from, when each delve is a new one (M1 spec §9). Null
     * on the authored site, which restarts in place.
     */
    private final dm.generate.SiteSource sites;
    private final Expedition expedition;
    private final JourneyVoice journey = new JourneyVoice();
    private final SessionGuard guard = new SessionGuard();

    public WsHandler(GameEngine engine, DmService dm, boolean demoMode, boolean voice) {
        this(engine, dm, demoMode, voice, null, null);
    }

    public WsHandler(GameEngine engine, DmService dm, boolean demoMode, boolean voice,
                     dm.generate.SiteSource sites) {
        this(engine, dm, demoMode, voice, null, sites);
    }

    WsHandler(GameEngine engine, DmService dm, boolean demoMode, boolean voice,
            Consumer<ServerMessage> testOutbound) {
        this(engine, dm, demoMode, voice, testOutbound, null);
    }

    WsHandler(GameEngine engine, DmService dm, boolean demoMode, boolean voice,
            Consumer<ServerMessage> testOutbound, dm.generate.SiteSource sites) {
        this(engine, dm, demoMode, voice, testOutbound, sites, null);
    }

    WsHandler(GameEngine engine, DmService dm, boolean demoMode, boolean voice,
            Consumer<ServerMessage> testOutbound, dm.generate.SiteSource sites, Expedition expedition) {
        this.expedition = expedition;
        this.sites = sites;
        this.engine = engine;
        this.dm = dm;
        this.demoMode = demoMode;
        this.voice = voice;
        this.testOutbound = testOutbound;
        if (expedition != null) {
            engine.road().onObservation(journey::collect);
            engine.road().onSighting(place -> expedition.sighted(engine.state().region().orElseThrow(), place));
        }
        if (testOutbound != null) {
            // Tests answer inside send(), before any wait starts, and speak nothing.
            this.reactionTimeoutMs = 0;
            this.reactionShowTimeoutMs = 0;
            this.waitForVoice = false;
        }
        engine.combat().reactions(this::askShield);
    }

    /**
     * How long the player has to answer a reaction prompt once it is on screen (spec §14 Q5).
     * Counted from the client's {@code reactionShown}, not from the send: the client queues the
     * panel behind the narrator's voice, and a window that started on the wire ran out while the
     * panel was still waiting to be shown (playtest 2026-12-17, emberdelve-3zf).
     */
    static final long REACTION_TIMEOUT_MS = 8_000;

    /**
     * How long a prompt may wait to be shown at all. A backstop for a client that never says it
     * showed the panel; the voice ahead of it is a sentence or two of combat prose, not a minute.
     */
    static final long REACTION_SHOW_TIMEOUT_MS = 45_000;

    /**
     * How long the first enemy turn after a DM turn waits for the client to finish speaking that
     * turn. A backstop for a client that never sends {@code spoken}; see {@link #handOffAfterVoice}.
     */
    static final long VOICE_WAIT_MS = 60_000;

    private long reactionTimeoutMs = REACTION_TIMEOUT_MS;
    private long reactionShowTimeoutMs = REACTION_SHOW_TIMEOUT_MS;
    private boolean waitForVoice = true;

    /** Only the enemy turn's thread can wait for the socket to answer. */
    private final ThreadLocal<Beats> prompting = new ThreadLocal<>();

    private record PendingReaction(String id, String actorId,
                                   java.util.concurrent.CompletableFuture<Void> shown,
                                   java.util.concurrent.CompletableFuture<Boolean> answer) {}

    private final java.util.concurrent.atomic.AtomicReference<PendingReaction> pendingReaction =
            new java.util.concurrent.atomic.AtomicReference<>();

    /**
     * Shield, asked in the dice tray. Held only on the enemy turn's own thread; anywhere else (an
     * opportunity attack on the player's own move, which runs on the socket that would carry the
     * answer) it declines rather than wait on itself.
     *
     * <p>Two waits: first for the panel to be shown, then the answer window from that moment.
     */
    private boolean askShield(String reactorId, String attackerId, dm.model.RollResult attack) {
        var beats = prompting.get();
        if (beats == null) {
            return false;
        }
        var offer = new PendingReaction(java.util.UUID.randomUUID().toString(), reactorId,
                new java.util.concurrent.CompletableFuture<>(),
                new java.util.concurrent.CompletableFuture<>());
        pendingReaction.set(offer);
        beats.promptId = offer.id();
        try {
            send(beats.ctx, new ServerMessage.ReactionPrompt(offer.id(), reactorId, attackerId,
                    Spell.SHIELD.name(), attack, reactionTimeoutMs));
            try {
                offer.shown().get(reactionShowTimeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.TimeoutException never) {
                if (!offer.answer().isDone()) {
                    log.warn("reaction prompt {} was never shown; declined", offer.id());
                    return false;
                }
            }
            return offer.answer().get(reactionTimeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
            return false;
        } finally {
            pendingReaction.compareAndSet(offer, null);
        }
    }

    /** Test seam: one inbound message, captured outbound frames. */
    static WsHandler forTest(GameEngine engine, DmService dm, Consumer<ServerMessage> outbound) {
        return new WsHandler(engine, dm, false, false, outbound);
    }

    static WsHandler forTest(GameEngine engine, DmService dm, Consumer<ServerMessage> outbound,
                             dm.generate.SiteSource sites) {
        return new WsHandler(engine, dm, false, false, outbound, sites);
    }

    /** Test seam: the live timings, shrunk, with the voice wait switched on. */
    WsHandler withLiveTimings(long reactionMs, long showMs) {
        this.reactionTimeoutMs = reactionMs;
        this.reactionShowTimeoutMs = showMs;
        this.waitForVoice = true;
        return this;
    }

    void handleMessage(JsonNode message) {
        handle(null, message);
    }

    public void register(WsConfig ws) {
        register(ws, true);
    }

    void register(WsConfig ws, boolean keepAlive) {
        ws.onConnect(ctx -> {
            if (!guard.claim(ctx.sessionId())) {
                // Not an error the client should retry. Say which one is already attached to,
                // because the usual cause is a browser tab left open beside the Godot editor.
                log.warn("refusing a second client: {}", ctx.sessionId());
                ctx.closeSession(4001, "Another client is already at this table.");
                return;
            }
            // The demo server lives exactly as long as its Godot process. Javalin's automatic
            // ping thread would outlive both the socket and that one-shot server.
            if (keepAlive) ctx.enableAutomaticPings();
            else ctx.session.setIdleTimeout(java.time.Duration.ZERO);
            log.info("client connected: {}", ctx.sessionId());
            connect(ctx);
            // Deliberately does NOT open the scene. See the `begin` case below.
        });

        ws.onMessage(ctx -> {
            try {
                handle(ctx, Json.MAPPER.readTree(ctx.message()));
            } catch (Exception e) {
                // No error recovery in M0 — log it and surface a visible toast (shortcut #13).
                log.error("failed to handle message: {}", ctx.message(), e);
                send(ctx, new ServerMessage.Error(String.valueOf(e.getMessage())));
            }
        });

        ws.onClose(ctx -> {
            journey.disconnect(ctx);
            guard.release(ctx.sessionId());
            log.info("client disconnected: {}", ctx.sessionId());
        });

        ws.onError(ctx -> log.error("ws error", ctx.error()));
    }

    void connect(WsContext ctx) {
        send(ctx, new ServerMessage.Hello(demoMode, voice, dm != null));
        if (expedition == null) {
            send(ctx, new ServerMessage.Scene(engine.scene()));
            return;
        }
        engine.road().onNarration(segment -> send(ctx, new ServerMessage.Narration(segment)));
        var travel = engine.state().travel();
        if (travel.isEmpty()) {
            send(ctx, new ServerMessage.RegionTitle());
        } else if (travel.get().ending().isPresent()) {
            send(ctx, Expedition.report(engine));
        } else {
            // A reconnect needs its own copy of the landscape, even from inside a site.
            send(ctx, new ServerMessage.Woodland(engine.road().picture(true, null)));
            if (!travel.get().outdoors()) send(ctx, new ServerMessage.Scene(engine.scene()));
            send(ctx, new ServerMessage.NarrationEnd());
            handOffAfterVoice(ctx);
        }
    }

    private void handle(WsContext ctx, JsonNode message) {
        try {
            dispatch(ctx, message);
        } finally {
            prefetchIfOver();
        }
    }

    /**
     * A delve that has ended starts making the next site while the ending page is read, so
     * DESCEND AGAIN waits only for whatever of the dress pass is left.
     */
    private void prefetchIfOver() {
        if (sites != null && engine.state().ending().isPresent()) {
            sites.prefetch();
        }
    }

    private void dispatch(WsContext ctx, JsonNode message) {
        String type = message.path("type").asText();
        if (expedition != null && regional(ctx, message, type)) return;
        if (expedition == null && engine.state().ending().isPresent() && !"restart".equals(type)) {
            // Table acknowledges the close too. There is no enemy turn to hand off.
            if (!"spoken".equals(type)) {
                send(ctx, new ServerMessage.Error("The delve is over."));
            }
            return;
        }

        switch (type) {
            case "freeText" -> freeText(ctx, new Crossing(message),
                    message.path("actorId").asText(),
                    message.path("text").asText());

            case "moveTo" -> act(ctx, sink -> engine.moveTo(
                    message.path("actorId").asText(),
                    message.path("x").asInt(),
                    message.path("y").asInt(),
                    sink, Optional.of(message.path("displayed"))
                            .filter(p -> p.path("x").isInt() && p.path("y").isInt())
                            .map(p -> new Square(p.get("x").asInt(), p.get("y").asInt()))));

            // A room change replaces everything, so it answers with a whole Scene rather than
            // diffs. The client already rebuilds props and tokens when roomId changes.
            case "enterExit" -> enterExit(ctx, message);

            case "attack" -> act(ctx, sink -> engine.combat().attack(
                    message.path("actorId").asText(),
                    message.path("targetId").asText(),
                    sink));

            case "endTurn" -> act(ctx, sink ->
                    engine.combat().endTurn(message.path("actorId").asText(), sink));

            // M5 phase 1: the rest of the action economy. Each is one click and the server
            // decides whether it is legal, exactly as for attack (spec §15).
            case "dash" -> act(ctx, sink ->
                    engine.combat().dash(message.path("actorId").asText(), sink));

            case "disengage" -> act(ctx, sink ->
                    engine.combat().disengage(message.path("actorId").asText(), sink));

            case "dodge" -> act(ctx, sink ->
                    engine.combat().dodge(message.path("actorId").asText(), sink));

            case "shove" -> act(ctx, sink -> engine.combat().shove(
                    message.path("actorId").asText(),
                    message.path("targetId").asText(),
                    ShoveMode.valueOf(message.path("mode").asText("KNOCK_DOWN").toUpperCase()),
                    sink));

            case "stand" -> act(ctx, sink ->
                    engine.combat().stand(message.path("actorId").asText(), sink));

            case "grapple" -> act(ctx, sink -> engine.combat().grapple(
                    message.path("actorId").asText(), message.path("targetId").asText(), sink));

            case "escape" -> act(ctx, sink ->
                    engine.combat().escape(message.path("actorId").asText(), sink));

            case "release" -> act(ctx, sink ->
                    engine.combat().release(message.path("actorId").asText(), sink));

            case "shoot" -> act(ctx, sink -> engine.combat().shoot(
                    message.path("actorId").asText(), message.path("targetId").asText(), sink));

            // M5 phase 3b: a spell, at one creature; the server picks the slot.
            case "cast" -> act(ctx, sink -> engine.combat().cast(
                    message.path("actorId").asText(),
                    Spell.valueOf(message.path("spell").asText()),
                    message.path("targetId").asText(), sink));

            // An area spell, aimed at a square from a footprint the server sent.
            case "castArea" -> act(ctx, sink -> engine.combat().castArea(
                    message.path("actorId").asText(),
                    Spell.valueOf(message.path("spell").asText()),
                    message.path("x").asInt(), message.path("y").asInt(), sink));

            // Picking an area spell asks where it can go. Read-only: no event, no log (§10a).
            case "footprints" -> send(ctx, new ServerMessage.Footprints(
                    message.path("spell").asText(),
                    engine.combat().footprints(message.path("actorId").asText(),
                            Spell.valueOf(message.path("spell").asText()))));

            // M5 phase 3b: the cleric's Channel Divinity.
            case "turnUndead" -> act(ctx, sink ->
                    engine.combat().turnUndead(message.path("actorId").asText(), sink));

            case "preserveLife" -> act(ctx, sink ->
                    engine.combat().preserveLife(message.path("actorId").asText(), sink));

            // The answer to a reaction prompt; the held enemy turn picks it up.
            case "react" -> {
                var waiting = pendingReaction.get();
                if (waiting != null && waiting.id().equals(message.path("promptId").asText())
                        && waiting.actorId().equals(message.path("actorId").asText())
                        && message.path("take").isBoolean()) {
                    waiting.shown().complete(null);
                    waiting.answer().complete(message.path("take").booleanValue());
                }
            }

            // The panel is on screen now: the answer window starts here (emberdelve-3zf).
            case "reactionShown" -> {
                var waiting = pendingReaction.get();
                if (waiting != null && waiting.id().equals(message.path("promptId").asText())) {
                    waiting.shown().complete(null);
                }
            }

            // The client's voice has reached the end of a DM turn. A fight that turn left on
            // the enemy's initiative starts now, not under the narration (emberdelve-hwn).
            case "spoken" -> handOff(ctx);

            // M5 phase 3a: class features.
            case "secondWind" -> act(ctx, sink ->
                    engine.combat().secondWind(message.path("actorId").asText(), sink));

            case "actionSurge" -> act(ctx, sink ->
                    engine.combat().actionSurge(message.path("actorId").asText(), sink));

            case "steadyAim" -> act(ctx, sink ->
                    engine.combat().steadyAim(message.path("actorId").asText(), sink));

            case "cunningAction" -> act(ctx, sink -> engine.combat().cunningAction(
                    message.path("actorId").asText(),
                    TurnAction.valueOf(message.path("action").asText()), sink));

            case "useItem" -> {
                var item = Consumable.valueOf(message.path("item").asText("").toUpperCase());
                sendDiffs(ctx, engine.useItem(message.path("actorId").asText(hero()), item));
                if (dm != null) {
                    submitTurn(ctx, sink -> dm.narrateItem(item, sink));
                }
            }

            case "rest" -> {
                String actorId = message.path("actorId").asText(hero());
                try {
                    int before = engine.log().events().size();
                    sendDiffs(ctx, engine.rest(actorId));
                    // Arcane Recovery happens on the rest by itself; said aloud, or it goes unseen
                    // (playtest 2026-12-16: the wizard never knew a slot had come back).
                    var recovered = engine.log().events().subList(before, engine.log().events().size())
                            .stream().filter(Event.SlotsRecovered.class::isInstance)
                            .map(Event.SlotsRecovered.class::cast).findFirst();
                    String beat = recovered.map(e -> "You rest, study your spellbook and recover "
                            + DmService.slotWords(e.slots()) + ".").orElse("You rest.");
                    if (dm != null) {
                        submitTurn(ctx, sink -> dm.narrateRest(beat, sink));
                    }
                } catch (IllegalArgumentException e) {
                    send(ctx, new ServerMessage.Error(e.getMessage()));
                }
            }

            // A takeable prop, or a marker the player pointed at. Click and the tools share
            // GameEngine.takeProp / inspectMarker.
            case "useProp" -> {
                String action = message.path("action").asText("");
                String id = message.path("propId").asText("");
                if ("inspect".equals(action)) {
                    inspectMarker(ctx, id);
                } else if ("take".equals(action)) {
                    try {
                        sendDiffs(ctx, engine.takeProp(id));
                        if (dm != null) {
                            submitTurn(ctx, dm::narrateTake);
                        }
                    } catch (IllegalArgumentException e) {
                        send(ctx, new ServerMessage.Error(e.getMessage()));
                    }
                }
            }

            // T5 debug hooks. These exist to prove diffs render without a model in the path,
            // and are replaced by real tool dispatch in T7.
            case "debugReveal" -> sendDiffs(ctx, engine.revealProp(message.path("propId").asText()));

            case "debugSpawnSkeleton" -> {
                var at = engine.defaultSkeletonSpawn();
                sendDiffs(ctx, engine.spawnSkeleton(at.x(), at.y()));
            }

            // M5 phases 2 and 3a: monsters with no model of their own are reachable from here
            // and nowhere else. The generator does not place them and spawn_entity's enum does
            // not offer them (spec §16 P2-Q1, P2-Q4). A closed list, as every input is.
            case "debugSpawn" -> {
                String kind = message.path("kind").asText();
                if (!DEBUG_ROSTER.contains(kind)) {
                    throw new IllegalArgumentException("Not on the debug roster: " + kind);
                }
                var at = engine.defaultSkeletonSpawn();
                sendDiffs(ctx, engine.spawnHostile(kind, at.x(), at.y()));
            }

            case "debugSetMode" -> sendDiffs(ctx,
                    engine.setMode(Mode.valueOf(message.path("mode").asText())));

            // §2 step 2: the room describes itself before the player types anything.
            //
            // Asked for by the client rather than pushed on connect. A socket opening is not a
            // player arriving: browsers refuse to play audio until someone has clicked something,
            // so narrating at connect meant the opening was spoken to a page that could not make
            // a sound, and the transcript — which is paced by the voice — desynchronised from it.
            // The client sends this from inside the click that starts the game.
            case "begin" -> {
                // The hero picked on the title screen. The site stays; the session is laid out
                // again around the new hero before a word is said, so the scene is resent first.
                var pregen = message.path("pregen").asText("");
                if (!pregen.isEmpty() && !pregen.equals(engine.pregen())) {
                    try {
                        engine.choosePregen(pregen);
                    } catch (IllegalArgumentException e) {
                        send(ctx, new ServerMessage.Error(e.getMessage()));
                        return;
                    }
                    generation.incrementAndGet();
                    if (dm != null) {
                        dm.reset();
                    }
                    send(ctx, new ServerMessage.Scene(engine.scene()));
                }
                openScene(ctx);
            }

            // DESCEND AGAIN continues an extraction. Death returns to the title.
            case "restart" -> {
                if (sites == null) {
                    restartOn(ctx, null);
                } else {
                    // A generated site is laid out and dressed first, which is model calls: off
                    // the socket's thread. The client holds its ending page until the scene lands.
                    turns.submit(() -> {
                        dm.engine.Site next;
                        try {
                            next = sites.take();
                        } catch (dm.generate.SiteDresser.DressFailed e) {
                            log.error("could not dress the next site: {}", e.getMessage());
                            send(ctx, new ServerMessage.Error(
                                    "The next site could not be dressed. Try DESCEND AGAIN again."));
                            return;
                        }
                        restartOn(ctx, next);
                    });
                }
            }

            case "debugScene" -> send(ctx, new ServerMessage.Scene(engine.scene()));

            // Combat without a model in the path, for the same reason debugRoll exists.
            case "debugStartCombat" -> act(ctx, sink -> {
                sink.diffs(engine.ensureDebugHostiles());
                engine.combat().start(sink);
            });

            // Re-runs the opening past its once-per-session guard, for tuning it without a restart.
            case "debugOpen" -> {
                if (dm != null) {
                    submitTurn(ctx, sink -> dm.openScene(sink, true));
                }
            }

            // A real roll down the real path, with no model in it. Exists so the dice tray's
            // feel can be tuned in a tight loop, and so the client works without an API key.
            case "debugRoll" -> send(ctx, new ServerMessage.Roll(engine.rollCheck(
                    hero(),
                    Skill.valueOf(message.path("skill").asText("PERCEPTION")),
                    Difficulty.valueOf(message.path("difficulty").asText("MEDIUM")))));

            default -> throw new IllegalArgumentException("Unknown message type: " + type);
        }
    }

    /** The id links the logs. Each process measures elapsed time on its own monotonic clock. */
    private record Crossing(long id, String request, long started) {
        Crossing(JsonNode message) {
            this(message.path("crossingId").asLong(),
                    "travel".equals(message.path("type").asText()) ? "enter" : message.path("type").asText(),
                    System.nanoTime());
        }

        void sent(String destination) {
            log.info("CROSSING id={} request={} destination={} scene_sent_ms={}", id, request, destination,
                    (System.nanoTime() - started) / 1_000_000);
        }
    }

    /** Only a live board may reach the dungeon dispatcher. A finished delve can still be outdoors. */
    private boolean regional(WsContext ctx, JsonNode message, String type) {
        var current = engine.state().travel();
        if ("spoken".equals(type)) return current.isEmpty() || current.get().outdoors()
                || current.get().ending().isPresent();
        if (current.isEmpty()) {
            if (!"begin".equals(type)) throw new IllegalArgumentException("Choose a hero first.");
            expedition.begin(engine, message.path("pregen").asText(""));
            journey.onFoot(ctx, true, null, null);
            return true;
        }
        var t = current.get();
        if (t.ending().isPresent()) {
            if (!"restart".equals(type)) throw new IllegalArgumentException("The expedition is over.");
            resetNarrator();
            engine.returnToTitle();
            expedition.clear();
            send(ctx, new ServerMessage.RegionTitle());
            return true;
        }
        if ("begin".equals(type) || "restart".equals(type)) {
            throw new IllegalArgumentException("The party has already set out.");
        }
        if (!"travel".equals(type)) {
            if (t.outdoors()) throw new IllegalArgumentException("The party is on the road.");
            return false;
        }
        if (!t.outdoors()) throw new IllegalArgumentException("Finish the encounter or leave the site first.");
        var action = message.path("action").asText();
        var actor = message.path("actorId").asText();
        var place = message.path("place").asText("");
        if ("enter".equals(action)) {
            var crossing = new Crossing(message);
            journey.interrupt();
            resetNarrator();
            expedition.enter(engine, actor, Region.Place.valueOf(place), crossing.id());
            send(ctx, new ServerMessage.Scene(engine.scene()));
            crossing.sent(engine.room().roomId());
            openScene(ctx);
        } else {
            var response = engine.road().act(new Walk.Request(action, actor, message.path("cell").asInt(-1),
                    place, 0, 0, message.path("id").asInt()));
            if (response instanceof Walk.Preview preview) {
                send(ctx, new ServerMessage.Woodland(preview));
            } else if (engine.combat().isActive()) {
                showDestination(ctx);
            } else {
                journey.onFoot(ctx, false, response, null);
            }
        }
        return true;
    }

    private void resetNarrator() {
        generation.incrementAndGet();
        if (dm != null) dm.reset();
    }

    /** The same hand-off follows an exit, a final player hit or an enemy turn, even mid-camp. */
    private void showDestination(WsContext ctx) {
        showDestination(ctx, null);
    }

    private void showDestination(WsContext ctx, Crossing crossing) {
        journey.interrupt();
        resetNarrator();
        var travel = engine.state().travel().orElseThrow();
        if (travel.ending().isPresent()) {
            send(ctx, Expedition.report(engine));
            if (crossing != null) crossing.sent("ending");
        } else if (travel.outdoors()) {
            journey.onFoot(ctx, false, null, crossing);
        } else if (journey.openFight(ctx, crossing)) return;
        send(ctx, new ServerMessage.NarrationEnd());
        handOffAfterVoice(ctx);
    }

    /**
     * Collect the facts of one order (possibly both watches of a camp). Publish the walk
     * first. Only a fresh observation or a change of board overtakes the current words.
     * The monitor covers publication and replacement, never a provider call.
     */
    private final class JourneyVoice {
        private final List<Observation> collected = new ArrayList<>();
        private record Cue(WsContext ctx, List<Observation> observations) {}
        private Cue current;
        private Future<?> writing;
        private int covered;

        synchronized void collect(Observation observation) {
            collected.add(observation);
        }

        private Cue take(WsContext ctx) {
            var cue = new Cue(ctx, List.copyOf(collected));
            collected.clear();
            return cue;
        }

        synchronized void onFoot(WsContext ctx, boolean departure, Object response, Crossing crossing) {
            var picture = engine.road().picture(departure, response);
            if (!collected.isEmpty()) {
                interrupt();
                picture.put("newCue", true);
            }
            send(ctx, new ServerMessage.Woodland(picture));
            if (crossing != null) crossing.sent("vale");
            // Release the title click before queuing the reading. Travel never waits on speech.
            if (departure) send(ctx, new ServerMessage.NarrationEnd());
            if (collected.isEmpty()) return;
            var cue = take(ctx);
            current = cue;
            covered = 0;
            if (dm == null || cue.observations().stream().noneMatch(Observation::needsProse)) speak(cue);
            else writing = turns.submit(() -> speak(cue));
        }

        private void speak(Cue cue) {
            try {
                for (var observation : cue.observations()) {
                    if (Thread.currentThread().isInterrupted()) return;
                    engine.road().narrate(observation, line -> {
                        synchronized (this) {
                            // A cancelled provider can keep delivering tokens.
                            if (current != cue) return;
                            publish(cue.ctx(), line, false);
                            covered++;
                        }
                    });
                    synchronized (this) {
                        if (current != cue) return;
                    }
                }
                finish(cue, null);
            } catch (RuntimeException failure) {
                finish(cue, failure);
            }
        }

        private synchronized void finish(Cue cue, RuntimeException failure) {
            if (current != cue) return;
            current = null;
            writing = null;
            if (failure != null) {
                log.error("journey narration failed", failure);
                send(cue.ctx(), new ServerMessage.Error("The DM stumbled: " + failure.getMessage()));
            }
        }

        private void publish(WsContext ctx, NarrationSegment line, boolean journalOnly) {
            engine.log().append(Event.narration(line.speakerId(), line.text()));
            send(ctx, new ServerMessage.Journey(line, journalOnly));
        }

        synchronized void interrupt() {
            if (current == null) return;
            var old = current;
            cancel();
            // Every spoken segment covers one fact, including written readings. A
            // replacement can arrive while the provider is still finishing its reply.
            old.observations().stream().flatMap(o -> o.facts().stream()).skip(covered)
                    .forEach(text -> publish(old.ctx(), NarrationSegment.narrator(text), true));
        }

        private void cancel() {
            current = null;
            if (writing != null) writing.cancel(true);
            writing = null;
        }

        synchronized void disconnect(WsContext ctx) {
            if (current != null && current.ctx().sessionId().equals(ctx.sessionId())) {
                cancel();
            }
        }

        /** A hostile reaction belongs to the clearing's opening and keeps the initiative gate. */
        synchronized boolean openFight(WsContext ctx, Crossing crossing) {
            // An inspection can spend the watch that starts a fight. Save the card before
            // the board changes, even if the threat narration stalls or fails.
            for (var observation : collected) {
                if (observation.delivery() == Delivery.READING) {
                    engine.road().narrate(observation, line -> publish(ctx, line, true));
                }
            }
            collected.removeIf(o -> o.delivery() == Delivery.READING);
            send(ctx, new ServerMessage.Scene(engine.scene()));
            if (crossing != null) crossing.sent("clearing");
            if (collected.isEmpty()) return false;
            var cue = take(ctx);
            var sink = turnSink(ctx, null);
            var intro = new CombatIntroduction(engine.state(), (line, journalOnly) -> {
                if (sink.stale()) return;
                engine.log().append(Event.narration(line.speakerId(), line.text()));
                if (journalOnly) sink.journal(line);
                else sink.narration(line);
            });
            Runnable opening = () -> {
                try {
                    for (var observation : cue.observations()) {
                        engine.road().narrate(observation, intro);
                    }
                    intro.finish();
                } catch (RuntimeException failure) {
                    log.error("clearing narration failed", failure);
                    sink.error(failure);
                }
                sink.complete();
            };
            if (dm == null) opening.run();
            else turns.submit(opening);
            return true;
        }
    }

    private void enterExit(WsContext ctx, JsonNode message) {
        enterExit(message, msg -> send(ctx, msg), ctx);
    }

    private void enterExit(JsonNode message, Consumer<ServerMessage> deliver) {
        enterExit(message, deliver, null);
    }

    private void enterExit(JsonNode message, Consumer<ServerMessage> deliver, WsContext ctx) {
        var crossing = new Crossing(message);
        String fromName = engine.room().name();
        var visitedBefore = Set.copyOf(engine.state().visitedRoomIds());
        engine.crossExit(message.path("exitId").asText(""));
        if (expedition != null && engine.state().travel().flatMap(Travel::inside).isEmpty()) {
            showDestination(ctx, crossing);
            return;
        }
        // Doors stay live during arrival speech. An older completion must never
        // acknowledge the new room's initiative or drain its arrival directive.
        generation.incrementAndGet();
        deliver.accept(new ServerMessage.Scene(engine.scene()));
        crossing.sent(engine.room().roomId());
        if (engine.state().ending().isPresent()) {
            if (dm == null) {
                deliver.accept(new ServerMessage.NarrationEnd());
            } else {
                submitTurn(ctx, sink -> dm.narrateClose(closeFacts(List.of()), sink));
            }
            return;
        }
        if (dm != null) {
            dm.noteCrossing(fromName, engine.room().name(),
                    visitedBefore.contains(engine.room().roomId()));
            submitTurn(ctx, dm::narrateArrival);
        } else {
            // The client holds exploration from the moment a door is clicked, on the assumption
            // that arrival prose is coming. With no key configured one never does, and without
            // this the hold never lifts — same as the `begin` case.
            deliver.accept(new ServerMessage.NarrationEnd());
        }
    }

    /**
     * Runs one player action and then hands the fight to whoever is next.
     *
     * <p>The player's own consequences are sent synchronously — the click-to-move budget has no
     * room for a thread hop. What happens after them is {@link #handOff}'s problem.
     */
    private void act(WsContext ctx, Consumer<CombatSink> action) {
        var mine = new Beats(ctx);
        action.accept(mine);
        if (mine.changedBoard()) return;

        // The player's own swing is narrated only when it is worth stopping for. Every ordinary
        // hit would put combat on a five-second-per-click clock, and design doc §7's "dramatic
        // beats only" exists precisely to stop that.
        if (mine.dramatic) {
            narrate(ctx, mine.facts);
            handOff(ctx, List.of());
            return;
        }

        // A condition that wore off as the player ended their turn is told at the head of the
        // foe's turn, in order, rather than narrated alone: a second call would lose the lock to
        // the foe's and be dropped, and without the line "paralyzed, attack, paralyzed again"
        // reads as one paralysis (playtest 2026-12-15).
        var carried = mine.ended ? List.copyOf(mine.facts) : List.<String>of();
        if (!carried.isEmpty() && (!engine.combat().isActive() || engine.combat().isPlayerTurn())) {
            narrate(ctx, carried);
            return;
        }
        handOff(ctx, carried);
    }

    private void handOff(WsContext ctx) {
        handOff(ctx, List.of());
    }

    /**
     * The hand-off at the end of a DM turn, held until the client has finished saying it.
     *
     * <p>Even a one-sentence opening has to finish. Walking into a room that starts a fight
     * used to run the enemy's first turn, and offer
     * Shield against it, while the narrator was still describing the room (playtest 2026-12-17).
     * The client sends {@code spoken} once its voice reaches the turn's end and its combat
     * ceremony has started; that runs {@link #handOff}. The timer is only the backstop.
     */
    private void handOffAfterVoice(WsContext ctx) {
        if (!waitForVoice) {
            handOff(ctx);
            return;
        }
        if (!engine.combat().isActive() || engine.combat().isPlayerTurn()) {
            return;
        }
        int at = generation.get();
        Thread.ofVirtual().start(() -> {
            try {
                Thread.sleep(VOICE_WAIT_MS);
            } catch (InterruptedException e) {
                return;
            }
            if (generation.get() == at) {
                handOff(ctx);
            }
        });
    }

    /**
     * Gives the fight to whoever is next, when that is not the player.
     *
     * <p>Called from both the player-action path and the end of a DM turn. It used to live only
     * on the first of those, which meant a fight the DM started — rather than one the player
     * walked into — simply stopped if the creature won initiative: nothing on the server would
     * ever run its turn, and the player was left looking at a HUD waiting on a skeleton that had
     * no reason to move.
     *
     * <p>The turn goes to a virtual thread because it spends real seconds on pacing and must not
     * hold the socket while it does.
     */
    private void handOff(WsContext ctx, List<String> carried) {
        if (!engine.combat().isActive() || engine.combat().isPlayerTurn()) {
            return;
        }
        if (!automatic.compareAndSet(false, true)) {
            return;
        }

        // Read before the turn runs. Every combatant acts once per round, so a creature's
        // first turn is always in round 1 — but a turn that closes the round leaves the
        // counter reading 2 by the time it is over.
        int round = engine.combat().view().round();

        turns.submit(() -> {
            var theirs = new Beats(ctx);
            theirs.facts.addAll(carried);
            theirs.dramatic = !carried.isEmpty();
            try {
                prompting.set(theirs);
                setStances();
                engine.combat().runAutomaticTurns(theirs, this::pause);
            } catch (Exception e) {
                log.error("enemy turn failed", e);
                send(ctx, new ServerMessage.Error("The skeleton froze: " + e.getMessage()));
                return;
            } finally {
                prompting.remove();
                automatic.set(false);
            }

            if (theirs.changedBoard()) return;
            theirs.reportRetreats();
            // The enemy's whole turn as one call — move and swing together, never one call
            // each. The client is still animating it, which is the cover the prose model
            // needs, exactly as the dice cover an exploration turn.
            //
            // The short retreat line covers a first turn spent getting away. If anyone
            // attacked, the usual first-turn narration still runs. After that, only the beats
            // worth stopping for. Narrating every turn meant 226 characters of prose for a
            // swing that missed, every time — six straight misses became six paragraphs about
            // nothing happening, and a narrator filling silence is worse than the silence.
            if (theirs.dramatic || theirs.ended
                    || (round == 1 && (theirs.retreats.isEmpty() || theirs.attacked))) {
                narrate(ctx, theirs.facts);
            }
        });
    }

    /**
     * The stance call for the enemy round about to run (M5 spec §8), against a deadline. What is
     * played is recorded either way, the model's choice or the role defaults it missed, so a replay
     * never waits on a model. With no DM there is no call, and every monster plays its role.
     */
    private void setStances() {
        if (dm == null || !engine.combat().isActive()) {
            return;
        }
        var chosen = dm.chooseStances(STANCE_DEADLINE);
        engine.combat().setStances(chosen.orElse(List.of()), chosen.isPresent());
    }

    /** About 1.5 s (M5 spec §14 Q11): long enough for the tools model's median, tuned in play. */
    static final java.time.Duration STANCE_DEADLINE = java.time.Duration.ofMillis(
            Long.getLong("emberdelve.stanceDeadlineMs", 1500));

    private void openScene(WsContext ctx) {
        if (dm != null) {
            submitTurn(ctx, sink -> dm.openScene(sink, false));
        } else {
            // The client holds input until the opening ends, even on a keyless server.
            send(ctx, new ServerMessage.NarrationEnd());
        }
    }

    private void restartOn(WsContext ctx, dm.engine.Site next) {
        boolean continuing = engine.canDescend();
        resetNarrator();
        if (continuing) {
            engine.descend(next);
        } else {
            engine.restart(next);
        }
        log.info("delve {} on site {}", engine.state().delveNumber(), engine.rooms().seed());
        send(ctx, new ServerMessage.Scene(engine.scene()));
        if (continuing) {
            openScene(ctx);
        }
    }

    private void narrate(WsContext ctx, List<String> facts) {
        prefetchIfOver();
        if (dm == null) {
            return;
        }
        if (engine.state().ending().isPresent()) {
            submitTurn(ctx, sink -> dm.narrateClose(closeFacts(facts), sink));
            return;
        }
        if (facts.isEmpty()) {
            return;
        }
        submitTurn(ctx, sink -> dm.narrateCombat(facts, sink));
    }

    private List<String> closeFacts(List<String> facts) {
        var out = new java.util.ArrayList<>(facts);
        var report = engine.scene().ending();
        if (report != null) {
            out.add(switch (report.ending()) {
                case PARTY_LOST -> "The party has fallen.";
                case EXTRACTED_WITH_OBJECTIVE -> "The party left the site with the " + report.objectiveName() + ".";
                case EXTRACTED_WITHOUT -> "The party left the site.";
            });
        }
        return out;
    }

    /**
     * Sends what a combat action produced, in the order it produced it, and keeps the plain-language
     * facts for the narrator.
     *
     * <p>{@code dramatic} is decided structurally rather than by reading the sentences: a natural
     * 20 or 1, or something reaching zero hit points. Sniffing the prose for the word "critical"
     * would break the moment anyone reworded a beat.
     */
    private final class Beats implements CombatSink {

        private final WsContext ctx;
        private final Optional<Event.ClearingEntered> clearing = engine.state().travel().flatMap(Travel::clearing);
        private final Optional<dm.state.CombatRecord> before = engine.state().combat();
        private final List<String> facts = new java.util.ArrayList<>();
        private final List<String> retreats = new ArrayList<>();
        private boolean attacked;
        private boolean dramatic;
        private String promptId;

        Beats(WsContext ctx) {
            this.ctx = ctx;
        }

        boolean changedBoard() {
            if (expedition == null) return false;
            var t = engine.state().travel().orElseThrow();
            if (t.ending().isEmpty() && clearing.equals(t.clearing())) return false;
            showDestination(ctx);
            return true;
        }

        @Override
        public void diffs(List<Diff> diffs) {
            for (Diff diff : diffs) {
                if (diff instanceof Diff.StatChanged stat
                        && "hp".equals(stat.stat()) && stat.to() <= 0) {
                    dramatic = true;
                }
            }
            sendDiffs(ctx, diffs);
        }

        @Override
        public void roll(dm.model.RollResult result) {
            if (result.request().purpose() == RollPurpose.ATTACK) attacked = true;
            if (result.outcome() == Outcome.CRIT || result.outcome() == Outcome.CRIT_FAIL) {
                dramatic = true;
            }
            if (promptId != null && result.request().purpose() == RollPurpose.ATTACK) {
                send(ctx, new ServerMessage.ReactionResult(promptId, result));
                promptId = null;
            } else {
                send(ctx, new ServerMessage.Roll(result));
            }
        }

        @Override
        public void saves(List<dm.model.RollResult> results) {
            if (results.size() > 1) {
                send(ctx, new ServerMessage.SaveGroup(results));
            } else {
                CombatSink.super.saves(results);
            }
        }

        @Override
        public void beat(String fact) {
            facts.add(fact);
        }

        @Override
        public void retreat(String actorId, Stance action, String fact) {
            // FLEE without a usable door plays as FALL_BACK. Only announce a change
            // after a real move. Crossing a door always matters, even on a later turn.
            if (action == Stance.FALL_BACK && before.isPresent()
                    && before.get().stanceOf(actorId) == engine.combat().stanceOf(actorId)) return;
            retreats.add(fact);
        }

        void reportRetreats() {
            if (retreats.isEmpty()) return;
            retreats.forEach(this::say);
            send(ctx, new ServerMessage.NarrationEnd());
        }

        @Override
        public void clearingWon(String fact) {
            // showDestination will close the paragraph. The next scene must follow this
            // line on the wire even when a second fight opens during the same camp.
            say(fact);
            if (expedition == null) send(ctx, new ServerMessage.NarrationEnd());
        }

        private void say(String fact) {
            var line = NarrationSegment.narrator(fact);
            engine.log().append(Event.narration(line.speakerId(), fact));
            send(ctx, new ServerMessage.Narration(line));
        }

        @Override
        public void conditionLanded() {
            dramatic = true;
        }

        @Override
        public void slotSpent() {
            dramatic = true;
        }

        private boolean ended;

        @Override
        public void conditionEnded() {
            ended = true;
        }
    }

    private void inspectMarker(WsContext ctx, String markerId) {
        Marker marker;
        try {
            marker = engine.inspectMarker(markerId);
        } catch (IllegalArgumentException e) {
            send(ctx, new ServerMessage.Error(e.getMessage()));
            return;
        }
        if (dm == null) {
            return;
        }
        String actorId = hero();
        // Recall, not a turn: emberdelve-5md.
        submitTurn(ctx, sink -> dm.narrateMarker(actorId, marker, sink));
    }

    /** The hero's id: the first of the party, whichever pregen was picked (M5 phase 3a). */
    private String hero() {
        return engine.state().party().stream()
                .map(PartyMember::entityId)
                .findFirst()
                .orElse("fighter");
    }

    private void pause() {
        if (testOutbound != null) {
            return;
        }
        try {
            Thread.sleep(BEAT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void freeText(WsContext ctx, Crossing crossing, String actorId, String text) {
        if (dm == null) {
            send(ctx, new ServerMessage.Error(
                    "No DM configured. Set VENICE_API_KEY in .env and restart the server."));
            return;
        }
        if (text.isBlank()) {
            return;
        }
        // Same reason the engine refuses a move: a dead fighter has no turns left to take, and
        // a DM asked to narrate one would invent a living player to narrate it for.
        if (engine.state().find(actorId).filter(Entity::isAlive).isEmpty()) {
            send(ctx, new ServerMessage.Error("Roderick is dead. Descend again to start a new session."));
            return;
        }

        // Off the socket thread: this call streams for seconds.
        submitTurn(ctx, crossing, sink -> dm.handleFreeText(actorId, text, sink));
    }

    /** Capture the room before queuing the worker, even if it won't run until after a crossing. */
    private void submitTurn(WsContext ctx, Consumer<TurnSink> turn) {
        submitTurn(ctx, null, turn);
    }

    private void submitTurn(WsContext ctx, Crossing crossing, Consumer<TurnSink> turn) {
        var sink = turnSink(ctx, crossing);
        turns.submit(() -> {
            if (!sink.stale()) turn.accept(sink);
        });
    }

    /** Bumped by a restart or a click crossing. A typed crossing completes as part of its turn. */
    private final java.util.concurrent.atomic.AtomicInteger generation =
            new java.util.concurrent.atomic.AtomicInteger();

    /** Where a DM turn's narration, diffs and dice go. */
    private TurnSink turnSink(WsContext ctx, Crossing crossing) {
        int at = generation.get();
        return new TurnSink() {
            @Override
            public boolean stale() {
                return generation.get() != at;
            }

            @Override
            public void narration(dm.model.NarrationSegment segment) {
                if (stale()) {
                    return;
                }
                send(ctx, new ServerMessage.Narration(segment));
            }

            @Override
            public void journal(NarrationSegment segment) {
                if (!stale()) send(ctx, new ServerMessage.Narration(segment, true));
            }

            @Override
            public void diffs(List<Diff> diffs) {
                if (stale()) {
                    return;
                }
                sendDiffs(ctx, diffs);
            }

            @Override
            public void roll(dm.model.RollResult result) {
                if (stale()) {
                    return;
                }
                send(ctx, new ServerMessage.Roll(result));
            }

            @Override
            public void scene(dm.model.SceneState scene) {
                if (stale()) {
                    return;
                }
                send(ctx, new ServerMessage.Scene(scene));
                if (crossing != null) crossing.sent(scene.roomId());
            }

            @Override
            public void complete() {
                if (stale()) {
                    return;
                }
                send(ctx, new ServerMessage.NarrationEnd());
                // A DM turn can start a fight, and whatever it started the fight against may go
                // first. This is the only place that would ever notice.
                handOffAfterVoice(ctx);
            }

            @Override
            public void leftSite() {
                if (!stale()) showDestination(ctx, crossing);
            }

            @Override
            public void error(Throwable error) {
                if (stale()) {
                    return;
                }
                send(ctx, new ServerMessage.Error("The DM stumbled: " + error.getMessage()));
            }
        };
    }

    private void sendDiffs(WsContext ctx, List<Diff> diffs) {
        if (expedition != null) {
            diffs = diffs.stream().filter(d -> !(d instanceof Diff.DelveEnded)).toList();
        }
        if (diffs.isEmpty()) {
            return;
        }
        send(ctx, new ServerMessage.Diffs(diffs));
    }

    private void send(WsContext ctx, ServerMessage message) {
        if (testOutbound != null) {
            testOutbound.accept(message);
            return;
        }
        try {
            ctx.send(Json.MAPPER.writeValueAsString(message));
        } catch (Exception e) {
            // Covers send failures too — a turn that outlives its socket lands here.
            log.error("could not deliver {} to client", message.getClass().getSimpleName(), e);
        }
    }
}
