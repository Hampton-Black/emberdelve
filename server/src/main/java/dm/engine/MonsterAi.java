package dm.engine;

import dm.ai.BeatRenderer;
import dm.model.EffectKind;
import dm.model.Entity;
import dm.model.Feature;
import dm.model.Role;
import dm.model.Square;
import dm.model.Stance;
import dm.model.TurnAction;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A monster's turn, by its {@link Role} (M5 spec §8). Every choice is deterministic and ties by
 * position or id, with no dice of its own, so a replay re-drives the events it produced and never
 * has to ask it again. A stance call, when there is one, sits above this and only chooses which
 * of these a monster plays.
 *
 * <p>Every role shares the front of the turn: a turned creature runs from its turner, an
 * incapacitated one does nothing, a prone one stands if it can afford to.
 */
final class MonsterAi {

    static void takeTurn(CombatEngine combat, Entity actor, CombatSink sink, Runnable beat) {
        Optional<Entity> nearest = nearestFoe(combat, actor);
        if (nearest.isEmpty()) {
            return;
        }
        Entity foe = nearest.get();
        // Turned: it can do nothing but run, as far from its turner as its legs will take it.
        var turner = combat.turnedBy(actor.id()).flatMap(id -> combat.state().find(id));
        if (turner.isPresent()) {
            runFrom(combat, actor, turner.get(), sink, beat);
            return;
        }
        // Paralyzed, unconscious or otherwise incapacitated: its turn passes with nothing done.
        if (combat.incapacitated(actor.id())) {
            return;
        }

        // A held breath before the creature does anything, so its turn reads as a turn rather
        // than as the player's click having two effects.
        beat.run();

        var role = Role.of(actor.kind());
        var stance = combat.stanceOf(actor.id());
        boolean leaving = stance == Stance.FALL_BACK || stance == Stance.FLEE;
        Entity self = actor;
        // A controller holds before it hurts: a spider webs from wherever it stands.
        if (role == Role.CONTROLLER && !leaving && combat.canWeb(self, foe)) {
            combat.web(self.id(), foe.id(), sink);
            if (!combat.isActive()) {
                return;
            }
            beat.run();
        }
        // Knocked down on the player's turn: get up first, for half its speed (M5 spec §15).
        if (combat.has(self.id(), EffectKind.PRONE) && !combat.speedZero(self.id())
                && combat.movementRemaining() >= CombatEngine.standCost(self)) {
            combat.stand(self.id(), sink);
        }

        switch (stance) {
            case HOLD -> strikeFromHere(combat, self, foe, sink);
            case PROTECT -> protect(combat, self, foe, role, sink, beat);
            case FALL_BACK -> fallBack(combat, self, foe, sink, beat);
            case FLEE -> flee(combat, self, foe, sink, beat);
            case PRESS -> press(combat, self, foe, role, sink, beat);
        }
    }

    /** The role's own turn: what every monster does when nobody has said otherwise. */
    private static void press(CombatEngine combat, Entity self, Entity foe, Role role,
                              CombatSink sink, Runnable beat) {
        switch (role) {
            case RANGED -> ranged(combat, self, foe, sink, beat);
            case SKIRMISHER -> skirmish(combat, self, foe, sink, beat);
            case BRUTE, CONTROLLER, SWARM -> closeAndSwing(combat, self, foe, role, sink, beat);
        }
    }

    /** HOLD, and the end of PROTECT: swing at what is in reach, else shoot, without moving. */
    private static void strikeFromHere(CombatEngine combat, Entity self, Entity foe,
                                       CombatSink sink) {
        if (!combat.isActive() || !combat.actionAvailable()) {
            return;
        }
        if (self.isAdjacentTo(foe)) {
            combat.swing(self, foe, sink);
        } else if (combat.rangedTargets(self).contains(foe.id())) {
            combat.shoot(self.id(), foe.id(), sink);
        }
    }

