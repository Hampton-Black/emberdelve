package dm.model;

import java.util.List;
import java.util.Map;

/**
 * What a caster's stat block says about its magic (M5 phase 3b): the ability it casts with, the
 * spells it has ready, and the slots a delve starts with, by slot level. A slot spent stays spent
 * until the next delve (spec §7).
 */
public record Spellcasting(Ability ability, List<Spell> spells, Map<Integer, Integer> slots) {
    public Spellcasting {
        if (ability == null) {
            throw new IllegalArgumentException("a caster casts with an ability");
        }
        spells = spells == null ? List.of() : List.copyOf(spells);
        slots = slots == null ? Map.of() : Map.copyOf(slots);
    }
}
