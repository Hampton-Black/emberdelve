package dm.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Throwaway (prose benchmark): d20s from a script, every other die at its middle. A scripted
 * roller clamps a face to the die's sides, so a d20 script used for damage rolls max every time.
 */
public final class BenchDice extends AbstractDiceRoller {
    private final List<Integer> script;
    private final Deque<Integer> left = new ArrayDeque<>();

    public BenchDice(List<Integer> d20s) {
        this.script = List.copyOf(d20s);
    }

    @Override
    protected int rollDie(int sides) {
        if (sides != 20) return (sides + 1) / 2;
        if (left.isEmpty()) left.addAll(script);
        return left.removeFirst();
    }
}
