package dm.sim;

import dm.engine.CombatEngine;
import dm.engine.CombatSink;
import dm.model.CombatVerb;
import dm.model.CombatView;
import dm.model.Consumable;
import dm.model.Entity;
import dm.model.Event;
import dm.model.ShoveMode;
import dm.model.Spell;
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
public enum HeroPolicy {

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
    GRAPPLE_FIRST,

    /**
     * M5 phase 3a, the Champion as a careful player runs one: when the hardest hit in reach could
     * drop the fighter or it is at half or under, Second Wind (else a potion) as the bonus action;
     * then {@link #WEAKEST_FIRST}, and Action Surge for a second swing the first time a foe is
     * still in reach after the first. Topple is the battleaxe's and needs no choosing.
     */
    FIGHTER,

    /**
     * M5 phase 3a, the Thief: a potion when the hardest hit in reach could drop it. With nobody in
     * reach and someone in sight, Steady Aim and a shot (advantage, so Sneak Attack). With someone
     * in reach, stab the weakest, then Cunning Action to Disengage and step as far from every foe
     * as the move allows, so a slow foe spends its turn closing. Vex carries the stab's advantage
     * into the next one.
     */
    ROGUE,

    /**
     * M5 phase 3b, the Life cleric: at half or under, or with a hit in reach that could drop her,
     * Preserve Life if it is open, then Healing Word (else a potion) as the bonus action. Turn
     * Undead when two or more undead are standing. Against a nearest foe vulnerable to her mace (a
     * skeleton), close and swing. Otherwise Guiding Bolt while three or more 1st-level slots are
     * left (two are kept for healing), else Sacred Flame, at the weakest foe not turned; the mace
     * when no spell reaches anyone. Shield of Faith is never cast: a slot each fight left her no
     * Healing Word by the third, and measured, it cost 17 points of delves lost.
     */
    CLERIC,

    /**
     * M5 phase 3b, the evoker: a potion when a hit in reach could drop him; Shield whenever it is
     * asked. Burning Hands or Shatter at the aim that catches the most foes, when that is two or
     * more and not himself; else Scorching Ray, then Magic Missile, then Fire Bolt at the weakest.
     * Then, with no foe beside him, he steps as far from them as the move allows.
     */
    WIZARD;

    /** The hero's average damage, 1d8+3 rounded up: a foe at or under it likely falls to a hit. */
    private static final int LIKELY_KILL = 8;

