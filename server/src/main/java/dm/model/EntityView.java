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
        boolean carriesLight
) {
    @JsonIgnore
    public boolean isAlive() {
        return hp > 0;
    }
}
