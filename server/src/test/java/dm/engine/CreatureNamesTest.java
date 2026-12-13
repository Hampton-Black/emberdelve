package dm.engine;

import dm.content.ContentLoader;
import dm.model.Entity;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** emberdelve-5yj: every skeleton was Vessk. */
class CreatureNamesTest {

    private static final ContentLoader CONTENT = new ContentLoader();

    private static GameEngine started(NameDraw names) {
        var engine = new GameEngine(CONTENT, new EventLog(), new ScriptedDiceRoller(10),
                Rooms.authored(CONTENT, "crypt", "gallery"), ClockDraw.random(), names);
        engine.start();
        return engine;
    }

    private static List<Entity> goblins(GameEngine engine) {
        return engine.state().entities().values().stream()
                .filter(e -> e.kind().equals("goblin"))
                .toList();
    }

    @Test
    @DisplayName("the first goblin is Vessk; a second draws a different name and stays a goblin")
    void secondSkeletonIsNotVessk() {
        var engine = started(NameDraw.random());

        engine.spawnSkeleton(6, 6);
        engine.spawnSkeleton(7, 7);

        var all = goblins(engine);
        assertEquals(2, all.size());
        assertEquals("Vessk", engine.state().find("goblin").orElseThrow().name());
        var second = engine.state().find("goblin-2").orElseThrow();
        assertNotEquals("Vessk", second.name());
        assertEquals("goblin", second.kind(), "kind keys mesh and voice; it never changes");
        assertTrue(CONTENT.entity("goblin").names().contains(second.name()));
    }

    @Test
    @DisplayName("no two goblins in a site share a name, dead ones included")
    void namesAreUniqueAcrossTheSite() {
        var engine = started(NameDraw.random());
        for (int i = 0; i < 5; i++) {
            engine.spawnSkeleton(2 + i, 6);
        }

        var names = goblins(engine).stream().map(Entity::name).toList();
        assertEquals(names.size(), names.stream().distinct().count(), names.toString());
    }

    @Test
    @DisplayName("the draw is asked by entity id, so replay can feed back what was recorded")
    void drawIsAskedById() {
        var engine = started((id, options) -> id.equals("goblin-2") ? "Recorded" : options.getFirst());

        engine.spawnSkeleton(6, 6);
        engine.spawnSkeleton(7, 7);

        assertEquals("Recorded", engine.state().find("goblin-2").orElseThrow().name());
    }
}
