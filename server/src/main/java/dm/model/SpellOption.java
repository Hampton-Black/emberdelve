package dm.model;

import java.util.List;

/**
 * A spell the active combatant can cast now (M5 phase 3b), decided by the server like every
 * other legal set: the slot it would spend (the lowest that holds it; 0 for a cantrip) and who it
 * can be cast at. An area spell names no target: it is aimed at a square, and its footprints are
 * asked for when the player picks it.
 */
public record SpellOption(Spell spell, int slotLevel, List<String> targets, boolean area) {
    public SpellOption {
        targets = targets == null ? List.of() : List.copyOf(targets);
    }
}
