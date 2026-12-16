package dm.sim;

import dm.content.ContentLoader;
import dm.engine.RandomDiceRoller;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The harness, kept honest on every build: each ladder row's dropped-from-full within three
 * points of PR 3's Python figure (M5 spec §9a's build-time bar; {@code ./gradlew sim} holds the full one,
 * 1.5 points at full samples). Small samples, fixed seeds, a few seconds.
 */
class HarnessCrossCheckTest {

    private static final int FIGHTS = 4_000;
    private static final double BAR = 3.0;

    private final Harness harness = new Harness(ContentLoader.phaseTwo(), true);
    private final Tables tables = new Tables(harness);

    @Test
    @DisplayName("every ladder row drops the hero from full about as often as the Python sim says")
    void ladderMatchesPython() {
        for (var row : Ladder.rows(true)) {
            double dropped = 100 * (1 - tables.survival(row.stage(), tables.heroMax(), FIGHTS,
                    HeroPolicy.ROSTER_ORDER));
            assertEquals(row.python().droppedPct(), dropped, BAR, row.label());
        }
    }

    @Test
    @DisplayName("one seed is one fight: the same dice give the same hit points left")
    void repeatable() {
        var stage = Ladder.rows(true).get(3).stage();
        for (long seed = 0; seed < 20; seed++) {
            assertEquals(
                    harness.fight(stage, 20, HeroPolicy.ROSTER_ORDER, RandomDiceRoller.seeded(seed)),
                    harness.fight(stage, 20, HeroPolicy.ROSTER_ORDER, RandomDiceRoller.seeded(seed)));
        }
    }

    @Test
    @DisplayName("every authored fight runs to an end with the hero closing in from the door")
    void roomsRun() {
        for (var stage : Ladder.rooms(ContentLoader.phaseTwo())) {
            for (long seed = 0; seed < 50; seed++) {
                int left = harness.fight(stage, 20, HeroPolicy.WEAKEST_FIRST,
                        RandomDiceRoller.seeded(seed));
                assertTrue(left >= 0 && left <= 20, stage.name());
            }
        }
    }

    @Test
    @DisplayName("each class plays a generated site's fights to an end on its own policy")
    void classesRun() {
        var content = new ContentLoader();
        var sites = Sites.generated(content, 3);
        for (var kind : new String[] {"fighter", "rogue"}) {
            var classHarness = new Harness(content, kind);
            var policy = kind.equals("fighter") ? HeroPolicy.FIGHTER : HeroPolicy.ROGUE;
            for (var site : sites) {
                for (var fight : site.fights()) {
                    for (long seed = 0; seed < 30; seed++) {
                        var result = classHarness.fight(fight, classHarness.heroMax(), 2, policy,
                                RandomDiceRoller.seeded(seed));
                        assertTrue(result.hp() <= classHarness.heroMax(), fight.name());
                    }
                }
                var delve = new Tables(classHarness).siteDelve(site, 20, policy);
                assertTrue(delve.lostPct() >= 0 && delve.lostPct() <= 100);
            }
        }
    }
}
