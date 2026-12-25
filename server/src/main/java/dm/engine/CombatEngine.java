package dm.engine;

import dm.ai.BeatRenderer;
import dm.content.RoomDefinition;
import dm.model.Ability;
import dm.model.ActiveEffect;
import dm.model.Advantage;
import dm.model.Combatant;
import dm.model.CombatVerb;
import dm.model.CombatView;
import dm.model.Consumable;
import dm.model.Effect;
import dm.model.EffectDuration;
import dm.model.SaveEnds;
import dm.model.EffectKind;
import dm.model.Feature;
import dm.model.DamageType;
import dm.model.Mastery;
import dm.model.EffectView;
import dm.model.Economy;
import dm.model.Diff;
import dm.model.Exit;
import dm.model.Ending;
import dm.model.Entity;
import dm.model.Event;
import dm.model.Mode;
import dm.model.Outcome;
import dm.model.RollRequest;
import dm.model.RollResult;
import dm.model.ShoveMode;
import dm.model.Spell;
import dm.model.SpellOption;
import dm.model.Square;
import dm.model.Stance;
import dm.model.TurnAction;
import dm.state.CombatRecord;
import dm.state.EventLog;
import dm.state.WorldState;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Initiative, movement, one melee attack, and M5 phase 1's turn: the full action economy, Dash,
 * Disengage, Dodge, Shove, standing up, a potion as the bonus action, advantage from effects,
 * damage defenses and opportunity attacks (M5 spec §15). No reach beyond five feet, no cover,
 * and no condition but the three effects {@link EffectKind} lists.
 *
 * <p>Every rule that decides what is <em>allowed</em> lives here and is shipped to the client as
 * a finished answer: {@link CombatView#legalMoves()} and {@link CombatView#legalTargets()}. The
 * client highlights squares; it never works out which ones.
 *
 * <p>Turn state is folded from the log rather than held in fields. A fight does not survive a
 * restart and is not meant to — M0 has no save (§12).
 */
public final class CombatEngine {

    private final EventLog log;
    private final DiceRoller dice;
    private final Supplier<RoomDefinition> currentRoom;
    private final Consumer<CombatSink> onFightStart;
    private final Supplier<Boolean> canRestSnapshot;
    private final BiFunction<List<Diff>, Boolean, List<Diff>> withCanRestHint;
    private final Supplier<dm.model.EndingReport> endingReport;
    private final Runnable onClearingWon;

    /**
     * Who is asked at each {@link Window}. Phase 0: nobody answers, so this only observes. Phase 1
     * turns it into a function that returns reactions. M5 spec §9a.
     */
    private Consumer<Window> windows = window -> { };
    private ReactionPrompt reactions = ReactionPrompt.DECLINE;

    /** Who answers a reaction that costs something: the socket, a test, or a replay's log. */
    public void reactions(ReactionPrompt prompt) {
        this.reactions = prompt == null ? ReactionPrompt.DECLINE : prompt;
    }

    private FleeHook fleeHook = FleeHook.NONE;

    /** What lies past this room's doors, for a monster that flees through one. */
    public void fleeHook(FleeHook hook) {
        this.fleeHook = hook == null ? FleeHook.NONE : hook;
    }

    // ---- Stances (M5 spec §8) ----

    /**
     * The enemy side's stances for the round, as the tools model chose them or as the defaults
     * played when it did not answer ({@code fromModel} false). A choice that names no living
     * hostile here, or a PROTECT whose ward is not one, is dropped and that monster presses.
     */
    public void setStances(List<dm.model.StanceChoice> choices, boolean fromModel) {
        requireOpen();
        var hostiles = livingEntities().stream().filter(e -> !e.isPlayerControlled())
                .map(Entity::id).collect(java.util.stream.Collectors.toSet());
        var seen = new HashSet<String>();
        var kept = choices.stream()
                .filter(c -> c.stance() != null && hostiles.contains(c.entityId()))
                .filter(c -> seen.add(c.entityId()))
                .filter(c -> c.stance() != dm.model.Stance.PROTECT
                        || (!c.protectId().equals(c.entityId()) && hostiles.contains(c.protectId())))
                .map(c -> c.stance() == dm.model.Stance.PROTECT ? c
                        : new dm.model.StanceChoice(c.entityId(), c.stance(), ""))
                .toList();
        int round = state().combat().map(CombatRecord::round).orElse(0);
        log.append(new Event.StanceSet(Instant.now(), round, kept, fromModel));
    }

    /** This round's stance for {@code entityId}; pressing when none was set. */
    public dm.model.Stance stanceOf(String entityId) {
        return state().combat().map(c -> c.stanceOf(entityId)).orElse(dm.model.Stance.PRESS);
    }

    /** Whom a monster under PROTECT stands by, if that ally is still up and here. */
    Optional<Entity> wardOf(String entityId) {
        return state().combat()
                .map(c -> c.stances().get(entityId))
                .filter(c -> c.stance() == dm.model.Stance.PROTECT)
                .flatMap(c -> state().find(c.protectId()))
                .filter(Entity::isAlive)
                .filter(e -> e.roomId().equals(state().roomId()));
    }

    /** The doors of this room that a monster could flee through. */
    List<Exit> fleeExits() {
        return terrain().exits().stream()
                .filter(exit -> !exit.wayOut() && fleeHook.leadsSomewhere(exit))
                .toList();
    }

    /**
     * A monster on or beside a door leaves the fight through it (M5 spec §14 Q8). Monsters only:
     * the party's exits stay closed until the fight is over. Whatever it held or was held by ends
     * with it, and ALERT ticks as it raises the alarm.
     */
    public void flee(String actorId, String exitId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        if (actor.isPlayerControlled()) {
            throw new IllegalArgumentException("The party cannot leave mid-fight");
        }
        var exit = fleeExits().stream().filter(e -> e.id().equals(exitId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        actor.name() + " cannot flee through " + exitId));
        if (chebyshev(exit.square(), actor) > 1) {
            throw new IllegalArgumentException(actor.name() + " is not at " + exitId);
        }
        var combat = state().combat().orElseThrow();
        for (var effect : combat.effects()) {
            if (effect.sourceId().equals(actorId) || effect.holderId().equals(actorId)) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(),
                        effect.holderId(), effect.kind()));
            }
        }
        fleeHook.fled(actorId, exit, sink);
        sink.diffs(List.of(new Diff.EntityRemoved(actorId)));
        sink.retreat(actorId, Stance.FLEE, BeatRenderer.renderFlee(state(), actorId, exit.direction()));
        // If the fight continues, runAutomaticTurns publishes the next actor after
        // advancing. The fugitive no longer has a turn to show in this room.
        settle(sink);
    }

    public CombatEngine(EventLog log, DiceRoller dice, Supplier<RoomDefinition> currentRoom) {
        this(log, dice, currentRoom, sink -> { });
    }

    public CombatEngine(EventLog log, DiceRoller dice, Supplier<RoomDefinition> currentRoom,
                        Consumer<CombatSink> onFightStart) {
        this(log, dice, currentRoom, onFightStart, () -> true, (diffs, ignored) -> diffs);
    }

    CombatEngine(EventLog log, DiceRoller dice, Supplier<RoomDefinition> currentRoom,
                 Consumer<CombatSink> onFightStart, Supplier<Boolean> canRestSnapshot,
                 BiFunction<List<Diff>, Boolean, List<Diff>> withCanRestHint) {
        this(log, dice, currentRoom, onFightStart, canRestSnapshot, withCanRestHint, () -> null, () -> {});
    }

    CombatEngine(EventLog log, DiceRoller dice, Supplier<RoomDefinition> currentRoom,
                 Consumer<CombatSink> onFightStart, Supplier<Boolean> canRestSnapshot,
                 BiFunction<List<Diff>, Boolean, List<Diff>> withCanRestHint,
                 Supplier<dm.model.EndingReport> endingReport, Runnable onClearingWon) {
        this.log = log;
        this.dice = dice;
        this.currentRoom = currentRoom;
        this.onFightStart = onFightStart;
        this.canRestSnapshot = canRestSnapshot;
        this.withCanRestHint = withCanRestHint;
        this.endingReport = endingReport;
        this.onClearingWon = onClearingWon;
    }

    /**
     * The room this fight is being fought in. A supplier rather than a value because the party
     * can now be somewhere else than where the engine was constructed, and terrain that lagged
     * behind would let a fighter walk through a pillar that is in a different room.
     */
    public RoomDefinition terrain() {
        return currentRoom.get();
    }

    WorldState state() {
        return log.state();
    }

    /** A test seam: observe every window this engine opens. Not a public API. */
    void onWindow(Consumer<Window> listener) {
        this.windows = listener;
    }

    /** Ask every eligible reactor at this window. Phase 0: the answer is always nobody. */
    private void open(Window window) {
        windows.accept(window);
    }

    private void requireOpen() {
        if (state().travel().filter(t -> t.outdoors() || t.ending().isPresent()).isPresent()) {
            throw new IllegalArgumentException("The party is outside.");
        }
        if (state().ending().isPresent()) {
            throw new IllegalArgumentException("The delve is over.");
        }
    }

    /** True while a fight is running. Folded, not held. */
    public boolean isActive() {
        return state().combat().isPresent();
    }

    /** Drop the fight without ending it in fiction. Only a new session should call this. */
    public void reset() {
        // Folded. {@link GameEngine#restart} clears the log, which drops the fight.
    }

    /** Null when no fight is running — the shape {@link Diff.CombatChanged} carries. */
    public CombatView view() {
        var combat = state().combat().orElse(null);
        if (combat == null) {
            return null;
        }
        var actor = activeEntity().filter(e -> e.roomId().equals(state().roomId()));
        // Keep the departed actor's place internally until advanceTurn walks past it.
        var present = combat.order().stream().filter(c -> state().find(c.entityId())
                .filter(e -> e.roomId().equals(state().roomId())).isPresent()).toList();
        return new CombatView(
                present,
                actor.map(Entity::id).orElse(""),
                combat.round(),
                combat.movementRemaining(),
                combat.actionAvailable(),
                actor.map(this::legalMoves).orElse(List.of()),
                actor.map(this::legalTargets).orElse(List.of()),
                combat.bonusActionAvailable(),
                actor.map(a -> combat.hasReaction(a.id())).orElse(false),
                actor.map(this::actions).orElse(List.of()),
                actor.map(this::provokingMoves).orElse(List.of()),
                actor.map(this::pushTargets).orElse(List.of()),
                combat.effects().stream()
                        .map(e -> new EffectView(e.holderId(), e.kind()))
                        .toList(),
                actor.map(a -> featureUsesOf(a)).orElse(java.util.Map.of()),
                actor.map(this::rangedTargets).orElse(List.of()),
                actor.map(this::spellOptions).orElse(List.of()),
                actor.map(a -> slotsOf(a)).orElse(java.util.Map.of()),
                armour(present));
    }

    /** Each living combatant's armour class now, for the client to draw rather than derive. */
    private java.util.Map<String, Integer> armour(List<Combatant> order) {
        var out = new java.util.LinkedHashMap<String, Integer>();
        for (var c : order) {
            state().find(c.entityId()).ifPresent(e -> out.put(e.id(), acOf(e)));
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    public String activeId() {
        return activeEntity().map(Entity::id).orElse("");
    }

    /** Whether the fight is waiting on a human. False also when no fight is running. */
    public boolean isPlayerTurn() {
        return activeEntity().map(Entity::isPlayerControlled).orElse(false);
    }

    // ---- Starting and ending ----

    /**
     * Rolls initiative for everything alive and puts the fight in motion.
     *
     * <p>Ties go to the higher DEX and then to the player, because a tie broken by map iteration
     * order is a tie broken by accident.
     */
    public void start(CombatSink sink) {
        requireOpen();
        // A fight with only one side in it would begin and never end: nothing would ever
        // satisfy isOver(), and the turn would sit on a combatant with nobody to attack.
        if (isActive() || isOver()) {
            return;
        }

        boolean canRestBefore = canRestSnapshot.get();
        onFightStart.accept(sink);

        var rolled = new ArrayList<Combatant>();
        var initiativeRolls = new HashMap<String, RollResult>();
        for (var entity : livingEntities()) {
            var initiative = RollRequest.initiative(entity.id(), entity.initiativeModifier());
            // Remarkable Athlete (Champion): advantage on initiative.
            if (entity.stats().has(Feature.REMARKABLE_ATHLETE)) {
                initiative = initiative.withAdvantage(Advantage.ADVANTAGE);
            }
            RollResult result = dice.roll(initiative);
            initiativeRolls.put(entity.id(), result);
            sink.roll(result);
            rolled.add(new Combatant(entity.id(), entity.name(), result.total(),
                    entity.isPlayerControlled()));
        }

        rolled.sort(initiativeOrder());
        var order = List.copyOf(rolled);
        log.append(new Event.CombatStarted(Instant.now(), order,
                rolled.stream().map(c -> initiativeRolls.get(c.entityId())).toList()));
        sink.diffs(withCanRestHint.apply(
                List.of(new Diff.ModeChanged(Mode.COMBAT), new Diff.CombatChanged(view())),
                canRestBefore));
    }

    private Comparator<Combatant> initiativeOrder() {
        return Comparator.comparingInt(Combatant::initiative).reversed()
                .thenComparing(c -> -modifierOf(c.entityId()))
                .thenComparing(c -> c.isPlayerControlled() ? 0 : 1)
                .thenComparing(Combatant::entityId);
    }

    /** An alarm mid-round never rerolls the existing participants or refreshes their actions. */
    void joinReinforcements(CombatSink sink) {
        for (var entity : livingEntities()) {
            var order = state().combat().orElseThrow().order();
            if (order.stream().anyMatch(c -> c.entityId().equals(entity.id()))) {
                continue;
            }
            var roll = dice.roll(RollRequest.initiative(entity.id(), entity.initiativeModifier()));
            var entrant = new Combatant(entity.id(), entity.name(), roll.total(), false);
            int index = java.util.Collections.binarySearch(order, entrant, initiativeOrder());
            log.append(new Event.ReinforcementJoined(Instant.now(), entrant, roll, -index - 1));
            sink.roll(roll);
        }
        if (activeEntity().filter(e -> e.roomId().equals(state().roomId())).isPresent()) {
            sink.diffs(List.of(new Diff.CombatChanged(view())));
        }
    }

    private void end(CombatSink sink) {
        boolean canRestBefore = canRestSnapshot.get();
        log.append(new Event.CombatEnded(Instant.now()));
        sink.diffs(withCanRestHint.apply(
                List.of(new Diff.ModeChanged(Mode.EXPLORATION), new Diff.CombatChanged(null)),
                canRestBefore));
    }

    /** True once one side has nobody left standing. */
    private boolean isOver() {
        boolean players = livingEntities().stream().anyMatch(Entity::isPlayerControlled);
        boolean hostiles = livingEntities().stream().anyMatch(e -> !e.isPlayerControlled());
        return !players || !hostiles;
    }

    // ---- The player's turn ----

    // Every action is declare -> windows -> resolve (M5 spec §4). Declare checks legality and
    // works out what would happen up to the first random step; windows ask reactors; resolve
    // appends the one run of events the action has always appended.

    /** A move that passed every legality check. {@code path} runs from the start square. */
    private record DeclaredMove(Entity actor, Square destination, int spent, List<Square> path) {}

    /** An attack that passed every legality check. */
    private record DeclaredAttack(Entity actor, Entity target) {}

    /**
     * A step along a declared path that a reactor will answer: the mover leaves
     * {@code reactorId}'s reach between {@code path[step - 1]} and {@code path[step]}.
     */
    private record Provocation(int step, String reactorId) {}

    public void moveTo(String actorId, int x, int y, CombatSink sink) {
        requireOpen();
        var move = declareMove(actorId, new Square(x, y));
        var provocations = walk(move);
        if (!provocations.isEmpty()) {
            log.append(new Event.MoveDeclared(Instant.now(), actorId, move.destination()));
        }
        resolveMove(move, provocations, sink);
    }

    private DeclaredMove declareMove(String actorId, Square destination) {
        var actor = requireActive(actorId);
        if (has(actor.id(), EffectKind.PRONE)) {
            throw new IllegalArgumentException(actor.name() + " has to stand up first");
        }
        if (speedZero(actor.id())) {
            throw new IllegalArgumentException(actor.name() + " cannot move");
        }
        if (!legalMoves(actor).contains(destination)) {
            var feared = fearSources(actor.id());
            if (!feared.isEmpty()) {
                throw new IllegalArgumentException(
                        actor.name() + " will not go any closer to " + feared.getFirst().name());
            }
        }
        var search = search(actor);
        Integer spent = search.cost().get(destination);
        if (destination.equals(search.start()) || spent == null || spent > movementRemaining()) {
            throw new IllegalArgumentException(
                    actor.name() + " cannot reach (" + destination.x() + "," + destination.y()
                            + ") this turn");
        }
        return new DeclaredMove(actor, destination, spent, search.pathTo(destination));
    }

    /**
     * Walk the declared path a square at a time and open {@link Window.LeavesReach} wherever a
     * step leaves a foe's reach. Phase 1 gives the window its first answer: a foe with its
     * reaction takes an opportunity attack, once per move, unless the mover disengaged (M5 spec
     * §15b). Both sides answer automatically (§14 Q5).
     */
    private List<Provocation> walk(DeclaredMove move) {
        return provocations(move.actor(), move.path(), true);
    }

    /**
     * Every answered step along {@code path}, in path order. {@code openWindows} is false when
     * the board is only asking which squares would provoke, so a test observing windows sees each
     * move's windows once.
     */
    private List<Provocation> provocations(Entity mover, List<Square> path, boolean openWindows) {
        // A creature the mover is dragging comes along and never leaves its reach.
        var held = grappling(mover.id()).map(ActiveEffect::holderId).orElse("");
        var foes = livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != mover.isPlayerControlled())
                .filter(e -> !e.id().equals(held))
                .toList();
        boolean disengaged = has(mover.id(), EffectKind.DISENGAGED);
        var answered = new java.util.LinkedHashSet<String>();
        var found = new ArrayList<Provocation>();
        for (int i = 1; i < path.size(); i++) {
            var from = path.get(i - 1);
            var to = path.get(i);
            for (var foe : foes) {
                if (chebyshev(from, foe) <= 1 && chebyshev(to, foe) > 1) {
                    if (openWindows) {
                        open(new Window.LeavesReach(mover.id(), foe.id(), from, to));
                    }
                    if (!disengaged && hasReaction(foe.id()) && answered.add(foe.id())) {
                        found.add(new Provocation(i, foe.id()));
                    }
                }
            }
        }
        return found;
    }

    /**
     * One run (M5 spec §5b): {@code EntityMoved} to the square each reactor's reach was left
     * from, the reactor's opportunity {@code AttackResolved}, and the rest of the path if the
     * mover still stands. A move nobody answers is one {@code EntityMoved}, as it always was.
     */
    private void resolveMove(DeclaredMove move, List<Provocation> provocations, CombatSink sink) {
        var path = move.path();
        String moverId = move.actor().id();
        int at = 0;
        for (var provocation : provocations) {
            int leaveFrom = provocation.step() - 1;
            if (leaveFrom > at) {
                stepAlong(moverId, path, at, leaveFrom, sink);
                at = leaveFrom;
            }
            var reactor = state().find(provocation.reactorId()).filter(Entity::isAlive);
            var mover = state().find(moverId).orElseThrow();
            if (reactor.isEmpty() || !hasReaction(reactor.get().id())) {
                continue;
            }
            resolveAttack(reactor.get(), mover, Economy.REACTION, false, sink);
            if (settle(sink) || !state().find(moverId).map(Entity::isAlive).orElse(false)
                    || has(moverId, EffectKind.PRONE) || speedZero(moverId)) {
                if (isActive()) {
                    sink.diffs(List.of(new Diff.CombatChanged(view())));
                }
                return;
            }
        }
        int last = path.size() - 1;
        if (last > at) {
            stepAlong(moverId, path, at, last, sink);
        }
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /**
     * The mover from {@code path[from]} to {@code path[to]}. A creature it has grappled comes
     * along behind, into the square before {@code path[to]}, and each square costs double
     * (SRD 5.2.1); dragging is not a move of the dragged creature's own and provokes nothing.
     */
    private void stepAlong(String moverId, List<Square> path, int from, int to, CombatSink sink) {
        var start = path.get(from);
        var end = path.get(to);
        var held = grappling(moverId);
        int spent = (to - from) * (held.isPresent() ? 2 : 1);
        log.append(new Event.EntityMoved(Instant.now(), moverId,
                start.x(), start.y(), end.x(), end.y(), spent));
        // Keep the same path and reaction boundaries the engine just resolved. A dragged
        // creature changes square in the same presentation beat as its grappler.
        var mover = state().find(moverId).orElseThrow();
        var walk = Diff.Walk.atSpeed(speed(mover) * 5, path.subList(from + 1, to));
        var moved = new Diff.EntityMoved(moverId, start.x(), start.y(), end.x(), end.y(), walk);
        if (held.isPresent()) {
            var dragged = state().find(held.get().holderId()).orElseThrow();
            var behind = path.get(to - 1);
            log.append(new Event.Dragged(Instant.now(), dragged.id(), moverId,
                    dragged.x(), dragged.y(), behind.x(), behind.y()));
            sink.diffs(List.of(moved, new Diff.EntityMoved(dragged.id(), dragged.x(), dragged.y(),
                    behind.x(), behind.y())));
        } else {
            sink.diffs(List.of(moved));
        }
        loosenGrapples(sink);
    }

    /** A ranged attack with the actor's ranged weapon, at a creature in range and in sight. */
    public void shoot(String actorId, String targetId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireAction(actor);
        var target = state().find(targetId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + targetId));
        if (!rangedTargets(actor).contains(targetId)) {
            throw new IllegalArgumentException(
                    actor.name() + " cannot shoot " + target.name() + " from there");
        }
        resolveAttack(actor, target, Economy.ACTION, true, sink);
        loosenGrapples(sink);
        if (!settle(sink)) {
            sink.diffs(List.of(new Diff.CombatChanged(view())));
        }
    }

    /** Hostiles within the ranged weapon's long range and in line of sight. */
    List<String> rangedTargets(Entity actor) {
        var weapon = actor.stats().ranged().orElse(null);
        if (weapon == null || !actionAvailable() || incapacitated(actor.id())) {
            return List.of();
        }
        return livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != actor.isPlayerControlled())
                .filter(e -> actor.distanceTo(e) <= weapon.longSquares())
                .filter(e -> inSight(actor, e))
                .map(Entity::id)
                .toList();
    }

    /** Line of sight between two creatures, across this room's props ({@link LineOfSight}). */
    boolean inSight(Entity from, Entity to) {
        var room = terrain();
        return LineOfSight.clear(new Square(from.x(), from.y()), new Square(to.x(), to.y()),
                room::blocksSight);
    }

    /** Line of sight from a square the creature is not standing on yet, for an AI choosing one. */
    boolean inSightFrom(Square from, Entity to) {
        return LineOfSight.clear(from, new Square(to.x(), to.y()), terrain()::blocksSight);
    }

    /** Frightened: disadvantage while a source of the fear is in line of sight. */
    private boolean fearInSight(Entity holder) {
        return fearSources(holder.id()).stream().anyMatch(fear -> inSight(holder, fear));
    }

    public void attack(String actorId, String targetId, CombatSink sink) {
        requireOpen();
        var declared = declareAttack(actorId, targetId);

        resolveAttack(declared.actor(), declared.target(), Economy.ACTION, false, sink);
        // Multiattack: the second blow, if the first left the target up and still in reach.
        if (declared.actor().stats().has(Feature.MULTIATTACK) && isActive()) {
            var actor = state().find(actorId).orElseThrow();
            var target = state().find(targetId).orElseThrow();
            if (actor.isAlive() && target.isAlive() && !incapacitated(actorId)
                    && actor.isAdjacentTo(target)) {
                resolveAttack(actor, target, Economy.ACTION, false, sink);
            }
        }
        loosenGrapples(sink);

        if (!settle(sink)) {
            sink.diffs(List.of(new Diff.CombatChanged(view())));
        }
    }

    /**
     * After anything that can drop a creature: if one side has nobody standing, the fight ends,
     * and an empty party ends the delve. Killing the last skeleton just ends the fight.
     *
     * @return true when the fight is over
     */
    private boolean settle(CombatSink sink) {
        if (!isOver()) {
            return false;
        }
        boolean players = livingEntities().stream().anyMatch(Entity::isPlayerControlled);
        var clearing = state().travel().flatMap(t -> t.clearing());
        if (clearing.isPresent()) {
            if (!players) log.append(new Event.RegionEnded(Instant.now(), dm.model.RegionEnding.LOST));
            end(sink);
            if (players) {
                sink.clearingWon(BeatRenderer.clearingVictory(clearing.get().clearing().opponent(), thisTurn()));
                onClearingWon.run();
            }
            return true;
        }
        if (!players) {
            log.append(new Event.DelveEnded(Instant.now(), Ending.PARTY_LOST, ""));
            if (state().travel().isPresent()) {
                log.append(new Event.RegionEnded(Instant.now(), dm.model.RegionEnding.LOST));
            }
            var report = endingReport.get();
            if (report != null) {
                sink.diffs(List.of(new Diff.DelveEnded(report)));
            }
        }
        end(sink);
        return true;
    }

    private DeclaredAttack declareAttack(String actorId, String targetId) {
        var actor = requireActive(actorId);
        requireAction(actor);
        var target = state().find(targetId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + targetId));
        if (!legalTargets(actor).contains(targetId)) {
            throw new IllegalArgumentException(
                    target.name() + " is not in reach of " + actor.name());
        }
        return new DeclaredAttack(actor, target);
    }

    /**
     * {@code d20 + toHit} against AC, natural 20 doubles the damage dice, natural 1 misses
     * regardless. Advantage comes from effects ({@link #advantageFor}); what lands goes through the
     * target's defense against the attacker's damage type. No crit tables, no fumble effects.
     *
     * <p>One event, whole. Split into a damage and a death, the beat handed to the narrator loses
     * its attacker — and m0-evaluation.md §4.4 is a record of what that costs: a killing blow
     * narrated backwards, with the player's hit points draining under a scene describing the
     * opposite.
     */
    /** What an attack is made with: the melee weapon the stat block carries, or its ranged one. */
    private record Weapon(String dice, int toHit, int damageModifier, DamageType type,
                          Optional<Mastery> mastery) {
        static Weapon of(Entity actor, boolean ranged) {
            if (ranged) {
                var r = actor.stats().ranged().orElseThrow(
                        () -> new IllegalArgumentException(actor.name() + " has no ranged weapon"));
                return new Weapon(r.damageDice(), r.toHit(), r.damageModifier(), r.damageType(),
                        r.mastery());
            }
            return new Weapon(actor.damageDice(), actor.toHit(), actor.damageModifier(),
                    actor.stats().damageType(), actor.stats().mastery());
        }
    }

    private void resolveAttack(Entity actor, Entity target, Economy economy, boolean ranged,
                               CombatSink sink) {
        var weapon = Weapon.of(actor, ranged);
        var advantage = ranged ? rangedAdvantage(actor, target) : advantageFor(actor, target);
        // Corrosive Form: a melee weapon pitted by an ooze hits less often.
        int dulled = ranged ? 0 : Math.min(4, count(actor.id(), EffectKind.DULLED));
        RollResult attack = dice.roll(RollRequest.attack(actor.id(), target.id(),
                weapon.toHit() - dulled, acOf(target), advantage));
        // Improved Critical (Champion): a natural 19 is a critical hit, and a critical hit hits.
        // The roll is re-read before anyone sees it, so the tray says CRIT.
        if (actor.stats().has(Feature.IMPROVED_CRITICAL) && attack.natural() == 19
                && attack.outcome() != Outcome.CRIT) {
            attack = new RollResult(attack.request(), attack.faces(), attack.total(),
                    Outcome.CRIT);
        }
        // Steady Aim's advantage is for one attack, and so is Vex's against this target.
        endEffects(actor.id(), EffectKind.AIMING);
        endVex(actor.id(), target.id());
        // Guiding Bolt's light is spent by the next attack against it, hit or miss.
        endEffects(target.id(), EffectKind.LIT);
        open(new Window.AttackRolled(actor.id(), target.id(), attack));
        // Shield (M5 spec §14 Q5): asked only when +5 would turn this hit into a miss. The roll
        // stays as it was thrown, a hit against the AC it was thrown at; the ward turns it.
        boolean shielded = false;
        if (shieldable(target, attack)) {
            shielded = reactions.shield(target.id(), actor.id(), attack);
            log.append(new Event.ReactionAnswered(Instant.now(), target.id(), Spell.SHIELD,
                    shielded));
            if (shielded) {
                castShield(target, sink);
            }
        }

        // Preserve the original roll on AttackResolved for replay. Only the final verdict
        // drives the transcript, impact and audio, against the AC now in effect.
        var verdict = shielded ? new RollResult(RollRequest.attack(actor.id(), target.id(),
                attack.request().modifier(), acOf(target), advantage),
                attack.faces(), attack.total(), Outcome.MISS) : attack;
        sink.roll(verdict);
        boolean missed = shielded || attack.outcome() == Outcome.MISS
                || attack.outcome() == Outcome.CRIT_FAIL;
        var damageType = weapon.type();

        if (missed) {
            log.append(new Event.AttackResolved(Instant.now(), actor.id(), target.id(),
                    attack, Optional.empty(), 0, false, false, economy, damageType,
                    Optional.empty(), ranged, Optional.empty()));
            sink.beat(BeatRenderer.render(log.state(), lastAttack()));
            return;
        }

        boolean crit = attack.isCrit() || autoCrit(actor, target);
        String damageDice = crit ? doubled(weapon.dice()) : weapon.dice();
        RollResult damage = dice.roll(
                RollRequest.damage(actor.id(), damageDice, weapon.damageModifier()));
        sink.roll(damage);
        open(new Window.DamageLanding(actor.id(), target.id(), damage));

        // Extra dice on the hit: Sneak Attack, or a goblin's die for an attack with advantage.
        // A creature has one or the other, never both.
        Optional<RollResult> sneak = Optional.empty();
        String extra = sneakAttackApplies(actor, target, advantage) ? SNEAK_ATTACK_DICE
                : actor.stats().has(Feature.ADVANTAGE_DIE) && advantage == Advantage.ADVANTAGE
                ? ADVANTAGE_DIE : null;
        if (extra != null) {
            var rolled = dice.roll(RollRequest.damage(actor.id(),
                    crit ? doubled(extra) : extra, 0));
            sink.roll(rolled);
            sneak = Optional.of(rolled);
        }

        int rolledDamage = damage.total() + sneak.map(RollResult::total).orElse(0);
        int dealt = target.stats().damageTaken(damageType, Math.max(0, rolledDamage));
        var hurt = target.damaged(dealt);

        // Undead Fortitude: the first trigger on dropping to 0 (spec §4). The save rides on the
        // attack's own event, after its damage, so a replay asks for the dice in the same order.
        Optional<RollResult> fortitude = Optional.empty();
        if (!hurt.isAlive() && target.stats().has(Feature.UNDEAD_FORTITUDE)
                && damageType != DamageType.RADIANT && !crit) {
            fortitude = savingThrow(target, Ability.CON, 5 + dealt, actor.id(), sink);
            if (saved(fortitude)) {
                dealt = target.hp() - 1;
                hurt = target.damaged(dealt);
            }
        }

        log.append(new Event.AttackResolved(Instant.now(), actor.id(), target.id(),
                attack, Optional.of(damage), dealt, true, !hurt.isAlive(), economy, damageType,
                sneak, ranged, fortitude));

        sink.diffs(List.of(new Diff.StatChanged(target.id(), "hp", target.hp(), hurt.hp())));
        sink.beat(BeatRenderer.render(log.state(), lastAttack()));
        afterDamage(target.id(), List.of(dealt), actor.id(), sink);
        if (!ranged && dealt > 0 && target.stats().has(Feature.CORROSIVE_FORM)
                && count(actor.id(), EffectKind.DULLED) < 4) {
            applyEffect(target.id(), actor.id(), EffectKind.DULLED, EffectDuration.UNTIL_REMOVED);
            sink.beat(BeatRenderer.renderDulled(state(), actor.id()));
        }
        // On hit (M5 spec §4): what rides on the attack, after the damage, on a target still up.
        applyEffects(actor.id(), target.id(), actor.stats().onHit(), sink);
        mastery(actor, target, weapon.mastery(), dealt, sink);
    }

    /**
     * A ranged attack's advantage: everything melee has, then disadvantage beyond normal range and
     * with a hostile beside the shooter who can act (SRD 5.2.1). Prone is range-aware in
     * {@link #advantageFor} already.
     */
    Advantage rangedAdvantage(Entity attacker, Entity target) {
        var weapon = attacker.stats().ranged().orElseThrow();
        return advantageFor(attacker, target,
                attacker.distanceTo(target) > weapon.normalSquares() || pressed(attacker));
    }

    private boolean pressed(Entity actor) {
        return livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != actor.isPlayerControlled())
                .filter(e -> !incapacitated(e.id()))
                .anyMatch(actor::isAdjacentTo);
    }

    Advantage advantageFor(Entity attacker, Entity target) {
        return advantageFor(attacker, target, false);
    }

    /** Combine every source before cancelling. Two disadvantages never outweigh one advantage. */
    private Advantage advantageFor(Entity attacker, Entity target, boolean rangedDisadvantage) {
        var against = conditionsOn(target.id());
        var by = conditionsOn(attacker.id());
        boolean beside = attacker.isAdjacentTo(target);
        boolean advantage = has(attacker.id(), EffectKind.AIMING)
                || (attacker.stats().has(Feature.PACK_TACTICS) && allyBeside(attacker, target))
                || vexing(attacker.id(), target.id())
                || has(target.id(), EffectKind.LIT)
                || (against.contains(EffectKind.PRONE) && beside)
                || against.contains(EffectKind.BLINDED)
                || against.contains(EffectKind.PARALYZED)
                || against.contains(EffectKind.RESTRAINED)
                || against.contains(EffectKind.UNCONSCIOUS);
        boolean disadvantage = rangedDisadvantage || dodging(target.id())
                // Prone: an attack from farther than 5 feet has disadvantage (SRD 5.2.1).
                || (against.contains(EffectKind.PRONE) && !beside)
                || by.contains(EffectKind.PRONE)
                || by.contains(EffectKind.BLINDED)
                || (by.contains(EffectKind.FRIGHTENED) && fearInSight(attacker))
                || by.contains(EffectKind.POISONED)
                || by.contains(EffectKind.RESTRAINED)
                || (by.contains(EffectKind.GRAPPLED) && !grappledBy(attacker.id(), target.id()));
        return net(advantage, disadvantage);
    }

    /** A hit from within 5 feet on a paralyzed or unconscious creature is a critical hit. */
    private boolean autoCrit(Entity attacker, Entity target) {
        var against = conditionsOn(target.id());
        return attacker.isAdjacentTo(target) && (against.contains(EffectKind.PARALYZED)
                || against.contains(EffectKind.UNCONSCIOUS));
    }

    /**
     * What is on a creature, with what each condition brings: paralyzed and unconscious are
     * incapacitated too, and unconscious is prone. Derived, not stored, so ending the one ends
     * the other.
     */
    java.util.Set<EffectKind> conditionsOn(String holderId) {
        var on = java.util.EnumSet.noneOf(EffectKind.class);
        for (var effect : effectsOn(holderId)) {
            on.add(effect.kind());
        }
        if (on.contains(EffectKind.PARALYZED) || on.contains(EffectKind.UNCONSCIOUS)) {
            on.add(EffectKind.INCAPACITATED);
        }
        if (on.contains(EffectKind.UNCONSCIOUS)) {
            on.add(EffectKind.PRONE);
        }
        return on;
    }

    boolean incapacitated(String holderId) {
        return conditionsOn(holderId).contains(EffectKind.INCAPACITATED);
    }

    /** Grappled, paralyzed, restrained or unconscious: speed 0, and it cannot increase. */
    boolean speedZero(String holderId) {
        var on = conditionsOn(holderId);
        return on.contains(EffectKind.GRAPPLED) || on.contains(EffectKind.PARALYZED)
                || on.contains(EffectKind.RESTRAINED) || on.contains(EffectKind.UNCONSCIOUS)
                || on.contains(EffectKind.STEADIED);
    }

    /** SRD 5.2.1 Dodge: no benefit while incapacitated or at speed 0. */
    private boolean dodging(String holderId) {
        return has(holderId, EffectKind.DODGING) && !incapacitated(holderId)
                && !speedZero(holderId);
    }

    /** Whether {@code holderId} is grappled by {@code grapplerId}. */
    private boolean grappledBy(String holderId, String grapplerId) {
        return effectsOn(holderId).stream().anyMatch(e -> e.kind() == EffectKind.GRAPPLED
                && e.sourceId().equals(grapplerId));
    }

    /** Who frightened {@code holderId}, if anyone: the squares closer to them are closed. */
    private List<Entity> fearSources(String holderId) {
        return effectsOn(holderId).stream()
                .filter(e -> e.kind() == EffectKind.FRIGHTENED)
                .map(e -> state().find(e.sourceId()))
                .flatMap(Optional::stream)
                .filter(Entity::isAlive)
                .toList();
    }

    /** The attack just appended. Rendered from the log so the beat and the board cannot disagree. */
    private Event.AttackResolved lastAttack() {
        var events = log.events();
        for (int i = events.size() - 1; i >= 0; i--) {
            if (events.get(i) instanceof Event.AttackResolved attack) {
                return attack;
            }
        }
        throw new IllegalStateException("no attack to render");
    }

    /** {@code 1d8} becomes {@code 2d8}. The modifier is deliberately not doubled, as in 5e. */
    private static String doubled(String expression) {
        var expr = DiceExpr.parse(expression);
        return (expr.count() * 2) + "d" + expr.sides();
    }

    public void endTurn(String actorId, CombatSink sink) {
        requireOpen();
        requireActive(actorId);
        advanceTurn(sink);
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    // ---- Phase 1's verbs ----

    public void dash(String actorId, CombatSink sink) {
        takeAction(actorId, TurnAction.DASH, sink);
    }

    public void disengage(String actorId, CombatSink sink) {
        takeAction(actorId, TurnAction.DISENGAGE, sink);
    }

    public void dodge(String actorId, CombatSink sink) {
        takeAction(actorId, TurnAction.DODGE, sink);
    }

    /**
     * Dash, Disengage or Dodge: the action, then the effect it leaves. Dash's extra movement is
     * the actor's speed, carried on the event so the fold reads no stat block.
     */
    private void takeAction(String actorId, TurnAction action, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireAction(actor);
        int gained = action == TurnAction.DASH ? speed(actor) : 0;
        log.append(new Event.ActionTaken(Instant.now(), actor.id(), action, Economy.ACTION,
                gained));
        switch (action) {
            case DISENGAGE -> applyEffect(actor.id(), actor.id(), EffectKind.DISENGAGED,
                    EffectDuration.UNTIL_HOLDER_TURN_END);
            case DODGE -> applyEffect(actor.id(), actor.id(), EffectKind.DODGING,
                    EffectDuration.UNTIL_HOLDER_TURN_START);
            case DASH -> { }
        }
        sink.beat(BeatRenderer.renderAction(state(), actor.id(), action));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    // ---- Weapon mastery (M5 phase 3a) ----

    /**
     * The weapon's mastery property after a hit (SRD 5.2.1). Every property the kits carry is
     * always worth using, so it is never asked: Topple on a creature already down does nothing and
     * is not rolled.
     */
    private void mastery(Entity actor, Entity target, Optional<Mastery> property, int dealt,
                         CombatSink sink) {
        var mastery = property.orElse(null);
        var standing = state().find(target.id()).filter(Entity::isAlive).orElse(null);
        if (mastery == null || standing == null) {
            return;
        }
        switch (mastery) {
            case TOPPLE -> {
                if (!has(target.id(), EffectKind.PRONE)) {
                    applyEffects(actor.id(), target.id(), List.of(new Effect.Save(Ability.CON,
                            masteryDc(actor), List.of(new Effect.ApplyCondition(EffectKind.PRONE,
                                    EffectDuration.UNTIL_REMOVED, 0, Optional.empty())),
                            List.of())), sink);
                }
            }
            case VEX -> {
                if (dealt > 0) {
                    int round = state().combat().map(CombatRecord::round).orElse(1);
                    applyEffect(target.id(), actor.id(), EffectKind.VEXING,
                            EffectDuration.UNTIL_HOLDER_NEXT_TURN_END,
                            nextTurnEndRound(actor.id(), round), Optional.empty());
                }
            }
        }
    }

    /** 8 + the ability the attack used + proficiency, which for a hero is 8 + its to-hit. */
    private static int masteryDc(Entity actor) {
        return 8 + actor.toHit();
    }

    private boolean vexing(String holderId, String targetId) {
        return effectsOn(holderId).stream().anyMatch(e -> e.kind() == EffectKind.VEXING
                && e.sourceId().equals(targetId));
    }

    private void endVex(String holderId, String targetId) {
        for (var effect : effectsOn(holderId)) {
            if (effect.kind() == EffectKind.VEXING && effect.sourceId().equals(targetId)) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), holderId,
                        EffectKind.VEXING));
            }
        }
    }

    // ---- Class features (M5 phase 3a) ----

    /** Sneak Attack at level 3. */
    static final String SNEAK_ATTACK_DICE = "2d6";
    static final String ADVANTAGE_DIE = "1d4";

    /** Second Wind's healing die; the fighter's level is added to it. */
    static final String SECOND_WIND_DICE = "1d10";
    static final int PREGEN_LEVEL = 3;

    /** Counted features {@code actor} has left, for the view. */
    private java.util.Map<Feature, Integer> featureUsesOf(Entity actor) {
        var left = new java.util.EnumMap<Feature, Integer>(Feature.class);
        for (var feature : actor.stats().features()) {
            if (feature.isCounted()) {
                left.put(feature, state().featureUses(actor.id(), feature));
            }
        }
        return java.util.Map.copyOf(left);
    }

    /**
     * SRD 5.2.1 Sneak Attack, once a turn: a hit with advantage, or with an ally of the attacker
     * beside the target who can act, and no disadvantage. Every rogue weapon here is finesse or
     * ranged, so the weapon never disqualifies it. Solo, the ally clause waits on a party.
     */
    private boolean sneakAttackApplies(Entity actor, Entity target, Advantage advantage) {
        if (!actor.stats().has(Feature.SNEAK_ATTACK) || sneakAttackedThisTurn(actor.id())) {
            return false;
        }
        if (advantage == Advantage.ADVANTAGE) {
            return true;
        }
        return allyBeside(actor, target) && advantage != Advantage.DISADVANTAGE;
    }

    /** An ally of the attacker, able to act, beside the target: Sneak Attack and Pack Tactics. */
    private boolean allyBeside(Entity actor, Entity target) {
        return livingEntities().stream()
                .filter(e -> !e.id().equals(actor.id()))
                .filter(e -> e.isPlayerControlled() == actor.isPlayerControlled())
                .filter(e -> !incapacitated(e.id()))
                .anyMatch(e -> e.isAdjacentTo(target));
    }

    /** The events of the turn in progress: everything since the last turn began. */
    private List<Event> thisTurn() {
        var events = log.events();
        int i = events.size() - 1;
        while (i >= 0 && !(events.get(i) instanceof Event.TurnAdvanced)
                && !(events.get(i) instanceof Event.CombatStarted)) {
            i--;
        }
        return events.subList(i + 1, events.size());
    }

    private boolean sneakAttackedThisTurn(String actorId) {
        return thisTurn().stream().anyMatch(e -> e instanceof Event.AttackResolved a
                && a.actorId().equals(actorId) && a.bonusDice().isPresent());
    }

    private boolean movedThisTurn(String actorId) {
        return thisTurn().stream().anyMatch(e -> e instanceof Event.EntityMoved m
                && m.entityId().equals(actorId));
    }

    private Entity requireFeature(String actorId, Feature feature) {
        requireOpen();
        var actor = requireActive(actorId);
        requireCapable(actor);
        if (!actor.stats().has(feature)) {
            throw new IllegalArgumentException(actor.name() + " has no " + feature);
        }
        var pool = feature.pool();
        if (pool.isCounted() && state().featureUses(actor.id(), pool) <= 0) {
            throw new IllegalArgumentException(actor.name() + " has no " + feature + " left");
        }
        return actor;
    }

    private void requireBonusAction(Entity actor) {
        if (!bonusActionAvailable()) {
            throw new IllegalArgumentException(actor.name() + " has used the bonus action");
        }
    }

    /** Second Wind: a bonus action, 1d10 + fighter level back. */
    public void secondWind(String actorId, CombatSink sink) {
        var actor = requireFeature(actorId, Feature.SECOND_WIND);
        requireBonusAction(actor);
        RollResult roll = dice.roll(RollRequest.damage(actor.id(), SECOND_WIND_DICE,
                PREGEN_LEVEL));
        sink.roll(roll);
        int healed = Math.min(actor.maxHp() - actor.hp(), Math.max(0, roll.total()));
        log.append(new Event.FeatureUsed(Instant.now(), actor.id(), Feature.SECOND_WIND,
                Optional.of(roll), healed));
        var after = state().find(actor.id()).orElseThrow();
        sink.diffs(List.of(new Diff.StatChanged(actor.id(), "hp", actor.hp(), after.hp())));
        sink.beat(BeatRenderer.renderFeature(state(), actor.id(), Feature.SECOND_WIND));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /** Action Surge: one more action this turn. Offered once the first is spent. */
    public void actionSurge(String actorId, CombatSink sink) {
        var actor = requireFeature(actorId, Feature.ACTION_SURGE);
        if (actionAvailable()) {
            throw new IllegalArgumentException(actor.name() + " has not acted yet");
        }
        log.append(new Event.FeatureUsed(Instant.now(), actor.id(), Feature.ACTION_SURGE,
                Optional.empty(), 0));
        sink.beat(BeatRenderer.renderFeature(state(), actor.id(), Feature.ACTION_SURGE));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /** Steady Aim: a bonus action before moving; advantage on the next attack, speed 0. */
    public void steadyAim(String actorId, CombatSink sink) {
        var actor = requireFeature(actorId, Feature.STEADY_AIM);
        requireBonusAction(actor);
        if (movedThisTurn(actor.id())) {
            throw new IllegalArgumentException(actor.name() + " has already moved this turn");
        }
        log.append(new Event.FeatureUsed(Instant.now(), actor.id(), Feature.STEADY_AIM,
                Optional.empty(), 0));
        applyEffect(actor.id(), actor.id(), EffectKind.AIMING, EffectDuration.UNTIL_HOLDER_TURN_END);
        applyEffect(actor.id(), actor.id(), EffectKind.STEADIED,
                EffectDuration.UNTIL_HOLDER_TURN_END);
        sink.beat(BeatRenderer.renderFeature(state(), actor.id(), Feature.STEADY_AIM));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /** Cunning Action: Dash or Disengage as the bonus action. */
    public void cunningAction(String actorId, TurnAction action, CombatSink sink) {
        var actor = requireActive(actorId);
        boolean cunning = actor.stats().has(Feature.CUNNING_ACTION);
        if (!cunning && !actor.stats().has(Feature.NIMBLE_ESCAPE)) {
            throw new IllegalArgumentException(actor.name() + " has no bonus-action Dash or Disengage");
        }
        requireBonusAction(actor);
        if (action == TurnAction.DODGE) {
            throw new IllegalArgumentException("Cunning Action is Dash or Disengage");
        }
        if (!cunning && action != TurnAction.DISENGAGE) {
            throw new IllegalArgumentException("Nimble Escape is Disengage");
        }
        int gained = action == TurnAction.DASH && !speedZero(actor.id())
                ? speed(actor) : 0;
        log.append(new Event.ActionTaken(Instant.now(), actor.id(), action,
                Economy.BONUS_ACTION, gained));
        if (action == TurnAction.DISENGAGE) {
            applyEffect(actor.id(), actor.id(), EffectKind.DISENGAGED,
                    EffectDuration.UNTIL_HOLDER_TURN_END);
        }
        sink.beat(BeatRenderer.renderAction(state(), actor.id(), action));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /**
     * Shove (SRD 5.2, an Unarmed Strike option): the target makes a STR or DEX save, whichever is
     * better for it, against {@code 8 + STR + proficiency}. On a failure it is pushed a square
     * directly away or knocked prone. A push is forced movement and provokes nothing.
     */
    public void shove(String actorId, String targetId, ShoveMode mode, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireAction(actor);
        var target = state().find(targetId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + targetId));
        if (!legalTargets(actor).contains(targetId)) {
            throw new IllegalArgumentException(
                    target.name() + " is not in reach of " + actor.name());
        }
        var pushTo = pushSquare(actor, target);
        if (mode == ShoveMode.PUSH && pushTo.isEmpty()) {
            throw new IllegalArgumentException(
                    "There is no room to push " + target.name() + " back");
        }

        var saves = target.stats();
        Ability ability = saves.saveModifier(Ability.STR) >= saves.saveModifier(Ability.DEX)
                ? Ability.STR : Ability.DEX;
        int dc = 8 + actor.stats().modifier(Ability.STR) + actor.stats().proficiency();
        var save = savingThrow(target, ability, dc, actor.id(), sink);

        boolean succeeded = !saved(save) && (mode != ShoveMode.KNOCK_DOWN
                || !target.stats().conditionImmunities().contains(EffectKind.PRONE));
        var from = new Square(target.x(), target.y());
        var to = succeeded && mode == ShoveMode.PUSH ? pushTo.get() : from;
        log.append(new Event.Shoved(Instant.now(), actor.id(), target.id(), mode, ability, dc,
                save, succeeded, from.x(), from.y(), to.x(), to.y()));
        if (!to.equals(from)) {
            sink.diffs(List.of(new Diff.EntityMoved(target.id(), from.x(), from.y(),
                    to.x(), to.y())));
        }
        if (succeeded && mode == ShoveMode.KNOCK_DOWN) {
            applyCondition(actor.id(), target, new Effect.ApplyCondition(EffectKind.PRONE,
                    EffectDuration.UNTIL_REMOVED, 0, Optional.empty()), sink);
        }
        loosenGrapples(sink);
        sink.beat(BeatRenderer.renderShove(state(), lastEvent(Event.Shoved.class)));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /**
     * A saving throw: d20 + the saver's modifier for {@code ability} (proficiency where it has
     * it) against {@code dc}, rolled and handed to the sink; the caller records the outcome in its
     * own event. Empty when a condition fails it outright — paralyzed and unconscious creatures
     * fail STR and DEX saves — so no die is thrown for a result nobody could change.
     *
     * <p>Advantage: a dodging creature on a DEX save. Disadvantage: a restrained one on a DEX
     * save. One of each is a straight roll.
     */
    Optional<RollResult> savingThrow(Entity saver, Ability ability, int dc, String sourceId,
            CombatSink sink) {
        var on = conditionsOn(saver.id());
        boolean physical = ability == Ability.STR || ability == Ability.DEX;
        if (physical && (on.contains(EffectKind.PARALYZED)
                || on.contains(EffectKind.UNCONSCIOUS))) {
            return Optional.empty();
        }
        boolean advantage = ability == Ability.DEX && dodging(saver.id());
        boolean disadvantage = ability == Ability.DEX && on.contains(EffectKind.RESTRAINED);
        RollResult save = dice.roll(RollRequest.save(saver.id(), sourceId, ability,
                saver.stats().saveModifier(ability), dc, net(advantage, disadvantage)));
        sink.roll(save);
        return Optional.of(save);
    }

    /** Whether a save succeeded; an automatic failure has no roll. */
    static boolean saved(Optional<RollResult> save) {
        return save.map(r -> r.outcome() == Outcome.SUCCESS).orElse(false);
    }

    private static Advantage net(boolean advantage, boolean disadvantage) {
        if (advantage == disadvantage) {
            return Advantage.NORMAL;
        }
        return advantage ? Advantage.ADVANTAGE : Advantage.DISADVANTAGE;
    }

    /** Off the ground, for half the creature's speed. Moving while prone is not offered. */
    public void stand(String actorId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        if (!has(actor.id(), EffectKind.PRONE)) {
            throw new IllegalArgumentException(actor.name() + " is already standing");
        }
        requireCapable(actor);
        if (speedZero(actor.id())) {
            throw new IllegalArgumentException(actor.name() + " cannot move to get up");
        }
        int cost = standCost(actor);
        if (movementRemaining() < cost) {
            throw new IllegalArgumentException(
                    actor.name() + " has too little movement left to stand");
        }
        log.append(new Event.StoodUp(Instant.now(), actor.id(), cost));
        endEffects(actor.id(), EffectKind.PRONE);
        sink.beat(BeatRenderer.renderStand(state(), actor.id()));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    // ---- Grapple (M5 phase 2) ----

    /**
     * Grab an adjacent foe (SRD 5.2.1 Unarmed Strike, Grapple): the target's STR or DEX save,
     * whichever it is better at, against DC 8 + STR + proficiency. A creature holds one grapple
     * at a time; the free hand is assumed, and every creature so far is Medium.
     */
    public void grapple(String actorId, String targetId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireAction(actor);
        var target = state().find(targetId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + targetId));
        if (!legalTargets(actor).contains(targetId)) {
            throw new IllegalArgumentException(
                    target.name() + " is not in reach of " + actor.name());
        }
        if (grappling(actor.id()).isPresent()) {
            throw new IllegalArgumentException(actor.name() + " already has hold of someone");
        }
        var saves = target.stats();
        Ability ability = saves.saveModifier(Ability.STR) >= saves.saveModifier(Ability.DEX)
                ? Ability.STR : Ability.DEX;
        int dc = grappleDc(actor);
        var save = savingThrow(target, ability, dc, actor.id(), sink);
        boolean succeeded = !saved(save)
                && !target.stats().conditionImmunities().contains(EffectKind.GRAPPLED);
        log.append(new Event.Grappled(Instant.now(), actor.id(), target.id(), ability, dc, save,
                succeeded));
        if (succeeded) {
            applyEffect(actor.id(), target.id(), EffectKind.GRAPPLED, EffectDuration.UNTIL_REMOVED);
            sink.conditionLanded();
        }
        sink.beat(BeatRenderer.renderGrapple(state(), lastEvent(Event.Grappled.class)));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /**
     * A grappled creature's action to break free: Athletics, or DEX standing for Acrobatics,
     * whichever it is better at, against the grapple's DC.
     */
    public void escape(String actorId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireAction(actor);
        if (!has(actor.id(), EffectKind.GRAPPLED) && has(actor.id(), EffectKind.WEBBED)) {
            escapeWeb(actor, sink);
            return;
        }
        var hold = effectsOn(actor.id()).stream()
                .filter(e -> e.kind() == EffectKind.GRAPPLED).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(actor.name() + " is not held"));
        var grappler = state().find(hold.sourceId()).orElseThrow();
        int dc = grappleDc(grappler);
        int athletics = actor.skillModifier(dm.model.Skill.ATHLETICS);
        int dex = actor.stats().modifier(Ability.DEX);
        var request = athletics >= dex
                ? RollRequest.contest(actor.id(), grappler.id(), dm.model.Skill.ATHLETICS,
                        athletics, dc)
                : RollRequest.abilityCheck(actor.id(), grappler.id(), Ability.DEX, dex, dc);
        if (athletics >= dex && actor.stats().has(Feature.REMARKABLE_ATHLETE)) {
            request = request.withAdvantage(Advantage.ADVANTAGE);
        }
        RollResult check = dice.roll(request);
        sink.roll(check);
        boolean escaped = check.outcome() == Outcome.SUCCESS || check.outcome() == Outcome.CRIT;
        log.append(new Event.GrappleEscaped(Instant.now(), actor.id(), grappler.id(), dc, check,
                escaped));
        if (escaped) {
            log.append(new Event.EffectEnded(Instant.now(), hold.instanceId(), actor.id(),
                    EffectKind.GRAPPLED));
        }
        sink.beat(BeatRenderer.renderEscape(state(), lastEvent(Event.GrappleEscaped.class)));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /**
     * Tearing free of a web: an action and a Strength (Athletics) check against the web's DC 13.
     * SRD 5.2.1 has the web broken as an object (AC 10, 5 hp); a check stands in for that here,
     * as SRD 5.1's DC 12 Strength check did, so Escape is the one way out of anything that holds.
     */
    private void escapeWeb(Entity actor, CombatSink sink) {
        var web = effectsOn(actor.id()).stream().filter(e -> e.kind() == EffectKind.WEBBED)
                .findFirst().orElseThrow();
        var request = RollRequest.contest(actor.id(), web.sourceId(), dm.model.Skill.ATHLETICS,
                actor.skillModifier(dm.model.Skill.ATHLETICS), WEB_DC);
        if (actor.stats().has(Feature.REMARKABLE_ATHLETE)) {
            request = request.withAdvantage(Advantage.ADVANTAGE);
        }
        RollResult check = dice.roll(request);
        sink.roll(check);
        boolean escaped = check.outcome() == Outcome.SUCCESS || check.outcome() == Outcome.CRIT;
        log.append(new Event.GrappleEscaped(Instant.now(), actor.id(), web.sourceId(), WEB_DC,
                check, escaped));
        if (escaped) {
            tearWeb(actor.id());
        }
        sink.beat(BeatRenderer.renderWebEscape(state(), actor.id(), escaped));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /** Let go. Free: no action, and a grappler that is incapacitated lets go on its own. */
    public void release(String actorId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        var held = grappling(actor.id()).orElseThrow(
                () -> new IllegalArgumentException(actor.name() + " is not holding anyone"));
        log.append(new Event.GrappleReleased(Instant.now(), actor.id(), held.holderId()));
        log.append(new Event.EffectEnded(Instant.now(), held.instanceId(), held.holderId(),
                EffectKind.GRAPPLED));
        sink.beat(BeatRenderer.renderCondition(state(), held.holderId(), EffectKind.GRAPPLED,
                false));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    private static int grappleDc(Entity grappler) {
        return 8 + grappler.stats().modifier(Ability.STR) + grappler.stats().proficiency();
    }

    /** The grapple {@code grapplerId} holds, if any: the {@code GRAPPLED} effect it is source of. */
    private Optional<ActiveEffect> grappling(String grapplerId) {
        return state().combat().stream()
                .flatMap(c -> c.effects().stream())
                .filter(e -> e.kind() == EffectKind.GRAPPLED && e.sourceId().equals(grapplerId))
                .findFirst();
    }

    /**
     * A grapple ends when the grappler is incapacitated, dead or gone, or when the two are no
     * longer within reach of each other (SRD 5.2.1). Run after anything that moves, drops or
     * disables a creature.
     */
    private void loosenGrapples(CombatSink sink) {
        var held = state().combat().stream()
                .flatMap(c -> c.effects().stream())
                .filter(e -> e.kind() == EffectKind.GRAPPLED)
                .toList();
        for (var hold : held) {
            var grappler = state().find(hold.sourceId()).filter(Entity::isAlive);
            var holder = state().find(hold.holderId()).filter(Entity::isAlive);
            boolean holds = grappler.isPresent() && holder.isPresent()
                    && !incapacitated(grappler.get().id())
                    && grappler.get().isAdjacentTo(holder.get());
            if (!holds) {
                log.append(new Event.EffectEnded(Instant.now(), hold.instanceId(),
                        hold.holderId(), EffectKind.GRAPPLED));
                if (holder.isPresent()) {
                    sink.beat(BeatRenderer.renderCondition(state(), hold.holderId(),
                            EffectKind.GRAPPLED, false));
                }
            }
        }
    }

    /**
     * A potion, as the bonus action (M5 spec §15c P1-Q3). Only checks the turn; the item, the
     * count and the event are {@link GameEngine#useItem}'s, which calls this first.
     */
    void requireBonusAction(String actorId) {
        requireOpen();
        var actor = requireActive(actorId);
        requireCapable(actor);
        if (!bonusActionAvailable()) {
            throw new IllegalArgumentException(
                    actor.name() + " has already used a bonus action this turn");
        }
    }

    /** Half the creature's speed, rounded up, in squares. */
    static int standCost(Entity actor) {
        return (actor.speedSquares() + 1) / 2;
    }

    // ---- Effects ----

    private void applyEffect(String sourceId, String holderId, EffectKind kind,
                             EffectDuration duration) {
        applyEffect(sourceId, holderId, kind, duration, 0, Optional.empty());
    }

    private void applyEffect(String sourceId, String holderId, EffectKind kind,
                             EffectDuration duration, int lastRound,
                             Optional<SaveEnds> saveEnds) {
        applyEffect(sourceId, holderId, kind, duration, lastRound, saveEnds, Optional.empty());
    }

    /** @param concentrationOf the spell a concentration effect is held for, by name */
    private void applyEffect(String sourceId, String holderId, EffectKind kind,
                             EffectDuration duration, int lastRound,
                             Optional<SaveEnds> saveEnds, Optional<String> concentrationOf) {
        long applied = log.events().stream().filter(Event.EffectApplied.class::isInstance).count();
        var effect = new ActiveEffect("effect-" + (applied + 1), sourceId, holderId, kind,
                duration, concentrationOf, lastRound, saveEnds);
        log.append(new Event.EffectApplied(Instant.now(), effect));
    }

    /**
     * The interpreter (M5 spec §4): runs {@code effects} from {@code sourceId} onto
     * {@code targetId}, in order. Each save is rolled, recorded as {@link Event.SaveMade}, and
     * its branch run in turn, so the log holds the rolls in the order they were asked for.
     */
    void applyEffects(String sourceId, String targetId, List<Effect> effects, CombatSink sink) {
        for (var effect : effects) {
            var target = state().find(targetId).orElse(null);
            if (target == null || !target.isAlive()) {
                return;
            }
            switch (effect) {
                case Effect.ApplyCondition c -> applyCondition(sourceId, target, c, sink);
                case Effect.Damage d -> {
                    var roll = dice.roll(RollRequest.damage(sourceId, d.dice(), 0));
                    sink.roll(roll);
                    int dealt = target.stats().damageTaken(d.damageType(),
                            Math.max(0, roll.total()));
                    var hurt = target.damaged(dealt);
                    log.append(new Event.EffectDamage(Instant.now(), sourceId, targetId, roll,
                            d.damageType(), dealt, !hurt.isAlive()));
                    sink.diffs(List.of(new Diff.StatChanged(targetId, "hp", target.hp(),
                            hurt.hp())));
                    sink.beat(BeatRenderer.renderEffectDamage(state(),
                            lastEvent(Event.EffectDamage.class)));
                    afterDamage(targetId, List.of(dealt), sourceId, sink);
                }
                case Effect.Save save -> {
                    var roll = savingThrow(target, save.ability(), save.dc(), sourceId, sink);
                    boolean saved = saved(roll);
                    log.append(new Event.SaveMade(Instant.now(), targetId, sourceId,
                            save.ability(), save.dc(), roll, saved, Optional.empty()));
                    applyEffects(sourceId, targetId, saved ? save.onSuccess() : save.onFail(),
                            sink);
                }
            }
        }
    }

    /**
     * One condition onto {@code target}, unless it is immune. Unconscious brings prone with it as
     * an effect of its own, because a creature is still prone when it wakes (SRD 5.2.1).
     */
    private void applyCondition(String sourceId, Entity target, Effect.ApplyCondition c,
            CombatSink sink) {
        if (target.stats().conditionImmunities().contains(c.kind())) {
            return;
        }
        // Knocked down while already down is no new condition (a wolf's bite on a prone hero).
        if (c.kind() == EffectKind.PRONE && has(target.id(), EffectKind.PRONE)) {
            return;
        }
        if (c.kind() == EffectKind.CORRODED) {
            if (acOf(target) > 10) {
                applyEffect(sourceId, target.id(), EffectKind.CORRODED,
                        EffectDuration.UNTIL_REMOVED);
                sink.beat(BeatRenderer.renderCorroded(state(), target.id()));
            }
            return;
        }
        int round = state().combat().map(CombatRecord::round).orElse(1);
        int lastRound = c.rounds() == 0 ? 0 : round + c.rounds() - 1;
        if (c.duration() == EffectDuration.UNTIL_HOLDER_NEXT_TURN_END) {
            lastRound = nextTurnEndRound(target.id(), round);
        }
        var duration = c.duration() == EffectDuration.UNTIL_HOLDER_NEXT_TURN_END
                ? EffectDuration.UNTIL_REMOVED : c.duration();
        applyEffect(sourceId, target.id(), c.kind(), duration, lastRound, c.saveEnds());
        if (c.kind() == EffectKind.UNCONSCIOUS && !has(target.id(), EffectKind.PRONE)) {
            applyEffect(sourceId, target.id(), EffectKind.PRONE, EffectDuration.UNTIL_REMOVED);
        }
        if (c.kind().isCondition()) {
            sink.conditionLanded();
            sink.beat(BeatRenderer.renderCondition(state(), target.id(), c.kind(), true));
        }
        if (incapacitated(target.id())) {
            endConcentration(target.id(), sink);
            endTurnedBy(target.id(), sink);
        }
        loosenGrapples(sink);
    }

    /**
     * The round whose end of {@code holderId}'s turn is "the end of its next turn": the next round
     * if the holder has already had its turn this round (or is having it), this one otherwise.
     */
    private int nextTurnEndRound(String holderId, int round) {
        var combat = state().combat().orElse(null);
        if (combat == null) {
            return round;
        }
        int holder = indexOf(combat.order(), holderId);
        int active = indexOf(combat.order(), combat.activeId());
        return holder > active ? round : round + 1;
    }

    /**
     * The end of {@code holderId}'s turn in {@code round}: each "save ends" effect it holds gets
     * its repeat save, and anything whose last round this is runs out. A save that ends it ends
     * it before the round limit is looked at, so one effect never ends twice.
     */
    private void endOfTurnEffects(String holderId, int round, CombatSink sink) {
        for (var effect : effectsOn(holderId)) {
            var holder = state().find(holderId).orElse(null);
            if (holder == null || !holder.isAlive()) {
                return;
            }
            boolean ended = false;
            if (effect.saveEnds().isPresent()) {
                var ends = effect.saveEnds().get();
                var roll = savingThrow(holder, ends.ability(), ends.dc(), effect.sourceId(), sink);
                boolean saved = saved(roll);
                log.append(new Event.SaveMade(Instant.now(), holderId, effect.sourceId(),
                        ends.ability(), ends.dc(), roll, saved,
                        Optional.of(effect.instanceId())));
                ended = saved;
            }
            if (!ended && effect.lastRound() > 0 && round >= effect.lastRound()) {
                ended = true;
            }
            if (ended) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), holderId,
                        effect.kind()));
                if (effect.kind().isCondition() && !has(holderId, effect.kind())) {
                    sink.beat(BeatRenderer.renderCondition(state(), holderId, effect.kind(),
                            false));
                    sink.conditionEnded();
                }
            }
        }
    }

    /** Ends every effect of {@code kind} on {@code holderId}, one event each, oldest first. */
    private void endEffects(String holderId, EffectKind kind) {
        for (var effect : effectsOn(holderId)) {
            if (effect.kind() == kind) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), holderId,
                        kind));
            }
        }
    }

    private void endEffectsLasting(String holderId, EffectDuration duration) {
        for (var effect : effectsOn(holderId)) {
            if (effect.duration() == duration) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), holderId,
                        effect.kind()));
            }
        }
    }

    private List<ActiveEffect> effectsOn(String holderId) {
        return state().combat().map(c -> c.effectsOn(holderId)).orElse(List.of());
    }

    public boolean has(String holderId, EffectKind kind) {
        return state().combat().map(c -> c.has(holderId, kind)).orElse(false);
    }

    private boolean hasReaction(String entityId) {
        return !incapacitated(entityId)
                && state().combat().map(c -> c.hasReaction(entityId)).orElse(false);
    }

    private <E extends Event> E lastEvent(Class<E> type) {
        var events = log.events();
        for (int i = events.size() - 1; i >= 0; i--) {
            if (type.isInstance(events.get(i))) {
                return type.cast(events.get(i));
            }
        }
        throw new IllegalStateException("no " + type.getSimpleName() + " in the log");
    }

    // ---- Spells (M5 phase 3b) ----

    /**
     * Casts {@code spell} at {@code targetId}, from the lowest slot that holds it (no upcasting:
     * a slot level would be a choice the bar has no room for yet). One event carries every die the
     * spell threw; what it leaves behind (light, a chill, a ward) follows as effects.
     */
    public void cast(String actorId, Spell spell, String targetId, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireCapable(actor);
        var option = spellOptions(actor).stream().filter(o -> o.spell() == spell).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        actor.name() + " cannot cast " + spell.label() + " now"));
        if (option.area()) {
            throw new IllegalArgumentException(spell.label() + " is aimed at a square");
        }
        var target = state().find(targetId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + targetId));
        if (!option.targets().contains(targetId)) {
            throw new IllegalArgumentException(
                    actor.name() + " cannot cast " + spell.label() + " at " + target.name());
        }
        // Starting a second concentration spell ends the first (SRD 5.2.1).
        if (spell.concentration()) {
            endConcentration(actor.id(), sink);
        }
        var stats = actor.stats();
        var rolls = new ArrayList<RollResult>();
        var dealt = new ArrayList<Integer>();
        int hits = 0;
        int hp = target.hp();
        boolean crit = false;
        var type = spell.damageType().orElse(DamageType.FORCE);
        switch (spell.shape()) {
            case ATTACK -> {
                for (int i = 0; i < spell.count() && hp > 0; i++) {
                    var advantage = spellAdvantage(actor, target);
                    var attack = dice.roll(RollRequest.attack(actor.id(), target.id(),
                            stats.spellAttackBonus(), acOf(target), advantage));
                    endEffects(target.id(), EffectKind.LIT);
                    sink.roll(attack);
                    rolls.add(attack);
                    if (attack.outcome() == Outcome.MISS
                            || attack.outcome() == Outcome.CRIT_FAIL) {
                        if (potent(actor, spell)) {
                            int grazed = graze(actor, target, spell, type, rolls, sink);
                            dealt.add(grazed);
                            hp -= grazed;
                        }
                        continue;
                    }
                    crit |= attack.isCrit();
                    var damage = dice.roll(RollRequest.damage(actor.id(), attack.isCrit()
                            ? doubled(spell.dice().orElseThrow()) : spell.dice().orElseThrow(), 0));
                    sink.roll(damage);
                    rolls.add(damage);
                    int taken = target.stats().damageTaken(type, Math.max(0, damage.total()));
                    dealt.add(taken);
                    hp -= taken;
                    hits++;
                }
            }
            case SAVE -> {
                int dc = stats.spellSaveDc();
                var save = savingThrow(target, spell.save().orElseThrow(), dc, actor.id(), sink);
                save.ifPresent(rolls::add);
                if (saved(save) && potent(actor, spell)) {
                    int grazed = graze(actor, target, spell, type, rolls, sink);
                    dealt.add(grazed);
                    hp -= grazed;
                }
                if (!saved(save)) {
                    var damage = dice.roll(RollRequest.damage(actor.id(),
                            spell.dice().orElseThrow(), 0));
                    sink.roll(damage);
                    rolls.add(damage);
                    int taken = target.stats().damageTaken(type, Math.max(0, damage.total()));
                    dealt.add(taken);
                    hp -= taken;
                    hits = 1;
                }
            }
            case AUTO_HIT -> {
                // Three darts at one creature: thrown together, so the tray shows three dice.
                var damage = dice.roll(RollRequest.damage(actor.id(),
                        spell.count() + spell.dice().orElseThrow().substring(1),
                        spell.count() * spell.flatPerThrow()));
                sink.roll(damage);
                rolls.add(damage);
                int taken = target.stats().damageTaken(type, Math.max(0, damage.total()));
                dealt.add(taken);
                hp -= taken;
                hits = spell.count();
            }
            case HEAL -> {
                // Disciple of Life: a slot's healing restores 2 + the slot's level more.
                int disciple = option.slotLevel() > 0 && stats.has(Feature.DISCIPLE_OF_LIFE)
                        ? 2 + option.slotLevel() : 0;
                var healing = dice.roll(RollRequest.damage(actor.id(), spell.dice().orElseThrow(),
                        stats.modifier(stats.spellcasting().orElseThrow().ability()) + disciple));
                sink.roll(healing);
                rolls.add(healing);
                hp = Math.min(target.maxHp(), hp + Math.max(0, healing.total()));
            }
            case WARD -> { }
        }
        // Undead Fortitude, as a blade's: after the damage, on the cast's own event.
        if (hp <= 0 && !dealt.isEmpty() && target.stats().has(Feature.UNDEAD_FORTITUDE)
                && type != DamageType.RADIANT && !crit) {
            int total = dealt.stream().mapToInt(Integer::intValue).sum();
            var fortitude = savingThrow(target, Ability.CON, 5 + total, actor.id(), sink);
            fortitude.ifPresent(rolls::add);
            if (saved(fortitude)) {
                hp = 1;
            }
        }
        int change = Math.max(0, hp) - target.hp();
        boolean killed = hp <= 0 && change < 0;
        log.append(new Event.SpellCast(Instant.now(), actor.id(), target.id(), spell,
                option.slotLevel(), rolls, hits, change, killed));
        if (change != 0) {
            sink.diffs(List.of(new Diff.StatChanged(target.id(), "hp", target.hp(),
                    target.hp() + change)));
        }
        sink.beat(BeatRenderer.renderSpell(state(), lastEvent(Event.SpellCast.class)));
        if (option.slotLevel() > 0) {
            sink.slotSpent();
        }

        boolean alive = state().find(target.id()).filter(Entity::isAlive).isPresent();
        int round = state().combat().map(CombatRecord::round).orElse(1);
        if (alive && hits > 0 && spell == Spell.GUIDING_BOLT) {
            applyEffect(actor.id(), target.id(), EffectKind.LIT,
                    EffectDuration.UNTIL_SOURCE_TURN_END, round + 1, Optional.empty());
        }
        if (alive && hits > 0 && spell == Spell.RAY_OF_FROST) {
            applyEffect(actor.id(), target.id(), EffectKind.CHILLED,
                    EffectDuration.UNTIL_SOURCE_TURN_START, 0, Optional.empty());
        }
        if (spell == Spell.SHIELD_OF_FAITH) {
            applyEffect(actor.id(), target.id(), EffectKind.WARDED, EffectDuration.CONCENTRATION,
                    0, Optional.empty(), Optional.of(spell.name()));
        }
        afterDamage(target.id(), dealt, actor.id(), sink);
        loosenGrapples(sink);
        if (!settle(sink)) {
            sink.diffs(List.of(new Diff.CombatChanged(view())));
        }
    }

    /** An ooze's eaten armor: -1 AC a stack, never taking it below 10. */
    private int corrosion(Entity entity) {
        int stacks = count(entity.id(), EffectKind.CORRODED);
        return stacks == 0 ? 0 : Math.min(stacks, Math.max(0, entity.ac() - 10));
    }

    /** How many of {@code kind} {@code holderId} holds: the stacking effects count. */
    int count(String holderId, EffectKind kind) {
        return (int) effectsOn(holderId).stream().filter(e -> e.kind() == kind).count();
    }

    // ---- The giant spider's web (M5 phase 3b) ----

    /** Whether {@code spider} can web {@code target} now: a use, the action, 60 feet, sight. */
    boolean canWeb(Entity spider, Entity target) {
        return spider.stats().has(Feature.WEB)
                && state().featureUses(spider.id(), Feature.WEB) > 0
                && actionAvailable() && !incapacitated(spider.id())
                && spider.distanceTo(target) <= 12 && inSight(spider, target)
                && !has(target.id(), EffectKind.WEBBED);
    }

    /** Web: DEX save DC 13, or restrained in it until the creature tears free. */
    public void web(String actorId, String targetId, CombatSink sink) {
        requireOpen();
        var spider = requireActive(actorId);
        var target = state().find(targetId).orElseThrow(
                () -> new IllegalArgumentException("No such entity: " + targetId));
        if (!canWeb(spider, target)) {
            throw new IllegalArgumentException(spider.name() + " cannot web " + target.name());
        }
        log.append(new Event.FeatureUsed(Instant.now(), spider.id(), Feature.WEB,
                Optional.empty(), 0));
        sink.beat(BeatRenderer.renderWeb(state(), spider.id(), target.id()));
        var roll = savingThrow(target, Ability.DEX, WEB_DC, spider.id(), sink);
        boolean saved = saved(roll);
        log.append(new Event.SaveMade(Instant.now(), target.id(), spider.id(), Ability.DEX,
                WEB_DC, roll, saved, Optional.empty()));
        if (!saved && !target.stats().conditionImmunities().contains(EffectKind.RESTRAINED)) {
            applyEffect(spider.id(), target.id(), EffectKind.WEBBED, EffectDuration.UNTIL_REMOVED);
            applyCondition(spider.id(), target, new Effect.ApplyCondition(EffectKind.RESTRAINED,
                    EffectDuration.UNTIL_REMOVED, 0, Optional.empty()), sink);
        }
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    static final int WEB_DC = 13;

    /** A web torn: the restraint it brought and its mark both end. */
    private void tearWeb(String holderId) {
        var web = effectsOn(holderId).stream().filter(e -> e.kind() == EffectKind.WEBBED)
                .findFirst().orElse(null);
        if (web == null) {
            return;
        }
        for (var effect : effectsOn(holderId)) {
            if (effect.sourceId().equals(web.sourceId()) && (effect.kind() == EffectKind.WEBBED
                    || effect.kind() == EffectKind.RESTRAINED)) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), holderId,
                        effect.kind()));
            }
        }
    }

    /** At the start of its turn, a creature whose Web is spent rolls to get it back. */
    private void recharge(String id) {
        var creature = state().find(id).orElse(null);
        if (creature == null || !creature.stats().has(Feature.WEB)
                || state().featureUses(id, Feature.WEB) > 0) {
            return;
        }
        var roll = dice.roll(RollRequest.damage(id, "1d6", 0));
        log.append(new Event.Recharged(Instant.now(), id, Feature.WEB, roll, roll.total() >= 5));
    }

    /** Potent Cantrip: an evoker's damaging cantrip still deals half on a miss or a save. */
    private static boolean potent(Entity caster, Spell spell) {
        return spell.level() == 0 && spell.dice().isPresent()
                && caster.stats().has(Feature.POTENT_CANTRIP);
    }

    /** Half a cantrip's damage, rolled and recorded, for a miss or a save. */
    private int graze(Entity caster, Entity target, Spell spell, DamageType type,
                      List<RollResult> rolls, CombatSink sink) {
        var damage = dice.roll(RollRequest.damage(caster.id(), spell.dice().orElseThrow(), 0));
        sink.roll(damage);
        rolls.add(damage);
        return target.stats().damageTaken(type, Math.max(0, damage.total()) / 2);
    }

    /** Whether {@code target} could turn {@code attack} with Shield now. */
    private boolean shieldable(Entity target, RollResult attack) {
        return attack.outcome() == Outcome.HIT
                && target.stats().spellcasting().filter(c -> c.spells().contains(Spell.SHIELD))
                        .isPresent()
                && hasReaction(target.id())
                && lowestSlot(target.id(), Spell.SHIELD.level()) > 0
                && attack.total() < acOf(target) + 5;
    }

    /** Shield: the reaction and a slot, and +5 AC until the start of the caster's next turn. */
    private void castShield(Entity caster, CombatSink sink) {
        int slot = lowestSlot(caster.id(), Spell.SHIELD.level());
        log.append(new Event.SpellCast(Instant.now(), caster.id(), caster.id(), Spell.SHIELD,
                slot, List.of(), 0, 0, false));
        applyEffect(caster.id(), caster.id(), EffectKind.SHIELDED,
                EffectDuration.UNTIL_HOLDER_TURN_START);
        sink.beat(BeatRenderer.renderSpell(state(), lastEvent(Event.SpellCast.class)));
        sink.slotSpent();
    }

    // ---- Channel Divinity (M5 phase 3b) ----

    /** Undead hostile to {@code actor} within 30 feet: what Turn Undead would turn. */
    private List<Entity> turnable(Entity actor) {
        return livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != actor.isPlayerControlled())
                .filter(e -> e.stats().has(Feature.UNDEAD))
                .filter(e -> actor.distanceTo(e) <= 6)
                .filter(e -> !has(e.id(), EffectKind.TURNED))
                .sorted(Comparator.comparing(Entity::id))
                .toList();
    }

    /**
     * Turn Undead: each Undead within 30 feet makes a WIS save against the cleric's spell save DC
     * or is turned for a minute: frightened, incapacitated, and fleeing. Any damage ends it early.
     */
    public void turnUndead(String actorId, CombatSink sink) {
        requireOpen();
        var actor = requireFeature(actorId, Feature.TURN_UNDEAD);
        requireAction(actor);
        var undead = turnable(actor);
        if (undead.isEmpty()) {
            throw new IllegalArgumentException("Nothing undead is near enough to turn");
        }
        log.append(new Event.FeatureUsed(Instant.now(), actor.id(), Feature.TURN_UNDEAD,
                Optional.empty(), 0));
        sink.beat(BeatRenderer.renderFeature(state(), actor.id(), Feature.TURN_UNDEAD));
        int dc = actor.stats().spellSaveDc();
        int round = state().combat().map(CombatRecord::round).orElse(1);
        var saves = new CombatSink.Buffer();
        for (var creature : undead) {
            var roll = savingThrow(creature, Ability.WIS, dc, actor.id(), saves);
            boolean saved = saved(roll);
            log.append(new Event.SaveMade(Instant.now(), creature.id(), actor.id(), Ability.WIS,
                    dc, roll, saved, Optional.empty()));
            if (saved) {
                sink.beat(BeatRenderer.renderTurned(state(), creature.id(), false));
                continue;
            }
            applyEffect(actor.id(), creature.id(), EffectKind.TURNED,
                    EffectDuration.UNTIL_REMOVED, round + 9, Optional.empty());
            for (var kind : List.of(EffectKind.FRIGHTENED, EffectKind.INCAPACITATED)) {
                if (!creature.stats().conditionImmunities().contains(kind)) {
                    applyEffect(actor.id(), creature.id(), kind, EffectDuration.UNTIL_REMOVED,
                            round + 9, Optional.empty());
                }
            }
            sink.conditionLanded();
            sink.beat(BeatRenderer.renderTurned(state(), creature.id(), true));
        }
        sink.saves(saves.collectedRolls());
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /**
     * Preserve Life, alone: a bloodied cleric heals up to half its maximum, 15 at most. The party
     * is one hero, so the "bloodied creatures within 30 feet" are the cleric.
     */
    public void preserveLife(String actorId, CombatSink sink) {
        requireOpen();
        var actor = requireFeature(actorId, Feature.PRESERVE_LIFE);
        requireAction(actor);
        int healed = preservable(actor);
        if (healed <= 0) {
            throw new IllegalArgumentException(actor.name() + " is not bloodied");
        }
        log.append(new Event.FeatureUsed(Instant.now(), actor.id(), Feature.PRESERVE_LIFE,
                Optional.empty(), healed));
        sink.diffs(List.of(new Diff.StatChanged(actor.id(), "hp", actor.hp(),
                actor.hp() + healed)));
        sink.beat(BeatRenderer.renderFeature(state(), actor.id(), Feature.PRESERVE_LIFE));
        sink.diffs(List.of(new Diff.CombatChanged(view())));
    }

    /** What Preserve Life would restore now: up to half the maximum, 15 at most. */
    private static int preservable(Entity actor) {
        int cap = actor.maxHp() / 2;
        return actor.hp() > cap ? 0 : Math.min(15, cap - actor.hp());
    }

    /** Turning ends on its holder: the fear, the incapacity and the flight, all at once. */
    private void endTurning(String holderId, CombatSink sink) {
        var turned = effectsOn(holderId).stream().filter(e -> e.kind() == EffectKind.TURNED)
                .findFirst().orElse(null);
        if (turned == null) {
            return;
        }
        for (var effect : effectsOn(holderId)) {
            if (effect.sourceId().equals(turned.sourceId()) && (effect.kind() == EffectKind.TURNED
                    || effect.kind() == EffectKind.FRIGHTENED
                    || effect.kind() == EffectKind.INCAPACITATED)) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), holderId,
                        effect.kind()));
            }
        }
        sink.beat(BeatRenderer.renderTurnEnded(state(), holderId));
        sink.conditionEnded();
    }

    /** The cleric is down or incapacitated: everything it turned stops fleeing. */
    private void endTurnedBy(String sourceId, CombatSink sink) {
        var combat = state().combat().orElse(null);
        if (combat == null) {
            return;
        }
        combat.effects().stream()
                .filter(e -> e.kind() == EffectKind.TURNED && e.sourceId().equals(sourceId))
                .map(ActiveEffect::holderId).distinct().toList()
                .forEach(holder -> endTurning(holder, sink));
    }

    /** The turner of a turned creature, if it is turned. */
    Optional<String> turnedBy(String holderId) {
        return effectsOn(holderId).stream().filter(e -> e.kind() == EffectKind.TURNED)
                .map(ActiveEffect::sourceId).findFirst();
    }

    /**
     * Where {@code actorId} can aim {@code spell} now, and what each aim covers: the read-only
     * answer to picking an area spell (M5 spec §10a, §14 Q9). Emits nothing.
     */
    public List<dm.model.Footprint> footprints(String actorId, Spell spell) {
        var actor = activeEntity().filter(a -> a.id().equals(actorId)).orElse(null);
        if (actor == null || actor.stats().spellcasting()
                .filter(c -> c.spells().contains(spell)).isEmpty()) {
            return List.of();
        }
        return footprints(actor, spell);
    }

    private List<dm.model.Footprint> footprints(Entity caster, Spell spell) {
        if (spell.area() == Spell.Area.NONE) {
            return List.of();
        }
        var room = terrain();
        var from = new Square(caster.x(), caster.y());
        var aims = new ArrayList<Square>();
        if (spell.area() == Spell.Area.CONE) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx != 0 || dy != 0) {
                        aims.add(new Square(from.x() + dx, from.y() + dy));
                    }
                }
            }
        } else {
            for (int y = 0; y < room.height(); y++) {
                for (int x = 0; x < room.width(); x++) {
                    var aim = new Square(x, y);
                    if (chebyshev(from, aim) <= spell.rangeSquares() && !room.isObstructed(x, y)
                            && LineOfSight.clear(from, aim, room::blocksSight)) {
                        aims.add(aim);
                    }
                }
            }
        }
        var footprints = new ArrayList<dm.model.Footprint>();
        for (var aim : aims) {
            // A cone spreads from the caster; a sphere from its centre. Walls and anything that
            // blocks sight stop it: a square the origin cannot see is not in the area.
            var origin = spell.area() == Spell.Area.CONE ? from : aim;
            var squares = Areas.template(spell, from, aim).stream()
                    .filter(s -> s.x() >= 0 && s.y() >= 0 && s.x() < room.width()
                            && s.y() < room.height())
                    .filter(s -> !room.isObstructed(s.x(), s.y()))
                    .filter(s -> LineOfSight.clear(origin, s, room::blocksSight))
                    .toList();
            if (!squares.isEmpty()) {
                footprints.add(new dm.model.Footprint(aim, squares));
            }
        }
        return List.copyOf(footprints);
    }

    /**
     * Casts an area spell aimed at {@code (x, y)}: every creature in the footprint saves, one
     * damage roll is shared (SRD 5.2.1), and a creature that saved takes half. The caster is not
     * spared if it stands in its own sphere.
     */
    public void castArea(String actorId, Spell spell, int x, int y, CombatSink sink) {
        requireOpen();
        var actor = requireActive(actorId);
        requireCapable(actor);
        var option = spellOptions(actor).stream().filter(o -> o.spell() == spell && o.area())
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        actor.name() + " cannot cast " + spell.label() + " now"));
        var aim = new Square(x, y);
        var footprint = footprints(actor, spell).stream().filter(f -> f.aim().equals(aim))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        spell.label() + " cannot be aimed there"));
        var caught = livingEntities().stream()
                .filter(e -> footprint.squares().contains(new Square(e.x(), e.y())))
                .sorted(Comparator.comparing(Entity::id))
                .toList();
        var stats = actor.stats();
        int dc = stats.spellSaveDc();
        var type = spell.damageType().orElse(DamageType.FORCE);
        var rolls = new ArrayList<RollResult>();
        var saves = new ArrayList<Boolean>();
        var group = new CombatSink.Buffer();
        for (var creature : caught) {
            var save = savingThrow(creature, spell.save().orElseThrow(), dc, actor.id(), group);
            saves.add(saved(save));
        }
        rolls.addAll(group.collectedRolls());
        sink.saves(group.collectedRolls());
        var hits = new ArrayList<Event.AreaHit>();
        if (!caught.isEmpty()) {
            var damage = dice.roll(RollRequest.damage(actor.id(), spell.dice().orElseThrow(), 0));
            sink.roll(damage);
            rolls.add(damage);
            for (int i = 0; i < caught.size(); i++) {
                var creature = caught.get(i);
                int rolled = Math.max(0, damage.total());
                int taken = creature.stats().damageTaken(type, saves.get(i) ? rolled / 2 : rolled);
                int dealt = Math.min(taken, creature.hp());
                if (dealt >= creature.hp() && creature.stats().has(Feature.UNDEAD_FORTITUDE)
                        && type != DamageType.RADIANT && taken > 0) {
                    var fortitude = savingThrow(creature, Ability.CON, 5 + taken, actor.id(),
                            sink);
                    fortitude.ifPresent(rolls::add);
                    if (saved(fortitude)) {
                        dealt = creature.hp() - 1;
                    }
                }
                hits.add(new Event.AreaHit(creature.id(), saves.get(i), dealt,
                        dealt >= creature.hp()));
            }
        }
        log.append(new Event.AreaSpellCast(Instant.now(), actor.id(), spell, option.slotLevel(),
                x, y, rolls, hits));
        for (var hit : hits) {
            if (hit.dealt() > 0) {
                int before = caught.stream().filter(c -> c.id().equals(hit.targetId()))
                        .findFirst().orElseThrow().hp();
                sink.diffs(List.of(new Diff.StatChanged(hit.targetId(), "hp", before,
                        before - hit.dealt())));
            }
        }
        sink.beat(BeatRenderer.renderArea(state(), lastEvent(Event.AreaSpellCast.class)));
        if (option.slotLevel() > 0) {
            sink.slotSpent();
        }
        for (var hit : hits) {
            afterDamage(hit.targetId(), List.of(hit.dealt()), actor.id(), sink);
        }
        loosenGrapples(sink);
        if (!settle(sink)) {
            sink.diffs(List.of(new Diff.CombatChanged(view())));
        }
    }

    /**
     * The spells {@code actor} can cast now: the action or bonus action it needs is open, a slot
     * holds it, no slot has been spent this turn already (SRD 5.2.1: one spell slot a turn), and
     * someone is in range and in sight. A heal is offered only at someone hurt, a ward only at
     * someone it is not already on.
     */
    List<SpellOption> spellOptions(Entity actor) {
        var casting = actor.stats().spellcasting().orElse(null);
        if (casting == null || incapacitated(actor.id())) {
            return List.of();
        }
        boolean slotSpent = thisTurn().stream().anyMatch(e -> e instanceof Event.SpellCast c
                && c.actorId().equals(actor.id()) && c.slotLevel() > 0);
        var options = new ArrayList<SpellOption>();
        for (var spell : casting.spells()) {
            if (spell.casting() == Spell.Casting.REACTION) {
                continue;
            }
            boolean economy = spell.casting() == Spell.Casting.ACTION ? actionAvailable()
                    : bonusActionAvailable();
            if (!economy) {
                continue;
            }
            int slot = 0;
            if (spell.level() > 0) {
                if (slotSpent) {
                    continue;
                }
                slot = lowestSlot(actor.id(), spell.level());
                if (slot == 0) {
                    continue;
                }
            }
            if (spell.area() != Spell.Area.NONE) {
                if (!footprints(actor, spell).isEmpty()) {
                    options.add(new SpellOption(spell, slot, List.of(), true));
                }
                continue;
            }
            var targets = spellTargets(actor, spell);
            if (!targets.isEmpty()) {
                options.add(new SpellOption(spell, slot, targets, false));
            }
        }
        return List.copyOf(options);
    }

    private List<String> spellTargets(Entity actor, Spell spell) {
        return livingEntities().stream()
                .filter(e -> spell.onAllies() == (e.isPlayerControlled() == actor.isPlayerControlled()))
                .filter(e -> e.id().equals(actor.id()) || actor.distanceTo(e) <= spell.rangeSquares())
                .filter(e -> e.id().equals(actor.id()) || inSight(actor, e))
                .filter(e -> spell.shape() != Spell.Shape.HEAL || e.hp() < e.maxHp())
                .filter(e -> spell.shape() != Spell.Shape.WARD || !has(e.id(), EffectKind.WARDED))
                .map(Entity::id)
                .toList();
    }

    /** The lowest slot level at or above {@code level} with a slot left; 0 when none. */
    private int lowestSlot(String casterId, int level) {
        for (int slot = level; slot <= 9; slot++) {
            if (state().spellSlots(casterId, slot) > 0) {
                return slot;
            }
        }
        return 0;
    }

    private java.util.Map<Integer, Integer> slotsOf(Entity actor) {
        return state().spellSlots().getOrDefault(actor.id(), java.util.Map.of());
    }

    /** A ranged spell attack: a ranged attack's disadvantage with an able foe beside the caster. */
    private Advantage spellAdvantage(Entity caster, Entity target) {
        return advantageFor(caster, target, pressed(caster));
    }

    /** Its armour class now: Shield of Faith adds 2. */
    int acOf(Entity entity) {
        return entity.ac() + (has(entity.id(), EffectKind.WARDED) ? 2 : 0)
                + (has(entity.id(), EffectKind.SHIELDED) ? 5 : 0)
                - corrosion(entity);
    }

    /** Its speed in squares this turn: Ray of Frost's chill takes 10 feet off. */
    int speed(Entity entity) {
        return Math.max(0, entity.speedSquares() - (has(entity.id(), EffectKind.CHILLED) ? 2 : 0));
    }

    /**
     * After damage lands on {@code targetId}: a creature that dropped stops concentrating, and one
     * still up makes a CON save for each blow (DC 10 or half the damage, at most 30), until one
     * fails (SRD 5.2.1).
     */
    private void afterDamage(String targetId, List<Integer> blows, String sourceId,
                             CombatSink sink) {
        var target = state().find(targetId).orElse(null);
        if (target == null) {
            return;
        }
        if (blows.stream().anyMatch(b -> b > 0)) {
            endTurning(targetId, sink);
        }
        if (!target.isAlive()) {
            endConcentration(targetId, sink);
            endTurnedBy(targetId, sink);
            return;
        }
        for (int blow : blows) {
            var held = concentrationOf(targetId);
            if (held.isEmpty() || blow <= 0) {
                return;
            }
            int dc = Math.min(30, Math.max(10, blow / 2));
            var roll = savingThrow(target, Ability.CON, dc, sourceId, sink);
            boolean kept = saved(roll);
            log.append(new Event.SaveMade(Instant.now(), targetId, sourceId, Ability.CON, dc,
                    roll, kept, Optional.of(held.get(0).instanceId())));
            if (!kept) {
                endConcentration(targetId, sink);
                return;
            }
        }
    }

    /** What {@code casterId} is concentrating on: the effects it holds by concentration. */
    private List<ActiveEffect> concentrationOf(String casterId) {
        return state().combat().map(c -> c.effects().stream()
                .filter(e -> e.sourceId().equals(casterId)
                        && e.duration() == EffectDuration.CONCENTRATION)
                .toList()).orElse(List.of());
    }

    /** Concentration ends: every effect it held ends with it, and the narrator is told once. */
    private void endConcentration(String casterId, CombatSink sink) {
        var held = concentrationOf(casterId);
        for (var effect : held) {
            log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(), effect.holderId(),
                    effect.kind()));
        }
        held.stream().flatMap(e -> e.concentrationOf().stream()).findFirst()
                .map(Spell::valueOf)
                .ifPresent(spell -> sink.beat(
                        BeatRenderer.renderConcentrationLost(state(), casterId, spell)));
    }

    /** Ends effects {@code sourceId} holds open with {@code duration}, up to {@code round}. */
    private void endSourced(String sourceId, EffectDuration duration, int round) {
        var combat = state().combat().orElse(null);
        if (combat == null) {
            return;
        }
        for (var effect : combat.effects()) {
            if (effect.sourceId().equals(sourceId) && effect.duration() == duration
                    && (effect.lastRound() == 0 || effect.lastRound() <= round)) {
                log.append(new Event.EffectEnded(Instant.now(), effect.instanceId(),
                        effect.holderId(), effect.kind()));
            }
        }
    }

    // ---- The skeleton's turn ----

    /**
     * Runs every consecutive non-player turn, ending each one.
     *
     * <p>{@code beat} is the pause between a creature closing the distance and swinging. It is a
     * parameter because it is a directorial choice, not a rule: the caller that owns a socket
     * spends real time on it, and a test spends none.
     */
    public void runAutomaticTurns(CombatSink sink, Runnable beat) {
        int guard = 0;
        while (isActive() && ++guard <= state().combat().orElseThrow().order().size() + 1) {
            var actor = activeEntity().orElse(null);
            if (actor == null) {
                return;
            }
            if (actor.isPlayerControlled()) {
                // A hero who can do nothing still has the turn, and ends it by hand: passing it
                // automatically ran the foe's two swings together and hid the lost turn
                // (playtest 2026-12-15). The narrator is told, with the foe's turn it closes.
                if (incapacitated(actor.id())) {
                    sink.beat(BeatRenderer.renderLostTurn(state(), actor.id()));
                }
                return;
            }
            MonsterAi.takeTurn(this, actor, sink, beat);
            if (isActive()) {
                advanceTurn(sink);
                sink.diffs(List.of(new Diff.CombatChanged(view())));
            }
        }
    }

    /**
     * What {@link MonsterAi} is allowed to ask for. Package-private: the AI is not a client,
     * and it goes through the same legality checks the player's clicks do.
     *
     * @return the actor at its new square — entities are immutable, so the caller's copy is stale
     */
    Entity step(Entity actor, Square to, CombatSink sink) {
        moveTo(actor.id(), to.x(), to.y(), sink);
        return state().find(actor.id()).orElseThrow();
    }

    void swing(Entity actor, Entity target, CombatSink sink) {
        attack(actor.id(), target.id(), sink);
    }

    int movementRemaining() {
        return state().combat().map(CombatRecord::movementRemaining).orElse(0);
    }

    boolean actionAvailable() {
        return state().combat().map(CombatRecord::actionAvailable).orElse(false);
    }

    boolean bonusActionAvailable() {
        return state().combat().map(CombatRecord::bonusActionAvailable).orElse(false);
    }

    /** Incapacitated: no action, bonus action or reaction. Ending the turn is still open. */
    private void requireCapable(Entity actor) {
        if (incapacitated(actor.id())) {
            throw new IllegalArgumentException(actor.name() + " cannot act");
        }
    }

    private void requireAction(Entity actor) {
        requireCapable(actor);
        if (!actionAvailable()) {
            throw new IllegalArgumentException(actor.name() + " has already acted this turn");
        }
    }

    // ---- Turn bookkeeping ----

    private void advanceTurn(CombatSink sink) {
        var combat = state().combat().orElse(null);
        if (combat == null) {
            return;
        }
        // Disengage lasts until the end of its holder's turn, which is now.
        endEffectsLasting(combat.activeId(), EffectDuration.UNTIL_HOLDER_TURN_END);
        endOfTurnEffects(combat.activeId(), combat.round(), sink);
        // Guiding Bolt's light lasts until the end of its caster's next turn.
        endSourced(combat.activeId(), EffectDuration.UNTIL_SOURCE_TURN_END, combat.round());
        var order = combat.order();
        int turnIndex = indexOf(order, combat.activeId());
        int round = combat.round();
        // Bounded: with everything dead the fight would already have ended.
        for (int i = 0; i < order.size(); i++) {
            turnIndex++;
            if (turnIndex >= order.size()) {
                turnIndex = 0;
                round++;
            }
            String nextId = order.get(turnIndex).entityId();
            // Alive and still here: a monster that fled is in another room, out of the fight.
            if (state().find(nextId).filter(Entity::isAlive)
                    .filter(e -> e.roomId().equals(state().roomId())).isPresent()) {
                log.append(new Event.TurnAdvanced(Instant.now(), nextId, round));
                // Dodge lasts until the start of its holder's next turn, which is now.
                endEffectsLasting(nextId, EffectDuration.UNTIL_HOLDER_TURN_START);
                // Ray of Frost's chill lasts until the start of its caster's next turn.
                endSourced(nextId, EffectDuration.UNTIL_SOURCE_TURN_START, Integer.MAX_VALUE);
                // A spent Web may come back on a 5 or 6 (Recharge 5-6).
                recharge(nextId);
                return;
            }
        }
    }

    private static int indexOf(List<Combatant> order, String entityId) {
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).entityId().equals(entityId)) {
                return i;
            }
        }
        return 0;
    }

    /** The combatant whose turn it is, or empty if that combatant has since died. */
    private Optional<Entity> activeEntity() {
        return state().combat()
                .flatMap(c -> state().find(c.activeId()))
                .filter(Entity::isAlive);
    }

    private Entity requireActive(String actorId) {
        var actor = activeEntity().orElseThrow(
                () -> new IllegalArgumentException("Nobody is taking a turn"));
        if (!actor.id().equals(actorId)) {
            throw new IllegalArgumentException("It is " + actor.name() + "'s turn, not " + actorId);
        }
        return actor;
    }

    private int modifierOf(String entityId) {
        return state().find(entityId).map(Entity::initiativeModifier).orElse(0);
    }

    // ---- Legality ----

    /** Everything adjacent, alive, and on the other side. */
    private List<String> legalTargets(Entity actor) {
        if (!actionAvailable() || incapacitated(actor.id())) {
            return List.of();
        }
        return livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != actor.isPlayerControlled())
                .filter(actor::isAdjacentTo)
                .map(Entity::id)
                .toList();
    }

    List<Square> legalMoves(Entity actor) {
        if (has(actor.id(), EffectKind.PRONE) || speedZero(actor.id())) {
            return List.of();
        }
        var fears = fearSources(actor.id());
        return reachable(actor).entrySet().stream()
                .filter(e -> e.getValue() > 0 && e.getValue() <= movementRemaining())
                .map(Map.Entry::getKey)
                // Frightened: never willingly closer to what it fears.
                .filter(square -> fears.stream().allMatch(
                        fear -> chebyshev(square, fear) >= actor.distanceTo(fear)))
                .sorted(Comparator.comparingInt(Square::y).thenComparingInt(Square::x))
                .toList();
    }

    /** The verbs open to {@code actor} now. The client lights these and dims the rest. */
    private List<CombatVerb> actions(Entity actor) {
        var open = new ArrayList<CombatVerb>();
        if (incapacitated(actor.id())) {
            return List.of();
        }
        boolean targets = !legalTargets(actor).isEmpty();
        boolean holding = grappling(actor.id()).isPresent();
        if (!rangedTargets(actor).isEmpty()) {
            open.add(CombatVerb.SHOOT);
        }
        if (targets) {
            open.add(CombatVerb.ATTACK);
            open.add(CombatVerb.SHOVE);
            if (!holding) {
                open.add(CombatVerb.GRAPPLE);
            }
        }
        if (actionAvailable()) {
            open.add(CombatVerb.DASH);
            open.add(CombatVerb.DISENGAGE);
            open.add(CombatVerb.DODGE);
        }
        if (bonusActionAvailable() && state().consumableCount(Consumable.POTION) > 0) {
            open.add(CombatVerb.POTION);
        }
        if (has(actor.id(), EffectKind.PRONE) && !speedZero(actor.id())
                && movementRemaining() >= standCost(actor)) {
            open.add(CombatVerb.STAND);
        }
        if (actionAvailable() && (has(actor.id(), EffectKind.GRAPPLED)
                || has(actor.id(), EffectKind.WEBBED))) {
            open.add(CombatVerb.ESCAPE);
        }
        if (holding) {
            open.add(CombatVerb.RELEASE);
        }
        var stats = actor.stats();
        boolean bonus = bonusActionAvailable();
        if (bonus && stats.has(Feature.SECOND_WIND)
                && state().featureUses(actor.id(), Feature.SECOND_WIND) > 0) {
            open.add(CombatVerb.SECOND_WIND);
        }
        // Offered once the action is spent: surging with it still open would waste the use.
        if (!actionAvailable() && stats.has(Feature.ACTION_SURGE)
                && state().featureUses(actor.id(), Feature.ACTION_SURGE) > 0) {
            open.add(CombatVerb.ACTION_SURGE);
        }
        if (bonus && stats.has(Feature.STEADY_AIM) && !movedThisTurn(actor.id())) {
            open.add(CombatVerb.STEADY_AIM);
        }
        if (!spellOptions(actor).isEmpty()) {
            open.add(CombatVerb.CAST);
        }
        boolean divinity = state().featureUses(actor.id(), Feature.CHANNEL_DIVINITY) > 0;
        if (actionAvailable() && divinity && stats.has(Feature.TURN_UNDEAD)
                && !turnable(actor).isEmpty()) {
            open.add(CombatVerb.TURN_UNDEAD);
        }
        if (actionAvailable() && divinity && stats.has(Feature.PRESERVE_LIFE)
                && preservable(actor) > 0) {
            open.add(CombatVerb.PRESERVE_LIFE);
        }
        if (bonus && stats.has(Feature.CUNNING_ACTION)) {
            open.add(CombatVerb.CUNNING_DASH);
            open.add(CombatVerb.CUNNING_DISENGAGE);
        }
        return List.copyOf(open);
    }

    /**
     * The legal squares an opportunity attack waits on, from the same path {@link #moveTo} walks
     * — so the warning and the swing cannot disagree (M5 spec §15c P1-Q4).
     */
    List<Square> provokingMoves(Entity actor) {
        var legal = legalMoves(actor);
        if (legal.isEmpty() || has(actor.id(), EffectKind.DISENGAGED)) {
            return List.of();
        }
        var search = search(actor);
        return legal.stream()
                .filter(square -> !provocations(actor, search.pathTo(square), false).isEmpty())
                .toList();
    }

    /** Legal targets with an open square directly behind them, away from {@code actor}. */
    private List<String> pushTargets(Entity actor) {
        return legalTargets(actor).stream()
                .filter(id -> state().find(id).flatMap(t -> pushSquare(actor, t)).isPresent())
                .toList();
    }

    /** One square directly away from the shover, if it is open. Diagonals push diagonally. */
    private Optional<Square> pushSquare(Entity actor, Entity target) {
        var to = new Square(target.x() + Integer.signum(target.x() - actor.x()),
                target.y() + Integer.signum(target.y() - actor.y()));
        var occupied = new HashSet<Square>();
        for (var other : livingEntities()) {
            occupied.add(new Square(other.x(), other.y()));
        }
        return isPassable(to, occupied, false) ? Optional.of(to) : Optional.empty();
    }

    /**
     * Breadth-first over passable squares, out to the actor's full speed.
     *
     * <p>Eight neighbours at one square each: 5e's simplified diagonal, matching the Chebyshev
     * distance {@link Entity#isAdjacentTo} already uses. Two different distance metrics in one
     * combat system is how "why can it hit me from there" bugs start.
     */
    Map<Square, Integer> reachable(Entity actor) {
        var cost = new HashMap<>(search(actor).cost());
        cost.remove(new Square(actor.x(), actor.y()));
        // A flier crosses furniture but comes down on the floor.
        if (actor.stats().has(Feature.FLIES)) {
            cost.keySet().removeIf(this::obstructed);
        }
        return cost;
    }

    /**
     * One breadth-first search, with the square each square was first reached from. The parents
     * are what turn a destination back into the path {@link #walk} steps along; first-reached
     * keeps that path deterministic, because the neighbour order below never changes.
     */
    private record Search(Square start, Map<Square, Integer> cost, Map<Square, Square> parent) {
        List<Square> pathTo(Square destination) {
            var path = new ArrayList<Square>();
            for (var at = destination; at != null; at = parent.get(at)) {
                path.add(at);
            }
            java.util.Collections.reverse(path);
            return List.copyOf(path);
        }
    }

    private Search search(Entity actor) {
        var start = new Square(actor.x(), actor.y());
        var cost = new HashMap<Square, Integer>();
        var parent = new HashMap<Square, Square>();
        var queue = new ArrayDeque<Square>();

        cost.put(start, 0);
        queue.add(start);

        var occupied = new HashSet<Square>();
        for (var other : livingEntities()) {
            if (!other.id().equals(actor.id())) {
                occupied.add(new Square(other.x(), other.y()));
            }
        }

        boolean flies = actor.stats().has(Feature.FLIES);
        // Dragging a grappled creature doubles every square (SRD 5.2.1).
        int step = grappling(actor.id()).isPresent() ? 2 : 1;
        // Dash can leave the active combatant more movement than its speed.
        int limit = actor.id().equals(activeId())
                ? Math.max(speed(actor), movementRemaining())
                : speed(actor);
        while (!queue.isEmpty()) {
            var square = queue.removeFirst();
            int here = cost.get(square);
            if (here >= limit) {
                continue;
            }

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) {
                        continue;
                    }
                    var next = new Square(square.x() + dx, square.y() + dy);
                    if (cost.containsKey(next) || !isPassable(next, occupied, flies)) {
                        continue;
                    }
                    cost.put(next, here + step);
                    parent.put(next, square);
                    queue.add(next);
                }
            }
        }

        return new Search(start, cost, parent);
    }

    private static int chebyshev(Square a, Square b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }

    private static int chebyshev(Square square, Entity entity) {
        return Math.max(Math.abs(square.x() - entity.x()), Math.abs(square.y() - entity.y()));
    }

    private boolean isPassable(Square square, Set<Square> occupied, boolean flies) {
        var room = currentRoom.get();
        return square.x() >= 0 && square.x() < room.width()
                && square.y() >= 0 && square.y() < room.height()
                && (flies || !obstructed(square))
                && !occupied.contains(square);
    }

    private boolean obstructed(Square square) {
        var room = currentRoom.get();
        return GameEngine.obstructs(room, state().takenIn(room.roomId()), square.x(), square.y());
    }

    /**
     * Sorted by id, not by whatever order the repository's map happens to hand back. Initiative
     * is rolled in this order, so an unsorted one would make {@code --demo} deal its scripted
     * faces to a different combatant on different runs.
     */
    List<Entity> livingEntities() {
        return state().entitiesHere().stream()
                .filter(Entity::isAlive)
                .sorted(Comparator.comparing(Entity::id))
                .toList();
    }
}
