package dm.sim;

import dm.engine.CombatEngine;
import dm.engine.CombatSink;
import dm.model.CombatVerb;
import dm.model.CombatView;
import dm.model.Consumable;
import dm.model.Entity;
import dm.model.Event;
import dm.model.ShoveMode;
import dm.model.Square;
import dm.state.EventLog;

import java.time.Instant;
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
    WEAKEST_FIRST,

    /**
     * {@link #WEAKEST_FIRST} with phase 1's choices (M5 spec §15c P1-Q6). When the hardest hit a
     * foe in reach can land would drop the hero: drink a potion as the bonus action if one is
     * left, and if that still leaves the hero in reach of the drop and another potion is in the
     * pack, Dodge instead of swinging, so the next turn's drink comes before the blow — unless the
     * weakest foe in reach would likely fall to the swing. With no potion left, Dodge only stalls a
     * lone hero, so it swings. A measurement, not a pass mark.
     */
    TACTICAL,

    /**
     * {@link #WEAKEST_FIRST}, but the first time a foe is in reach the hero knocks it prone
     * instead of swinging. Measures what Shove alone is worth to a hero with one attack a turn.
     */
    SHOVE_FIRST,
    /**
     * M5 phase 2: grabs the first foe in reach instead of its first swing, then swings. A held foe
     * cannot walk off, but it swings back as before, so this measures what holding is worth to a
     * lone hero with one attack a turn.
     */
    GRAPPLE_FIRST;

    /** The hero's average damage, 1d8+3 rounded up: a foe at or under it likely falls to a hit. */
    private static final int LIKELY_KILL = 8;

    void takeTurn(CombatEngine combat, EventLog log, String heroId, CombatSink sink) {
        var hero = find(log, heroId);
        if (this == TACTICAL && reachThreat(log, combat.view()) >= hero.hp()) {
            drinkIfAble(combat, log, hero);
            hero = find(log, heroId);
        }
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

        var heroNow = find(log, heroId);
        pick(log, view.legalTargets(), target.get()).ifPresent(id -> {
            if (!combat.view().actionAvailable()) {
                return;
            }
            var foe = find(log, id);
            if (this == TACTICAL && reachThreat(log, combat.view()) >= heroNow.hp()
                    && foe.hp() > LIKELY_KILL && log.state().consumableCount(Consumable.POTION) > 0
                    && combat.view().actions().contains(CombatVerb.DODGE)) {
                combat.dodge(heroId, sink);
                return;
            }
            if (this == GRAPPLE_FIRST && !grappledYet(log)
                    && combat.view().actions().contains(CombatVerb.GRAPPLE)) {
                combat.grapple(heroId, id, sink);
                return;
            }
            if (this == SHOVE_FIRST && !shovedYet(log)
                    && combat.view().actions().contains(CombatVerb.SHOVE)) {
                combat.shove(heroId, id, ShoveMode.KNOCK_DOWN, sink);
                return;
            }
            combat.attack(heroId, id, sink);
        });
    }

    /** The most one swing from a foe in reach could deal, crits aside. */
    private static int reachThreat(EventLog log, CombatView view) {
        return livingFoes(log).stream()
                .filter(e -> view.legalTargets().contains(e.id()))
                .mapToInt(HeroPolicy::maxHit)
                .max().orElse(0);
    }

    private static int maxHit(Entity e) {
        String[] dice = e.damageDice().split("d");
        return Integer.parseInt(dice[0]) * Integer.parseInt(dice[1]) + e.damageModifier();
    }

    /**
     * The potion as the bonus action: the same {@code ItemUsed} that {@code GameEngine.useItem}
     * appends, whose fold heals and spends the bonus action. The harness has no {@code GameEngine}.
     */
    private static void drinkIfAble(CombatEngine combat, EventLog log, Entity hero) {
        int potions = log.state().consumableCount(Consumable.POTION);
        if (potions <= 0 || !combat.view().bonusActionAvailable() || hero.hp() >= hero.maxHp()) {
            return;
        }
        log.append(new Event.ItemUsed(Instant.now(), hero.id(), Consumable.POTION, potions - 1));
    }

    private static boolean grappledYet(EventLog log) {
        return log.events().stream().anyMatch(Event.Grappled.class::isInstance);
    }

    private static boolean shovedYet(EventLog log) {
        return log.events().stream().anyMatch(Event.Shoved.class::isInstance);
    }

    /** Whom the hero is walking towards. */
    private Optional<Entity> goal(EventLog log, Entity hero) {
        var foes = livingFoes(log);
        return switch (this) {
            case ROSTER_ORDER -> foes.stream().findFirst();
            case WEAKEST_FIRST, TACTICAL, SHOVE_FIRST, GRAPPLE_FIRST -> foes.stream()
                    .min(Comparator.comparingInt(hero::distanceTo).thenComparing(Entity::id));
        };
    }

    /** Whom the hero swings at, once something is in reach. */
    private Optional<String> pick(EventLog log, List<String> inReach, Entity goal) {
        return switch (this) {
            case ROSTER_ORDER -> inReach.contains(goal.id()) ? Optional.of(goal.id())
                    : Optional.empty();
            case WEAKEST_FIRST, TACTICAL, SHOVE_FIRST, GRAPPLE_FIRST -> livingFoes(log).stream()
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
