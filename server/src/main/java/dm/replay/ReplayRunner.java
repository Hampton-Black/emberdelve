package dm.replay;

import dm.content.ContentLoader;
import dm.engine.ClockDraw;
import dm.engine.ClockTables;
import dm.engine.CombatSink;
import dm.engine.GameEngine;
import dm.engine.Site;
import dm.engine.Rooms;
import dm.engine.ScriptedClockDraw;
import dm.model.ClockId;
import dm.model.Combatant;
import dm.model.ConsequenceId;
import dm.model.Diff;
import dm.model.Event;
import dm.model.RollResult;
import dm.state.EventLog;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Re-executes a recorded session against a fresh engine and compares what came out.
 *
 * <p>The model is not stubbed so much as absent: its decisions are already in the file, as the
 * inputs it produced. What is under test is everything downstream of them.
 */
public final class ReplayRunner {

    public record Result(boolean matched, int compared, String firstDivergence) {
    }

    private static final CombatSink SILENT = new CombatSink() {
        @Override public void diffs(List<Diff> diffs) { }
        @Override public void roll(RollResult result) { }
        @Override public void beat(String text) { }
    };

    private ReplayRunner() {
    }

    public static Result replay(Path jsonl) {
        return replay(jsonl, new ContentLoader());
    }

