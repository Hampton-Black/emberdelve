package dm.engine;

import dm.ai.BeatRenderer;
import dm.content.ContentLoader;
import dm.content.Dressings;
import dm.content.EntityDefinition;
import dm.content.RoomDefinition;
import dm.generate.WhiteMarks;
import dm.model.LightingPreset;
import dm.model.ClockId;
import dm.model.Consumable;
import dm.model.ConsequenceId;
import dm.model.Disposition;
import dm.model.Diff;
import dm.model.Directive;
import dm.model.DirectiveRail;
import dm.model.Ending;
import dm.model.EndingReport;
import dm.model.Entity;
import dm.model.Event;
import dm.model.Exit;
import dm.model.MarkerTag;
import dm.model.Mode;
import dm.model.ObjectiveFate;
import dm.model.Objective;
import dm.model.PartyLight;
import dm.model.Appearances;
import dm.model.Prop;
import dm.model.RollRequest;
import dm.model.RollResult;
import dm.model.Skill;
import dm.model.Difficulty;
import dm.model.RoomView;
import dm.model.SceneState;
import dm.model.Square;
import dm.model.WallSegment;
import dm.region.RegionGenerator;
import dm.region.Region;
import dm.model.RegionEnding;
import dm.woodland.WatchLoop;
import dm.state.EventLog;
import dm.state.WorldState;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Authoritative state. Applies actions and emits diffs; the client renders what it is told
 * and computes nothing (invariant #1).
 */
public final class GameEngine {

    private final ContentLoader content;
    private final EventLog log;
    private final DiceRoller dice;
    private Rooms rooms;
    /** The site call's words, recorded as {@code SiteDressed} at start. None for the authored site. */
    private java.util.Optional<dm.generate.SiteDressing> siteDressing = java.util.Optional.empty();
    private final CombatEngine combat;
    private final WatchLoop road = new WatchLoop(this);
    private final ClockDraw draw;
    private final NameDraw names;
    /**
     * Where a room's words come from the first time it is recorded. The content files for the
     * authored site; the recorded {@code RoomDressed} events on replay; the dress pass's output
     * for a generated site (M1 spec §8d).
     */
    private java.util.function.Function<RoomDefinition, dm.generate.Dressing> dresser =
            Dressings::of;
    private final DirectiveRail directives;
    private List<Diff> pendingDiffs = List.of();

    public GameEngine(ContentLoader content, EventLog log, DiceRoller dice) {
        this(content, log, dice, Rooms.authored(content, "crypt"), ClockDraw.random());
    }

    public GameEngine(ContentLoader content, EventLog log, DiceRoller dice, RoomDefinition room) {
        this(content, log, dice, Rooms.of(room), ClockDraw.random());
    }

    public GameEngine(ContentLoader content, EventLog log, DiceRoller dice, Rooms rooms) {
        this(content, log, dice, rooms, ClockDraw.random());
    }

    public GameEngine(ContentLoader content, EventLog log, DiceRoller dice, Rooms rooms,
                      ClockDraw draw) {
        this(content, log, dice, rooms, draw, NameDraw.random());
    }

    public GameEngine(ContentLoader content, EventLog log, DiceRoller dice, Rooms rooms,
                      ClockDraw draw, NameDraw names) {
        this.content = content;
        this.names = names;
        this.log = log;
        this.dice = dice;
        this.rooms = rooms;
        this.draw = draw;
        this.combat = new CombatEngine(log, dice, this::room, this::onFightStart,
                this::canRest, this::withCanRestIfChanged, this::endingReport, road::wonFight);
        this.combat.fleeHook(new FleeHook() {
            @Override
            public boolean leadsSomewhere(dm.model.Exit exit) {
                return GameEngine.this.rooms.has(exit.toRoomId());
            }

            @Override
            public void fled(String entityId, dm.model.Exit exit, CombatSink sink) {
                monsterFled(entityId, exit, sink);
            }
        });
        this.directives = new DirectiveRail(() -> this.combat.isActive());
    }

    /**
     * Keep every doorway and its landing free for the next crossing. Pick the nearest
     * unoccupied floor square, breaking ties in reading order.
     */
    private void monsterFled(String entityId, Exit exit, CombatSink sink) {
        var destination = rooms.structure(exit.toRoomId());
        var landing = landingIn(destination);
        var reserved = new LinkedHashSet<Square>();
        reserved.add(landing);
        for (var door : destination.exits()) {
            reserved.add(door.square());
            reserved.add(door.inward(destination.width(), destination.height()));
        }
        state().living().stream().filter(e -> e.roomId().equals(destination.roomId()))
                .forEach(e -> reserved.add(new Square(e.x(), e.y())));
        var taken = state().takenIn(destination.roomId());
        Square arrival = null;
        int best = Integer.MAX_VALUE;
        for (int y = 0; y < destination.height(); y++) {
            for (int x = 0; x < destination.width(); x++) {
                var at = new Square(x, y);
                int distance = Math.max(Math.abs(x - landing.x()), Math.abs(y - landing.y()));
                if (distance < best && !reserved.contains(at) && !obstructs(destination, taken, x, y)) {
                    arrival = at;
                    best = distance;
                }
            }
        }
        if (arrival == null) {
            throw new IllegalStateException("No free floor beyond " + exit.id());
        }
        log.append(new Event.Fled(Instant.now(), entityId, exit.id(), exit.toRoomId(),
                arrival.x(), arrival.y()));
        sink.diffs(tickClock(ClockId.ALERT));
    }

    private Square landingIn(RoomDefinition destination) {
        return destination.exits().stream()
                .filter(e -> e.toRoomId().equals(state().roomId()))
                .findFirst()
                .map(back -> back.inward(destination.width(), destination.height()))
                .orElseGet(() -> {
                    var at = destination.startPositions().party().getFirst();
                    return new Square(at.x(), at.y());
                });
    }

    public DirectiveRail directives() {
        return directives;
    }

    /**
     * Play this site from the next {@link #start()}: its rooms, its words, and its site dressing.
     * The live path's way into a generated site, and DESCEND AGAIN's way into a fresh one.
     */
    public void useSite(Site site) {
        state().region().ifPresent(r -> r.verifyLayout(site.rooms()));
        this.rooms = site.rooms();
        this.dresser = site.dresser();
        this.siteDressing = site.dressing();
    }

    /** The site call's words, as the log records them. Empty for the authored site. */
    public java.util.Optional<dm.generate.SiteDressing> siteDressing() {
        return log.delveEvents().stream()
                .filter(Event.SiteDressed.class::isInstance)
                .map(Event.SiteDressed.class::cast)
                .map(e -> new dm.generate.SiteDressing(e.name(), e.premise(), e.whyTheReliquary()))
                .findFirst();
    }

    /** Replace where rooms' words come from. Set before {@link #start()}. */
    public void dressWith(java.util.function.Function<RoomDefinition, dm.generate.Dressing> source) {
        this.dresser = source;
    }

    /**
     * Spend a torch: LIGHT returns to empty. Signs fire on crossing upward only, so this
     * must not announce a threshold on the way down. Hook for emberdelve-4h9.2 / 4h9.12.
     */
    public List<Diff> resetLight() {
        var before = partyLight();
        log.append(new Event.ClockTicked(Instant.now(), ClockId.LIGHT, 0));
        var after = partyLight();
        if (after == before) {
            return List.of();
        }
        return List.of(new Diff.PartyLightChanged(after));
    }

    /** Hook for emberdelve-4h9.11: a rest ticks both clocks. */
    public List<Diff> restTick() {
        var diffs = new ArrayList<Diff>();
        diffs.addAll(tickClock(ClockId.LIGHT));
        diffs.addAll(tickClock(ClockId.ALERT));
        return diffs;
    }

    /** Advance one clock one segment. Rest, crossings and a natural 1 all come through here. */
    public List<Diff> tickClock(ClockId id) {
        return tickClock(id, false);
    }

    private List<Diff> tickClock(ClockId id, boolean startingFight) {
        var clock = state().clock(id);
        int previous = clock.filled();
        if (id != ClockId.ALERT && previous >= clock.segments()) {
            return List.of();
        }
        boolean torchBefore = id == ClockId.LIGHT && canSpendTorch();
        var lightBefore = id == ClockId.LIGHT ? partyLight() : null;
        int next = Math.min(previous + 1, clock.segments());
        log.append(new Event.ClockTicked(Instant.now(), id, next));
        var diffs = new ArrayList<Diff>();
        var signs = ClockTables.signs(id);
        for (int segment = previous + 1; segment <= next && segment < clock.segments(); segment++) {
            var sign = signs.get(segment);
            if (sign != null) {
                fire(id, sign);
            }
        }
        if (next >= clock.segments()) {
            diffs.addAll(fireFill(id, startingFight));
        }
        if (id == ClockId.LIGHT && canSpendTorch() != torchBefore) {
            diffs.add(consumablesDiff());
        }
        if (id == ClockId.LIGHT) {
            var lightAfter = partyLight();
            if (lightAfter != lightBefore) {
                diffs.add(new Diff.PartyLightChanged(lightAfter));
            }
        }
        return diffs;
    }

    public List<Diff> takePendingDiffs() {
        var diffs = pendingDiffs;
        pendingDiffs = List.of();
        return diffs;
    }

    private void onFightStart(CombatSink sink) {
        if (state().travel().flatMap(t -> t.clearing()).isPresent()) return;
        // An arrival on this tick is included in the initiative roll already under way.
        sink.diffs(tickClock(ClockId.ALERT, true));
    }

    private List<Diff> fireFill(ClockId id, boolean startingFight) {
        var diffs = new ArrayList<Diff>();
        if (id == ClockId.WATCH) {
            // The abbey reads the filled clock when the party enters it, never in the fold.
            fire(id, ConsequenceId.ABBEY_STIRS);
            return diffs;
        }
        if (id == ClockId.LIGHT) {
            // The torch clock owns the party's light and nothing else: the room's fires are ALERT's
            // (emberdelve-ujz). The clause says what is still burning, so a dead torch under lit
            // sconces never reads as pitch dark (emberdelve-4f9's original complaint).
            fire(id, ClockTables.LIGHT_FILL);
            diffs.addAll(tickClock(ClockId.ALERT));
            return diffs;
        }
        var options = alertFillOptions();
        var drawn = options.isEmpty()
                ? ConsequenceId.IT_PASSES_BY
                : draw.pick(options);
        log.append(new Event.ConsequenceFired(Instant.now(), id, drawn));
        diffs.addAll(moveFires());
        switch (drawn) {
            case SOMETHING_WANDERS_IN, PATROL_ARRIVES -> {
                if (drawn == ConsequenceId.SOMETHING_WANDERS_IN) {
                    var clause = ClockTables.clause(drawn);
                    if (!clause.isBlank()) {
                        directives.latch(Directive.aboutRoom(state().roomId(), clause));
                    }
                }
                diffs.addAll(spawnTorchbearerHere());
            }
            case DRAWN_BY_THE_NOISE -> {
                boolean canRestBefore = canRest();
                var hostile = hostileElsewhere().orElseThrow();
                var at = defaultSkeletonSpawn();
                if (!squareFree(at.x(), at.y())) {
                    at = openSquare();
                }
                log.append(new Event.EntityMoved(Instant.now(), hostile.id(),
                        hostile.x(), hostile.y(), at.x(), at.y(), 0));
                diffs.add(new Diff.EntityAdded(state().find(hostile.id()).orElseThrow().toView()));
                addCanRestIfChanged(diffs, canRestBefore);
            }
            default -> { return diffs; }
        }
        if (!startingFight) {
            var buffer = new CombatSink.Buffer();
            if (combat.isActive()) {
                combat.joinReinforcements(buffer);
            } else {
                combat.start(buffer);
            }
            diffs.addAll(buffer.collectedDiffs());
        }
        return diffs;
    }

    private List<ConsequenceId> alertFillOptions() {
        var options = new ArrayList<>(ClockTables.ALERT_FILL);
        // Brute+2 is never designed; ALERT fattens a fight up to three living hostiles. Spec §14.
        if (livingHostilesHere() >= 3) {
            options.remove(ConsequenceId.PATROL_ARRIVES);
            options.remove(ConsequenceId.SOMETHING_WANDERS_IN);
        }
        if (hostileElsewhere().isEmpty()) {
            options.remove(ConsequenceId.DRAWN_BY_THE_NOISE);
        }
        if (options.isEmpty()) {
            options.add(ConsequenceId.IT_PASSES_BY);
        }
        return options;
    }

    private Optional<Entity> hostileElsewhere() {
        return state().living().stream()
                .filter(e -> !e.isPlayerControlled())
                .filter(e -> !e.roomId().equals(state().roomId()))
                // A creature that just fled cannot answer its own alarm.
                .filter(e -> state().combat().stream().flatMap(c -> c.order().stream())
                        .noneMatch(c -> c.entityId().equals(e.id())))
                .findFirst();
    }

    /**
     * What ALERT brings in carries its own light: a handheld torch on the token. A torch moving
     * through a dark room means the site is awake (emberdelve-ujz).
     */
    private List<Diff> spawnTorchbearerHere() {
        var at = defaultSkeletonSpawn();
        if (!squareFree(at.x(), at.y())) {
            at = openSquare();
        }
        return spawnHostile(torchbearerKind(), at.x(), at.y(), true);
    }

    /**
     * Who ALERT sends: a skeleton where the site's dead walk, a goblin in a goblin warren or a beast
     * lair (beasts carry no torch; goblins keep them). The authored five are undead.
     */
    private String torchbearerKind() {
        boolean undead = false;
        boolean goblins = false;
        for (var room : rooms.all()) {
            for (var o : room.occupants()) {
                switch (o.kind()) {
                    case "skeleton", "zombie" -> undead = true;
                    case "goblin", "hobgoblin", "wolf", "bat", "rat" -> goblins = true;
                    default -> { }
                }
            }
        }
        return goblins && !undead ? "goblin" : "skeleton";
    }

    /**
     * ALERT puts the room's wall torches out. Fires only ever go dark: a fires object's
     * {@code to} is {@code DARK} ({@code SiteRules} checks it), and the engine applies nothing
     * else, so no ALERT move can make a room brighter (emberdelve-ujz, M1 spec §16).
     */
    private List<Diff> moveFires() {
        var structure = rooms.structure(state().roomId());
        if (structure.fires() == null || structure.fires().to() != LightingPreset.DARK) {
            return List.of();
        }
        var diffs = setLighting(structure, LightingPreset.DARK);
        var moved = structure.fires().moved();
        if (!diffs.isEmpty() && moved != null && !moved.isBlank()) {
            directives.latch(Directive.aboutRoom(structure.roomId(), moved));
        }
        return diffs;
    }

    private List<Diff> setLighting(RoomDefinition structure, LightingPreset to) {
        var from = state().lightingIn(structure.roomId()).orElse(structure.lighting());
        if (from == to) {
            return List.of();
        }
        log.append(new Event.RoomLightingChanged(Instant.now(), structure.roomId(), from, to));
        return List.of(new Diff.RoomLightingChanged(structure.roomId(), to));
    }

    private void fire(ClockId clock, ConsequenceId id) {
        log.append(new Event.ConsequenceFired(Instant.now(), clock, id));
        var clause = id == ConsequenceId.LIGHT_OUT
                ? ClockTables.lightOutClause(state().consumableCount(Consumable.TORCH),
                        stillBurning())
                : ClockTables.clause(id);
        if (!clause.isBlank()) {
            directives.latch(Directive.aboutParty(clause));
        }
    }

    /**
     * What the room is still lit by when the party's torch dies, or null when nothing is. The
     * fires object's current sentence where there is one, else the room's preset.
     */
    private String stillBurning() {
        var structure = rooms.structure(state().roomId());
        var now = state().lightingIn(structure.roomId()).orElse(structure.lighting());
        if (now == LightingPreset.DARK) {
            return null;
        }
        if (structure.fires() != null && structure.fires().lit() != null
                && !structure.fires().lit().isBlank()) {
            return structure.fires().lit();
        }
        return ClockTables.roomLight(now);
    }

    /** Folded from LIGHT filled. Never stored. Spec §7a. */
    private PartyLight partyLight() {
        return PartyLight.of(state().clock(ClockId.LIGHT).filled());
    }

    /** The log. The only way anything in this engine writes. */
    public EventLog log() {
        return log;
    }

    /** The world as it stands. A value — hold it for as long as you need one answer. */
    public WorldState state() {
        return log.state();
    }

    /** Phase 1A keeps the existing dungeon entry while recording the surrounding region. */
    public void startInRegion() {
        if (state().travel().isPresent()) throw new IllegalStateException("The party has already set out.");
        var region = new RegionGenerator(content).generate(rooms);
        log.append(new Event.RegionLaidOut(Instant.now(), region));
        start();
    }

    /** Spawn and provision the party once, at the start of the session. */
    public void start() {
        if (state().travel().isPresent()) throw new IllegalStateException("The party has already set out.");
        var entrance = enterSite();
        provision(entrance.roomId(), entrance.startPositions().party());
    }

    public WatchLoop road() {
        return road;
    }

    /** One temporary board. No site crossing, dressing, clock ticks or new supplies. */
    public void enterClearing(Event.ClearingEntered entry) {
        if (!state().travel().orElseThrow().outdoors()) {
            throw new IllegalStateException("A road fight needs a party on the road.");
        }
        rooms = Rooms.of(entry.clearing().room());
        log.append(entry);
        combat.start(new CombatSink.Buffer());
    }

    /** The same pregens and supplies, with the first landing in the Vale instead of a room. */
    public void startOnRoad() {
        if (state().region().isEmpty() || !state().party().isEmpty()) {
            throw new IllegalStateException("The party must set out once, after the survey.");
        }
        provision("road", List.of(new RoomDefinition.Point(0, 0)));
    }

    private void provision(String roomId, List<RoomDefinition.Point> starts) {
        var hero = content.entity(pregen);
        var members = new ArrayList<Entity>();
        for (int i = 0; i < starts.size(); i++) {
            var at = starts.get(i);
            String id = starts.size() == 1 ? hero.id() : hero.id() + "-" + i;
            members.add(hero.spawn(id, roomId, at.x(), at.y()));
        }
        log.append(new Event.PartySpawned(Instant.now(), List.copyOf(members)));
        log.append(new Event.ConsumablesGranted(Instant.now(), WorldState.STARTING_CONSUMABLES));
        log.append(new Event.ModeEntered(Instant.now(), Mode.EXPLORATION));
    }

    /** Check before waiting for room descriptions and again when the party crosses. */
    public void requireEntrance(String actorId, Region.Place place) {
        var travel = state().travel().orElseThrow();
        if (!travel.atEntrance(place) || !travel.walk().party().contains(new dm.model.PartyMember(actorId))
                || !state().find(actorId).orElseThrow().isAlive()) {
            throw new IllegalArgumentException("The party cannot enter this site here.");
        }
    }

    /** Only the discovered entrance underfoot can start a regional delve. */
    public void enterFromRoad(String actorId, Region.Place place, Site site) {
        requireEntrance(actorId, place);
        var travel = state().travel().orElseThrow();
        var surveyed = state().region().orElseThrow().site(place);
        if (surveyed.seed() != site.rooms().seed()) {
            throw new IllegalArgumentException("The party cannot enter this site here.");
        }
        useSite(site);
        log.append(new Event.SiteChosen(Instant.now(), actorId, place));
        enterSite();
        // WATCH never ticks ALERT from within a consequence. Arrival owns these ticks (ADR-0012).
        var watch = state().clock(ClockId.WATCH);
        if (place == Region.Place.DROWNED_ABBEY && watch.filled() == watch.segments()) {
            tickClock(ClockId.ALERT);
            if (!travel.completed().contains(Region.Place.ANCIENT_PRISON)) {
                tickClock(ClockId.ALERT);
            }
        }
        log.append(new Event.ModeEntered(Instant.now(), Mode.EXPLORATION));
    }

    public boolean canDescend() {
        return state().travel().isEmpty() && state().ending().filter(e -> e != Ending.PARTY_LOST).isPresent();
    }

    /** Continue after extraction. Authored play repeats the same layout. */
    public void descend(Site next) {
        if (!canDescend()) {
            throw new IllegalStateException("Only an extracted party can enter another site.");
        }
        if (next != null) {
            useSite(next);
        }
        enterSite();
        log.append(new Event.ModeEntered(Instant.now(), Mode.EXPLORATION));
    }

    private RoomDefinition enterSite() {
        var entrance = rooms.first();
        var landings = entrance.startPositions().party().stream()
                .map(at -> new Square(at.x(), at.y())).toList();
        if (landings.size() < state().party().size()) {
            throw new IllegalStateException("The entrance cannot accommodate the party.");
        }
        pendingDiffs = List.of();
        directives.clear();
        log.append(new Event.SiteLaidOut(Instant.now(), rooms.seed(), rooms.structureOnly()));
        log.append(new Event.SiteEntered(Instant.now(), entrance.roomId(), landings));
        siteDressing.ifPresent(d -> log.append(new Event.SiteDressed(Instant.now(), d.name(),
                d.premise(), d.whyTheReliquary())));
        recordDressing(entrance.roomId());
        return entrance;
    }

    /**
     * Write down what a room looks like, the first time anyone stands in it.
     *
     * <p>Authored rooms go through this exactly as generated ones will — spec §5b. The prose is
     * already on disk, so the event is redundant today and is the point: it means the fold, the
     * compose and the replay of a dressed room are all exercised now, with no model in the path,
     * rather than for the first time in the generator plan.
     */
    private void recordDressing(String roomId) {
        if (state().dressingOf(roomId).isPresent()) {
            return;
        }
        log.append(new Event.RoomDressed(Instant.now(), roomId,
                dresser.apply(rooms.structure(roomId))));
    }

    /**
     * Wipe the session and lay the room out again.
     *
     * <p>Not save/load, which §12 rules out — there is nothing to load. It is the same thing
     * restarting the process does, reached without restarting the process, which matters because
     * the skeleton is genuinely dangerous and a playtest that ends in death should not also end in
     * a terminal.
     */
    public void restart() {
        restart(null);
    }

    /** Between expeditions there is no party until the player chooses a hero. */
    public void returnToTitle() {
        if (state().travel().flatMap(t -> t.ending()).isEmpty()) {
            throw new IllegalStateException("The expedition is still under way.");
        }
        combat.reset();
        directives.clear();
        log.clear();
    }

    /**
     * The pregenerated heroes a delve can start with (M5 spec §3 item 13, §16a phase 3a): content
     * ids, each a level 3 build transcribed from SRD 5.2.1: two martial classes from 3a, two
     * casters from 3b.
     */
    public static final List<String> PREGENS = List.of("fighter", "rogue", "cleric", "wizard");

    private String pregen = "fighter";

    public String pregen() {
        return pregen;
    }

    /**
     * The hero picked on the title screen. Lays the same site out again with that hero in it, so
     * nothing has happened yet that a different hero would have done differently. A pick of the
     * hero already standing there changes nothing.
     */
    public void choosePregen(String id) {
        if (!PREGENS.contains(id)) {
            throw new IllegalArgumentException("No pregen '" + id + "'; one of " + PREGENS);
        }
        if (id.equals(pregen)) {
            return;
        }
        if (state().travel().isPresent() || state().delveNumber() > 1) {
            throw new IllegalArgumentException("The party has already set out.");
        }
        pregen = id;
        restartSession();
    }

    /** Replay: the recorded party names the hero, so the next {@link #start} spawns that one. */
    public void usePregen(String id) {
        if (!PREGENS.contains(id)) {
            throw new IllegalArgumentException("No pregen '" + id + "'; one of " + PREGENS);
        }
        pregen = id;
    }

    /**
     * Start a fresh session after a loss. Null keeps the current layout.
     * An extracted party continues with {@link #descend} instead.
     */
    public void restart(Site next) {
        if (next != null) {
            useSite(next);
        }
        // A new session returns to the title. An unnamed begin keeps this default.
        pregen = "fighter";
        restartSession();
    }

    private void restartSession() {
        combat.reset();
        var previousRegion = state().region();
        Event.SessionStarted header = log.events().stream()
                .filter(Event.SessionStarted.class::isInstance)
                .map(Event.SessionStarted.class::cast)
                .findFirst()
                .orElse(null);
        log.clear();
        if (header != null) {
            log.append(new Event.SessionStarted(Instant.now(), header.schemaVersion(),
                    rooms.seed(), header.toolModel(), header.proseModel()));
        }
        if (previousRegion.isPresent() && previousRegion.get().seed() != rooms.seed()) {
            startInRegion();
        } else {
            previousRegion.ifPresent(r -> log.append(new Event.RegionLaidOut(Instant.now(), r)));
            start();
        }
    }

    /**
     * The content files, for anything that needs what an entity <em>is</em> rather than where it
     * stands — the narrator needs to know the fighter carries a longsword, and {@link Entity}
     * deliberately carries only what the rules use.
     */
    public ContentLoader content() {
        return content;
    }

    /** The room the party is standing in, structure and dressing composed. */
    public RoomDefinition room() {
        return room(state().roomId());
    }

    /**
     * Any room, dressed with whatever the log is holding for it.
     *
     * <p>Composed on read rather than cached. Spec §5b: a cache would not survive
     * {@code restart()} and could not be rebuilt by a replay that has no model.
     */
    public RoomDefinition room(String roomId) {
        var structure = rooms.structure(roomId);
        return state().dressingOf(roomId)
                .map(dressing -> Dressings.applyTo(structure, dressing))
                .orElse(structure);
    }

    public Rooms rooms() {
        return rooms;
    }

    public DiceRoller dice() {
        return dice;
    }

    public CombatEngine combat() {
        return combat;
    }

    /**
     * The scene as the client is allowed to see it: hidden props are omitted entirely until
     * revealed, so a curious player cannot read the secrets out of a websocket frame.
     */
    public SceneState scene() {
        var here = room();
        var visible = visiblePropsOf(here, state().revealedHere());

        var entities = state().entitiesHere().stream()
                .sorted(java.util.Comparator.comparing(Entity::id))
                .map(e -> e.toView(combat.acOf(e)))
                .toList();

        // Off the visible list, not off here.isObstructed(): that consults hidden props too, and
        // a red square over a secret is a worse bug than no hint at all.
        var blocked = visible.stream()
                .filter(p -> p.type().blocksMovement())
                .map(p -> new Square(p.x(), p.y()))
                .toList();

        var known = knownRoomIds(here);
        var roomViews = known.stream().map(this::roomView).toList();

        return new SceneState(state().delveNumber(), state().loot(), here.roomId(), rooms.backdrop(),
                roomViews, entities, blocked,
                state().mode(), combat.view(), state().consumableCount(Consumable.POTION),
                state().consumableCount(Consumable.TORCH),
                state().consumableCount(Consumable.ROPE), canSpendTorch(), canRest(),
                partyLight(), state().holdingObjective(), Objective.of(rooms.all()).label,
                state().ending().isPresent() ? endingReport() : null,
                state().markersHere().stream().map(dm.model.Marker::toView).toList());
    }

    /**
     * Sentence parts and ledger for the current ending. Folded from the log; never a second
     * write path. Spec §9, §10.
     */
    EndingReport endingReport() {
        var ending = state().ending().orElseThrow();
        var names = state().party().stream()
                .map(member -> state().find(member.entityId()))
                .flatMap(Optional::stream)
                .map(Entity::name)
                .toList();
        int potionsUsed = 0;
        int torchesUsed = 0;
        int fights = 0;
        int lootTaken = 0;
        int potionsFound = 0;
        int torchesFound = 0;
        for (var event : log.delveEvents()) {
            switch (event) {
                case Event.ItemUsed used when used.item() == Consumable.POTION -> potionsUsed++;
                case Event.ItemUsed used when used.item() == Consumable.TORCH -> torchesUsed++;
                case Event.CombatStarted ignored -> fights++;
                case Event.PropTaken ignored -> lootTaken++;
                case Event.EquipmentRecovered e -> {
                    potionsFound += e.potions();
                    torchesFound += e.torches();
                }
                default -> { }
            }
        }
        // A recovered cache was not part of what the party brought in.
        int potionsBrought = state().consumableCount(Consumable.POTION) + potionsUsed - potionsFound;
        int torchesBrought = state().consumableCount(Consumable.TORCH) + torchesUsed - torchesFound;
        // Every takeable but the objective: the hoard's prize and each alcove's cache.
        int lootInSite = (int) rooms.all().stream()
                .flatMap(r -> r.props().stream())
                .filter(p -> p.actions().contains("take"))
                .filter(p -> !Objective.isObjective(p.id()))
                .count();
        String hurt = null;
        if (ending != Ending.PARTY_LOST) {
            hurt = state().party().stream()
                    .map(member -> state().find(member.entityId()))
                    .flatMap(Optional::stream)
                    .filter(Entity::isAlive)
                    .findFirst()
                    .map(BeatRenderer::condition)
                    .orElse(null);
        }
        var fate = switch (ending) {
            case EXTRACTED_WITH_OBJECTIVE -> ObjectiveFate.CARRIED_OUT;
            case EXTRACTED_WITHOUT -> ObjectiveFate.LEFT_WHERE_IT_LAY;
            case PARTY_LOST -> state().holdingObjective()
                    ? ObjectiveFate.FELL_WITH_HIM
                    : ObjectiveFate.LEFT_WHERE_IT_LAY;
        };
        return new EndingReport(ending, names, room().name(), Objective.of(rooms.all()).label,
                state().visitedRoomIds().size(), rooms.size(),
                potionsUsed, potionsBrought, torchesUsed, torchesBrought, fights, fate, hurt,
                lootTaken, lootInSite);
    }

    /**
     * Take a takeable prop. The click and {@code take_prop} both come through here.
     * Spec §4c, §8f.
     */
    public List<Diff> takeProp(String propId) {
        requireOpen();
        if (combat.isActive()) {
            throw new IllegalArgumentException("You cannot take that in the middle of a fight.");
        }
        var definition = room().prop(propId);
        var prop = definition.toProp();
        if (prop.hidden() && !state().revealedHere().contains(propId)) {
            throw new IllegalArgumentException("'" + propId + "' is not visible");
        }
        if (!prop.actions().contains("take")) {
            throw new IllegalArgumentException("'" + propId + "' cannot be taken");
        }
        if (state().takenHere().contains(propId)) {
            throw new IllegalArgumentException("'" + propId + "' has already been taken");
        }
        boolean objective = Objective.isObjective(propId);
        var diffs = new ArrayList<Diff>();
        if (objective) {
            log.append(new Event.ObjectiveTaken(Instant.now(), state().roomId(), propId));
            if (Objective.EQUIPMENT.id.equals(propId)) {
                log.append(new Event.EquipmentRecovered(Instant.now(), Region.Share.MAIN, 2, 2));
                diffs.add(consumablesDiff());
            }
            if (state().travel().flatMap(t -> t.inside()).orElse(null) == Region.Place.DROWNED_ABBEY) {
                var hint = new Event.RelicHint(Instant.now(),
                        "As you lift the reliquary, three knocks sound beneath the stone. Then silence.");
                log.append(hint);
                road.announce(hint.observation());
            }
        } else {
            log.append(new Event.PropTaken(Instant.now(), state().roomId(), propId));
        }
        directives.latch(Directive.aboutRoom(state().roomId(),
                ClockTables.taken(definition.description(), objective)));
        diffs.add(new Diff.PropRemoved(propId, state().holdingObjective(),
                state().loot(), scene().blocked()));
        return List.copyOf(diffs);
    }

    /** Exploration-only; no living hostile in this room. Spec §5b. */
    public boolean canRest() {
        if (combat.isActive() || state().travel().filter(t -> t.inside().isEmpty()).isPresent()) {
            return false;
        }
        return state().entitiesHere().stream()
                .noneMatch(e -> e.isAlive() && !e.isPlayerControlled());
    }

    private List<Diff> withCanRestIfChanged(List<Diff> diffs, boolean canRestBefore) {
        if (canRest() == canRestBefore) {
            return diffs;
        }
        var out = new ArrayList<>(diffs);
        out.add(new Diff.CanRestChanged(canRest()));
        return out;
    }

    private void addCanRestIfChanged(List<Diff> diffs, boolean canRestBefore) {
        if (canRest() != canRestBefore) {
            diffs.add(new Diff.CanRestChanged(canRest()));
        }
    }

    private boolean canSpendTorch() {
        return state().mode() != Mode.COMBAT
                && state().consumableCount(Consumable.TORCH) > 0
                && state().clock(ClockId.LIGHT).filled() > 0;
    }

    private Diff consumablesDiff() {
        return new Diff.ConsumablesChanged(
                state().consumableCount(Consumable.POTION),
                state().consumableCount(Consumable.TORCH),
                state().consumableCount(Consumable.ROPE),
                canSpendTorch());
    }

    /**
     * Every room the client is told exists: rooms the party has stood in, plus rooms visible
     * through one of the current room's own exits — spec §8b. Not transitive: a room two doors
     * away is not offered just because the door in front of it is.
     *
     * <p>A room reachable only through a one-way exit has no {@link Rooms#origins() origin} to
     * place it at, so it is left out here exactly as {@link Rooms} itself leaves it out rather
     * than guess at a position. M3's authored content has no such exit.
     */
    private Set<String> knownRoomIds(RoomDefinition here) {
        var origins = rooms.origins();
        var known = new LinkedHashSet<String>();
        for (var roomId : state().visitedRoomIds()) {
            if (origins.containsKey(roomId)) {
                known.add(roomId);
            }
        }
        for (var exit : here.exits()) {
            if (rooms.has(exit.toRoomId()) && origins.containsKey(exit.toRoomId())) {
                known.add(exit.toRoomId());
            }
        }
        return known;
    }

    /**
     * One room's whole picture, current or not — decision 6: current and non-current rooms are
     * built by the same code, because {@link Rooms#coveredWalls()} decides the shared-wall owner
     * by BFS distance rather than by which room the party is standing in.
     */
    private RoomView roomView(String roomId) {
        var structure = rooms.structure(roomId);
        var visited = state().hasVisited(roomId);
        // Geometry only when unvisited — the DM was never told this room exists, so a furnished
        // neighbour would be a room on screen the narrator can and will contradict.
        var props = visited ? visiblePropsOf(structure, state().revealedIn(roomId)) : List.<Prop>of();
        var origin = rooms.origins().get(roomId);

        // The name is the dressed one: a generated room's structure is unnamed until the dress
        // pass names it, and the structure's null left the lintel blank and broke the door tag.
        return new RoomView(roomId, room(roomId).name(), structure.width(), structure.height(), structure.floorType(),
                structure.wallType(),
                state().lightingIn(roomId).orElse(structure.lighting()),
                props, structure.exits(),
                coveredWallsOf(roomId), origin.x(), origin.z(), visited);
    }

    /**
     * The segments this room leaves to a room nearer the entrance, in a fixed order.
     *
     * <p>{@link Rooms#coveredWalls()} answers in a {@code Set} because the rule is about
     * membership. The wire wants a sequence, and an unordered one would put different bytes on
     * it for the same session — so it is sorted here, at the one place a set becomes a list,
     * rather than left to whoever reads it.
     */
    private List<WallSegment> coveredWallsOf(String roomId) {
        return rooms.coveredWalls().getOrDefault(roomId, Set.<WallSegment>of()).stream()
                .sorted(java.util.Comparator.comparing(WallSegment::direction)
                        .thenComparingInt(WallSegment::x)
                        .thenComparingInt(WallSegment::y))
                .toList();
    }

    /**
     * Whether a solid prop on the authored floor plan still blocks this square.
     * Taken props are gone from play even though the authored list still lists them.
     */
    static boolean obstructs(RoomDefinition room, Set<String> taken, int x, int y) {
        return room.props().stream()
                .anyMatch(p -> p.x() == x && p.y() == y
                        && p.type().blocksMovement()
                        && !taken.contains(p.id()));
    }

    /** A room's props as the client may see them: hidden ones withheld unless revealed there. */
    private List<Prop> visiblePropsOf(RoomDefinition def, Set<String> revealed) {
        var taken = state().takenIn(def.roomId());
        var marked = WhiteMarks.in(rooms.all(), def).map(WhiteMarks::propId).orElse("");
        return def.props().stream()
                .filter(p -> !p.hidden() || revealed.contains(p.id()))
                .filter(p -> !taken.contains(p.id()))
                .map(p -> new Prop(p.id(), p.type(), p.x(), p.y(), p.rotation(), false, p.actions(),
                        Appearances.orDefault(p.type(), p.appearance()), marked.equals(p.id())))
                .toList();
    }

    public Mode mode() {
        return state().mode();
    }

    // ---- Mutations. Each returns the diffs the client needs to catch up. ----

    /**
     * Take the party through a door.
     *
     * <p>The whole party, always — spec §6a. {@code PartyMoved} carries a list of movers so that
     * splitting is a policy change rather than a schema bump, but M3's policy is that the list is
     * everyone still standing.
     *
     * <p>No adjacency requirement. Crossing implies walking to the door, everyone lands on
     * {@link Exit#inward}, and where anyone stood beforehand has no consequence — a rule here
     * would only ever produce a rejection the player finds annoying.
     */
    public List<Diff> crossExit(String exitId) {
        return crossExit(exitId, true);
    }

    /**
     * {@code releaseOccupants} is the live path. Replay applies {@link Event.PartyMoved} without
     * minting the room's authored encounter — {@link Event.EntitySpawned} already named who was
     * waiting.
     */
    public List<Diff> crossExit(String exitId, boolean releaseOccupants) {
        return crossExit(exitId, firstArrival -> diffs -> {
            if (!releaseOccupants) return false;
            boolean hostile = firstArrival && spawnAuthoredOccupants(diffs);
            return hostile || fugitiveHere();
        });
    }

    /** A previous fight follows the escapee, even on a detour. Ids can recur in the next site. */
    private boolean fugitiveHere() {
        var here = state();
        return log.delveEvents().stream().anyMatch(event -> event instanceof Event.Fled fled
                && here.find(fled.entityId()).filter(Entity::isAlive)
                        .filter(e -> e.roomId().equals(here.roomId())).isPresent());
    }

    /**
     * Replay's crossing: the creatures the session recorded as waiting in the room arrive where
     * the live crossing spawned them, before the entry's clock ticks, so the events come back in
     * the order they were written. The fight they start, if any, is replayed from its own
     * {@link Event.CombatStarted}.
     */
    public List<Diff> crossExitReplaying(String exitId, List<Entity> waiting) {
        return crossExit(exitId, firstArrival -> diffs -> {
            for (var entity : waiting) {
                diffs.addAll(spawnRecorded(entity));
            }
            return false;
        });
    }

    /**
     * {@code arrivals} is asked, with whether this is the party's first time in the room, for
     * what is waiting there. It adds its diffs and answers whether a fight should start once the
     * entry's clocks have ticked.
     */
    private List<Diff> crossExit(String exitId,
            java.util.function.Function<Boolean, java.util.function.Predicate<List<Diff>>> arrivals) {
        requireOpen();
        if (combat.isActive()) {
            // Fleeing is a rules milestone. Without this the fight's initiative order survives
            // in a room nobody is standing in.
            throw new IllegalArgumentException(
                    "You cannot leave in the middle of a fight.");
        }

        var here = room();
        var exit = here.exits().stream()
                .filter(e -> e.id().equals(exitId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "No exit '" + exitId + "' in " + here.roomId()));

        if (exit.wayOut()) {
            var ending = state().holdingObjective()
                    ? dm.model.Ending.EXTRACTED_WITH_OBJECTIVE
                    : dm.model.Ending.EXTRACTED_WITHOUT;
            log.append(new Event.DelveEnded(Instant.now(), ending, exitId));
            var report = endingReport();
            var entry = state().travel().flatMap(t -> t.entry());
            log.append(new Event.SiteLeft(Instant.now(), rooms.seed()));
            directives.clear();
            entry.ifPresent(e -> {
                if (e.place() != Region.Place.DROWNED_ABBEY) {
                    road.leftOptionalSite(e.actorId());
                } else if (ending == Ending.EXTRACTED_WITH_OBJECTIVE) {
                    log.append(new Event.RegionEnded(Instant.now(), RegionEnding.WON));
                    road.announce("You carry the reliquary out of the Drowned Abbey. "
                            + "The order’s contract is fulfilled.");
                }
            });
            return List.of(new Diff.DelveEnded(report));
        }

        if (!rooms.has(exit.toRoomId())) {
            throw new IllegalArgumentException(
                    "'" + exitId + "' leads to " + exit.toRoomId() + ", which is not in this "
                            + "session");
        }

        var destination = rooms.structure(exit.toRoomId());
        var arrival = landingIn(destination);

        var movers = state().party().stream()
                .map(member -> state().find(member.entityId()))
                .flatMap(Optional::stream)
                .filter(Entity::isAlive)
                .map(Entity::id)
                .toList();

        boolean firstArrival = !state().hasVisited(exit.toRoomId());

        // Dressed before the move, so anything reading state() after this call finds a room
        // that already knows what it looks like.
        recordDressing(exit.toRoomId());
        log.append(new Event.PartyMoved(Instant.now(), movers, here.roomId(),
                exit.toRoomId(), exitId, arrival.x(), arrival.y()));

        // The room's own occupants are in it before either clock moves. An ALERT fill on entry
        // can start a fight, and initiative is rolled once, for whoever is standing here then: an
        // occupant spawned after that roll was in the room and never got a turn (emberdelve-ik6).
        var diffs = new ArrayList<Diff>();
        boolean hostileOccupant = arrivals.apply(firstArrival).test(diffs);
        diffs.addAll(tickClock(ClockId.LIGHT));
        diffs.addAll(tickClock(ClockId.ALERT));
        if (hostileOccupant && !combat.isActive()) {
            var buffer = new CombatSink.Buffer();
            combat.start(buffer);
            diffs.addAll(buffer.collectedDiffs());
        }
        // A room change replaces everything, which is what a fresh Scene is for. The caller
        // sends one; clock diffs still land in the log and on a Scene that roomView() reads.
        return diffs;
    }

    /**
     * In combat this is the same call the skeleton makes, spending the same movement and checked
     * against the same reachable set. Out of combat there is nothing to spend, so a move is
     * whatever the player clicked.
     */
    public void moveTo(String actorId, int x, int y, CombatSink sink) {
        moveTo(actorId, x, y, sink, Optional.empty());
    }

    /** A second click can arrive while the model is still en route. Its displayed square
     * affects only the visual bends, never the actor, legality, origin or destination. */
    public void moveTo(String actorId, int x, int y, CombatSink sink, Optional<Square> displayed) {
        requireOpen();
        if (combat.isActive()) {
            combat.moveTo(actorId, x, y, sink);
            return;
        }

        var entity = state().find(actorId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + actorId));

        // Out of combat nothing else was checking this. A fighter who lost the fight was still
        // free to walk around the room he had just died in, because the only aliveness test here
        // was on the square being moved into rather than on whoever was moving.
        if (!entity.isAlive()) {
            throw new IllegalArgumentException(entity.name() + " is dead.");
        }

        if (!isInBounds(x, y)) {
            throw new IllegalArgumentException("Off the grid: " + x + "," + y);
        }
        if (obstructs(room(), state().takenHere(), x, y)) {
            throw new IllegalArgumentException("Something solid is already at " + x + "," + y);
        }
        boolean occupied = state().entitiesHere().stream()
                .anyMatch(e -> e.isAlive() && !e.id().equals(actorId) && e.x() == x && e.y() == y);
        if (occupied) {
            throw new IllegalArgumentException("Someone is standing at " + x + "," + y);
        }

        // Zero movement spent: outside a fight there is no budget to spend. The field exists so
        // a fight's remaining movement folds out of the log instead of living in a field.
        var walk = explorationWalk(entity, new Square(x, y), displayed);
        log.append(new Event.EntityMoved(Instant.now(), actorId,
                entity.x(), entity.y(), x, y, 0));
        sink.diffs(List.of(new Diff.EntityMoved(actorId, entity.x(), entity.y(), x, y, walk)));
    }

    private Diff.Walk explorationWalk(Entity actor, Square to, Optional<Square> displayed) {
        var obstacles = new LinkedHashSet<Square>();
        // Only visible furniture can influence a detour. A hidden prop must not give itself away.
        visiblePropsOf(room(), state().revealedHere()).stream()
                .filter(p -> p.type().blocksMovement())
                .forEach(p -> obstacles.add(new Square(p.x(), p.y())));
        state().entitiesHere().stream().filter(e -> e.isAlive() && !e.id().equals(actor.id()))
                .forEach(e -> obstacles.add(new Square(e.x(), e.y())));
        var from = displayed.filter(p -> isInBounds(p.x(), p.y()) && !obstacles.contains(p))
                .orElse(new Square(actor.x(), actor.y()));
        return ExplorationWalk.describe(actor.speedFeet(), from, to, room().width(), room().height(),
                obstacles);
    }

    public List<Diff> revealProp(String propId) {
        return revealProp(propId, true);
    }

    /**
     * {@code releaseContained} is the live path. Replay applies {@link Event.PropRevealed}
     * without minting a creature — {@link Event.EntitySpawned} already named who came out —
     * and without revealing what an alcove holds, whose own {@link Event.PropRevealed} follows
     * in the log (M1 §7f).
     */
    public List<Diff> revealProp(String propId, boolean releaseContained) {
        requireOpen();
        var definition = room().prop(propId);
        var diffs = new ArrayList<Diff>();
        reveal(definition, diffs);
        if (releaseContained) {
            // What lies in an alcove is found with it: one search, two things on the board.
            for (var held : room().heldIn(propId)) {
                reveal(held, diffs);
            }
            diffs.addAll(spawnContained(definition));
        }
        return diffs;
    }

    private void reveal(RoomDefinition.PropDefinition definition, List<Diff> diffs) {
        if (!state().revealedHere().contains(definition.id())) {
            log.append(new Event.PropRevealed(Instant.now(), state().roomId(), definition.id()));
            diffs.add(new Diff.PropRevealed(definition.toProp().revealed()));
        }
    }

    /**
     * A reconcile-placed glyph. Invalid tag and out-of-bounds are the dispatcher's to refuse;
     * this still bounds-checks so a click path cannot invent a square.
     */
    public List<Diff> placeMarker(MarkerTag tag, int x, int y, String text) {
        requireOpen();
        if (!isInBounds(x, y)) {
            throw new IllegalArgumentException("(" + x + "," + y + ") is off the grid");
        }
        String id = "marker-" + UUID.randomUUID().toString().substring(0, 8);
        log.append(new Event.MarkerPlaced(Instant.now(), id, state().roomId(), tag, x, y, text));
        return List.of(new Diff.MarkerPlaced(new dm.model.MarkerView(id, tag, x, y)));
    }

    /**
     * The player pointed at a marker. Records which one; the next prompt carries tag + text,
     * never a grid coordinate.
     */
    public dm.model.Marker inspectMarker(String markerId) {
        requireOpen();
        var marker = state().markersHere().stream()
                .filter(m -> m.id().equals(markerId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "there is no marker '" + markerId + "' here"));
        log.append(new Event.MarkerInspected(Instant.now(), markerId));
        return marker;
    }

    /**
     * Puts a hostile on the grid under a unique id ({@code skeleton}, {@code skeleton-2},
     * {@code brute}, …). Kind, not id, keys voice and mesh. A dead occupant of {@code skeleton}
     * stays dead; the next spawn is a different creature.
     */
    public List<Diff> spawnSkeleton(int x, int y) {
        return spawnHostile("skeleton", x, y);
    }

    public List<Diff> spawnHostile(String kind, int x, int y) {
        return spawnHostile(kind, x, y, false);
    }

    private List<Diff> spawnHostile(String kind, int x, int y, boolean carriesLight) {
        requireOpen();
        boolean canRestBefore = canRest();
        var definition = content.entity(kind);
        var id = nextEntityId(kind);
        var spawned = definition.spawn(id, nameFor(definition, id), room().roomId(), x, y);
        if (carriesLight) {
            spawned = spawned.carryingLight();
        }
        log.append(new Event.EntitySpawned(Instant.now(), spawned));
        var diffs = new ArrayList<Diff>();
        diffs.add(new Diff.EntityAdded(spawned.toView()));
        addCanRestIfChanged(diffs, canRestBefore);
        return diffs;
    }

    /**
     * Replay path: the log already named the creature. Do not mint a fresh skeleton from
     * content — that would ignore a recorded brute and restat an old fight.
     */
    public List<Diff> spawnRecorded(Entity entity) {
        requireOpen();
        boolean canRestBefore = canRest();
        log.append(new Event.EntitySpawned(Instant.now(), entity));
        var diffs = new ArrayList<Diff>();
        diffs.add(new Diff.EntityAdded(entity.toView()));
        addCanRestIfChanged(diffs, canRestBefore);
        return diffs;
    }

    /**
     * Debug start-combat's pack: two skeletons and a brute, so a fight has composition with
     * no model in the path. Leaves an already-present hostile alone.
     */
    public List<Diff> ensureDebugHostiles() {
        requireOpen();
        boolean hostileHere = state().entitiesHere().stream()
                .anyMatch(e -> e.isAlive() && !e.isPlayerControlled());
        if (hostileHere) {
            return List.of();
        }
        var diffs = new ArrayList<Diff>();
        diffs.addAll(spawnHostile("skeleton", openSquare().x(), openSquare().y()));
        diffs.addAll(spawnHostile("skeleton", openSquare().x(), openSquare().y()));
        diffs.addAll(spawnHostile("brute", openSquare().x(), openSquare().y()));
        return diffs;
    }

    private List<Diff> spawnContained(RoomDefinition.PropDefinition prop) {
        var kind = prop.contains();
        if (kind == null || kind.isBlank() || kindHere(kind, false)) {
            return List.of();
        }
        var at = defaultSkeletonSpawn();
        if (!squareFree(at.x(), at.y())) {
            at = openSquare();
        }
        return spawnHostile(kind, at.x(), at.y());
    }

    private boolean kindHere(String kind, boolean livingOnly) {
        return state().entitiesHere().stream()
                .anyMatch(e -> kind.equals(e.kind()) && (!livingOnly || e.isAlive()));
    }

    private long livingHostilesHere() {
        return state().entitiesHere().stream()
                .filter(e -> e.isAlive() && !e.isPlayerControlled())
                .count();
    }

    /**
     * First visit only. Replay names the same creatures via {@link Event.EntitySpawned}. Starts
     * no fight: the caller does, after the entry's clock ticks, so a fight ALERT starts on entry
     * already has these creatures in it. Answers whether any of them is hostile.
     */
    private boolean spawnAuthoredOccupants(List<Diff> diffs) {
        boolean hostile = false;
        for (var occupant : room().occupants()) {
            int x = occupant.x();
            int y = occupant.y();
            if (!squareFree(x, y)) {
                var open = openSquare();
                x = open.x();
                y = open.y();
            }
            diffs.addAll(spawnHostile(occupant.kind(), x, y));
            if (occupant.disposition() == Disposition.HOSTILE) {
                hostile = true;
            }
        }
        return hostile;
    }

    /**
     * The first creature of a kind keeps the content name — the crypt's notes are written about
     * Vessk. Every later one draws from the names nobody in the site has had, dead or alive, and
     * falls back to the content name only when the pool is spent. Kind, mesh and voice never
     * change (emberdelve-5yj).
     */
    private String nameFor(EntityDefinition definition, String entityId) {
        var used = state().entities().values().stream()
                .filter(e -> definition.kind().equals(e.kind()))
                .map(Entity::name)
                .collect(java.util.stream.Collectors.toSet());
        if (!used.contains(definition.name())) {
            return definition.name();
        }
        var options = definition.names().stream().filter(n -> !used.contains(n)).toList();
        return options.isEmpty() ? definition.name() : names.pick(entityId, options);
    }

    private String nextEntityId(String kind) {
        if (state().find(kind).isEmpty()) {
            return kind;
        }
        int n = 2;
        while (state().find(kind + "-" + n).isPresent()) {
            n++;
        }
        return kind + "-" + n;
    }

    private RoomDefinition.Point openSquare() {
        var prefer = defaultSkeletonSpawn();
        int width = room().width();
        int height = room().height();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int px = (prefer.x() + x) % width;
                int py = (prefer.y() + y) % height;
                if (squareFree(px, py)) {
                    return new RoomDefinition.Point(px, py);
                }
            }
        }
        throw new IllegalStateException("no open square to spawn on");
    }

    private boolean squareFree(int x, int y) {
        if (!isInBounds(x, y) || obstructs(room(), state().takenHere(), x, y)) {
            return false;
        }
        return state().entitiesHere().stream()
                .noneMatch(e -> e.isAlive() && e.x() == x && e.y() == y);
    }

    /** Where the skeleton comes out of the sarcophagus, if the DM does not name a square. */
    public RoomDefinition.Point defaultSkeletonSpawn() {
        return room().startPositions().skeletonSpawn();
    }

    /**
     * Entering {@link Mode#COMBAT} goes through {@link CombatEngine#start} instead — a mode flag
     * without an initiative order is a UI that says COMBAT while nobody has a turn.
     */
    public List<Diff> setMode(Mode mode) {
        if (state().mode() == mode || mode == Mode.COMBAT) {
            return List.of();
        }
        log.append(new Event.ModeEntered(Instant.now(), mode));
        return List.of(new Diff.ModeChanged(mode));
    }

    /**
     * Rolls a skill check and logs it (invariant #6). The only path to one: the tool dispatcher
     * and the debug hook both come through here, so tuning the dice tray against a debug roll
     * tunes the real thing rather than a lookalike.
     */
    public RollResult rollCheck(String actorId, Skill skill, Difficulty difficulty) {
        requireOpen();
        var actor = state().find(actorId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + actorId));

        var request = RollRequest.skillCheck(actorId, skill, actor.skillModifier(skill),
                difficulty);
        // Remarkable Athlete (Champion): advantage on Athletics.
        if (skill == Skill.ATHLETICS && actor.stats().has(dm.model.Feature.REMARKABLE_ATHLETE)) {
            request = request.withAdvantage(dm.model.Advantage.ADVANTAGE);
        }
        var result = dice.roll(request);
        log.append(new Event.CheckResolved(Instant.now(), actorId, Optional.of(skill),
                difficulty.dc(), result, result.outcome()));
        pendingDiffs = result.natural() == 1 ? tickClock(ClockId.LIGHT) : List.of();
        return result;
    }

    /**
     * How many checks have failed in a row, with no success since.
     *
     * <p>Handed to the DM as a fact so escalation cannot drift. Whether the model does anything
     * with it is its own decision; whether it is true is not. Reported rather than acted on here
     * — the engine has no opinion about what a stuck player deserves.
     */
    public int consecutiveFailedChecks() {
        return state().consecutiveFailedChecks();
    }

    public boolean isInBounds(int x, int y) {
        var room = room();
        return x >= 0 && x < room.width() && y >= 0 && y < room.height();
    }

    private void requireOpen() {
        if (state().travel().filter(t -> t.outdoors() || t.ending().isPresent()).isPresent()) {
            throw new IllegalArgumentException("The party is outside.");
        }
        if (state().ending().isPresent()) {
            throw new IllegalArgumentException("The delve is over.");
        }
    }

    /**
     * Spend a potion or a torch; the client may also send {@code useItem} with no model in the
     * path. Spec §5b. In a fight only the potion, and only as the turn's bonus action (M5 spec
     * §15c P1-Q3); the fold spends the bonus action off the same {@code ItemUsed}.
     */
    public List<Diff> useItem(String actorId, Consumable item) {
        requireOpen();
        boolean fighting = combat.isActive();
        if (fighting && item != Consumable.POTION) {
            throw new IllegalArgumentException("You cannot use that in the middle of a fight.");
        }
        if (fighting) {
            combat.requireBonusAction(actorId);
        }
        if (item == Consumable.ROPE) {
            throw new IllegalArgumentException("Rope has no use yet.");
        }
        int count = state().consumableCount(item);
        if (count <= 0) {
            throw new IllegalArgumentException("You have no " + item.name().toLowerCase() + " left.");
        }
        if (item == Consumable.TORCH && state().clock(ClockId.LIGHT).filled() == 0) {
            throw new IllegalArgumentException(
                    "The torch is already full — spending one would reset nothing.");
        }
        var actor = state().find(actorId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + actorId));
        if (!actor.isAlive()) {
            throw new IllegalArgumentException(actor.name() + " is dead.");
        }

        int hpFrom = actor.hp();
        int remaining = count - 1;
        log.append(new Event.ItemUsed(Instant.now(), actorId, item, remaining));

        var diffs = new ArrayList<Diff>();
        if (item == Consumable.POTION) {
            int hpTo = state().find(actorId).orElseThrow().hp();
            diffs.add(new Diff.StatChanged(actorId, "hp", hpFrom, hpTo));
            directives.latch(Directive.aboutParty(ClockTables.POTION_DRUNK));
        }
        if (item == Consumable.TORCH) {
            diffs.addAll(resetLight());
            directives.latch(Directive.aboutParty(ClockTables.TORCH_RELIT));
        }
        diffs.add(consumablesDiff());
        if (fighting) {
            diffs.add(new Diff.CombatChanged(combat.view()));
        }
        return diffs;
    }

    /**
     * Catch breath: four hit points, both clocks tick once. Exploration-only; refused with a
     * living hostile in the room, including WARY. Spec §5b.
     */
    /**
     * Arcane Recovery, once a delve, on a rest: spent slots back whose levels add up to 2 at most
     * (half a level 3 wizard's level, rounded up), the highest first.
     */
    private void arcaneRecovery(Entity actor) {
        var casting = actor.stats().spellcasting().orElse(null);
        if (casting == null || !actor.stats().has(dm.model.Feature.ARCANE_RECOVERY)
                || state().featureUses(actor.id(), dm.model.Feature.ARCANE_RECOVERY) <= 0) {
            return;
        }
        int budget = 2;
        var back = new java.util.TreeMap<Integer, Integer>();
        for (int level = 5; level >= 1; level--) {
            int spent = casting.slots().getOrDefault(level, 0)
                    - state().spellSlots(actor.id(), level);
            while (spent > 0 && level <= budget) {
                back.merge(level, 1, Integer::sum);
                budget -= level;
                spent--;
            }
        }
        if (!back.isEmpty()) {
            log.append(new Event.SlotsRecovered(Instant.now(), actor.id(), back));
        }
    }

    public List<Diff> rest(String actorId) {
        requireOpen();
        if (combat.isActive()) {
            throw new IllegalArgumentException("You cannot rest in the middle of a fight.");
        }
        boolean hostileHere = state().entitiesHere().stream()
                .anyMatch(e -> e.isAlive() && !e.isPlayerControlled());
        if (hostileHere) {
            throw new IllegalArgumentException(
                    "You cannot rest while something hostile is in the room.");
        }
        var actor = state().find(actorId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + actorId));
        if (!actor.isAlive()) {
            throw new IllegalArgumentException(actor.name() + " is dead.");
        }

        int hpFrom = actor.hp();
        int hpTo = Math.min(actor.maxHp(), hpFrom + 4);
        log.append(new Event.Rested(Instant.now(), actorId, hpTo));
        arcaneRecovery(actor);
        directives.latch(Directive.aboutRoom(state().roomId(), ClockTables.REST));

        var diffs = new ArrayList<Diff>();
        if (hpTo != hpFrom) {
            diffs.add(new Diff.StatChanged(actorId, "hp", hpFrom, hpTo));
        }
        diffs.addAll(restTick());
        return diffs;
    }
}