    /**
     * PROTECT: stand beside the ward, on the side nearest the foe, and fight from there. A ward
     * that has fallen or gone leaves the monster pressing.
     */
    private static void protect(CombatEngine combat, Entity self, Entity foe, Role role,
                                CombatSink sink, Runnable beat) {
        var ward = combat.wardOf(self.id());
        if (ward.isEmpty()) {
            press(combat, self, foe, role, sink, beat);
            return;
        }
        if (!self.isAdjacentTo(foe) && canMove(combat, self)) {
            var at = self;
            var reach = combat.reachable(self);
            var guard = combat.legalMoves(self).stream()
                    .filter(s -> chebyshev(s, ward.get()) <= 1)
                    .min(Comparator.<Square>comparingInt(s -> chebyshev(s, foe))
                            .thenComparingInt(s -> reach.getOrDefault(s, 0))
                            .thenComparingInt(Square::y)
                            .thenComparingInt(Square::x))
                    .filter(s -> chebyshev(s, foe) < at.distanceTo(foe)
                            || at.distanceTo(ward.get()) > 1);
            if (guard.isPresent()) {
                self = combat.step(self, guard.get(), sink);
                if (!self.isAlive() || !combat.isActive()) {
                    return;
                }
                beat.run();
            }
        }
        strikeFromHere(combat, self, foe, sink);
    }

    /**
     * FALL_BACK: out of reach, as far as the move allows. Beside the foe it Disengages first, as
     * a bonus action with Nimble Escape and otherwise with its action. Then a bow still shoots.
     */
    private static void fallBack(CombatEngine combat, Entity self, Entity foe, CombatSink sink,
                                 Runnable beat) {
        if (!canMove(combat, self)) {
            strikeFromHere(combat, self, foe, sink);
            return;
        }
        if (self.isAdjacentTo(foe)) {
            disengage(combat, self, sink);
        }
        self = combat.state().find(self.id()).orElse(self);
        var provoking = new HashSet<>(combat.provokingMoves(self));
        var safe = combat.legalMoves(self).stream().filter(s -> !provoking.contains(s)).toList();
        var away = farthestFrom(combat, self, foe, safe);
        if (away.isPresent()) {
            self = combat.step(self, away.get(), sink);
            if (!self.isAlive() || !combat.isActive()) {
                return;
            }
            sink.retreat(self.id(), Stance.FALL_BACK,
                    BeatRenderer.renderWithdraw(combat.state(), self.id(), foe.id()));
            beat.run();
        }
        if (combat.actionAvailable() && combat.rangedTargets(self).contains(foe.id())) {
            combat.shoot(self.id(), foe.id(), sink);
        }
    }

    /**
     * FLEE: make for the nearest door that leads somewhere, Disengaging if the foe is beside it
     * and Dashing if not, and leave through it once it stands on or beside it. With no such door
     * it falls back instead.
     */
    private static void flee(CombatEngine combat, Entity self, Entity foe, CombatSink sink,
                             Runnable beat) {
        var from = self;
        var door = combat.fleeExits().stream()
                .min(Comparator.<dm.model.Exit>comparingInt(e -> chebyshev(e.square(), from))
                        .thenComparing(dm.model.Exit::id));
        if (door.isEmpty()) {
            fallBack(combat, self, foe, sink, beat);
            return;
        }
        var exit = door.get();
        if (chebyshev(exit.square(), self) > 1 && canMove(combat, self)) {
            if (self.isAdjacentTo(foe)) {
                disengage(combat, self, sink);
            } else if (combat.actionAvailable()) {
                combat.dash(self.id(), sink);
            }
            var me = combat.state().find(self.id()).orElse(self);
            var reach = combat.reachable(me);
            var toward = combat.legalMoves(me).stream()
                    .min(Comparator.<Square>comparingInt(s -> chebyshev(s, exit.square()))
                            .thenComparingInt(s -> reach.getOrDefault(s, 0))
                            .thenComparingInt(Square::y)
                            .thenComparingInt(Square::x))
                    .filter(s -> chebyshev(s, exit.square()) < chebyshev(exit.square(), me));
            if (toward.isPresent()) {
                self = combat.step(me, toward.get(), sink);
                if (!self.isAlive() || !combat.isActive()) {
                    return;
                }
                beat.run();
            }
        }
        if (chebyshev(exit.square(), self) <= 1) {
            combat.flee(self.id(), exit.id(), sink);
        }
    }

