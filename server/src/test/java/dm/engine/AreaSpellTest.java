package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.CombatStats;
import dm.model.Event;
import dm.model.Footprint;
import dm.model.Spell;
import dm.model.SpellOption;
import dm.model.Spellcasting;
import dm.model.Square;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 3b (m5c.23): area templates. The same test caster as {@link SpellcastingTest} (DEX +3,
 * save DC 13), in the crypt, whose west pillar stands on (3,4).
 */
class AreaSpellTest {

    private static GameEngine fight(EventLog log, int cx, int cy, List<Square> skeletons,
                                    Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.usePregen("rogue");
        engine.start();
        for (var square : skeletons) {
            engine.spawnSkeleton(square.x(), square.y());
        }
        var rogue = engine.state().find("rogue").orElseThrow();
        var s = rogue.stats();
        var caster = new CombatStats(s.abilities(), s.proficiency(), s.saveProficiencies(),
                s.damageType(), s.defenses(), s.onHit(), s.conditionImmunities(), s.features(),
                s.mastery(), s.ranged(), Optional.of(new Spellcasting(Ability.DEX,
                        List.of(Spell.FIRE_BOLT, Spell.BURNING_HANDS, Spell.SHATTER),
                        Map.of(1, 4, 2, 2))));
        log.append(new Event.EntitySpawned(Instant.now(), rogue.withStats(caster)));
        log.append(new Event.EntityMoved(Instant.now(), "rogue", rogue.x(), rogue.y(), cx, cy, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("rogue", engine.combat().activeId());
        return engine;
    }

    private static Event.AreaSpellCast lastCast(GameEngine engine) {
        return engine.log().events().stream().filter(Event.AreaSpellCast.class::isInstance)
                .map(Event.AreaSpellCast.class::cast).reduce((a, b) -> b).orElseThrow();
    }

    private static Footprint at(List<Footprint> footprints, int x, int y) {
        return footprints.stream().filter(f -> f.aim().equals(new Square(x, y))).findFirst()
                .orElseThrow();
    }

    // ---- The templates ----

    @Test
    @DisplayName("a 15-foot cone ahead is 1, 3 and 3 squares; toward a corner it is a 3x3 block")
    void coneShapes() {
        var ahead = Areas.cone(new Square(5, 5), 1, 0, 3);
        assertEquals(List.of(new Square(6, 5),
                new Square(7, 4), new Square(7, 5), new Square(7, 6),
                new Square(8, 4), new Square(8, 5), new Square(8, 6)), ahead);
        var corner = Areas.cone(new Square(5, 5), 1, 1, 3);
        assertEquals(9, corner.size());
        assertTrue(corner.contains(new Square(8, 8)));
        assertFalse(corner.contains(new Square(5, 5)), "the caster is never in its own cone");
        assertThrows(IllegalArgumentException.class, () -> Areas.cone(new Square(0, 0), 0, 0, 3));
    }

    @Test
    @DisplayName("a 10-foot sphere is a 5x5 block around its centre")
    void sphereShape() {
        var sphere = Areas.sphere(new Square(5, 5), 2);
        assertEquals(25, sphere.size());
        assertTrue(sphere.contains(new Square(3, 7)));
        assertFalse(sphere.contains(new Square(2, 5)));
    }

    // ---- In a fight ----

    @Test
    @DisplayName("an area spell is offered with no target, and its footprints are asked for")
    void footprintsOnSelection() {
        var engine = fight(new EventLog(), 6, 1, List.of(new Square(6, 6)), 20, 1);
        var burning = engine.combat().view().spells().stream()
                .filter(o -> o.spell() == Spell.BURNING_HANDS).findFirst().orElseThrow();
        assertTrue(burning.area());
        assertTrue(burning.targets().isEmpty());
        assertTrue(engine.combat().view().spells().stream().anyMatch(SpellOption::area));

        int before = engine.log().events().size();
        var cones = engine.combat().footprints("rogue", Spell.BURNING_HANDS);
        assertEquals(before, engine.log().events().size(), "read-only: nothing in the log");
        assertTrue(cones.size() <= 8);
        assertTrue(cones.stream().allMatch(f -> Math.abs(f.aim().x() - 6) <= 1
                && Math.abs(f.aim().y() - 1) <= 1), "a cone is aimed at a neighbouring square");
        assertTrue(engine.combat().footprints("rogue", Spell.FIRE_BOLT).isEmpty());
        assertTrue(engine.combat().footprints("skeleton", Spell.SHATTER).isEmpty(),
                "not the skeleton's turn, and not its spell");
    }

    @Test
    @DisplayName("a pillar stops a sphere: the squares behind it are not in the area")
    void pillarStopsTheBlast() {
        var engine = fight(new EventLog(), 6, 1, List.of(new Square(6, 6)), 20, 1);
        var spheres = engine.combat().footprints("rogue", Spell.SHATTER);
        var aimed = at(spheres, 3, 2);
        assertTrue(aimed.squares().contains(new Square(3, 3)));
        assertFalse(aimed.squares().contains(new Square(3, 4)), "the pillar itself");
        assertTrue(spheres.stream().noneMatch(f -> f.aim().equals(new Square(3, 4))),
                "nothing is aimed into a pillar");
    }

    @Test
    @DisplayName("Burning Hands: each creature saves, one roll shared, half on a success")
    void burningHands() {
        // Initiative 20, 1, 1. Vessk saves 2 + 3 (fails), the second skeleton 15 + 3 (saves).
        // 3d6 rolls 4, 4, 4.
        var engine = fight(new EventLog(), 6, 4,
                List.of(new Square(6, 5), new Square(7, 6)), 20, 1, 1, 2, 15, 4, 4, 4);
        var sink = new CombatSink.Buffer();
        engine.combat().castArea("rogue", Spell.BURNING_HANDS, 6, 5, sink);
        var cast = lastCast(engine);
        assertEquals(1, cast.slotLevel());
        assertEquals(2, cast.hits().size());
        assertEquals(new Event.AreaHit("skeleton", false, 12, false), cast.hits().get(0));
        assertEquals(new Event.AreaHit("skeleton-2", true, 6, false), cast.hits().get(1));
        assertEquals(1, engine.state().find("skeleton").orElseThrow().hp());
        assertEquals(7, engine.state().find("skeleton-2").orElseThrow().hp());
        assertEquals(3, engine.state().spellSlots("rogue", 1));
        var beat = sink.collectedBeats().getFirst();
        assertTrue(beat.startsWith("You cast Burning Hands. Vessk takes 12 damage."), beat);
        assertTrue(beat.contains("takes 6 damage, half of it."), beat);
        assertFalse(engine.combat().view().actionAvailable());
    }

    @Test
    @DisplayName("Shatter does not spare its caster")
    void shatterCatchesTheCaster() {
        // Vessk's CON save 2 + 2 fails, the rogue's 2 + 2 fails; 3d8 rolls 1, 1, 1.
        var engine = fight(new EventLog(), 6, 1, List.of(new Square(6, 3)), 20, 1, 2, 2, 1, 1, 1);
        engine.combat().castArea("rogue", Spell.SHATTER, 6, 2, new CombatSink.Buffer());
        var cast = lastCast(engine);
        assertEquals(List.of("rogue", "skeleton"),
                cast.hits().stream().map(Event.AreaHit::targetId).toList());
        assertEquals(21, engine.state().find("rogue").orElseThrow().hp());
        assertEquals(2, cast.slotLevel());
    }

    @Test
    @DisplayName("an aim with no footprint is refused")
    void badAim() {
        var engine = fight(new EventLog(), 6, 1, List.of(new Square(6, 6)), 20, 1);
        assertThrows(IllegalArgumentException.class, () -> engine.combat()
                .castArea("rogue", Spell.BURNING_HANDS, 6, 4, new CombatSink.Buffer()));
        assertThrows(IllegalArgumentException.class, () -> engine.combat()
                .cast("rogue", Spell.SHATTER, "skeleton", new CombatSink.Buffer()));
    }

    @Test
    @DisplayName("an area spell replays as one")
    void areaReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fight(log, 6, 4, List.of(new Square(6, 5), new Square(7, 6)),
                20, 1, 1, 2, 15, 4, 4, 4, 10);
        engine.combat().castArea("rogue", Spell.BURNING_HANDS, 6, 5, new CombatSink.Buffer());
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