    /** Against other content: a rules test's session, played with {@link ContentLoader#featureless}. */
    public static Result replay(Path jsonl, ContentLoader content) {
        var recorded = EventLog.load(jsonl).events();

        var dice = new ReplayDiceRoller(recorded.stream()
                .flatMap(ReplayRunner::rollsIn)
                .toList());

        var log = new EventLog();
        var names = new HashMap<String, String>();
        boolean onFoot = recorded.stream().anyMatch(Event.OnFoot.class::isInstance);
        // A road-only log is complete even when the party never entered a site.
        var initial = onFoot ? recorded.stream().filter(Event.RegionLaidOut.class::isInstance)
                .map(Event.RegionLaidOut.class::cast).findFirst().orElseThrow()
                .region().site(dm.region.Region.Place.DROWNED_ABBEY).toRooms() : roomsIn(recorded);
        var engine = new GameEngine(content, log, dice, initial,
                drawIn(recorded), (id, options) -> names.getOrDefault(id, options.getFirst()));
        engine.road().replayClearings(recorded.stream().filter(Event.ClearingEntered.class::isInstance)
                .map(Event.ClearingEntered.class::cast).map(Event.ClearingEntered::clearing).iterator());
        // A player's answers to reaction prompts, read back in order rather than asked (§5d).
        var answers = new java.util.ArrayDeque<>(recorded.stream()
                .filter(Event.ReactionAnswered.class::isInstance)
                .map(Event.ReactionAnswered.class::cast)
                .toList());
        engine.combat().reactions((reactorId, attackerId, attack) -> {
            var answer = answers.pollFirst();
            return answer != null && answer.taken();
        });
        var skipBundle = new HashSet<Class<? extends Event>>();
        var consumed = new HashSet<Integer>();
        int[] multiattackLeft = {0};
        int moveLegsLeft = 0;
        boolean recordedFight = false;
        for (int index = 0; index < recorded.size(); index++) {
            var event = recorded.get(index);
            if (consumed.contains(index)) {
                continue;
            }
            if (event instanceof Event.ConsequenceFired fired) {
                skipBundle = new HashSet<>(bundleInputs(fired.id()));
            }
            if (!skipBundle.isEmpty() && skipBundle.remove(event.getClass())) {
                continue;
            }
            switch (event) {
                case Event.RegionLaidOut e -> log.append(e);
                case Event.OnFoot e when engine.state().travel().isEmpty() ->
                        engine.road().startRecorded(e.change());
                case Event.TravelOrdered e -> engine.road().act(e.request());
                case Event.SiteLaidOut ignored -> {
                    int end = index + 1;
                    while (end < recorded.size() && !(recorded.get(end) instanceof Event.SiteLaidOut)) {
                        end++;
                    }
                    var site = siteIn(recorded.subList(index, end), names);
                    if (onFoot) {
                        if (index == 0 || !(recorded.get(index - 1) instanceof Event.SiteChosen choice)) {
                            return new Result(false, index, "Missing site choice before layout at event " + index);
                        }
                        engine.enterFromRoad(choice.actorId(), choice.place(), site);
                    } else if (engine.state().party().isEmpty()) {
                        engine.useSite(site);
                    } else {
                        engine.descend(site);
                    }
                    skipBundle.clear();
                }
                case Event.PartySpawned e -> {
                    engine.usePregen(e.members().getFirst().kind());
                    if (onFoot) engine.startOnRoad();
                    else engine.start();
                }
                case Event.EntitySpawned e -> engine.spawnRecorded(e.entity());
                case Event.PropRevealed e -> engine.revealProp(e.propId(), false);
                case Event.CombatStarted ignored -> {
                    // A crossing may already have started this fight in the fresh engine.
                    // A second start in the recording itself would replace its turn order.
                    if (recordedFight) {
                        var prefix = compare(recorded.subList(0, index), log.events());
                        String reason = "Duplicate CombatStarted at line " + (index + 1)
                                + ": initiative already rolled for this fight";
                        return new Result(false, prefix.compared(), prefix.matched() ? reason
                                : reason + "\nFirst divergence at " + prefix.firstDivergence());
                    }
                    recordedFight = true;
                    engine.combat().start(SILENT);
                }
                case Event.CombatEnded ignored -> recordedFight = false;
                case Event.MoveDeclared e -> {
                    // Re-drive the intended destination exactly once. Reactions, their effects,
                    // drags and any completed legs are outputs of this call.
                    int before = log.events().size();
                    engine.combat().moveTo(e.actorId(), e.destination().x(), e.destination().y(), SILENT);
                    moveLegsLeft = (int) log.events().stream().skip(before)
                            .filter(Event.EntityMoved.class::isInstance).count();
                }
                case Event.EntityMoved e -> {
                    if (moveLegsLeft > 0) {
                        moveLegsLeft--;
                    } else {
                        move(engine, e, recorded, index, consumed);
                    }
                }
                // An opportunity attack is part of the move that provoked it; that move's run
                // has already consumed it. One that reaches here was not, and diverges loudly.
                case Event.AttackResolved e when e.economy() == dm.model.Economy.REACTION -> { }
                // A multiattack's later blows are part of the Attack that made the first.
                case Event.AttackResolved e when multiattackLeft[0] > 0 -> multiattackLeft[0]--;
                case Event.AttackResolved e when e.ranged() ->
                        engine.combat().shoot(e.actorId(), e.targetId(), SILENT);
                case Event.AttackResolved e -> {
                    long before = attacksBy(log, e.actorId());
                    engine.combat().attack(e.actorId(), e.targetId(), SILENT);
                    multiattackLeft[0] = (int) (attacksBy(log, e.actorId()) - before) - 1;
                }
                case Event.ActionTaken e when e.economy() == dm.model.Economy.BONUS_ACTION ->
                        engine.combat().cunningAction(e.actorId(), e.action(), SILENT);
                case Event.FeatureUsed e -> {
                    switch (e.feature()) {
                        case SECOND_WIND -> engine.combat().secondWind(e.actorId(), SILENT);
                        case ACTION_SURGE -> engine.combat().actionSurge(e.actorId(), SILENT);
                        case STEADY_AIM -> engine.combat().steadyAim(e.actorId(), SILENT);
                        case TURN_UNDEAD -> engine.combat().turnUndead(e.actorId(), SILENT);
                        case PRESERVE_LIFE -> engine.combat().preserveLife(e.actorId(), SILENT);
                        // The web's target is the creature whose save follows it.
                        case WEB -> engine.combat().web(e.actorId(),
                                webTarget(recorded, index, e.actorId()), SILENT);
                        default -> throw new IllegalStateException(
                                "no input drives " + e.feature());
                    }
                }
                case Event.ActionTaken e -> {
                    switch (e.action()) {
                        case DASH -> engine.combat().dash(e.actorId(), SILENT);
                        case DISENGAGE -> engine.combat().disengage(e.actorId(), SILENT);
                        case DODGE -> engine.combat().dodge(e.actorId(), SILENT);
                    }
                }
                // The stances the model chose, or the defaults it missed: read back, never asked.
                case Event.StanceSet e ->
                        engine.combat().setStances(e.choices(), e.fromModel());
                case Event.Fled e -> engine.combat().flee(e.entityId(), e.exitId(), SILENT);
                // Shield is cast inside the attack it answers, which has already replayed it.
                case Event.SpellCast e when e.spell() == dm.model.Spell.SHIELD -> { }
                case Event.SpellCast e ->
                        engine.combat().cast(e.actorId(), e.spell(), e.targetId(), SILENT);
                case Event.AreaSpellCast e -> engine.combat().castArea(e.actorId(), e.spell(),
                        e.aimX(), e.aimY(), SILENT);
                case Event.Shoved e ->
                        engine.combat().shove(e.actorId(), e.targetId(), e.mode(), SILENT);
                case Event.StoodUp e -> engine.combat().stand(e.entityId(), SILENT);
                case Event.Grappled e ->
                        engine.combat().grapple(e.actorId(), e.targetId(), SILENT);
                case Event.GrappleEscaped e -> engine.combat().escape(e.actorId(), SILENT);
                case Event.GrappleReleased e -> engine.combat().release(e.actorId(), SILENT);
                // Part of the grappler's move, which replay has already re-driven.
                case Event.Dragged ignored -> { }
                case Event.CheckResolved e ->
                        engine.rollCheck(e.actorId(), e.skill().orElseThrow(),
                                dm.model.Difficulty.ofDc(e.dc()));
                case Event.ItemUsed e -> engine.useItem(e.actorId(), e.item());
                case Event.Rested e -> engine.rest(e.actorId());
                // TurnAdvanced names the incoming combatant. Ending that id would require
                // the engine to end a turn that has not started. End whoever is active now;
                // compare checks the event the engine emits.
                case Event.TurnAdvanced ignored -> {
                    if (engine.combat().isActive()) {
                        engine.combat().endTurn(engine.combat().activeId(), SILENT);
                    }
                }
                // The exit id is recorded, so replay walks the same door rather than inferring
                // one from the destination — a room with two ways into it would otherwise be a
                // coin flip that diverges on the landing square.
                case Event.PartyMoved e ->
                        engine.crossExitReplaying(e.throughExitId(),
                                waitingAfter(recorded, index, e.toRoomId(), consumed));
                case Event.ObjectiveTaken e -> engine.takeProp(e.propId());
                case Event.PropTaken e -> engine.takeProp(e.propId());
                case Event.DelveEnded e -> {
                    if (!e.throughExitId().isBlank()) {
                        engine.crossExit(e.throughExitId(), false);
                    }
                }
                // Everything else is an input the engine does not act on, or an outcome the
                // engine produces for itself. Replaying either would double it.
                default -> { }
            }
        }

        return compare(recorded, log.events());
    }

