package dm.engine;

import dm.ai.BeatRenderer;
import dm.model.Entity;
import dm.model.Square;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

/**
 * Move toward the nearest player character; attack if adjacent. That is the entire monster
 * behaviour M0 asks for (§4), and it is deliberately not a behaviour tree.
 *
 * <p>It is worth being clear about what this is not: it does not flee at low health, focus the
 * weakest target, or use the pillars for cover. A skeleton that fought cleverly would be a better
 * skeleton and a worse answer to the question M0 is asking, which is whether the <em>loop</em>
 * feels like a game.
 */
final class SkeletonAi {

    /** The square farthest from {@code from} it can reach, ties to the top-left; none if none. */
    private static void flee(CombatEngine combat, Entity actor, Entity from, CombatSink sink,
                             Runnable beat) {
        if (combat.has(actor.id(), dm.model.EffectKind.PRONE) || combat.speedZero(actor.id())) {
            return;
        }
        int here = actor.distanceTo(from);
        var away = combat.legalMoves(actor).stream()
                .filter(s -> Math.max(Math.abs(s.x() - from.x()), Math.abs(s.y() - from.y())) > here)
                .max(java.util.Comparator.<dm.model.Square>comparingInt(
                                s -> Math.max(Math.abs(s.x() - from.x()), Math.abs(s.y() - from.y())))
                        .thenComparing(java.util.Comparator.comparingInt(dm.model.Square::y)
                                .reversed())
                        .thenComparing(java.util.Comparator.comparingInt(dm.model.Square::x)
                                .reversed()));
        if (away.isEmpty()) {
            return;
        }
        beat.run();
        combat.step(actor, away.get(), sink);
    }

    static void takeTurn(CombatEngine combat, Entity actor, CombatSink sink, Runnable beat) {
        Optional<Entity> nearest = nearestFoe(combat, actor);
        if (nearest.isEmpty()) {
            return;
        }
        Entity foe = nearest.get();
        // Turned: it can do nothing but run, as far from its turner as its legs will take it.
        var turner = combat.turnedBy(actor.id()).flatMap(id -> combat.state().find(id));
        if (turner.isPresent()) {
            flee(combat, actor, turner.get(), sink, beat);
            return;
        }
        // Paralyzed, unconscious or otherwise incapacitated: its turn passes with nothing done.
        if (combat.incapacitated(actor.id())) {
            return;
        }

        // A held breath before the creature does anything, so its turn reads as a turn rather
        // than as the player's click having two effects.
        beat.run();

        Entity self = actor;
        // A spider webs first, from wherever it stands, then closes on what it caught.
        if (combat.canWeb(self, foe)) {
            combat.web(self.id(), foe.id(), sink);
            if (!combat.isActive()) {
                return;
            }
            beat.run();
        }
        // Knocked down on the player's turn: get up first, for half its speed (M5 spec §15).
        if (combat.has(self.id(), dm.model.EffectKind.PRONE) && !combat.speedZero(self.id())
                && combat.movementRemaining() >= CombatEngine.standCost(self)) {
            combat.stand(self.id(), sink);
        }
        if (!self.isAdjacentTo(foe) && !combat.has(self.id(), dm.model.EffectKind.PRONE)
                && !combat.speedZero(self.id())) {
            var step = closestStep(combat, self, foe);
            if (step.isPresent()) {
                self = combat.step(self, step.get(), sink);
                if (!self.isAlive() || !combat.isActive()) {
                    return;
                }
                // From here rather than from moveTo: a move only knows a destination, and what
                // the narrator needs is why. Only this class knows the skeleton was closing.
                sink.beat(self.isAdjacentTo(foe)
                        ? BeatRenderer.renderClose(combat.state(), self.id(), foe.id())
                        : BeatRenderer.renderAdvance(combat.state(), self.id(), foe.id()));
                beat.run();
            }
        }

        if (self.isAdjacentTo(foe) && combat.actionAvailable()) {
            combat.swing(self, foe, sink);
        }
    }

    /** Ties broken by id so a skeleton between two identical targets does not pick at random. */
    private static Optional<Entity> nearestFoe(CombatEngine combat, Entity actor) {
        return combat.livingEntities().stream()
                .filter(e -> e.isPlayerControlled() != actor.isPlayerControlled())
                .min(Comparator.comparingInt(actor::distanceTo).thenComparing(Entity::id));
    }

    /**
     * The reachable square that ends up nearest the target, preferring the cheapest one — so a
     * skeleton that could stop three squares away or six does not burn movement to stand still.
     */
    private static Optional<Square> closestStep(CombatEngine combat, Entity actor, Entity foe) {
        var legal = new java.util.HashSet<>(combat.legalMoves(actor));
        return combat.reachable(actor).entrySet().stream()
                .filter(e -> e.getValue() <= combat.movementRemaining())
                .filter(e -> legal.contains(e.getKey()))
                .min(Comparator
                        .comparingInt((Map.Entry<Square, Integer> e) -> chebyshev(e.getKey(), foe))
                        .thenComparingInt(Map.Entry::getValue))
                .map(Map.Entry::getKey)
                .filter(square -> chebyshev(square, foe) < actor.distanceTo(foe));
    }

    private static int chebyshev(Square square, Entity entity) {
        return Math.max(Math.abs(square.x() - entity.x()), Math.abs(square.y() - entity.y()));
    }

    private SkeletonAi() {
    }
}
