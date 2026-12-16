package dm.state;

import dm.model.ActiveEffect;
import dm.model.Combatant;
import dm.model.EffectKind;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The durable half of a fight — everything a replayed log must be able to rebuild.
 *
 * <p>Not a {@link dm.model.CombatView}. The view carries legal moves and legal targets, which are
 * computed from the rules and must not be folded: a rules change would then be invisible to every
 * session recorded before it. This is what happened; the view is what it means.
 *
 * <p>Effects live here because every phase 1 effect is a fight's: Dodge and Disengage end at a
 * turn boundary, and prone ends when the fight does. Phase 2's spells may outlast a fight, and
 * move then.
 */
public record CombatRecord(
        List<Combatant> order,
        String activeId,
        int round,
        int movementRemaining,
        boolean actionAvailable,
        boolean bonusActionAvailable,
        /** Who has spent a reaction since the start of their own last turn. */
        Set<String> reactionsSpent,
        List<ActiveEffect> effects,
        /** The enemy side's stances this round, by monster id; one not named presses. */
        java.util.Map<String, dm.model.StanceChoice> stances
) {
    public CombatRecord {
        order = List.copyOf(order);
        reactionsSpent = Set.copyOf(reactionsSpent);
        effects = List.copyOf(effects);
        stances = stances == null ? java.util.Map.of() : java.util.Map.copyOf(stances);
    }

    public CombatRecord(List<Combatant> order, String activeId, int round, int movementRemaining,
                        boolean actionAvailable, boolean bonusActionAvailable,
                        Set<String> reactionsSpent, List<ActiveEffect> effects) {
        this(order, activeId, round, movementRemaining, actionAvailable, bonusActionAvailable,
                reactionsSpent, effects, java.util.Map.of());
    }

    public CombatRecord joined(Combatant combatant, int index) {
        var next = new ArrayList<>(order);
        next.add(index, combatant);
        return new CombatRecord(next, activeId, round, movementRemaining, actionAvailable,
                bonusActionAvailable, reactionsSpent, effects, stances);
    }

    public CombatRecord withStances(List<dm.model.StanceChoice> choices) {
        var next = new java.util.LinkedHashMap<String, dm.model.StanceChoice>();
        choices.forEach(c -> next.put(c.entityId(), c));
        return new CombatRecord(order, activeId, round, movementRemaining, actionAvailable,
                bonusActionAvailable, reactionsSpent, effects, next);
    }

    public dm.model.Stance stanceOf(String entityId) {
        var choice = stances.get(entityId);
        return choice == null ? dm.model.Stance.PRESS : choice.stance();
    }

    /** A fight's first turn: everyone's economy is whole and nobody holds an effect. */
    public static CombatRecord start(List<Combatant> order, String activeId, int speedSquares) {
        return new CombatRecord(order, activeId, 1, speedSquares, true, true, Set.of(), List.of());
    }

    public CombatRecord spendMovement(int squares) {
        return new CombatRecord(order, activeId, round,
                Math.max(0, movementRemaining - squares), actionAvailable, bonusActionAvailable,
                reactionsSpent, effects, stances);
    }

    public CombatRecord gainMovement(int squares) {
        return new CombatRecord(order, activeId, round, movementRemaining + squares,
                actionAvailable, bonusActionAvailable, reactionsSpent, effects, stances);
    }

    public CombatRecord spendAction() {
        return new CombatRecord(order, activeId, round, movementRemaining, false,
                bonusActionAvailable, reactionsSpent, effects, stances);
    }

    /** Action Surge: the action is open again. */
    public CombatRecord regainAction() {
        return new CombatRecord(order, activeId, round, movementRemaining, true,
                bonusActionAvailable, reactionsSpent, effects, stances);
    }

    public CombatRecord spendBonusAction() {
        return new CombatRecord(order, activeId, round, movementRemaining, actionAvailable, false,
                reactionsSpent, effects, stances);
    }

    public CombatRecord spendReaction(String entityId) {
        var spent = new LinkedHashSet<>(reactionsSpent);
        spent.add(entityId);
        return new CombatRecord(order, activeId, round, movementRemaining, actionAvailable,
                bonusActionAvailable, spent, effects, stances);
    }

    public boolean hasReaction(String entityId) {
        return !reactionsSpent.contains(entityId);
    }

    /** A creature's turn begins: its movement, action and bonus action, and its reaction back. */
    public CombatRecord beginTurn(String nextId, int newRound, int speedSquares) {
        var spent = new LinkedHashSet<>(reactionsSpent);
        spent.remove(nextId);
        return new CombatRecord(order, nextId, newRound, speedSquares, true, true, spent, effects,
                stances);
    }

    public CombatRecord withEffect(ActiveEffect effect) {
        var next = new ArrayList<>(effects);
        next.add(effect);
        return new CombatRecord(order, activeId, round, movementRemaining, actionAvailable,
                bonusActionAvailable, reactionsSpent, next, stances);
    }

    public CombatRecord withoutEffect(String instanceId) {
        var next = effects.stream().filter(e -> !e.instanceId().equals(instanceId)).toList();
        return new CombatRecord(order, activeId, round, movementRemaining, actionAvailable,
                bonusActionAvailable, reactionsSpent, next, stances);
    }

    public boolean has(String holderId, EffectKind kind) {
        return effects.stream().anyMatch(e -> e.holderId().equals(holderId) && e.kind() == kind);
    }

    public List<ActiveEffect> effectsOn(String holderId) {
        return effects.stream().filter(e -> e.holderId().equals(holderId)).toList();
    }
}