    private static long attacksBy(EventLog log, String actorId) {
        return log.events().stream().filter(ev -> ev instanceof Event.AttackResolved a
                && a.actorId().equals(actorId)).count();
    }

    /** Whoever saves against a web: the next save in the log with the spider as its source. */
    private static String webTarget(List<Event> recorded, int index, String spiderId) {
        for (int i = index + 1; i < recorded.size(); i++) {
            if (recorded.get(i) instanceof Event.SaveMade save && save.sourceId().equals(spiderId)) {
                return save.saverId();
            }
        }
        throw new IllegalStateException("a web with no save after it");
    }

    /**
     * The room's occupants, as the live crossing spawned them: the run of {@code EntitySpawned}
     * in the destination straight after {@code PartyMoved}, before the entry's clocks tick
     * (emberdelve-ik6). Marked consumed so the main loop does not spawn them twice.
     */
    private static List<dm.model.Entity> waitingAfter(List<Event> recorded, int index,
            String roomId, Set<Integer> consumed) {
        var waiting = new java.util.ArrayList<dm.model.Entity>();
        for (int next = index + 1; next < recorded.size(); next++) {
            if (!(recorded.get(next) instanceof Event.EntitySpawned spawned)
                    || !spawned.entity().roomId().equals(roomId)) {
                break;
            }
            waiting.add(spawned.entity());
            consumed.add(next);
        }
        return waiting;
    }

