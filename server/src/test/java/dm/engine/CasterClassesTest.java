package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.CombatVerb;
import dm.model.Diff;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.Feature;
import dm.model.Spell;
import dm.model.SpellOption;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 3b (m5c.24): the Cleric (Life) and the Wizard (Evoker) at level 3, transcribed from
 * SRD 5.2.1, and the features each brings. The skeleton is SRD: AC 14, 13 hp, +5, WIS -1.
 */
class CasterClassesTest {

    private static GameEngine fight(EventLog log, String hero, int hx, int hy, int sx, int sy,
                                    Integer... faces) {
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.usePregen(hero);
        engine.start();
        engine.spawnSkeleton(sx, sy);
        var h = engine.state().find(hero).orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), hero, h.x(), h.y(), hx, hy, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals(hero, engine.combat().activeId());
        return engine;
    }

    private static GameEngine fight(String hero, int hx, int hy, int sx, int sy,
                                    Integer... faces) {
        return fight(new EventLog(), hero, hx, hy, sx, sy, faces);
    }

    private static List<Spell> offered(GameEngine engine) {
        return engine.combat().view().spells().stream().map(SpellOption::spell).toList();
    }

    private static int hp(GameEngine engine, String id) {
        return engine.state().find(id).orElseThrow().hp();
    }

    @Test
    @DisplayName("four pregens, the casters with their SRD numbers")
    void pregens() {
        assertEquals(List.of("fighter", "rogue", "cleric", "wizard"), GameEngine.PREGENS);
        var content = new ContentLoader();
        var cleric = content.entity("cleric").spawn("cleric", "crypt", 0, 0);
        assertEquals(16, cleric.ac());
        assertEquals(24, cleric.maxHp());
        assertEquals(5, cleric.stats().spellAttackBonus());
        assertEquals(13, cleric.stats().spellSaveDc());
        assertEquals(Map.of(1, 4, 2, 2), cleric.stats().spellcasting().orElseThrow().slots());
        var wizard = content.entity("wizard").spawn("wizard", "crypt", 0, 0);
        assertEquals(14, wizard.ac(), "Mage Armor, cast at dawn");
        assertEquals(20, wizard.maxHp());
        assertEquals(Ability.INT, wizard.stats().spellcasting().orElseThrow().ability());
        assertEquals(Map.of(1, 3, 2, 2), wizard.stats().spellcasting().orElseThrow().slots(),
                "a 1st-level slot already spent on Mage Armor");
        assertTrue(content.entity("skeleton").stats().has(Feature.UNDEAD));
    }

    @Test
    @DisplayName("the casters' spells are offered; Shield never is, it is asked")
    void offeredSpells() {
        var wizard = fight("wizard", 6, 1, 6, 6, 1, 20);
        assertTrue(offered(wizard).containsAll(List.of(Spell.FIRE_BOLT, Spell.MAGIC_MISSILE,
                Spell.BURNING_HANDS, Spell.SCORCHING_RAY, Spell.SHATTER)));
        assertFalse(offered(wizard).contains(Spell.SHIELD));
        var cleric = fight("cleric", 6, 1, 6, 6, 20, 1);
        assertTrue(offered(cleric).containsAll(List.of(Spell.SACRED_FLAME, Spell.GUIDING_BOLT,
                Spell.SHIELD_OF_FAITH)));
        assertFalse(offered(cleric).contains(Spell.CURE_WOUNDS), "nobody is hurt yet");
    }

    // ---- Cleric ----

    @Test
    @DisplayName("Disciple of Life: Cure Wounds from a 1st-level slot heals 3 more")
    void discipleOfLife() {
        var log = new EventLog();
        var engine = fight(log, "cleric", 6, 1, 6, 6, 20, 1, 1, 1);
        log.append(new Event.EntitySpawned(Instant.now(),
                engine.state().find("cleric").orElseThrow().withHp(5)));
        engine.combat().cast("cleric", Spell.CURE_WOUNDS, "cleric", new CombatSink.Buffer());
        assertEquals(5 + 2 + 3 + 3, hp(engine, "cleric"), "2d8 rolls 1, 1; WIS +3; 2 + slot 1");
    }

    @Test
    @DisplayName("Turn Undead: a failed WIS save turns the skeleton, which flees until it is hurt")
    void turnUndead() {
        // Skeleton three squares off. Its WIS save 5 - 1 fails DC 13.
        var engine = fight("cleric", 6, 1, 6, 4, 20, 1, 5, 10);
        var view = engine.combat().view();
        assertTrue(view.actions().contains(CombatVerb.TURN_UNDEAD));
        assertFalse(view.actions().contains(CombatVerb.PRESERVE_LIFE), "not bloodied");
        assertEquals(2, view.featureUses().get(Feature.CHANNEL_DIVINITY));

        var sink = new CombatSink.Buffer();
        engine.combat().turnUndead("cleric", sink);
        assertTrue(engine.combat().has("skeleton", EffectKind.TURNED));
        assertTrue(engine.combat().has("skeleton", EffectKind.FRIGHTENED));
        assertTrue(engine.combat().has("skeleton", EffectKind.INCAPACITATED));
        assertEquals(1, engine.state().featureUses("cleric", Feature.CHANNEL_DIVINITY));
        assertTrue(sink.collectedBeats().contains("Vessk is turned, and flees."),
                sink.collectedBeats().toString());
        assertFalse(engine.combat().view().actionAvailable());

        int before = engine.state().find("skeleton").orElseThrow()
                .distanceTo(engine.state().find("cleric").orElseThrow());
        engine.combat().endTurn("cleric", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertTrue(skeleton.distanceTo(engine.state().find("cleric").orElseThrow()) > before,
                "it ran");
        assertEquals(24, hp(engine, "cleric"), "and did not swing");

        // Any damage ends it: Sacred Flame, its DEX save 10 + 3 = 13 saves, so nothing... use
        // Guiding Bolt instead: 10 + 5 hits, 4d6 of 10s.
        engine.combat().cast("cleric", Spell.GUIDING_BOLT, "skeleton", new CombatSink.Buffer());
        assertFalse(engine.combat().has("skeleton", EffectKind.TURNED));
        assertFalse(engine.combat().has("skeleton", EffectKind.INCAPACITATED));
    }

    @Test
    @DisplayName("Preserve Life: bloodied, the cleric heals to half its maximum")
    void preserveLife() {
        var log = new EventLog();
        var engine = fight(log, "cleric", 6, 1, 6, 6, 20, 1);
        log.append(new Event.EntitySpawned(Instant.now(),
                engine.state().find("cleric").orElseThrow().withHp(13)));
        assertFalse(engine.combat().view().actions().contains(CombatVerb.PRESERVE_LIFE));
        log.append(new Event.EntitySpawned(Instant.now(),
                engine.state().find("cleric").orElseThrow().withHp(4)));
        assertTrue(engine.combat().view().actions().contains(CombatVerb.PRESERVE_LIFE));
        engine.combat().preserveLife("cleric", new CombatSink.Buffer());
        assertEquals(12, hp(engine, "cleric"));
        assertEquals(1, engine.state().featureUses("cleric", Feature.CHANNEL_DIVINITY));
    }

    @Test
    @DisplayName("Channel Divinity: two uses, and a rest gives one back")
    void channelDivinityRests() {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(10));
        engine.usePregen("cleric");
        engine.start();
        for (int i = 0; i < 2; i++) {
            log.append(new Event.FeatureUsed(Instant.now(), "cleric", Feature.PRESERVE_LIFE,
                    java.util.Optional.empty(), 0));
        }
        assertEquals(0, engine.state().featureUses("cleric", Feature.CHANNEL_DIVINITY));
        engine.rest("cleric");
        assertEquals(1, engine.state().featureUses("cleric", Feature.CHANNEL_DIVINITY));
    }

    // ---- Wizard ----

    @Test
    @DisplayName("Potent Cantrip: a Fire Bolt that misses still deals half")
    void potentCantrip() {
        // The bolt 2 + 5 misses AC 14; 1d10 rolls 9, half is 4.
        var engine = fight("wizard", 6, 1, 6, 6, 1, 20, 2, 9);
        var sink = new CombatSink.Buffer();
        engine.combat().cast("wizard", Spell.FIRE_BOLT, "skeleton", sink);
        assertEquals(9, hp(engine, "skeleton"));
        assertTrue(sink.collectedBeats().getFirst().contains("it only grazes, for 4 damage."),
                sink.collectedBeats().toString());
    }

    @Test
    @DisplayName("Shield: asked when +5 turns the hit, and taken, the blow misses")
    void shieldTaken() {
        // The skeleton beside the wizard: 10 + 5 = 15 hits AC 14 and misses 19.
        var engine = fight("wizard", 6, 5, 6, 6, 1, 20, 10);
        var asked = new java.util.ArrayList<Integer>();
        engine.combat().reactions((reactor, attacker, attack) -> {
            asked.add(attack.total());
            return true;
        });
        engine.combat().endTurn("wizard", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        assertEquals(List.of(15), asked);
        assertEquals(20, hp(engine, "wizard"));
        assertEquals(2, engine.state().spellSlots("wizard", 1));
        var answer = engine.log().events().stream().filter(Event.ReactionAnswered.class::isInstance)
                .map(Event.ReactionAnswered.class::cast).findFirst().orElseThrow();
        assertTrue(answer.taken());
        var attack = engine.log().events().stream().filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast).findFirst().orElseThrow();
        assertFalse(attack.hit());
        // It lasts until the start of the wizard's next turn.
        assertEquals("wizard", engine.combat().activeId());
        assertFalse(engine.combat().has("wizard", EffectKind.SHIELDED));
    }

    @Test
    @DisplayName("Shield on the wire: the armour class the client draws is the one it hit against")
    void shieldedArmourClassReachesTheClient() {
        var engine = fight("wizard", 6, 5, 6, 6, 1, 20, 10);
        var wizard = engine.scene().entities().stream()
                .filter(e -> e.id().equals("wizard")).findFirst().orElseThrow();
        assertEquals(14, wizard.ac(), "the scene carries the armour class now");
        assertEquals(14, engine.combat().view().armour().get("wizard"));
        assertEquals(engine.combat().view().order().size(), engine.combat().view().armour().size());

        engine.combat().reactions((reactor, attacker, attack) -> true);
        engine.combat().endTurn("wizard", new CombatSink.Buffer());
        var enemyRound = new CombatSink.Buffer();
        engine.combat().runAutomaticTurns(enemyRound, () -> { });
        var shielded = enemyRound.collectedDiffs().stream()
                .filter(Diff.CombatChanged.class::isInstance)
                .map(d -> ((Diff.CombatChanged) d).combat())
                .filter(java.util.Objects::nonNull)
                .map(v -> v.armour().get("wizard"))
                .toList();
        assertTrue(shielded.contains(19), "Shield's +5 is drawn while it lasts: " + shielded);
        assertEquals(14, engine.combat().view().armour().get("wizard"), "and gone on its turn");
    }

    @Test
    @DisplayName("Shield declined is recorded; a hit it could not turn is never asked")
    void shieldDeclinedOrPointless() {
        var declined = fight("wizard", 6, 5, 6, 6, 1, 20, 10, 3);
        declined.combat().endTurn("wizard", new CombatSink.Buffer());
        declined.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        assertEquals(14, hp(declined, "wizard"), "1d6+3 rolls 3");
        assertTrue(declined.log().events().stream().anyMatch(e ->
                e instanceof Event.ReactionAnswered a && !a.taken()));

        // 19 + 5 = 24 would hit even AC 19: nothing to ask.
        var pointless = fight("wizard", 6, 5, 6, 6, 1, 20, 19, 3);
        pointless.combat().reactions((r, a, attack) -> fail("asked for nothing"));
        pointless.combat().endTurn("wizard", new CombatSink.Buffer());
        pointless.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        assertTrue(pointless.log().events().stream()
                .noneMatch(Event.ReactionAnswered.class::isInstance));
    }

    @Test
    @DisplayName("Arcane Recovery: once a delve, a rest gives back a spent 2nd-level slot")
    void arcaneRecovery() {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(10));
        engine.usePregen("wizard");
        engine.start();
        log.append(new Event.SpellCast(Instant.now(), "wizard", "wizard", Spell.SHATTER, 2,
                List.of(), 0, 0, false));
        log.append(new Event.SpellCast(Instant.now(), "wizard", "wizard", Spell.MAGIC_MISSILE, 1,
                List.of(), 0, 0, false));
        engine.rest("wizard");
        assertEquals(2, engine.state().spellSlots("wizard", 2), "the highest spent first");
        assertEquals(2, engine.state().spellSlots("wizard", 1), "and that was the budget");
        assertEquals(0, engine.state().featureUses("wizard", Feature.ARCANE_RECOVERY));
        engine.rest("wizard");
        assertEquals(2, engine.state().spellSlots("wizard", 1), "once a delve");
    }

    @Test
    @DisplayName("a Shield taken and a turning replay as they were played")
    void castersReplay(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = fight(log, "wizard", 6, 5, 6, 6, 1, 20, 10, 6, 6, 6);
        engine.combat().reactions((r, a, attack) -> true);
        engine.combat().endTurn("wizard", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        engine.combat().castArea("wizard", Spell.BURNING_HANDS, 6, 6, new CombatSink.Buffer());
        writer.close();
        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());

        var turning = SessionWriter.open(dir.resolve("turning"));
        var tlog = new EventLog(turning);
        tlog.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var cleric = fight(tlog, "cleric", 6, 1, 6, 4, 20, 1, 5, 10);
        cleric.combat().turnUndead("cleric", new CombatSink.Buffer());
        cleric.combat().endTurn("cleric", new CombatSink.Buffer());
        cleric.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        turning.close();
        var turned = ReplayRunner.replay(turning.path());
        assertTrue(turned.matched(), "divergence at: " + turned.firstDivergence());
    }
}
