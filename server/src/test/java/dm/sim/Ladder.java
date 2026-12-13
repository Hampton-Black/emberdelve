package dm.sim;

import dm.content.ContentLoader;
import dm.model.Square;

import java.util.List;
import java.util.Map;

/**
 * The fights the tables are run over: M4's settled ladder on open ground, and the authored
 * site's fights as it stages them.
 *
 * <p>The Python figures are PR 3's corrected run ({@code docs/evidence/m4-attrition-sim.py} on
 * branch {@code claude/project-thread-jnzt20}, seed 20260909), copied by hand into the plan's §2
 * and from there into here. They are what the harness is checked against (Q7).
 */
final class Ladder {

    /** One row of PR 3's table. A doubt window of {@code null} is "none". */
    record Python(double droppedPct, int fiftyAt, Integer windowLo, Integer windowHi,
                  double survives5Pct) {
    }

    record Row(String key, String label, List<Stage.Foe> roster, Python python) {
        Stage stage() {
            return Arena.of(label, roster);
        }
    }

    /**
     * The four rows. {@code pythonStats} runs the brute at DEX 0, as the Python file has it;
     * content says +1. The cross-check uses Python's stats so a disagreement in the file is not
     * read as a disagreement in the engine.
     */
    static List<Row> rows(boolean pythonStats) {
        Integer bruteDex = pythonStats ? 0 : null;
        var mob = new Stage.Foe("skeleton", 0, 0);
        var brute = new Stage.Foe("brute", 0, 0, bruteDex);
        return List.of(
                new Row("mob2", "2 mobs", List.of(mob, mob),
                        new Python(3.3, 6, 5, 9, 40.7)),
                new Row("mob3", "3 mobs", List.of(mob, mob, mob),
                        new Python(23.8, 13, 12, 18, 11.5)),
                new Row("brute", "1 brute", List.of(brute),
                        new Python(15.0, 9, 8, 14, 29.2)),
                new Row("brute+mob2", "brute + 2 mobs", List.of(brute, mob, mob),
                        new Python(70.9, 20, null, null, 1.6)));
    }

    static Map<String, Stage> byKey(boolean pythonStats) {
        return rows(pythonStats).stream()
                .collect(java.util.stream.Collectors.toMap(Row::key, Row::stage));
    }

    static final List<String> CAREFUL = List.of("mob2", "brute", "mob3");
    static final List<String> GREEDY = List.of("mob2", "brute", "mob3", "brute", "brute+mob2");

    /** PR 3's delve losses, percent. */
    static final double PYTHON_CAREFUL_LOST = 46.7;
    static final double PYTHON_GREEDY_LOST = 94.0;

    /**
     * Today's authored fights, as the site stages them: the hero where the party stands on
     * arriving (the crypt's start, or just inside the door from the room before), foes where the
     * room puts them, props in the way. The gallery and chapel have no occupants; their skeleton is
     * the one the DM spawns at the room's spawn square. The undercroft pair are WARY and fight
     * only if provoked; this is that fight, begun the moment the hero steps in.
     */
    static List<Stage> rooms(ContentLoader content) {
        return List.of(
                room(content, "crypt", "crypt: the lid skeleton",
                        List.of(new Stage.Foe("skeleton", 6, 6))),
                room(content, "gallery", "gallery: a skeleton at its spawn",
                        List.of(new Stage.Foe("skeleton", 5, 8))),
                room(content, "chapel", "chapel: a skeleton at its spawn",
                        List.of(new Stage.Foe("skeleton", 7, 8))),
                room(content, "undercroft", "undercroft: the wary pair, provoked",
                        List.of(new Stage.Foe("skeleton", 4, 5), new Stage.Foe("skeleton", 6, 5))),
                room(content, "vault", "vault: the brute",
                        List.of(new Stage.Foe("brute", 7, 4))));
    }

    private static Stage room(ContentLoader content, String id, String label,
                              List<Stage.Foe> foes) {
        var room = content.room(id);
        var start = room.startPositions().party().getFirst();
        return new Stage(label, room, new Square(start.x(), start.y()), foes);
    }

    private Ladder() {
    }
}
