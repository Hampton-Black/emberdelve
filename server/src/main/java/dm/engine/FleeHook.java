package dm.engine;

import dm.model.Exit;

/**
 * Where a fleeing monster goes (M5 spec §14 Q8). The combat engine knows the room it is fighting
 * in and nothing past its doors, so the game engine answers: which doors lead somewhere in this
 * session, and what leaving through one does (the move, then ALERT's tick).
 */
public interface FleeHook {

    /** No session behind the doors: nothing can flee, and FLEE falls back instead. */
    FleeHook NONE = new FleeHook() {
        @Override
        public boolean leadsSomewhere(Exit exit) {
            return false;
        }

        @Override
        public void fled(String entityId, Exit exit, CombatSink sink) {
            throw new IllegalStateException("nowhere to flee to");
        }
    };

    boolean leadsSomewhere(Exit exit);

    /** Appends the {@code Fled} and whatever it sets off, and reports the diffs. */
    void fled(String entityId, Exit exit, CombatSink sink);
}
