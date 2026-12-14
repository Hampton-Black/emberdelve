package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.Advantage;
import dm.model.Effect;
import dm.model.EffectDuration;
import dm.model.EffectKind;
import dm.model.SaveEnds;
import dm.replay.ReplayRunner;
import dm.state.SessionWriter;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.Optional;
import dm.model.Event;
import dm.model.RollPurpose;
import dm.model.ShoveMode;
import dm.state.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 2 (spec §16a): saving throws, the effect interpreter, the nine conditions, Grapple and
 * the ghoul. Same ground as {@link CombatPhaseOneTest}: fighter at (6,5), skeleton on the lid
 * square (6,6), initiative 20 / 1 puts the fighter first.
 */
class CombatPhaseTwoTest {

    private static GameEngine fight(Integer... faces) {
        var log = new EventLog();
        var engine = new GameEngine(new ContentLoader(), log, new ScriptedDiceRoller(faces));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId());
        return engine;
    }

    // ---- m5c.9: saving throws ----

    @Test
    @DisplayName("a save on each of the six abilities adds that ability's save modifier and names it")
    void everyAbilitySaves() {
        var engine = fight(20, 1, 10, 10, 10, 10, 10, 10);
        var fighter = engine.state().find("fighter").orElseThrow();
        for (var ability : Ability.values()) {
            var sink = new CombatSink.Buffer();
            var save = engine.combat().savingThrow(fighter, ability, 12, "skeleton", sink);
            assertEquals(RollPurpose.SAVE, save.request().purpose());
            assertEquals(ability, save.request().ability().orElseThrow());
            assertEquals(10 + fighter.stats().saveModifier(ability), save.total(), ability.name());
            assertEquals(List.of(save), sink.collectedRolls());
        }
    }

    @Test
    @DisplayName("a dodging creature has advantage on a DEX save and on no other")
    void dodgeGivesAdvantageOnDexOnly() {
        var engine = fight(20, 1, 3, 15, 3, 15);
        engine.combat().dodge("fighter", new CombatSink.Buffer());
        var fighter = engine.state().find("fighter").orElseThrow();
        var dex = engine.combat().savingThrow(fighter, Ability.DEX, 12, "skeleton",
                new CombatSink.Buffer());
        var str = engine.combat().savingThrow(fighter, Ability.STR, 12, "skeleton",
                new CombatSink.Buffer());
        assertEquals(Advantage.ADVANTAGE, dex.request().advantage());
        assertEquals(Advantage.NORMAL, str.request().advantage());
    }

    @Test
    @DisplayName("a shove's save names the ability the target chose")
    void shoveSaveNamesTheAbility() {
        var engine = fight(20, 1, 2);
        engine.combat().shove("fighter", "skeleton", ShoveMode.KNOCK_DOWN,
                new CombatSink.Buffer());
        var shoved = engine.log().events().stream()
                .filter(Event.Shoved.class::isInstance).map(Event.Shoved.class::cast)
                .findFirst().orElseThrow();
        assertEquals(shoved.saveAbility(), shoved.save().request().ability().orElseThrow());
        assertEquals(Ability.DEX, shoved.saveAbility(), "the skeleton's DEX beats its STR");
    }

    // ---- m5c.10: the interpreter and durations ----

    private static Effect.ApplyCondition prone(int rounds, Optional<SaveEnds> saveEnds) {
        return new Effect.ApplyCondition(EffectKind.PRONE, EffectDuration.UNTIL_REMOVED, rounds,
                saveEnds);
    }

    private static boolean has(GameEngine engine, String id, EffectKind kind) {
        return engine.combat().has(id, kind);
    }

    @Test
    @DisplayName("a failed save runs its onFail branch and a made one its onSuccess, each recorded")
    void saveBranches() {
        // fighter 20, skeleton 1; then the skeleton's CON save: 2 fails DC 10, 18 makes it
        var engine = fight(20, 1, 2, 18);
        var rider = new Effect.Save(Ability.CON, 10,
                List.of(prone(0, Optional.empty())), List.of());
        engine.combat().applyEffects("fighter", "skeleton", List.of(rider),
                new CombatSink.Buffer());
        assertTrue(has(engine, "skeleton", EffectKind.PRONE), "failed: onFail ran");
        var made = engine.log().events().stream().filter(Event.SaveMade.class::isInstance)
                .map(Event.SaveMade.class::cast).toList();
        assertEquals(1, made.size());
        assertFalse(made.getFirst().saved());
        assertEquals(Ability.CON, made.getFirst().save().request().ability().orElseThrow());
    }

    @Test
    @DisplayName("a save-ends effect is saved against at the end of each of the holder's turns")
    void saveEndsAtEndOfTurn() {
        // fighter 20, skeleton 1; end-of-turn saves 3 (fail), then 19 (succeed)
        var engine = fight(20, 1, 3, 19);
        engine.combat().applyEffects("skeleton", "fighter",
                List.of(prone(0, Optional.of(new SaveEnds(Ability.STR, 15)))),
                new CombatSink.Buffer());
        var sink = new CombatSink.Buffer();
        engine.combat().endTurn("fighter", sink);
        assertTrue(has(engine, "fighter", EffectKind.PRONE), "a failed repeat save keeps it");
        assertEquals(1, sink.collectedRolls().size(), "the repeat save is thrown");

        // the skeleton's turn: drive it to the fighter's next end of turn
        engine.combat().endTurn("skeleton", new CombatSink.Buffer());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        assertFalse(has(engine, "fighter", EffectKind.PRONE), "a made repeat save ends it");
        var ended = engine.log().events().stream().filter(Event.SaveMade.class::isInstance)
                .map(Event.SaveMade.class::cast).toList().getLast();
        assertTrue(ended.saved());
        assertTrue(ended.against().isPresent());
    }

    @Test
    @DisplayName("an effect lasting N rounds runs out at the end of its holder's turn in the Nth round")
    void roundsRunOut() {
        var engine = fight(20, 1);
        engine.combat().applyEffects("skeleton", "fighter", List.of(prone(2, Optional.empty())),
                new CombatSink.Buffer());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());   // end of round 1
        assertTrue(has(engine, "fighter", EffectKind.PRONE));
        engine.combat().endTurn("skeleton", new CombatSink.Buffer());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());   // end of round 2
        assertFalse(has(engine, "fighter", EffectKind.PRONE));
    }

    /** The skeleton, with a rider on its attack: a failed STR save knocks the target down. */
    private static GameEngine riderFight(EventLog log, Integer... faces) {
        var content = new ContentLoader();
        var engine = new GameEngine(content, log, new ScriptedDiceRoller(faces));
        engine.start();
        var base = content.entity("skeleton").spawn("skeleton", "crypt", 6, 6);
        var rider = new Effect.Save(Ability.STR, 15,
                List.of(prone(0, Optional.of(new SaveEnds(Ability.STR, 15)))), List.of());
        engine.spawnRecorded(base.withStats(base.stats().withOnHit(List.of(rider))));
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        engine.combat().start(new CombatSink.Buffer());
        return engine;
    }

    // Initiative 20 / 1. The skeleton swings 15 (+3 hits AC 16), damage 2, and the fighter's STR
    // save of 3 fails. The fighter's next turn ends with the repeat save, 19, which ends it.
    private static final Integer[] RIDER_SCRIPT = {20, 1, 15, 2, 3, 19, 1, 1, 1, 1};

    @Test
    @DisplayName("an attack's on-hit rider runs after the damage, and its save ends it later")
    void onHitRider() {
        var engine = riderFight(new EventLog(), RIDER_SCRIPT);
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        assertTrue(has(engine, "fighter", EffectKind.PRONE), "the rider landed");
        var events = engine.log().events();
        int hit = events.indexOf(events.stream().filter(Event.AttackResolved.class::isInstance)
                .findFirst().orElseThrow());
        assertInstanceOf(Event.SaveMade.class, events.get(hit + 1), "the save follows the hit");

        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        assertFalse(has(engine, "fighter", EffectKind.PRONE), "the repeat save ended it");
    }

    @Test
    @DisplayName("a rider and its repeat save replay from the log in the order they were rolled")
    void effectSavesReplay(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = riderFight(log, RIDER_SCRIPT);
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        writer.close();

        var result = ReplayRunner.replay(writer.path());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
