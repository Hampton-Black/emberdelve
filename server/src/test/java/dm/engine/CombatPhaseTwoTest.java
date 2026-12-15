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
        var engine = new GameEngine(ContentLoader.featureless(), log, new ScriptedDiceRoller(faces));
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
            var save = engine.combat().savingThrow(fighter, ability, 12, "skeleton", sink).orElseThrow();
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
                new CombatSink.Buffer()).orElseThrow();
        var str = engine.combat().savingThrow(fighter, Ability.STR, 12, "skeleton",
                new CombatSink.Buffer()).orElseThrow();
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
        assertEquals(shoved.saveAbility(), shoved.save().orElseThrow().request().ability().orElseThrow());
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
        assertEquals(Ability.CON, made.getFirst().save().orElseThrow().request().ability().orElseThrow());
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
        var content = ContentLoader.featureless();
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

        var result = ReplayRunner.replay(writer.path(), ContentLoader.featureless());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    // ---- m5c.11: the nine conditions ----

    private static void put(GameEngine engine, String sourceId, String targetId, EffectKind kind,
            CombatSink sink) {
        engine.combat().applyEffects(sourceId, targetId, List.of(new Effect.ApplyCondition(kind,
                EffectDuration.UNTIL_REMOVED, 0, Optional.empty())), sink);
    }

    private static void put(GameEngine engine, String sourceId, String targetId, EffectKind kind) {
        put(engine, sourceId, targetId, kind, new CombatSink.Buffer());
    }

    @Test
    @DisplayName("a paralyzed creature cannot act or move, fails STR and DEX saves without a roll")
    void paralyzedIsHelpless() {
        var engine = fight(20, 1, 10);
        put(engine, "skeleton", "fighter", EffectKind.PARALYZED);
        var view = engine.combat().view();
        assertTrue(view.actions().isEmpty(), view.actions().toString());
        assertTrue(view.legalMoves().isEmpty());
        assertTrue(view.legalTargets().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> engine.combat().attack("fighter", "skeleton", new CombatSink.Buffer()));

        var fighter = engine.state().find("fighter").orElseThrow();
        var sink = new CombatSink.Buffer();
        assertTrue(engine.combat().savingThrow(fighter, Ability.DEX, 5, "skeleton", sink)
                .isEmpty(), "an automatic failure throws no die");
        assertTrue(sink.collectedRolls().isEmpty());
        assertTrue(engine.combat().savingThrow(fighter, Ability.CON, 5, "skeleton", sink)
                .isPresent(), "CON is still rolled");
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
    }

    @Test
    @DisplayName("a hit from beside a paralyzed creature is a critical hit, at advantage")
    void hitOnParalyzedIsCrit() {
        // Initiative 20 / 1; the skeleton's kept die 14 (+3 hits AC 16), then its damage dice.
        var engine = fight(20, 1, 14, 2, 3, 4);
        put(engine, "skeleton", "fighter", EffectKind.PARALYZED);
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        var attack = engine.log().events().stream().filter(Event.AttackResolved.class::isInstance)
                .map(Event.AttackResolved.class::cast).findFirst().orElseThrow();
        assertEquals(Advantage.ADVANTAGE, attack.attack().request().advantage());
        assertTrue(attack.hit());
        assertEquals("2d4", attack.damage().orElseThrow().request().dice(),
                "the skeleton's 1d4 doubled");
    }

    @Test
    @DisplayName("a paralyzed skeleton loses its turn and takes no opportunity attack")
    void incapacitatedLosesTurnAndReaction() {
        var engine = fight(20, 1);
        put(engine, "fighter", "skeleton", EffectKind.PARALYZED);
        // walk away: no opportunity attack from a creature that cannot react
        engine.combat().moveTo("fighter", 6, 2, new CombatSink.Buffer());
        assertTrue(engine.log().events().stream().noneMatch(Event.AttackResolved.class::isInstance));
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        engine.combat().runAutomaticTurns(new CombatSink.Buffer(), () -> { });
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(6, skeleton.y(), "it did not move");
        assertEquals("fighter", engine.combat().activeId(), "its turn passed");
    }

    @Test
    @DisplayName("restrained: attacks against at advantage, its own at disadvantage, DEX saves too")
    void restrained() {
        var engine = fight(20, 1, 10, 10);
        put(engine, "skeleton", "fighter", EffectKind.RESTRAINED);
        var fighter = engine.state().find("fighter").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(Advantage.ADVANTAGE, engine.combat().advantageFor(skeleton, fighter));
        assertEquals(Advantage.DISADVANTAGE, engine.combat().advantageFor(fighter, skeleton));
        var dex = engine.combat().savingThrow(fighter, Ability.DEX, 10, "skeleton",
                new CombatSink.Buffer()).orElseThrow();
        assertEquals(Advantage.DISADVANTAGE, dex.request().advantage());
        assertTrue(engine.combat().view().legalMoves().isEmpty(), "speed 0");
    }

    @Test
    @DisplayName("poisoned and blinded attackers swing at disadvantage; a blinded target is easier")
    void poisonedAndBlinded() {
        var engine = fight(20, 1);
        var fighter = engine.state().find("fighter").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        put(engine, "skeleton", "fighter", EffectKind.POISONED);
        assertEquals(Advantage.DISADVANTAGE, engine.combat().advantageFor(fighter, skeleton));
        put(engine, "fighter", "skeleton", EffectKind.BLINDED);
        assertEquals(Advantage.NORMAL, engine.combat().advantageFor(fighter, skeleton),
                "poisoned and a blinded target cancel");
        assertEquals(Advantage.DISADVANTAGE, engine.combat().advantageFor(skeleton, fighter),
                "a blinded skeleton swings at disadvantage");
    }

    @Test
    @DisplayName("a frightened creature is offered no square closer to what it fears")
    void frightenedCannotApproach() {
        var engine = fight(20, 1);
        var log = engine.log();
        log.append(new Event.EntityMoved(Instant.now(), "fighter", 6, 5, 6, 2, 0));
        put(engine, "skeleton", "fighter", EffectKind.FRIGHTENED);
        var fighter = engine.state().find("fighter").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        var moves = engine.combat().view().legalMoves();
        assertFalse(moves.isEmpty());
        for (var square : moves) {
            int d = Math.max(Math.abs(square.x() - skeleton.x()),
                    Math.abs(square.y() - skeleton.y()));
            assertTrue(d >= fighter.distanceTo(skeleton), square + " is closer");
        }
        assertThrows(IllegalArgumentException.class,
                () -> engine.combat().moveTo("fighter", 6, 4, new CombatSink.Buffer()));
    }

    @Test
    @DisplayName("an immune creature never takes the condition")
    void immunity() {
        var content = ContentLoader.featureless();
        var engine = new GameEngine(content, new EventLog(), new ScriptedDiceRoller(20, 1));
        engine.start();
        var base = content.entity("skeleton").spawn("skeleton", "crypt", 6, 6);
        var immune = new dm.model.CombatStats(base.stats().abilities(), base.stats().proficiency(),
                base.stats().saveProficiencies(), base.stats().damageType(),
                base.stats().defenses(), List.of(), java.util.Set.of(EffectKind.POISONED));
        engine.spawnRecorded(base.withStats(immune));
        engine.combat().start(new CombatSink.Buffer());
        put(engine, "fighter", "skeleton", EffectKind.POISONED);
        assertFalse(engine.combat().has("skeleton", EffectKind.POISONED));
    }

    @Test
    @DisplayName("unconscious brings prone, and the creature is still prone when it wakes")
    void unconsciousLeavesProne() {
        var engine = fight(20, 1);
        put(engine, "fighter", "skeleton", EffectKind.UNCONSCIOUS);
        assertTrue(engine.combat().has("skeleton", EffectKind.PRONE));
        var unconscious = engine.state().combat().orElseThrow().effectsOn("skeleton").stream()
                .filter(e -> e.kind() == EffectKind.UNCONSCIOUS).findFirst().orElseThrow();
        engine.log().append(new Event.EffectEnded(Instant.now(), unconscious.instanceId(),
                "skeleton", EffectKind.UNCONSCIOUS));
        assertTrue(engine.combat().has("skeleton", EffectKind.PRONE));
    }

    @Test
    @DisplayName("a condition landing is a beat in plain words, and marks the moment dramatic")
    void conditionBeat() {
        var engine = fight(20, 1);
        var sink = new CombatSink.Buffer();
        put(engine, "skeleton", "fighter", EffectKind.PARALYZED, sink);
        assertEquals(1, sink.conditionsLanded());
        assertEquals(List.of("You are paralyzed."), sink.collectedBeats());
        assertTrue(dm.ai.DmService.conditionTags(engine.state(), "fighter").contains("paralyzed"));
    }

    @Test
    @DisplayName("'until the end of its next turn' from a foe's turn ends as the holder's turn ends")
    void untilNextTurnEnd() {
        var engine = fight(20, 1);
        engine.combat().endTurn("fighter", new CombatSink.Buffer());   // the skeleton's turn now
        engine.combat().applyEffects("skeleton", "fighter", List.of(new Effect.ApplyCondition(
                EffectKind.PARALYZED, EffectDuration.UNTIL_HOLDER_NEXT_TURN_END, 0,
                Optional.empty())), new CombatSink.Buffer());
        engine.combat().endTurn("skeleton", new CombatSink.Buffer());
        assertTrue(engine.combat().has("fighter", EffectKind.PARALYZED), "for the fighter's turn");
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        assertFalse(engine.combat().has("fighter", EffectKind.PARALYZED), "and no longer");
    }

    @Test
    @DisplayName("'until the end of its next turn' landed on the holder's own turn outlasts it")
    void untilNextTurnEndOnOwnTurn() {
        var engine = fight(20, 1);
        engine.combat().applyEffects("skeleton", "fighter", List.of(new Effect.ApplyCondition(
                EffectKind.POISONED, EffectDuration.UNTIL_HOLDER_NEXT_TURN_END, 0,
                Optional.empty())), new CombatSink.Buffer());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        assertTrue(engine.combat().has("fighter", EffectKind.POISONED), "this turn is not the next");
        engine.combat().endTurn("skeleton", new CombatSink.Buffer());
        engine.combat().endTurn("fighter", new CombatSink.Buffer());
        assertFalse(engine.combat().has("fighter", EffectKind.POISONED));
    }

    // ---- m5c.12: Grapple ----

    @Test
    @DisplayName("a grapple is the target's better of STR or DEX against 8 + STR + proficiency")
    void grappleLands() {
        var engine = fight(20, 1, 5);
        var sink = new CombatSink.Buffer();
        engine.combat().grapple("fighter", "skeleton", sink);
        var grab = engine.log().events().stream().filter(Event.Grappled.class::isInstance)
                .map(Event.Grappled.class::cast).findFirst().orElseThrow();
        assertEquals(Ability.DEX, grab.saveAbility(), "the skeleton is quicker than strong");
        assertEquals(13, grab.dc());
        assertTrue(grab.succeeded());
        assertTrue(engine.combat().has("skeleton", EffectKind.GRAPPLED));
        assertEquals(1, sink.conditionsLanded());
        assertEquals("You grab for Vessk. Vessk is held fast.",
                sink.collectedBeats().getFirst());
        var actions = engine.combat().view().actions();
        assertTrue(actions.contains(dm.model.CombatVerb.RELEASE));
        assertFalse(actions.contains(dm.model.CombatVerb.GRAPPLE), "one hold at a time");
        assertFalse(actions.contains(dm.model.CombatVerb.ATTACK), "the action is spent");
    }

    @Test
    @DisplayName("a grappler drags its catch at double cost, and the catch provokes nothing")
    void grapplerDrags() {
        var engine = fight(20, 1, 5);
        engine.combat().grapple("fighter", "skeleton", new CombatSink.Buffer());
        engine.combat().moveTo("fighter", 6, 3, new CombatSink.Buffer());
        var fighter = engine.state().find("fighter").orElseThrow();
        var skeleton = engine.state().find("skeleton").orElseThrow();
        assertEquals(3, fighter.y());
        assertEquals(4, skeleton.y(), "pulled into the square behind");
        assertEquals(2, engine.combat().movementRemaining(), "two squares at double cost");
        assertTrue(engine.combat().has("skeleton", EffectKind.GRAPPLED), "still held");
        assertTrue(engine.log().events().stream()
                .noneMatch(Event.AttackResolved.class::isInstance), "no opportunity attack");
        assertTrue(engine.combat().view().legalMoves().stream()
                .allMatch(sq -> Math.max(Math.abs(sq.x() - 6), Math.abs(sq.y() - 3)) <= 1),
                "the two squares left buy one more step");
    }

    @Test
    @DisplayName("Athletics breaks a grapple against the grappler's DC, and spends the action")
    void escapeAGrapple() {
        var engine = fight(20, 1, 10);
        put(engine, "skeleton", "fighter", EffectKind.GRAPPLED);
        assertTrue(engine.combat().view().actions().contains(dm.model.CombatVerb.ESCAPE));
        assertTrue(engine.combat().view().legalMoves().isEmpty(), "held, speed 0");
        var sink = new CombatSink.Buffer();
        engine.combat().escape("fighter", sink);
        var check = sink.collectedRolls().getFirst();
        assertEquals(dm.model.Skill.ATHLETICS, check.request().skill().orElseThrow());
        assertEquals(15, check.total());
        assertFalse(engine.combat().has("fighter", EffectKind.GRAPPLED));
        assertFalse(engine.combat().actionAvailable());
        assertEquals("You break free of Vessk's grip.", sink.collectedBeats().getFirst());
    }

    @Test
    @DisplayName("a grapple ends on release, and when the grappler is incapacitated")
    void grappleEnds() {
        var engine = fight(20, 1, 5);
        engine.combat().grapple("fighter", "skeleton", new CombatSink.Buffer());
        engine.combat().release("fighter", new CombatSink.Buffer());
        assertFalse(engine.combat().has("skeleton", EffectKind.GRAPPLED));

        var again = fight(20, 1, 5);
        again.combat().grapple("fighter", "skeleton", new CombatSink.Buffer());
        put(again, "skeleton", "fighter", EffectKind.PARALYZED);
        assertFalse(again.combat().has("skeleton", EffectKind.GRAPPLED));
    }

    @Test
    @DisplayName("a grapple, a drag and a release replay from the log")
    void grappleReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        var engine = new GameEngine(ContentLoader.featureless(), log, new ScriptedDiceRoller(20, 1, 5));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        engine.combat().start(new CombatSink.Buffer());
        engine.combat().grapple("fighter", "skeleton", new CombatSink.Buffer());
        engine.combat().moveTo("fighter", 6, 3, new CombatSink.Buffer());
        engine.combat().release("fighter", new CombatSink.Buffer());
        writer.close();

        var result = ReplayRunner.replay(writer.path(), ContentLoader.featureless());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }

    // ---- m5c.13: the ghoul ----

    @Test
    @DisplayName("the ghoul is SRD 5.2.1's: AC 12, 22 hp, claws +4 for 1d4+2, immune to poison")
    void ghoulStatBlock() {
        var ghoul = ContentLoader.featureless().entity("ghoul").spawn("ghoul", "crypt", 6, 6);
        assertEquals(12, ghoul.ac());
        assertEquals(22, ghoul.maxHp());
        assertEquals(4, ghoul.toHit());
        assertEquals("1d4", ghoul.damageDice());
        assertEquals(2, ghoul.initiativeModifier());
        assertTrue(ghoul.stats().conditionImmunities().contains(EffectKind.POISONED));
        assertEquals(1, ghoul.stats().onHit().size());
    }

    @Test
    @DisplayName("a ghoul's claw paralyzes on a failed CON save, the hero ends the lost turn, and it ends")
    void ghoulParalyzes(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        // Initiative 1 for the fighter and 20 for the ghoul: the ghoul goes first. Its claw: 15
        // to hit, 2 damage; the fighter's CON save: 1.
        var engine = new GameEngine(ContentLoader.featureless(), log,
                new ScriptedDiceRoller(1, 20, 15, 2, 1, 1, 1, 1, 1, 1));
        engine.start();
        engine.spawnHostile("ghoul", 6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        var sink = new CombatSink.Buffer();
        engine.combat().start(sink);
        engine.combat().runAutomaticTurns(sink, () -> { });

        assertTrue(sink.collectedBeats().contains("You are paralyzed."), sink.collectedBeats().toString());
        assertTrue(sink.collectedBeats().contains("It is your turn, and you cannot move a muscle."));
        assertEquals("fighter", engine.combat().activeId(), "the turn waits for End Turn");
        assertTrue(engine.combat().view().actions().isEmpty(), "nothing to do but end it");
        var ending = new CombatSink.Buffer();
        engine.combat().endTurn("fighter", ending);
        assertEquals(1, ending.conditionsEnded(), "the narrator is told it wore off");
        sink = ending;
        assertFalse(engine.combat().has("fighter", EffectKind.PARALYZED),
                "until the end of the fighter's next turn, which has now ended");
        assertTrue(sink.collectedBeats().contains("You are no longer paralyzed."));
        writer.close();

        var result = ReplayRunner.replay(writer.path(), ContentLoader.featureless());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
