package dm.sim;

import dm.content.ContentLoader;
import dm.content.EntityDefinition;
import dm.engine.CombatEngine;
import dm.engine.CombatSink;
import dm.engine.DiceRoller;
import dm.model.Consumable;
import dm.model.Diff;
import dm.model.Entity;
import dm.model.Event;
import dm.model.RollResult;
import dm.state.EventLog;
import dm.state.WorldState;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs one fight to the end through the real {@link CombatEngine}, with no model and no socket.
 *
 * <p>Each fight gets its own {@link EventLog} and engine, and no {@code SessionWriter}, so
 * nothing is written to {@code server/sessions/}. Content is read once: {@link ContentLoader}
 * parses the JSON on every call, and a few million fights would spend their time there.
 */
final class Harness {

    static final String HERO_ID = "fighter";

    /** A turn the engine never ends would hang a parallel run; no real fight gets near this. */
    private static final int MAX_TURNS = 2_000;

    private static final CombatSink QUIET = new CombatSink() {
        @Override
        public void diffs(List<Diff> diffs) {
        }

        @Override
        public void roll(RollResult result) {
        }
    };

    private final ContentLoader content;
    private final Map<String, EntityDefinition> definitions = new ConcurrentHashMap<>();

    /**
     * The M4 hero the Python sim was written against: AC 16, 20 hp. M5 phase 3a made the fighter
     * a level 3 Champion (AC 17, 28 hp); the cross-check still runs the old one, so a disagreement
     * with Python is a disagreement in the engine and not a newer stat block.
     */
    static final int M4_AC = 16;
    static final int M4_HP = 20;

    private final boolean m4Hero;

    Harness(ContentLoader content) {
        this(content, false);
    }

    Harness(ContentLoader content, boolean m4Hero) {
        this.content = content;
        this.m4Hero = m4Hero;
    }

    int heroMax() {
        return m4Hero ? M4_HP : definition("fighter").maxHp();
    }

    EntityDefinition definition(String kind) {
        return definitions.computeIfAbsent(kind, content::entity);
    }

    /** Hit points the hero has left when one side is down: zero or less means dropped. */
    int fight(Stage stage, int heroHp, HeroPolicy policy, DiceRoller dice) {
        return fight(stage, heroHp, 0, policy, dice).hp();
    }

    /** What one fight left: the hero's hit points, and the potions not drunk in it. */
    record Result(int hp, int potions) {
    }

    /** A fight with {@code potions} in the pack, for a policy that drinks them mid-fight. */
    Result fight(Stage stage, int heroHp, int potions, HeroPolicy policy, DiceRoller dice) {
        var log = new EventLog();
        var room = stage.room();
        var combat = new CombatEngine(log, dice, () -> room);

        var heroAs = definition("fighter")
                .spawn(HERO_ID, WorldState.EMPTY.roomId(), stage.hero().x(), stage.hero().y());
        if (m4Hero) {
            heroAs = new Entity(heroAs.id(), heroAs.kind(), heroAs.name(), M4_AC, M4_HP,
                    M4_HP, heroAs.toHit(), heroAs.damageDice(), heroAs.damageModifier(),
                    heroAs.speedFeet(), heroAs.initiativeModifier(), heroAs.roomId(),
                    heroAs.x(), heroAs.y(), heroAs.isPlayerControlled(),
                    heroAs.skillModifiers()).withStats(heroAs.stats());
        }
        var hero = heroAs.withHp(heroHp);
        log.append(new Event.PartySpawned(Instant.now(), List.of(hero)));
        if (potions > 0) {
            log.append(new Event.ConsumablesGranted(Instant.now(),
                    Map.of(Consumable.POTION, potions)));
        }
        if (!room.roomId().equals(WorldState.EMPTY.roomId())) {
            log.append(new Event.PartyMoved(Instant.now(), List.of(HERO_ID),
                    WorldState.EMPTY.roomId(), room.roomId(), "", stage.hero().x(),
                    stage.hero().y()));
        }

        var seen = new HashMap<String, Integer>();
        for (var foe : stage.foes()) {
            int n = seen.merge(foe.kind(), 1, Integer::sum);
            String id = n == 1 ? foe.kind() : foe.kind() + "-" + n;
            var spawned = definition(foe.kind()).spawn(id, room.roomId(), foe.x(), foe.y());
            if (foe.dexOverride() != null) {
                spawned = withDex(spawned, foe.dexOverride());
            }
            log.append(new Event.EntitySpawned(Instant.now(), spawned));
        }

        combat.start(QUIET);
        int turns = 0;
        while (combat.isActive()) {
            if (++turns > MAX_TURNS) {
                throw new IllegalStateException(stage.name() + ": fight did not end");
            }
            if (HERO_ID.equals(combat.activeId())) {
                policy.takeTurn(combat, log, HERO_ID, QUIET);
                if (combat.isActive() && HERO_ID.equals(combat.activeId())) {
                    combat.endTurn(HERO_ID, QUIET);
                }
            } else {
                combat.runAutomaticTurns(QUIET, () -> { });
            }
        }
        return new Result(log.state().find(HERO_ID).map(Entity::hp).orElse(0),
                log.state().consumableCount(Consumable.POTION));
    }

    private static Entity withDex(Entity e, int dex) {
        return new Entity(e.id(), e.kind(), e.name(), e.ac(), e.hp(), e.maxHp(), e.toHit(),
                e.damageDice(), e.damageModifier(), e.speedFeet(), dex, e.roomId(), e.x(), e.y(),
                e.isPlayerControlled(), e.skillModifiers()).withStats(e.stats());
    }
}
