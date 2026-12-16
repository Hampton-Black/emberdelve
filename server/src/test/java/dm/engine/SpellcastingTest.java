package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.Advantage;
import dm.model.CombatStats;
import dm.model.CombatVerb;
import dm.model.EffectDuration;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.Spell;
import dm.model.SpellOption;
import dm.model.Spellcasting;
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
 * M5 phase 3b (m5c.22): spellcasting, slots and concentration. The caster is the rogue pregen
 * given every spell the engine has, casting with DEX (+3): spell attack +5, save DC 13, four
 * 1st-level slots and two 2nd. The skeleton is SRD: AC 14, 13 hp, DEX +3, CON +2.
 */
class SpellcastingTest {

    private static GameEngine fight(EventLog log, int cx, int cy, int sx, int sy,
                                    Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.usePregen("rogue");
        engine.start();
        engine.spawnSkeleton(sx, sy);
        var rogue = engine.state().find("rogue").orElseThrow();
        var s = rogue.stats();
        var caster = new CombatStats(s.abilities(), s.proficiency(), s.saveProficiencies(),
                s.damageType(), s.defenses(), s.onHit(), s.conditionImmunities(), s.features(),
                s.mastery(), s.ranged(), Optional.of(new Spellcasting(Ability.DEX,
                        List.of(Spell.values()), Map.of(1, 4, 2, 2))));
        log.append(new Event.EntitySpawned(Instant.now(), rogue.withStats(caster)));
        log.append(new Event.EntityMoved(Instant.now(), "rogue", rogue.x(), rogue.y(), cx, cy, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("rogue", engine.combat().activeId());
        return engine;
    }

    private static GameEngine fight(int cx, int cy, int sx, int sy, Integer... faces) {
        return fight(new EventLog(), cx, cy, sx, sy, faces);
    }

    private static Event.SpellCast lastCast(GameEngine engine) {
        return engine.log().events().stream().filter(Event.SpellCast.class::isInstance)
                .map(Event.SpellCast.class::cast).reduce((a, b) -> b).orElseThrow();
    }

    private static List<Spell> offered(GameEngine engine) {
        return engine.combat().view().spells().stream().map(SpellOption::spell).toList();
    }

    private static int hp(GameEngine engine, String id) {
        return engine.state().find(id).orElseThrow().hp();
    }

    @Test
    @DisplayName("Fire Bolt: a spell attack, no slot, the action spent")
    void fireBolt() {
        // Initiative 20, 1; the bolt 15 + 5 hits AC 14; 1d10 rolls 6.
        var engine = fight(6, 1, 6, 6, 20, 1, 15, 6);
        assertTrue(engine.combat().view().actions().contains(CombatVerb.CAST));
        assertTrue(offered(engine).contains(Spell.FIRE_BOLT));
        assertFalse(offered(engine).contains(Spell.CURE_WOUNDS), "nobody is hurt");

        var sink = new CombatSink.Buffer();
        engine.combat().cast("rogue", Spell.FIRE_BOLT, "skeleton", sink);
        var cast = lastCast(engine);
        assertEquals(0, cast.slotLevel());
        assertEquals(-6, cast.hpChange());
        assertEquals(7, hp(engine, "skeleton"));
        assertEquals(Map.of(1, 4, 2, 2), engine.combat().view().spellSlots(), "a cantrip is free");
        assertTrue(sink.collectedBeats().getFirst()
                        .startsWith("You cast Fire Bolt at Vessk, and it strikes for 6 damage."),
                sink.collectedBeats().toString());
        assertFalse(engine.combat().view().actionAvailable());
        assertEquals(List.of(Spell.SHIELD_OF_FAITH), offered(engine),
                "the bonus action is still open");
    }

    @Test
    @DisplayName("Magic Missile never misses, spends a slot, and closes slots for the turn")
    void magicMissile() {
        // Three darts, 1d4 + 1 each: faces 1, 2, 3 and +3.
        var engine = fight(6, 1, 6, 6, 20, 1, 1, 2, 3);
        engine.combat().cast("rogue", Spell.MAGIC_MISSILE, "skeleton", new CombatSink.Buffer());
        var cast = lastCast(engine);
        assertEquals(1, cast.slotLevel());
        assertEquals(3, cast.hits());
        assertEquals(-9, cast.hpChange());
        assertEquals(3, engine.state().spellSlots("rogue", 1));
        assertTrue(offered(engine).isEmpty(),
                "Shield of Faith would be a second slot this turn (SRD 5.2.1)");
    }

    @Test
    @DisplayName("Sacred Flame: a DEX save against DC 13, radiant on a failure, nothing on a success")
    void sacredFlame() {
        // Save 2 + 3 = 5 fails; 1d8 rolls 4.
        var engine = fight(6, 1, 6, 6, 20, 1, 2, 4);
        engine.combat().cast("rogue", Spell.SACRED_FLAME, "skeleton", new CombatSink.Buffer());
        assertEquals(-4, lastCast(engine).hpChange());
        assertEquals(13, lastCast(engine).rolls().getFirst().request().dc().orElseThrow());

        var saved = fight(6, 1, 6, 6, 20, 1, 15);
        var sink = new CombatSink.Buffer();
        saved.combat().cast("rogue", Spell.SACRED_FLAME, "skeleton", sink);
        assertEquals(0, lastCast(saved).hits());
        assertEquals(13, hp(saved, "skeleton"));
        assertTrue(sink.collectedBeats().getFirst().endsWith("Vessk evades it."),
                sink.collectedBeats().toString());
    }

    @Test
    @DisplayName("Shield of Faith: +2 AC held by concentration, broken by a failed CON save")
    void shieldOfFaithAndConcentration() {
        // Skeleton beside the rogue. The rogue wards itself and ends its turn. The skeleton's
        // 11 + 5 = 16 would hit AC 14 and reaches 16: a hit; 1d6+3 rolls 3 for 6. CON save 1 + 2
        // fails DC 10. Then everything else rolls 10.
        var engine = fight(6, 5, 6, 6, 20, 1, 11, 3, 1, 10);
        engine.combat().cast("rogue", Spell.SHIELD_OF_FAITH, "rogue", new CombatSink.Buffer());
        var rogue = engine.state().find("rogue").orElseThrow();
        assertEquals(16, engine.combat().acOf(rogue));
        var ward = engine.state().combat().orElseThrow().effectsOn("rogue").stream()
                .filter(e -> e.kind() == EffectKind.WARDED).findFirst().orElseThrow();
        assertEquals(EffectDuration.CONCENTRATION, ward.duration());
        assertEquals(Optional.of("SHIELD_OF_FAITH"), ward.concentrationOf());

        var sink = new CombatSink.Buffer();
        engine.combat().endTurn("rogue", sink);
        engine.combat().runAutomaticTurns(sink, () -> { });
        var save = engine.log().events().stream().filter(Event.SaveMade.class::isInstance)
                .map(Event.SaveMade.class::cast).filter(s -> s.ability() == Ability.CON)
                .findFirst().orElseThrow();
        assertEquals(10, save.dc());
        assertFalse(save.saved());
        assertFalse(engine.combat().has("rogue", EffectKind.WARDED));
        assertTrue(sink.collectedBeats().contains(
                "Your concentration breaks, and Shield of Faith ends."),
                sink.collectedBeats().toString());
    }

    @Test
    @DisplayName("the ward turns a blow that would have landed")
    void wardTurnsABlow() {
        // The skeleton's 10 + 5 = 15 hits AC 14 and misses 16.
        var engine = fight(6, 5, 6, 6, 20, 1, 10);
        engine.combat().cast("rogue", Spell.SHIELD_OF_FAITH, "rogue", new CombatSink.Buffer());
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        assertEquals(24, hp(engine, "rogue"));
        assertTrue(engine.combat().has("rogue", EffectKind.WARDED), "no damage, no save");
    }

    @Test
    @DisplayName("a ward is not offered at someone it is already on")
    void wardOnce() {
        var log = new EventLog();
        var engine = fight(log, 6, 1, 6, 6, 20, 1);
        engine.combat().cast("rogue", Spell.SHIELD_OF_FAITH, "rogue", new CombatSink.Buffer());
        // A second turn, by hand.
        log.append(new Event.TurnAdvanced(Instant.now(), "rogue", 2));
        assertTrue(engine.combat().has("rogue", EffectKind.WARDED));
        assertFalse(offered(engine).contains(Spell.SHIELD_OF_FAITH));
    }

    @Test
    @DisplayName("Guiding Bolt lights its target until the end of the caster's next turn")
    void guidingBolt() {
        // The bolt 15 hits; 4d6 rolls 1, 1, 1, 1. Then 10s for whatever the skeleton does.
        var engine = fight(6, 1, 6, 6, 20, 1, 15, 1, 1, 1, 1, 10);
        engine.combat().cast("rogue", Spell.GUIDING_BOLT, "skeleton", new CombatSink.Buffer());
        assertEquals(9, hp(engine, "skeleton"));
        assertTrue(engine.combat().has("skeleton", EffectKind.LIT));
        var rogue = engine.state().find("rogue").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(Advantage.ADVANTAGE, engine.combat().advantageFor(rogue, skeleton));

        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        assertEquals("rogue", engine.combat().activeId());
        assertTrue(engine.combat().has("skeleton", EffectKind.LIT), "the caster's next turn");
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        assertFalse(engine.combat().has("skeleton", EffectKind.LIT), "and the end of it");
    }

    @Test
    @DisplayName("Guiding Bolt's light is spent by the next attack against the target")
    void guidingBoltIsSpent() {
        // The bolt 15 hits for four. A second turn, by hand: Fire Bolt rolls with advantage
        // (3 and 15), and the light goes out.
        var log = new EventLog();
        var engine = fight(log, 6, 1, 6, 6, 20, 1, 15, 1, 1, 1, 1, 3, 15, 2);
        engine.combat().cast("rogue", Spell.GUIDING_BOLT, "skeleton", new CombatSink.Buffer());
        log.append(new Event.TurnAdvanced(Instant.now(), "rogue", 2));
        engine.combat().cast("rogue", Spell.FIRE_BOLT, "skeleton", new CombatSink.Buffer());
        var attack = lastCast(engine).rolls().getFirst();
        assertEquals(Advantage.ADVANTAGE, attack.request().advantage());
        assertFalse(engine.combat().has("skeleton", EffectKind.LIT));
    }

    @Test
    @DisplayName("Ray of Frost takes ten feet off the target's next turn")
    void rayOfFrost() {
        // The ray 15 hits; 1d8 rolls 2.
        var engine = fight(6, 1, 6, 6, 20, 1, 15, 2);
        engine.combat().cast("rogue", Spell.RAY_OF_FROST, "skeleton", new CombatSink.Buffer());
        assertTrue(engine.combat().has("skeleton", EffectKind.CHILLED));
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        assertEquals("skeleton", engine.combat().activeId());
        assertEquals(4, engine.combat().view().movementRemaining(), "speed 30 ft less 10");
    }

    @Test
    @DisplayName("Healing Word is a bonus action, offered only at someone hurt")
    void healingWord() {
        var log = new EventLog();
        var engine = fight(log, 6, 1, 6, 6, 20, 1, 3, 4);
        assertFalse(offered(engine).contains(Spell.HEALING_WORD));
        var rogue = engine.state().find("rogue").orElseThrow();
        log.append(new Event.EntitySpawned(Instant.now(), rogue.withHp(10)));
        assertTrue(offered(engine).contains(Spell.HEALING_WORD));
        engine.combat().cast("rogue", Spell.HEALING_WORD, "rogue", new CombatSink.Buffer());
        assertEquals(20, hp(engine, "rogue"), "2d4 rolls 3 and 4, + 3");
        assertFalse(engine.combat().view().bonusActionAvailable());
        assertTrue(engine.combat().view().actionAvailable());
    }

    @Test
    @DisplayName("no slots, no levelled spells; cantrips stay")
    void slotsRunOut() {
        var log = new EventLog();
        var engine = fight(log, 6, 1, 6, 6, 20, 1);
        for (int i = 0; i < 4; i++) {
            log.append(new Event.SpellCast(Instant.now(), "rogue", "rogue",
                    Spell.SHIELD_OF_FAITH, 1, List.of(), 0, 0, false));
        }
        for (int i = 0; i < 2; i++) {
            log.append(new Event.SpellCast(Instant.now(), "rogue", "rogue",
                    Spell.SCORCHING_RAY, 2, List.of(), 0, 0, false));
        }
        log.append(new Event.TurnAdvanced(Instant.now(), "rogue", 2));
        assertEquals(List.of(Spell.FIRE_BOLT, Spell.RAY_OF_FROST, Spell.SACRED_FLAME),
                offered(engine));
    }

    @Test
    @DisplayName("a spell replays as a spell")
    void castReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fight(log, 6, 5, 6, 6, 20, 1, 15, 4, 5, 11, 3, 1, 10);
        engine.combat().cast("rogue", Spell.FIRE_BOLT, "skeleton", new CombatSink.Buffer());
        engine.combat().cast("rogue", Spell.SHIELD_OF_FAITH, "rogue", new CombatSink.Buffer());
        engine.combat().endTurn("rogue", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    @Test
    void rangedSpellCombinesAdjacentPressureAndConditionsBeforeCancelling() {
        var log = new EventLog();
        var engine = fight(log, 6, 5, 6, 6, 20, 1, 15, 6);
        // A prone caster has disadvantage twice (prone, pressed), and advantage once
        // from the prone target within five feet.
        for (var id : List.of("rogue", "skeleton")) {
            log.append(new Event.EffectApplied(Instant.now(), new dm.model.ActiveEffect("prone-" + id,
                    "skeleton", id, EffectKind.PRONE, EffectDuration.UNTIL_REMOVED,
                    Optional.empty(), 0, Optional.empty())));
        }
        engine.combat().cast("rogue", Spell.FIRE_BOLT, "skeleton", new CombatSink.Buffer());
        assertEquals(Advantage.NORMAL, lastCast(engine).rolls().getFirst().request().advantage());
    }
}