    public void takeTurn(CombatEngine combat, EventLog log, String heroId, CombatSink sink) {
        if (this == FIGHTER) {
            fighterTurn(combat, log, heroId, sink);
            return;
        }
        if (this == ROGUE) {
            rogueTurn(combat, log, heroId, sink);
            return;
        }
        if (this == CLERIC) {
            clericTurn(combat, log, heroId, sink);
            return;
        }
        if (this == WIZARD) {
            wizardTurn(combat, log, heroId, sink);
            return;
        }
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

    private static void fighterTurn(CombatEngine combat, EventLog log, String heroId,
                                    CombatSink sink) {
        var hero = find(log, heroId);
        if (reachThreat(log, combat.view()) >= hero.hp() || hero.hp() * 2 <= hero.maxHp()) {
            if (combat.view().actions().contains(CombatVerb.SECOND_WIND)) {
                combat.secondWind(heroId, sink);
            } else {
                drinkIfAble(combat, log, hero);
            }
        }
        if (!closeAndStrike(combat, log, heroId, sink)) {
            return;
        }
        if (surgeReady(combat, log, heroId)) {
            combat.actionSurge(heroId, sink);
            weakestInReach(log, combat.view().legalTargets())
                    .ifPresent(id -> combat.attack(heroId, id, sink));
        }
    }

    /** Action Surge is offered once the action is spent; it is only worth it with a foe in reach. */
    private static boolean surgeReady(CombatEngine combat, EventLog log, String heroId) {
        if (!combat.isActive() || !heroId.equals(combat.activeId())) {
            return false;
        }
        var view = combat.view();
        return view.actions().contains(CombatVerb.ACTION_SURGE)
                && livingFoes(log).stream().anyMatch(e -> find(log, heroId).isAdjacentTo(e));
    }

    private static void rogueTurn(CombatEngine combat, EventLog log, String heroId,
                                  CombatSink sink) {
        var hero = find(log, heroId);
        if (reachThreat(log, combat.view()) >= hero.hp()) {
            drinkIfAble(combat, log, hero);
        }
        var view = combat.view();
        if (view.legalTargets().isEmpty() && !view.rangedTargets().isEmpty()) {
            if (view.actions().contains(CombatVerb.STEADY_AIM)) {
                combat.steadyAim(heroId, sink);
            }
            weakestInReach(log, combat.view().rangedTargets())
                    .ifPresent(id -> combat.shoot(heroId, id, sink));
            return;
        }
        if (!closeAndStrike(combat, log, heroId, sink)) {
            return;
        }
        if (!combat.isActive() || !heroId.equals(combat.activeId())
                || !combat.view().actions().contains(CombatVerb.CUNNING_DISENGAGE)) {
            return;
        }
        combat.cunningAction(heroId, dm.model.TurnAction.DISENGAGE, sink);
        var me = find(log, heroId);
        var foes = livingFoes(log);
        int now = foes.stream().mapToInt(me::distanceTo).min().orElse(0);
        combat.view().legalMoves().stream()
                .max(Comparator
                        .comparingInt((Square s) -> foes.stream()
                                .mapToInt(f -> chebyshev(s, f.x(), f.y())).min().orElse(0))
                        .thenComparingInt(s -> -s.y())
                        .thenComparingInt(s -> -s.x()))
                .filter(s -> foes.stream().mapToInt(f -> chebyshev(s, f.x(), f.y())).min()
                        .orElse(0) > now)
                .ifPresent(s -> combat.moveTo(heroId, s.x(), s.y(), sink));
    }

    private static void clericTurn(CombatEngine combat, EventLog log, String heroId,
                                   CombatSink sink) {
        var hero = find(log, heroId);
        if (hero.hp() * 2 <= hero.maxHp() || reachThreat(log, combat.view()) >= hero.hp()) {
            if (combat.view().actions().contains(CombatVerb.PRESERVE_LIFE)) {
                combat.preserveLife(heroId, sink);
            }
            if (!castAt(combat, heroId, Spell.HEALING_WORD, heroId, sink)) {
                drinkIfAble(combat, log, find(log, heroId));
            }
        }
        long undead = livingFoes(log).stream()
                .filter(e -> e.stats().has(dm.model.Feature.UNDEAD)).count();
        if (undead >= 2 && combat.view().actions().contains(CombatVerb.TURN_UNDEAD)) {
            combat.turnUndead(heroId, sink);
        }
        if (!combat.isActive() || !combat.view().actionAvailable()) {
            return;
        }
        // The mace is the better blow against a foe that breaks under it: a skeleton's DEX save
        // shrugs off Sacred Flame half the time, and bludgeoning doubles on it.
        var me = find(log, heroId);
        var nearest = livingFoes(log).stream()
                .min(Comparator.comparingInt(me::distanceTo).thenComparing(Entity::id));
        if (nearest.isPresent() && nearest.get().stats().defenses()
                .get(me.stats().damageType()) == dm.model.Defense.VULNERABLE) {
            closeAndStrike(combat, log, heroId, sink);
            return;
        }
        var bolt = log.state().spellSlots(heroId, 1) >= 3 ? Spell.GUIDING_BOLT : null;
        for (var spell : java.util.Arrays.asList(bolt, Spell.SACRED_FLAME)) {
            if (spell == null) {
                continue;
            }
            var target = weakestUnturned(combat, log, targets(combat.view(), spell));
            if (target.isPresent()) {
                combat.cast(heroId, spell, target.get(), sink);
                return;
            }
        }
        closeAndStrike(combat, log, heroId, sink);
    }

    private static void wizardTurn(CombatEngine combat, EventLog log, String heroId,
                                   CombatSink sink) {
        var hero = find(log, heroId);
        if (reachThreat(log, combat.view()) >= hero.hp()) {
            drinkIfAble(combat, log, hero);
        }
        if (combat.view().actionAvailable() && !castArea(combat, log, heroId, sink)) {
            boolean cast = false;
            for (var spell : List.of(Spell.SCORCHING_RAY, Spell.MAGIC_MISSILE, Spell.FIRE_BOLT)) {
                var target = weakestUnturned(combat, log, targets(combat.view(), spell));
                if (target.isPresent()) {
                    combat.cast(heroId, spell, target.get(), sink);
                    cast = true;
                    break;
                }
            }
            if (!cast && !closeAndStrike(combat, log, heroId, sink)) {
                return;
            }
        }
        if (!combat.isActive() || !heroId.equals(combat.activeId())) {
            return;
        }
        var me = find(log, heroId);
        var foes = livingFoes(log);
        if (foes.stream().anyMatch(me::isAdjacentTo)) {
            return;
        }
        int now = foes.stream().mapToInt(me::distanceTo).min().orElse(0);
        combat.view().legalMoves().stream()
                .filter(s -> !combat.view().provokingMoves().contains(s))
                .max(Comparator
                        .comparingInt((Square s) -> foes.stream()
                                .mapToInt(f -> chebyshev(s, f.x(), f.y())).min().orElse(0))
                        .thenComparingInt(s -> -s.y())
                        .thenComparingInt(s -> -s.x()))
                .filter(s -> foes.stream().mapToInt(f -> chebyshev(s, f.x(), f.y())).min()
                        .orElse(0) > now)
                .ifPresent(s -> combat.moveTo(heroId, s.x(), s.y(), sink));
    }

    /** The area spell at the aim catching the most foes, two or more and never the caster. */
    private static boolean castArea(CombatEngine combat, EventLog log, String heroId,
                                    CombatSink sink) {
        var hero = find(log, heroId);
        var foes = livingFoes(log);
        Spell best = null;
        dm.model.Footprint aim = null;
        int caught = 1;
        for (var option : combat.view().spells()) {
            if (!option.area()) {
                continue;
            }
            for (var footprint : combat.footprints(heroId, option.spell())) {
                var squares = new java.util.HashSet<>(footprint.squares());
                if (squares.contains(new Square(hero.x(), hero.y()))) {
                    continue;
                }
                int n = (int) foes.stream().filter(f -> squares.contains(new Square(f.x(), f.y())))
                        .count();
                if (n > caught) {
                    caught = n;
                    best = option.spell();
                    aim = footprint;
                }
            }
        }
        if (best == null) {
            return false;
        }
        combat.castArea(heroId, best, aim.aim().x(), aim.aim().y(), sink);
        return true;
    }

    /** Spell on {@code targetId} if it is on offer there now. */
    private static boolean castAt(CombatEngine combat, String heroId, Spell spell, String targetId,
                                  CombatSink sink) {
        if (!combat.isActive() || !targets(combat.view(), spell).contains(targetId)) {
            return false;
        }
        combat.cast(heroId, spell, targetId, sink);
        return true;
    }

    private static List<String> targets(CombatView view, Spell spell) {
        return view.spells().stream().filter(o -> o.spell() == spell)
                .flatMap(o -> o.targets().stream()).toList();
    }

    /** The weakest foe among {@code ids}, turned ones last. */
    private static Optional<String> weakestUnturned(CombatEngine combat, EventLog log,
                                                    List<String> ids) {
        return livingFoes(log).stream()
                .filter(e -> ids.contains(e.id()))
                .min(Comparator.comparing((Entity e) -> combat.has(e.id(),
                                dm.model.EffectKind.TURNED))
                        .thenComparingInt(Entity::hp).thenComparing(Entity::id))
                .map(Entity::id);
    }

    /**
     * {@link #WEAKEST_FIRST}'s close and swing. False when there was nobody left to walk at, or
     * the walk ended the fight.
     */
    private static boolean closeAndStrike(CombatEngine combat, EventLog log, String heroId,
                                          CombatSink sink) {
        var hero = find(log, heroId);
        var target = livingFoes(log).stream()
                .min(Comparator.comparingInt(hero::distanceTo).thenComparing(Entity::id));
        if (target.isEmpty()) {
            return false;
        }
        var view = combat.view();
        if (!view.legalTargets().contains(target.get().id())) {
            closeOn(combat, view, hero, target.get(), sink);
            if (!combat.isActive()) {
                return false;
            }
        }
        if (combat.view().actionAvailable()) {
            weakestInReach(log, combat.view().legalTargets())
                    .ifPresent(id -> combat.attack(heroId, id, sink));
        }
        return combat.isActive();
    }

    private static Optional<String> weakestInReach(EventLog log, List<String> inReach) {
        return livingFoes(log).stream()
                .filter(e -> inReach.contains(e.id()))
                .min(Comparator.comparingInt(Entity::hp).thenComparing(Entity::id))
                .map(Entity::id);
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
            case WEAKEST_FIRST, TACTICAL, SHOVE_FIRST, GRAPPLE_FIRST, FIGHTER, ROGUE, CLERIC,
                 WIZARD -> foes.stream()
                    .min(Comparator.comparingInt(hero::distanceTo).thenComparing(Entity::id));
        };
    }

    /** Whom the hero swings at, once something is in reach. */
    private Optional<String> pick(EventLog log, List<String> inReach, Entity goal) {
        return switch (this) {
            case ROSTER_ORDER -> inReach.contains(goal.id()) ? Optional.of(goal.id())
                    : Optional.empty();
            case WEAKEST_FIRST, TACTICAL, SHOVE_FIRST, GRAPPLE_FIRST, FIGHTER, ROGUE, CLERIC,
                 WIZARD -> livingFoes(log).stream()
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