    /**
     * Inputs the trigger already re-emitted when this consequence's fill fired (ADR-0012). */
    private static Set<Class<? extends Event>> bundleInputs(ConsequenceId id) {
        if (ClockTables.bundleIsEmpty(id)) {
            return Set.of();
        }
        return switch (id) {
            // start() is idempotent. A fill caused by the start itself still needs that
            // CombatStarted input to drive the tick and its bundled spawn.
            case SOMETHING_WANDERS_IN, PATROL_ARRIVES -> Set.of(Event.EntitySpawned.class);
            case DRAWN_BY_THE_NOISE -> Set.of(Event.EntityMoved.class);
            default -> Set.of();
        };
    }

    /**
     * The site as the session recorded it (M1 spec §6). Never the content files: a room file
     * edited since, or a generator changed since, would replay a different site.
     */
    private static Rooms roomsIn(List<Event> recorded) {
        var laidOut = recorded.stream()
                .filter(Event.SiteLaidOut.class::isInstance)
                .map(Event.SiteLaidOut.class::cast)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "This log records no site_laid_out, so its rooms cannot be rebuilt"));
        return Rooms.site(laidOut.seed(), laidOut.rooms());
    }

    /** Room and creature ids can repeat, even with a different dressing or name. */
    private static Site siteIn(List<Event> recorded, Map<String, String> names) {
        names.clear();
        var dressed = new HashMap<String, dm.generate.Dressing>();
        for (var event : recorded) {
            if (event instanceof Event.RoomDressed e) {
                dressed.putIfAbsent(e.roomId(), e.dressing());
            } else if (event instanceof Event.EntitySpawned spawned) {
                names.putIfAbsent(spawned.entity().id(), spawned.entity().name());
            }
        }
        // The words a session was played with, not whatever the content files say today — and
        // the site call's, which the replay reads back rather than asking a model for (§8d).
        var siteDressing = recorded.stream()
                .filter(Event.SiteDressed.class::isInstance)
                .map(Event.SiteDressed.class::cast)
                .map(e -> new dm.generate.SiteDressing(e.name(), e.premise(), e.whyTheReliquary()))
                .findFirst();
        return new Site(roomsIn(recorded), room -> dressed.getOrDefault(room.roomId(),
                dm.generate.Dressing.empty()), siteDressing);
    }

    /** Read the recorded ALERT draws without consuming combat dice. */
    private static ClockDraw drawIn(List<Event> recorded) {
        var fills = recorded.stream()
                .filter(Event.ConsequenceFired.class::isInstance)
                .map(Event.ConsequenceFired.class::cast)
                .filter(e -> e.clock() == ClockId.ALERT)
                .map(Event.ConsequenceFired::id)
                .filter(ClockTables.ALERT_FILL::contains)
                .toList();
        return fills.isEmpty() ? ClockDraw.random() : new ScriptedClockDraw(fills);
    }

    /**
     * A move in a fight is one run (M5 spec §5b): {@code EntityMoved}, any opportunity attacks it
     * provoked, and the rest of the path. The engine is asked for the whole move once, to the
     * run's last square, and the events after the first are marked consumed — asking for each
     * leg would walk the second leg from a different square and could provoke differently.
     */
    private static void move(GameEngine engine, Event.EntityMoved e, List<Event> recorded,
                             int index, Set<Integer> consumed) {
        if (engine.state().combat().isEmpty()) {
            engine.moveTo(e.entityId(), e.x(), e.y(), SILENT);
            return;
        }
        int x = e.x();
        int y = e.y();
        boolean afterReaction = false;
        for (int j = index + 1; j < recorded.size(); j++) {
            var next = recorded.get(j);
            if (next instanceof Event.AttackResolved oa
                    && oa.economy() == dm.model.Economy.REACTION
                    && oa.targetId().equals(e.entityId())) {
                consumed.add(j);
                afterReaction = true;
            } else if (afterReaction && next instanceof Event.EntityMoved rest
                    && rest.entityId().equals(e.entityId())) {
                consumed.add(j);
                x = rest.x();
                y = rest.y();
                afterReaction = false;
            } else {
                break;
            }
        }
        engine.combat().moveTo(e.entityId(), x, y, SILENT);
    }

    private static java.util.stream.Stream<RollResult> rollsIn(Event event) {
        return switch (event) {
            case Event.AttackResolved e -> java.util.stream.Stream.of(
                    java.util.stream.Stream.of(e.attack()), e.damage().stream(),
                    e.bonusDice().stream(), e.fortitude().stream()).flatMap(x -> x);
            case Event.FeatureUsed e -> e.roll().stream();
            case Event.EncounterChecked e -> e.roll().stream();
            case Event.ReactionRolled e -> java.util.stream.Stream.of(e.roll());
            case Event.EffectDamage e -> java.util.stream.Stream.of(e.roll());
            case Event.Recharged e -> java.util.stream.Stream.of(e.roll());
            case Event.SpellCast e -> e.rolls().stream();
            case Event.AreaSpellCast e -> e.rolls().stream();
            case Event.CheckResolved e -> java.util.stream.Stream.of(e.roll());
            case Event.Shoved e -> e.save().stream();
            case Event.SaveMade e -> e.save().stream();
            case Event.Grappled e -> e.save().stream();
            case Event.GrappleEscaped e -> java.util.stream.Stream.of(e.check());
            case Event.ReinforcementJoined e -> java.util.stream.Stream.of(e.initiative());
            case Event.CombatStarted e -> initiativeInAskOrder(e);
            default -> java.util.stream.Stream.empty();
        };
    }

    /**
     * The log stores initiative in turn order; the engine asks in livingEntities() order
     * (entity id). A skeleton-first fight must not falsely diverge.
     */
    private static java.util.stream.Stream<RollResult> initiativeInAskOrder(Event.CombatStarted e) {
        var byId = new HashMap<String, RollResult>();
        for (int i = 0; i < e.order().size(); i++) {
            byId.put(e.order().get(i).entityId(), e.initiative().get(i));
        }
        return e.order().stream()
                .sorted(Comparator.comparing(Combatant::entityId))
                .map(c -> byId.get(c.entityId()));
    }

    /**
     * Compares the two streams, ignoring timestamps and the input events the engine never
     * re-emits. A divergence is reported by index and by both sides, because "they differ" is
     * not a debugging aid.
     */
    private static Result compare(List<Event> recorded, List<Event> produced) {
        var expected = skipInputs(recorded);
        var actual = skipInputs(produced);

        int limit = Math.min(expected.size(), actual.size());
        for (int i = 0; i < limit; i++) {
            if (!sameFact(expected.get(i), actual.get(i))) {
                return new Result(false, i,
                        "index %d:%n  recorded %s%n  produced %s"
                                .formatted(i, expected.get(i), actual.get(i)));
            }
        }
        if (expected.size() != actual.size()) {
            return new Result(false, limit,
                    "the session recorded %d events and the replay produced %d"
                            .formatted(expected.size(), actual.size()));
        }
        return new Result(true, expected.size(), null);
    }

    /** Keep the facts the engine emits again, including each room dressing and supply grant. */
    private static List<Event> skipInputs(List<Event> events) {
        var kept = new ArrayList<Event>();
        for (var event : events) {
            switch (event) {
                case Event.SessionStarted ignored -> { }
                case Event.MoveDeclared ignored -> { }
                case Event.PlayerSaid ignored -> { }
                case Event.ToolCallIssued ignored -> { }
                case Event.NarrationLogged ignored -> { }
                case Event.FactAsserted ignored -> { }
                case Event.MarkerPlaced ignored -> { }
                case Event.MarkerInspected ignored -> { }
                default -> kept.add(event);
            }
        }
        return kept;
    }

    /** Equality with the clock taken out of it: two runs never share a timestamp. */
    private static boolean sameFact(Event a, Event b) {
        if (a instanceof Event.RegionLaidOut left && b instanceof Event.RegionLaidOut right) {
            return left.region().equals(right.region());
        }
        if (a instanceof Event.OnFoot left && b instanceof Event.OnFoot right) {
            return left.change().equals(right.change());
        }
        // Map iteration order can change between recording and replay.
        if (a instanceof Event.ConsumablesGranted left && b instanceof Event.ConsumablesGranted right) {
            return left.counts().equals(right.counts());
        }
        if (a instanceof Event.RoomDressed left && b instanceof Event.RoomDressed right) {
            return left.roomId().equals(right.roomId()) && left.dressing().equals(right.dressing());
        }
        return a.getClass() == b.getClass() && a.toString().replaceAll("at=[^,)]+", "")
                .equals(b.toString().replaceAll("at=[^,)]+", ""));
    }
}
