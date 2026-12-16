package dm.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

/** What the client is allowed to know about an entity. Never the full stat block. */
public record EntityView(
        String id,
        String kind,
        String name,
        int x,
        int y,
        int hp,
        int maxHp,
        boolean isPlayerControlled,
        /** A handheld torch on the token: a light the client draws. emberdelve-ujz. */
        boolean carriesLight,
        /**
         * Its armour class now, as {@code CombatEngine.acOf} computes it: Shield, Shield of Faith
         * and corrosion included. The client draws this number and never derives one.
         * emberdelve-chr.3.
         */
        int ac
) {
    @JsonIgnore
    public boolean isAlive() {
        return hp > 0;
    }
}
