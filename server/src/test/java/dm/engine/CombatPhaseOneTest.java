package dm.engine;

import dm.content.ContentLoader;
import dm.model.Ability;
import dm.model.Advantage;
import dm.model.CombatStats;
import dm.model.CombatVerb;
import dm.model.Consumable;
import dm.model.DamageType;
import dm.model.Economy;
import dm.model.EffectKind;
import dm.model.Event;
import dm.model.ShoveMode;
import dm.model.Square;
import dm.model.TurnAction;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 phase 1 (spec §15): the stat block, the economy, Dash, Disengage, Dodge, Shove, standing up,
 * the potion as a bonus action, advantage from effects, damage defenses, and opportunity attacks.
 *
 * <p>The crypt: fighter beside the skeleton, which stands on the lid square (6,6) with the
 * sarcophagus at (6,7) behind it. Initiative 20 / 1 puts the fighter first.
 */
class CombatPhaseOneTest {

    private record Fixture(GameEngine engine, EventLog log) {
        CombatEngine combat() {
            return engine.combat();
        }

        <E extends Event> List<E> events(Class<E> type) {
            return log.events().stream().filter(type::isInstance).map(type::cast).toList();
        }

        <E extends Event> E last(Class<E> type) {
            return events(type).getLast();
        }
    }

    private static final CombatSink.Buffer SINK = new CombatSink.Buffer();

