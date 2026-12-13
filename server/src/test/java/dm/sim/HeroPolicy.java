package dm.sim;

import dm.engine.CombatEngine;
import dm.engine.CombatSink;
import dm.model.CombatView;
import dm.model.Entity;
import dm.model.Square;
import dm.state.EventLog;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The scripted player (M5 spec §9a). Close on the target, swing, end turn — through the same public calls
 * and the same shipped legal sets the client uses, so the hero can do nothing a player cannot.
 */
enum HeroPolicy {

    /**
     * Swing at the first foe still standing, in the order they were spawned. This is the Python
     * mirror's {@code alive[0]}, so the cross-check compares like with like: against brute and two
     * mobs it means the brute first.
     */
    ROSTER_ORDER,

    /**
     * Of the foes within reach, the one with the fewest hit points left, ties by id; with none in
     * reach, close on the nearest. What a player does in a room, and what the room table uses.
     */
    WEAKEST_FIRST;

    void takeTurn(CombatEngine combat, EventLog log, String heroId, CombatSink sink) {
        var hero = find(log, heroId);
        var target = goal(log, hero);
        if (target.isEmpty()) {
            return;
        }

        var view = combat.view();
        if (!view.legalTargets().contains(target.get().id())) {
            closeOn(combat, view, hero, target.get(), sink);
            if (!combat.isActive()) {
                return;
            }
            view = combat.view();
        }

        pick(log, view.legalTargets(), target.get()).ifPresent(id -> {
            if (combat.view().actionAvailable()) {
                combat.attack(heroId, id, sink);
            }
        });
    }

    /** Whom the hero is walking towards. */
    private Optional<Entity> goal(EventLog log, Entity hero) {
        var foes = livingFoes(log);
        return switch (this) {
            case ROSTER_ORDER -> foes.stream().findFirst();
            case WEAKEST_FIRST -> foes.stream()
                    .min(Comparator.comparingInt(hero::distanceTo).thenComparing(Entity::id));
        };
    }

    /** Whom the hero swings at, once something is in reach. */
    private Optional<String> pick(EventLog log, List<String> inReach, Entity goal) {
        return switch (this) {
            case ROSTER_ORDER -> inReach.contains(goal.id()) ? Optional.of(goal.id())
                    : Optional.empty();
            case WEAKEST_FIRST -> livingFoes(log).stream()
                    .filter(e -> inReach.contains(e.id()))
                    .min(Comparator.comparingInt(Entity::hp).thenComparing(Entity::id))
                    .map(Entity::id);
        };
    }

    /**
     * The legal square that ends nearest the target, then the one nearest where the hero stands
     * (the shipped set carries no costs, and straight-line distance is the honest proxy), then by
     * position so the choice is never left to list order. Only taken if it actually gets closer.
     */
    private static void closeOn(CombatEngine combat, CombatView view, Entity hero, Entity target,
                                CombatSink sink) {
        view.legalMoves().stream()
                .min(Comparator
                        .comparingInt((Square s) -> chebyshev(s, target.x(), target.y()))
                        .thenComparingInt(s -> chebyshev(s, hero.x(), hero.y()))
                        .thenComparingInt(Square::y)
                        .thenComparingInt(Square::x))
                .filter(s -> chebyshev(s, target.x(), target.y()) < hero.distanceTo(target))
                .ifPresent(s -> combat.moveTo(hero.id(), s.x(), s.y(), sink));
    }

    private static List<Entity> livingFoes(EventLog log) {
        return log.state().entitiesHere().stream()
                .filter(e -> e.isAlive() && !e.isPlayerControlled())
                .toList();
    }

    private static Entity find(EventLog log, String id) {
        return log.state().find(id).orElseThrow();
    }

    private static int chebyshev(Square s, int x, int y) {
        return Math.max(Math.abs(s.x() - x), Math.abs(s.y() - y));
    }
}