    /** Disengage: the bonus action with Nimble Escape, else the action, if either is left. */
    private static void disengage(CombatEngine combat, Entity self, CombatSink sink) {
        if (self.stats().has(Feature.NIMBLE_ESCAPE) && combat.bonusActionAvailable()) {
            combat.cunningAction(self.id(), TurnAction.DISENGAGE, sink);
        } else if (combat.actionAvailable()) {
            combat.disengage(self.id(), sink);
        }
    }

    /** Close on {@code foe} and swing. The swarm closes from the side its pack is not on. */
    private static Entity closeAndSwing(CombatEngine combat, Entity self, Entity foe, Role role,
                                        CombatSink sink, Runnable beat) {
        if (!self.isAdjacentTo(foe) && canMove(combat, self)) {
            var step = closestStep(combat, self, foe, role == Role.SWARM);
            if (step.isPresent()) {
                self = combat.step(self, step.get(), sink);
                if (!self.isAlive() || !combat.isActive()) {
                    return self;
                }
                // From here rather than from moveTo: a move only knows a destination, and what
                // the narrator needs is why. Only this class knows the monster was closing.
                sink.beat(self.isAdjacentTo(foe)
                        ? BeatRenderer.renderClose(combat.state(), self.id(), foe.id())
                        : BeatRenderer.renderAdvance(combat.state(), self.id(), foe.id()));
                beat.run();
            }
        }
        if (self.isAdjacentTo(foe) && combat.actionAvailable()) {
            combat.swing(self, foe, sink);
        }
        return combat.state().find(self.id()).orElse(self);
    }

    /**
     * Hit and step out. A skirmisher that cannot reach its foe this turn and carries a bow shoots
     * instead; one that swung uses Nimble Escape to Disengage and walks back out of reach, so the
     * hero spends its own move to catch it.
     */
    private static void skirmish(CombatEngine combat, Entity self, Entity foe, CombatSink sink,
                                 Runnable beat) {
        boolean reaches = self.isAdjacentTo(foe) || (canMove(combat, self)
                && closestStep(combat, self, foe, false)
                        .filter(s -> chebyshev(s, foe) <= 1).isPresent());
        if (!reaches && combat.rangedTargets(self).contains(foe.id())) {
            combat.shoot(self.id(), foe.id(), sink);
            return;
        }
        self = closeAndSwing(combat, self, foe, Role.SKIRMISHER, sink, beat);
        if (!combat.isActive() || !self.isAlive() || !self.isAdjacentTo(foe)
                || !self.stats().has(Feature.NIMBLE_ESCAPE)
                || !combat.bonusActionAvailable() || !canMove(combat, self)) {
            return;
        }
        var away = farthestFrom(combat, self, foe, combat.legalMoves(self));
        if (away.isEmpty()) {
            return;
        }
        combat.cunningAction(self.id(), TurnAction.DISENGAGE, sink);
        var after = combat.state().find(self.id()).orElse(self);
        combat.step(after, away.get(), sink);
        sink.beat(BeatRenderer.renderWithdraw(combat.state(), self.id(), foe.id()));
    }

    /**
     * Keep distance and shoot. Beside its foe it uses the melee weapon, since walking off would
     * draw a free swing. Otherwise it stands where the bow still reaches without disadvantage and
     * as far off as that allows, never stepping where it loses sight, then shoots.
     */
    private static void ranged(CombatEngine combat, Entity self, Entity foe, CombatSink sink,
                               Runnable beat) {
        var bow = self.stats().ranged();
        if (bow.isEmpty() || self.isAdjacentTo(foe)) {
            closeAndSwing(combat, self, foe, Role.RANGED, sink, beat);
            return;
        }
        int normal = bow.get().normalSquares();
        if (canMove(combat, self)) {
            var here = new Square(self.x(), self.y());
            var provoking = new HashSet<>(combat.provokingMoves(self));
            var reach = combat.reachable(self);
            var options = new java.util.ArrayList<Square>(combat.legalMoves(self));
            options.add(here);
            var best = options.stream()
                    .filter(s -> !provoking.contains(s))
                    .filter(s -> chebyshev(s, foe) > 1)
                    .filter(s -> combat.inSightFrom(s, foe))
                    .max(Comparator
                            .comparingInt((Square s) -> Math.min(chebyshev(s, foe), normal))
                            .thenComparingInt(s -> -reach.getOrDefault(s, 0))
                            .thenComparingInt(s -> -s.y())
                            .thenComparingInt(s -> -s.x()));
            if (best.isPresent() && !best.get().equals(here)) {
                boolean back = chebyshev(best.get(), foe) > self.distanceTo(foe);
                self = combat.step(self, best.get(), sink);
                if (!self.isAlive() || !combat.isActive()) {
                    return;
                }
                sink.beat(back ? BeatRenderer.renderWithdraw(combat.state(), self.id(), foe.id())
                        : BeatRenderer.renderAdvance(combat.state(), self.id(), foe.id()));
                beat.run();
            } else if (best.isEmpty()) {
                // Nowhere it can see from: close until it can, or until it is in reach.
                closeAndSwing(combat, self, foe, Role.RANGED, sink, beat);
                return;
            }
        }
        if (combat.actionAvailable() && combat.rangedTargets(self).contains(foe.id())) {
            combat.shoot(self.id(), foe.id(), sink);
        }
    }

