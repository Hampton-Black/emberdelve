package dm.model;

import java.util.List;

/**
 * A spell the active combatant can cast now (M5 phase 3b), decided by the server like every
 * other legal set: the slot it would spend (the lowest that holds it; 0 for a cantrip) and who it
 * can be cast at.
 */
public record SpellOption(Spell spell, int slotLevel, List<String> targets) {
    public SpellOption {
        targets = targets == null ? List.of() : List.copyOf(targets);
    }
}
