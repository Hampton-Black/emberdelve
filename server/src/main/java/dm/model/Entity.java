package dm.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.Map;

/**
 * The authoritative server-side entity. The client only ever sees the {@link EntityView}
 * projection of this — it is never told a stat block (invariant #1).
 */
public record Entity(
        String id,
        String kind,
        String name,
        int ac,
        int hp,
        int maxHp,
        int toHit,
        String damageDice,
        int damageModifier,
        int speedFeet,
        /** DEX, and the only ability score the engine ever consults. Combat rolls initiative. */
        int initiativeModifier,
        /** Which room it is standing in. Scoping lives on the entity so there is nothing to desync. */
        String roomId,
        int x,
        int y,
        boolean isPlayerControlled,
        Map<Skill, Integer> skillModifiers,
        /**
         * A handheld torch: what ALERT brings in carries its own light (emberdelve-ujz). A small
         * light on the token, rendered by the client; nothing in the rules reads it.
         */
        boolean carriesLight,
        /** Abilities, proficiency and defenses: what the phase 1 rules read (M5 spec §15b). */
        CombatStats stats
) {
    /** Everything but a carried torch, which only ALERT's arrivals have. */
    public Entity(String id, String kind, String name, int ac, int hp, int maxHp, int toHit,
                  String damageDice, int damageModifier, int speedFeet, int initiativeModifier,
                  String roomId, int x, int y, boolean isPlayerControlled,
                  Map<Skill, Integer> skillModifiers) {
        this(id, kind, name, ac, hp, maxHp, toHit, damageDice, damageModifier, speedFeet,
                initiativeModifier, roomId, x, y, isPlayerControlled, skillModifiers, false,
                CombatStats.NONE);
    }

    /** Everything but a stat block, which tests that never shove or save can leave out. */
    public Entity(String id, String kind, String name, int ac, int hp, int maxHp, int toHit,
                  String damageDice, int damageModifier, int speedFeet, int initiativeModifier,
                  String roomId, int x, int y, boolean isPlayerControlled,
                  Map<Skill, Integer> skillModifiers, boolean carriesLight) {
        this(id, kind, name, ac, hp, maxHp, toHit, damageDice, damageModifier, speedFeet,
                initiativeModifier, roomId, x, y, isPlayerControlled, skillModifiers, carriesLight,
                CombatStats.NONE);
    }

    public Entity {
        var ordered = new java.util.EnumMap<Skill, Integer>(Skill.class);
        ordered.putAll(skillModifiers);
        skillModifiers = java.util.Collections.unmodifiableMap(ordered);
        stats = stats == null ? CombatStats.NONE : stats;
    }

    @JsonIgnore
    public boolean isAlive() {
        return hp > 0;
    }

    /** Squares of movement per turn. Five feet to a square. */
    public int speedSquares() {
        return speedFeet / 5;
    }

    public int skillModifier(Skill skill) {
        return skillModifiers.getOrDefault(skill, 0);
    }

    public Entity movedTo(int newX, int newY) {
        return new Entity(id, kind, name, ac, hp, maxHp, toHit, damageDice, damageModifier,
                speedFeet, initiativeModifier, roomId, newX, newY, isPlayerControlled,
                skillModifiers, carriesLight, stats);
    }

    /** Through a door, or a hostile drawn into the party's room. */
    public Entity movedToRoom(String newRoomId, int newX, int newY) {
        return new Entity(id, kind, name, ac, hp, maxHp, toHit, damageDice, damageModifier,
                speedFeet, initiativeModifier, newRoomId, newX, newY, isPlayerControlled,
                skillModifiers, carriesLight, stats);
    }

    public Entity withHp(int newHp) {
        return new Entity(id, kind, name, ac, Math.clamp(newHp, 0, maxHp), maxHp, toHit,
                damageDice, damageModifier, speedFeet, initiativeModifier, roomId, x, y,
                isPlayerControlled, skillModifiers, carriesLight, stats);
    }

    public Entity carryingLight() {
        return new Entity(id, kind, name, ac, hp, maxHp, toHit, damageDice, damageModifier,
                speedFeet, initiativeModifier, roomId, x, y, isPlayerControlled, skillModifiers,
                true, stats);
    }

    /** Same creature, with a stat block. Spawning is the only caller outside tests. */
    public Entity withStats(CombatStats newStats) {
        return new Entity(id, kind, name, ac, hp, maxHp, toHit, damageDice, damageModifier,
                speedFeet, initiativeModifier, roomId, x, y, isPlayerControlled, skillModifiers,
                carriesLight, newStats);
    }

    public Entity damaged(int amount) {
        return withHp(hp - amount);
    }

    /** Its view at its own armour class: right outside a fight, where no effect moves it. */
    public EntityView toView() {
        return toView(ac);
    }

    /** Its view at the armour class the fight says it has now. */
    public EntityView toView(int acNow) {
        return new EntityView(id, kind, name, x, y, hp, maxHp, isPlayerControlled, carriesLight,
                acNow);
    }

    /** Chebyshev distance — diagonals cost one square, as in 5e's simplified grid rules. */
    public int distanceTo(Entity other) {
        return Math.max(Math.abs(x - other.x), Math.abs(y - other.y));
    }

    public boolean isAdjacentTo(Entity other) {
        return distanceTo(other) <= 1;
    }
}