    /** Fighter at {@code (fx, fy)}, skeleton on the lid square, fight started, fighter's turn. */
    private static Fixture fight(EventLog log, int fx, int fy, Integer... faces) {
        var engine = new GameEngine(ContentLoader.featureless(), log, new ScriptedDiceRoller(faces));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), fx, fy, 0));
        engine.combat().start(new CombatSink.Buffer());
        assertEquals("fighter", engine.combat().activeId(), "the script should put the fighter first");
        return new Fixture(engine, log);
    }

    private static Fixture fight(Integer... faces) {
        return fight(new EventLog(), 6, 5, faces);
    }

    // ---- m5c.2: the stat block ----

    @Test
    @DisplayName("the fighter's attack is derived from STR and proficiency, with the same totals")
    void fighterAttackIsDerived() {
        var fighter = fight(20, 1).engine().state().find("fighter").orElseThrow();
        assertEquals(5, fighter.toHit());
        assertEquals(3, fighter.damageModifier());
        assertEquals(2, fighter.stats().proficiency());
        assertEquals(5, fighter.stats().saveModifier(Ability.STR), "proficient in STR saves");
        assertEquals(1, fighter.stats().saveModifier(Ability.DEX));
        assertEquals(DamageType.SLASHING, fighter.stats().damageType());
    }

    @Test
    @DisplayName("the skeleton keeps its flat numbers and gains its defenses")
    void skeletonStatBlock() {
        var skeleton = fight(20, 1).engine().state().find("skeleton").orElseThrow();
        assertEquals(3, skeleton.toHit());
        assertEquals(DamageType.PIERCING, skeleton.stats().damageType());
        assertEquals(8, skeleton.stats().damageTaken(DamageType.BLUDGEONING, 4), "vulnerable");
        assertEquals(0, skeleton.stats().damageTaken(DamageType.POISON, 4), "immune");
        assertEquals(4, skeleton.stats().damageTaken(DamageType.SLASHING, 4));
    }

    @Test
    @DisplayName("an attack records its economy and damage type")
    void attackRecordsEconomyAndType() {
        // attack 14 (+5 = 19 vs 12), damage 1 (+3 = 4).
        var f = fight(20, 1, 14, 1);
        f.combat().attack("fighter", "skeleton", SINK);
        var attack = f.last(Event.AttackResolved.class);
        assertEquals(Economy.ACTION, attack.economy());
        assertEquals(DamageType.SLASHING, attack.damageType());
        assertEquals(4, attack.damageDealt());
    }

    @Test
    @DisplayName("what lands goes through the target's defense")
    void vulnerabilityDoublesWhatLands() {
        // A club: the fighter's stat block with bludgeoning damage. attack 14, damage 1 (+3 = 4),
        // doubled to 8 against a skeleton with 6 hp.
        var log = new EventLog();
        var f = fight(log, 6, 5, 20, 1, 14, 1);
        var fighter = f.engine().state().find("fighter").orElseThrow();
        var s = fighter.stats();
        log.append(new Event.EntitySpawned(Instant.now(), fighter.withStats(new CombatStats(
                s.abilities(), s.proficiency(), s.saveProficiencies(), DamageType.BLUDGEONING,
                s.defenses()))));

        f.combat().attack("fighter", "skeleton", SINK);

        var attack = f.last(Event.AttackResolved.class);
        assertEquals(4, attack.damage().orElseThrow().total());
        assertEquals(8, attack.damageDealt());
        assertTrue(attack.killed());
    }

    // ---- m5c.3: the economy, Dash, Disengage, Dodge ----

    @Test
    @DisplayName("a fresh turn offers every verb its economy allows")
    void freshTurnOffersVerbs() {
        var view = fight(20, 1).combat().view();
        assertTrue(view.actionAvailable());
        assertTrue(view.bonusActionAvailable());
        assertTrue(view.reactionAvailable());
        assertEquals(List.of(CombatVerb.ATTACK, CombatVerb.SHOVE, CombatVerb.GRAPPLE,
                CombatVerb.DASH,
                CombatVerb.DISENGAGE, CombatVerb.DODGE, CombatVerb.POTION), view.actions());
    }

    @Test
    @DisplayName("Dash spends the action and doubles the movement, carried on the event")
    void dashDoublesMovement() {
        var f = fight(20, 1);
        f.combat().dash("fighter", SINK);

        var taken = f.last(Event.ActionTaken.class);
        assertEquals(TurnAction.DASH, taken.action());
        assertEquals(6, taken.movementGained());
        var view = f.combat().view();
        assertEquals(12, view.movementRemaining());
        assertFalse(view.actionAvailable());
        assertTrue(view.legalMoves().contains(new Square(6, 0)) || view.legalMoves().stream()
                .anyMatch(sq -> Math.max(Math.abs(sq.x() - 6), Math.abs(sq.y() - 5)) > 6),
                "Dash reaches past a single move's six squares");
        assertThrows(IllegalArgumentException.class, () -> f.combat().dodge("fighter", SINK),
                "one action a turn");
    }

    @Test
    @DisplayName("Dodge gives attacks against it disadvantage until the start of its next turn")
    void dodgeImposesDisadvantage() {
        // Skeleton's swing rolls two d20s, 18 and 3; disadvantage keeps the 3 (+3 = 6), a miss.
        var f = fight(20, 1, 18, 3);
        f.combat().dodge("fighter", SINK);
        assertEquals(EffectKind.DODGING, f.last(Event.EffectApplied.class).effect().kind());

        f.combat().endTurn("fighter", SINK);
        f.combat().runAutomaticTurns(SINK, () -> { });

        var swing = f.last(Event.AttackResolved.class);
        assertEquals(Advantage.DISADVANTAGE, swing.attack().request().advantage());
        assertEquals(List.of(3, 18), swing.attack().faces(), "kept die first");
        assertFalse(swing.hit());
        // Back to the fighter: the dodge has ended, by its own event.
        assertEquals("fighter", f.combat().activeId());
        var ended = f.last(Event.EffectEnded.class);
        assertEquals(EffectKind.DODGING, ended.kind());
        assertFalse(f.combat().has("fighter", EffectKind.DODGING));
    }

    @Test
    @DisplayName("Disengage closes the opportunity attack for the rest of the turn, then ends")
    void disengageClosesTheWindow() {
        var f = fight(20, 1);
        assertFalse(f.combat().view().provokingMoves().isEmpty(), "walking away provokes");

        f.combat().disengage("fighter", SINK);
        assertEquals(List.of(), f.combat().view().provokingMoves());

        f.combat().moveTo("fighter", 6, 2, SINK);
        assertTrue(f.events(Event.AttackResolved.class).isEmpty(), "no opportunity attack");

        f.combat().endTurn("fighter", SINK);
        assertTrue(f.events(Event.EffectEnded.class).stream()
                .anyMatch(e -> e.kind() == EffectKind.DISENGAGED), "it ends with the turn");
    }

    // ---- m5c.4: opportunity attacks ----

    @Test
    @DisplayName("leaving reach provokes one opportunity attack that spends the reactor's reaction")
    void leavingReachProvokes() {
        // The skeleton's swing: 15 (+3 = 18 vs 16) hits, damage 2 (+1 = 3).
        var f = fight(20, 1, 15, 2);
        var provoking = f.combat().view().provokingMoves();
        assertTrue(provoking.contains(new Square(6, 2)));
        assertFalse(provoking.contains(new Square(5, 5)), "a square still in reach provokes nothing");

        f.combat().moveTo("fighter", 6, 2, SINK);

        var swing = f.last(Event.AttackResolved.class);
        assertEquals("skeleton", swing.actorId());
        assertEquals(Economy.REACTION, swing.economy());
        assertEquals(3, swing.damageDealt());
        assertEquals(25, f.engine().state().find("fighter").orElseThrow().hp());
        var moved = f.last(Event.EntityMoved.class);
        assertEquals(new Square(6, 2), new Square(moved.x(), moved.y()));
        assertTrue(f.combat().view().actionAvailable(), "the fighter's own action is untouched");
        assertFalse(f.engine().state().combat().orElseThrow().hasReaction("skeleton"));
    }

    @Test
    @DisplayName("a move that leaves reach partway is a run: move, swing, rest of the move")
    void provokedMidPathIsARun() {
        var f = fight(20, 1, 2);
        var combat = f.combat();
        // Find a provoking square whose path does not leave reach on its first step.
        var target = combat.view().provokingMoves().stream()
                .filter(sq -> Math.max(Math.abs(sq.x() - 6), Math.abs(sq.y() - 6)) == 2)
                .filter(sq -> !(sq.y() <= 4))
                .findFirst();
        assertTrue(target.isPresent(), "no mid-path provoking square: " + combat.view().provokingMoves());
        int before = f.log().events().size();
        combat.moveTo("fighter", target.get().x(), target.get().y(), SINK);
        var run = f.log().events().subList(before, f.log().events().size());
        assertInstanceOf(Event.AttackResolved.class,
                run.stream().filter(Event.AttackResolved.class::isInstance).findFirst().orElseThrow());
        int spent = run.stream().filter(Event.EntityMoved.class::isInstance)
                .mapToInt(e -> ((Event.EntityMoved) e).movementSpent()).sum();
        var last = (Event.EntityMoved) run.getLast();
        assertEquals(target.get(), new Square(last.x(), last.y()));
        assertEquals(6 - combat.view().movementRemaining(), spent, "the legs add up to the move");
    }

    @Test
    @DisplayName("an opportunity attack that drops the player ends the delve and stops the move")
    void opportunityAttackCanEndTheDelve() {
        // The fighter at 2 hp, then provoke: 15 hits, damage 2 (+1 = 3).
        var log = new EventLog();
        var f = fight(log, 6, 5, 20, 1, 15, 2);
        var hurt = f.engine().state().find("fighter").orElseThrow().withHp(2);
        log.append(new Event.EntitySpawned(Instant.now(), hurt));

        f.combat().moveTo("fighter", 6, 2, SINK);

        assertEquals(Economy.REACTION, f.last(Event.AttackResolved.class).economy());
        assertFalse(f.combat().isActive());
        assertTrue(f.engine().state().ending().isPresent());
        var fighter = f.engine().state().find("fighter").orElseThrow();
        assertEquals(0, fighter.hp());
        assertEquals(new Square(6, 5), new Square(fighter.x(), fighter.y()),
                "the move stops where the blow landed");
    }

    // ---- m5c.5: Shove, prone, advantage ----

    @Test
    @DisplayName("a shove that knocks down leaves the skeleton prone, and attacks on it gain advantage")
    void shoveKnocksProne() {
        // Skeleton's DEX save: 5 (+2 = 7 vs DC 13) fails. Then nothing more this turn.
        var f = fight(20, 1, 5);
        var view = f.combat().view();
        assertFalse(view.pushTargets().contains("skeleton"), "the sarcophagus is behind it");

        f.combat().shove("fighter", "skeleton", ShoveMode.KNOCK_DOWN, SINK);

        var shove = f.last(Event.Shoved.class);
        assertEquals(Ability.DEX, shove.saveAbility(), "DEX +2 beats STR -1");
        assertEquals(13, shove.dc());
        assertTrue(shove.succeeded());
        assertTrue(f.combat().has("skeleton", EffectKind.PRONE));
        assertEquals(Advantage.ADVANTAGE, f.combat().advantageFor(
                f.engine().state().find("fighter").orElseThrow(),
                f.engine().state().find("skeleton").orElseThrow()));
        assertFalse(f.combat().view().actionAvailable(), "Shove is the action");
    }

    @Test
    @DisplayName("a prone skeleton stands on its turn, for half its speed, then swings")
    void proneSkeletonStands() {
        // Save 5 fails; skeleton's swing 2 misses.
        var f = fight(20, 1, 5, 2);
        f.combat().shove("fighter", "skeleton", ShoveMode.KNOCK_DOWN, SINK);
        f.combat().endTurn("fighter", SINK);
        f.combat().runAutomaticTurns(SINK, () -> { });

        var stood = f.last(Event.StoodUp.class);
        assertEquals("skeleton", stood.entityId());
        assertEquals(3, stood.movementSpent());
        assertFalse(f.combat().has("skeleton", EffectKind.PRONE));
        assertEquals(Advantage.NORMAL, f.last(Event.AttackResolved.class).attack().request().advantage());
    }

    @Test
    @DisplayName("a push moves the target one square straight back; a made save moves nothing")
    void shovePushes() {
        // Fighter west of the skeleton. First save 5 fails, the second 19 succeeds.
        var f = fight(new EventLog(), 5, 6, 20, 1, 5);
        assertTrue(f.combat().view().pushTargets().contains("skeleton"));
        f.combat().shove("fighter", "skeleton", ShoveMode.PUSH, SINK);
        var skeleton = f.engine().state().find("skeleton").orElseThrow();
        assertEquals(new Square(7, 6), new Square(skeleton.x(), skeleton.y()));

        var g = fight(new EventLog(), 5, 6, 20, 1, 19);
        g.combat().shove("fighter", "skeleton", ShoveMode.PUSH, SINK);
        assertFalse(g.last(Event.Shoved.class).succeeded());
        var still = g.engine().state().find("skeleton").orElseThrow();
        assertEquals(new Square(6, 6), new Square(still.x(), still.y()));
    }

    @Test
    @DisplayName("a prone creature must stand before it moves")
    void proneMustStand() {
        var log = new EventLog();
        var f = fight(log, 6, 5, 20, 1);
        log.append(new Event.EffectApplied(Instant.now(), new dm.model.ActiveEffect("effect-x",
                "skeleton", "fighter", EffectKind.PRONE, dm.model.EffectDuration.UNTIL_REMOVED,
                java.util.Optional.empty())));
        var view = f.combat().view();
        assertEquals(List.of(), view.legalMoves());
        assertTrue(view.actions().contains(CombatVerb.STAND));
        assertThrows(IllegalArgumentException.class, () -> f.combat().moveTo("fighter", 6, 2, SINK));

        f.combat().stand("fighter", SINK);
        assertEquals(3, f.combat().view().movementRemaining());
        assertFalse(f.combat().view().legalMoves().isEmpty());
    }

    // ---- m5c.6: the potion as the bonus action ----

    @Test
    @DisplayName("a potion in a fight is the bonus action: it heals, and the action is still there")
    void potionIsTheBonusAction() {
        var log = new EventLog();
        var f = fight(log, 6, 5, 20, 1);
        log.append(new Event.EntitySpawned(Instant.now(),
                f.engine().state().find("fighter").orElseThrow().withHp(10)));

        f.engine().useItem("fighter", Consumable.POTION);

        assertEquals(18, f.engine().state().find("fighter").orElseThrow().hp());
        var view = f.combat().view();
        assertFalse(view.bonusActionAvailable());
        assertTrue(view.actionAvailable());
        assertFalse(view.actions().contains(CombatVerb.POTION));
        assertThrows(IllegalArgumentException.class,
                () -> f.engine().useItem("fighter", Consumable.POTION), "one bonus action a turn");
        assertThrows(IllegalArgumentException.class,
                () -> f.engine().useItem("fighter", Consumable.TORCH), "only the potion in a fight");
    }

    // ---- Replay ----

    @Test
    @DisplayName("a fight with every phase 1 verb replays identical from the log alone")
    void phaseOneReplays(@TempDir Path dir) {
        var writer = SessionWriter.open(dir);
        var log = new EventLog(writer);
        log.append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION, 0L,
                "none", "none"));
        // Initiative 20 / 1. Round 1: potion is drunk at full health, Shove knock-down (save 5
        // fails). Skeleton stands and swings (4 misses). Round 2: Dodge. Skeleton swings with
        // disadvantage (17 and 2 keep 2). Round 3: walk away, provoking (15 hits, 2 damage);
        // Dash. Skeleton closes and swings (3 misses). Round 4: Disengage and walk away.
        var engine = new GameEngine(ContentLoader.featureless(), log,
                new ScriptedDiceRoller(20, 1, 5, 4, 17, 2, 15, 2, 3));
        engine.start();
        engine.spawnSkeleton(6, 6);
        var fighter = engine.state().find("fighter").orElseThrow();
        log.append(new Event.EntityMoved(Instant.now(), "fighter",
                fighter.x(), fighter.y(), 6, 5, 0));
        var combat = engine.combat();
        combat.start(SINK);

        engine.useItem("fighter", Consumable.POTION);
        combat.shove("fighter", "skeleton", ShoveMode.KNOCK_DOWN, SINK);
        combat.endTurn("fighter", SINK);
        combat.runAutomaticTurns(SINK, () -> { });

        combat.dodge("fighter", SINK);
        combat.endTurn("fighter", SINK);
        combat.runAutomaticTurns(SINK, () -> { });

        combat.moveTo("fighter", 6, 2, SINK);
        combat.dash("fighter", SINK);
        combat.endTurn("fighter", SINK);
        combat.runAutomaticTurns(SINK, () -> { });

        assertTrue(combat.isActive() && combat.isPlayerTurn(), "round 4 is the fighter's");
        {
            combat.disengage("fighter", SINK);
            var away = combat.view().legalMoves().getFirst();
            combat.moveTo("fighter", away.x(), away.y(), SINK);
            combat.endTurn("fighter", SINK);
        }
        writer.close();

        assertFalse(log.events().stream().noneMatch(e -> e instanceof Event.AttackResolved a
                && a.economy() == Economy.REACTION), "the run includes an opportunity attack");
        var result = ReplayRunner.replay(writer.path(), ContentLoader.featureless());
        assertTrue(result.matched(), "divergence at: " + result.firstDivergence());
    }
}