    /** Turned: the square farthest from its turner it can reach, ties to the top-left. */
    private static void runFrom(CombatEngine combat, Entity actor, Entity from, CombatSink sink,
                                Runnable beat) {
        if (!canMove(combat, actor)) {
            return;
        }
        var away = farthestFrom(combat, actor, from, combat.legalMoves(actor));
        if (away.isEmpty()) {
            return;
        }
        beat.run();
        combat.step(actor, away.get(), sink);
    }

    /** Of {@code squares}, the one farthest from {@code from}, if it is farther than now. */
    private static Optional<Square> farthestFrom(CombatEngine combat, Entity actor, Entity from,
                                                 List<Square> squares) {
        int here = actor.distanceTo(from);
        return squares.stream()
                .filter(s -> chebyshev(s, from) > here)
                .max(Comparator.<Square>comparingInt(s -> chebyshev(s, from))
                        .thenComparing(Comparator.comparingInt(Square::y).reversed())
                        .thenComparing(Comparator.comparingInt(Square::x).reversed()));
    }

    private static boolean canMove(CombatEngine combat, Entity actor) {
        return !combat.has(actor.id(), EffectKind.PRONE) && !combat.speedZero(actor.id());
    }

    /** Ties broken by id so a monster between two identical targets does not pick at random. */
    private static Optional<Entity> nearestFoe(CombatEngine combat, Entity actor) {
        return combat.livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != actor.isPlayerControlled())
                .min(Comparator.comparingInt(actor::distanceTo).thenComparing(Entity::id));
    }

    /**
     * The reachable square that ends up nearest the target, preferring the cheapest one — so a
     * monster that could stop three squares away or six does not burn movement to stand still.
     * With {@code spread}, among squares as near, the one farthest from its own side: a pack
     * closing on one hero takes its sides rather than queueing behind each other.
     */
    private static Optional<Square> closestStep(CombatEngine combat, Entity actor, Entity foe,
                                                boolean spread) {
        var legal = new HashSet<>(combat.legalMoves(actor));
        var pack = combat.livingEntities().stream()
                .filter(e -> !e.id().equals(actor.id()))
                .filter(e -> e.isPlayerControlled() == actor.isPlayerControlled())
                .toList();
        Comparator<Map.Entry<Square, Integer>> order = Comparator
                .comparingInt((Map.Entry<Square, Integer> e) -> chebyshev(e.getKey(), foe));
        if (spread) {
            order = order.thenComparingInt(e -> -pack.stream()
                    .mapToInt(p -> chebyshev(e.getKey(), p)).min().orElse(0));
        }
        order = order.thenComparingInt(Map.Entry::getValue);
        return combat.reachable(actor).entrySet().stream()
                .filter(e -> e.getValue() <= combat.movementRemaining())
                .filter(e -> legal.contains(e.getKey()))
                .min(order)
                .map(Map.Entry::getKey)
                .filter(square -> chebyshev(square, foe) < actor.distanceTo(foe));
    }

    private static int chebyshev(Square a, Square b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }

    private static int chebyshev(Square square, Entity entity) {
        return Math.max(Math.abs(square.x() - entity.x()), Math.abs(square.y() - entity.y()));
    }

    private MonsterAi() {
    }
}
