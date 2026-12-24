package dm.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import dm.generate.Dressing;
import dm.region.Encounter;
import dm.region.Hex;
import dm.region.Region;
import dm.woodland.Walk;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The append-only spine. Roll results are logged here with their faces and outcome
 * (invariant #6) â replay reads results, it never re-rolls from a seed.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Event.SessionStarted.class, name = "session_started"),
        @JsonSubTypes.Type(value = Event.RegionLaidOut.class, name = "region_laid_out"),
        @JsonSubTypes.Type(value = Event.TravelOrdered.class, name = "travel_ordered"),
        @JsonSubTypes.Type(value = Event.OnFoot.class, name = "on_foot"),
        @JsonSubTypes.Type(value = Event.SiteChosen.class, name = "site_chosen"),
        @JsonSubTypes.Type(value = Event.WatchSpent.class, name = "watch_spent"),
        @JsonSubTypes.Type(value = Event.EncounterChecked.class, name = "encounter_checked"),
        @JsonSubTypes.Type(value = Event.SignShown.class, name = "sign_shown"),
        @JsonSubTypes.Type(value = Event.EncounterAvoided.class, name = "encounter_avoided"),
        @JsonSubTypes.Type(value = Event.ReactionRolled.class, name = "reaction_rolled"),
        @JsonSubTypes.Type(value = Event.ClearingEntered.class, name = "clearing_entered"),
        @JsonSubTypes.Type(value = Event.ClearingLeft.class, name = "clearing_left"),
        @JsonSubTypes.Type(value = Event.HexRevealed.class, name = "hex_revealed"),
        @JsonSubTypes.Type(value = Event.Camped.class, name = "camped"),
        @JsonSubTypes.Type(value = Event.EquipmentRecovered.class, name = "equipment_recovered"),
        @JsonSubTypes.Type(value = Event.RelicHint.class, name = "relic_hint"),
        @JsonSubTypes.Type(value = Event.RegionEnded.class, name = "region_ended"),
        @JsonSubTypes.Type(value = Event.SiteLaidOut.class, name = "site_laid_out"),
        @JsonSubTypes.Type(value = Event.SiteEntered.class, name = "site_entered"),
        @JsonSubTypes.Type(value = Event.SiteLeft.class, name = "site_left"),
        @JsonSubTypes.Type(value = Event.SiteDressed.class, name = "site_dressed"),
        @JsonSubTypes.Type(value = Event.PlayerSaid.class, name = "player_said"),
        @JsonSubTypes.Type(value = Event.ToolCallIssued.class, name = "tool_call_issued"),
        @JsonSubTypes.Type(value = Event.NarrationLogged.class, name = "narration_logged"),
        @JsonSubTypes.Type(value = Event.PartySpawned.class, name = "party_spawned"),
        @JsonSubTypes.Type(value = Event.EntitySpawned.class, name = "entity_spawned"),
        @JsonSubTypes.Type(value = Event.MoveDeclared.class, name = "move_declared"),
        @JsonSubTypes.Type(value = Event.EntityMoved.class, name = "entity_moved"),
        @JsonSubTypes.Type(value = Event.PartyMoved.class, name = "party_moved"),
        @JsonSubTypes.Type(value = Event.AttackResolved.class, name = "attack_resolved"),
        @JsonSubTypes.Type(value = Event.CheckResolved.class, name = "check_resolved"),
        @JsonSubTypes.Type(value = Event.PropRevealed.class, name = "prop_revealed"),
        @JsonSubTypes.Type(value = Event.RoomDressed.class, name = "room_dressed"),
        @JsonSubTypes.Type(value = Event.CombatStarted.class, name = "combat_started"),
        @JsonSubTypes.Type(value = Event.TurnAdvanced.class, name = "turn_advanced"),
        @JsonSubTypes.Type(value = Event.CombatEnded.class, name = "combat_ended"),
        @JsonSubTypes.Type(value = Event.ModeEntered.class, name = "mode_entered"),
        @JsonSubTypes.Type(value = Event.FactAsserted.class, name = "fact_asserted"),
        @JsonSubTypes.Type(value = Event.ClockTicked.class, name = "clock_ticked"),
        @JsonSubTypes.Type(value = Event.ConsequenceFired.class, name = "consequence_fired"),
        @JsonSubTypes.Type(value = Event.RoomLightingChanged.class, name = "room_lighting_changed"),
        @JsonSubTypes.Type(value = Event.ConsumablesGranted.class, name = "consumables_granted"),
        @JsonSubTypes.Type(value = Event.ItemUsed.class, name = "item_used"),
        @JsonSubTypes.Type(value = Event.Rested.class, name = "rested"),
        @JsonSubTypes.Type(value = Event.ObjectiveTaken.class, name = "objective_taken"),
        @JsonSubTypes.Type(value = Event.PropTaken.class, name = "prop_taken"),
        @JsonSubTypes.Type(value = Event.DelveEnded.class, name = "delve_ended"),
        @JsonSubTypes.Type(value = Event.MarkerPlaced.class, name = "marker_placed"),
        @JsonSubTypes.Type(value = Event.MarkerInspected.class, name = "marker_inspected"),
        @JsonSubTypes.Type(value = Event.ActionTaken.class, name = "action_taken"),
        @JsonSubTypes.Type(value = Event.EffectApplied.class, name = "effect_applied"),
        @JsonSubTypes.Type(value = Event.EffectEnded.class, name = "effect_ended"),
        @JsonSubTypes.Type(value = Event.Shoved.class, name = "shoved"),
        @JsonSubTypes.Type(value = Event.StoodUp.class, name = "stood_up"),
        @JsonSubTypes.Type(value = Event.Grappled.class, name = "grappled"),
        @JsonSubTypes.Type(value = Event.GrappleEscaped.class, name = "grapple_escaped"),
        @JsonSubTypes.Type(value = Event.GrappleReleased.class, name = "grapple_released"),
        @JsonSubTypes.Type(value = Event.Dragged.class, name = "dragged"),
        @JsonSubTypes.Type(value = Event.FeatureUsed.class, name = "feature_used"),
        @JsonSubTypes.Type(value = Event.SaveMade.class, name = "save_made"),
        @JsonSubTypes.Type(value = Event.SpellCast.class, name = "spell_cast"),
        @JsonSubTypes.Type(value = Event.AreaSpellCast.class, name = "area_spell_cast"),
        @JsonSubTypes.Type(value = Event.ReactionAnswered.class, name = "reaction_answered"),
        @JsonSubTypes.Type(value = Event.SlotsRecovered.class, name = "slots_recovered"),
        @JsonSubTypes.Type(value = Event.EffectDamage.class, name = "effect_damage"),
        @JsonSubTypes.Type(value = Event.Recharged.class, name = "recharged"),
        @JsonSubTypes.Type(value = Event.StanceSet.class, name = "stance_set"),
        @JsonSubTypes.Type(value = Event.ReinforcementJoined.class, name = "reinforcement_joined"),
        @JsonSubTypes.Type(value = Event.Fled.class, name = "fled"),
})
public sealed interface Event {

    /**
     * Bumped whenever a recorded log stops being readable by this build. Old logs are refused,
     * never upgraded â spec Â§3. Discarding one is free; an upgrader is a tax paid forever.
     *
     * <p>2 (M3): entities carry a {@code roomId}, so every {@code party_spawned} and
     * {@code entity_spawned} line written at schema 1 describes an entity standing nowhere.
     *
     * <p>3 (M4): clocks, consequences, a room's fires becoming folded lighting, and
     * {@code rested} recording a pause that heals and ticks both clocks.
     *
     * <p>4: the mob kind is {@code skeleton}, not {@code goblin} — the content id, the
     * {@code spawn_entity} enum and every entity id ({@code skeleton-2}) a log carries.
     *
     * <p>5 (M1): a site's structure is recorded ({@code site_laid_out}) and replay builds its
     * rooms from that rather than from the content files; the site's words are recorded
     * ({@code site_dressed}); an entity may carry a torch. M1 spec §6.
     *
     * <p>6 (M5 phase 1): an entity carries a stat block ({@code stats}); an attack records its
     * economy and damage type; the turn's economy, effects, shoves and standing up are events.
     * M5 spec §15.
     *
     * <p>7 (M5 phase 2): a save names its ability.
     *
     * <p>8 (M5 phase 3a): the hero is a level 3 pregen, picked on the title screen, with class
     * features ({@code feature_used}) and Sneak Attack's dice on the attack that dealt them.
     *
     * <p>9 (M5 phase 3a): the fighter's battleaxe topples, the rogue's blades vex, and an attack
     * records whether it was ranged.
     *
     * <p>10 (M5 phase 3b): a creature may carry spellcasting, a spell cast is an event, and an
     * effect may be held by concentration.
     *
     * <p>11 (M6): one session can contain several delves. Phase 1A adds the optional regional
     * layout before the first site. Existing schema 11 sessions remain readable.
     */
    int SCHEMA_VERSION = 11;

    Instant at();

    /** Present once in a generated Vale session. The seed is an identifier, never a replay recipe. */
    record RegionLaidOut(Instant at, dm.region.Region region) implements Event {}

    /** Player inputs. Route previews and stale advances never commit an order. */
    record TravelOrdered(Instant at, Walk.Request request) implements Event {}
    record OnFoot(Instant at, Walk.Change change) implements Event {}
    record SiteChosen(Instant at, String actorId, Region.Place place) implements Event {}

    /** One full watch. A partial walk stays in the on-foot fold, even through a camp. */
    record WatchSpent(Instant at, String actorId, Hex from, Hex to, int cost, dm.woodland.WatchLoop.Activity activity)
            implements Event {}
    /** A safe watch has no die. A camp makes one check for the whole night. */
    record EncounterChecked(Instant at, Hex hex, boolean camping, Optional<RollResult> roll)
            implements Event {}
    record SignShown(Instant at, int fromCell, int cell, Encounter encounter) implements Event {}
    record EncounterAvoided(Instant at, Encounter encounter) implements Event {}
    record ReactionRolled(Instant at, Encounter encounter, RollResult roll, Encounter.Reaction reaction,
                          boolean camping) implements Event {}
    record ClearingEntered(Instant at, String actorId, dm.generate.RoomGenerator.Clearing clearing,
                           dm.woodland.WatchLoop.CampStage camp) implements Event {}
    record ClearingLeft(Instant at, String actorId) implements Event {}
    /** Only the observations made on this step, never the whole contents of a hex. */
    record HexRevealed(Instant at, Hex hex, List<String> observations) implements Event {
        public HexRevealed { observations = List.copyOf(observations); }
    }
    record Camped(Instant at, String actorId, Hex hex) implements Event {}
    record EquipmentRecovered(Instant at, Region.Share share, int potions, int torches) implements Event {}
    record RelicHint(Instant at, String observation) implements Event {}
    record RegionEnded(Instant at, RegionEnding ending) implements Event {}

    record NarrationLogged(Instant at, String speakerId, String text) implements Event {}

    record ModeEntered(Instant at, Mode mode) implements Event {}

    // ---- Session ----

    /**
     * Always the first line of a log. The version so a stale log is refused rather than migrated;
     * the seed and the models because six weeks from now, reading a session back, "which model
     * wrote this" is the first question.
     */
    record SessionStarted(Instant at, int schemaVersion, long seed,
                          String toolModel, String proseModel) implements Event {}

    /**
     * The site's structure, recorded before each {@link SiteEntered}: shape,
     * props, exits, occupants, the fires' direction and roles — no prose, which is
     * {@link RoomDressed}'s. Inert in the fold. Replay builds its rooms from this, so a log keeps
     * replaying after the generator changes (M1 spec §6, §15 Q1). The entrance is first.
     *
     * <p>{@code seed} is what {@code --generate} and {@code --dump} reproduce on this build, and
     * no longer load-bearing for replay. Zero for the authored site.
     */
    record SiteLaidOut(Instant at, long seed, List<dm.content.RoomDefinition> rooms)
            implements Event {}

    /** Landings are in party order. Only the first site also needs a PartySpawned. */
    record SiteEntered(Instant at, String roomId, List<Square> landings) implements Event {
        public SiteEntered {
            landings = List.copyOf(landings);
        }
    }

    /** Extraction leaves the site. A party lost inside never crosses this boundary. */
    record SiteLeft(Instant at, long seed) implements Event {}

    /**
     * The site call's words: the site's name, a two-sentence premise, and why the reliquary is
     * here. Model-written, so recorded, and replay reads it back rather than calling a model.
     * M1 spec §8a.
     */
    record SiteDressed(Instant at, String name, String premise, String whyTheReliquary)
            implements Event {}

    // ---- Inputs: fine-grained, and inert in the fold ----

    record PlayerSaid(Instant at, String actorId, String text) implements Event {}

    /** Every call the model made, whether or not the dispatcher accepted it. */
    record ToolCallIssued(Instant at, Phase phase, String name, String argumentsJson,
                          boolean accepted, String message) implements Event {}

    // ---- Outcomes: coarse, and folded to state ----

    record PartySpawned(Instant at, List<Entity> members) implements Event {}

    record EntitySpawned(Instant at, Entity entity) implements Event {}

    /** Replay input for a provoked move. A reaction can stop it before even one step lands. */
    record MoveDeclared(Instant at, String actorId, Square destination) implements Event {}

    /**
     * {@code movementSpent} is zero outside combat. Carried so a fight's remaining movement is a
     * fold over the log rather than a field in {@code CombatEngine} that nothing records.
     */
    record EntityMoved(Instant at, String entityId, int fromX, int fromY, int x, int y,
                       int movementSpent) implements Event {}

    /**
     * The party crossed a threshold. The one event that changes which room anything is in.
     *
     * <p>{@code entityIds} is a list although M3's policy is that it is everyone. Collapsing it
     * later is free; un-collapsing it is a schema bump and a refused log â the same argument that
     * made {@code RollResult.faces} a list from day one.
     *
     * <p>{@code x} and {@code y} are the landing square, carried rather than recomputed from
     * {@code Exit.inward()}: the fold has no {@code ContentLoader} and must not grow one, and a
     * recomputed square would silently change if a room file were edited after the session was
     * recorded.
     */
    record PartyMoved(Instant at, List<String> entityIds, String fromRoomId, String toRoomId,
                      String throughExitId, int x, int y) implements Event {}

    /**
     * One attack, whole. Coarse on purpose: split into damage and death, the beat handed to the
     * narrator loses its attacker, and m0-evaluation.md Â§4.4 is what that costs.
     */
    record AttackResolved(Instant at, String actorId, String targetId, RollResult attack,
                          Optional<RollResult> damage, int damageDealt,
                          boolean hit, boolean killed,
                          /** {@code REACTION} for an opportunity attack; it spends no action. */
                          Economy economy,
                          /**
                           * What the blow dealt. {@code damageDealt} is already after the target's
                           * defense, so the fold never reads this; the beat and the record do.
                           */
                          DamageType damageType,
                          /**
                           * Extra dice on a hit, rolled after the weapon's (M5 phase 3a): Sneak
                           * Attack's, or a goblin's die for an attack with advantage.
                           * {@code damageDealt} already includes them.
                           */
                          Optional<RollResult> bonusDice,
                          /** Made with the ranged weapon (M5 phase 3a). */
                          boolean ranged,
                          /** The target's save against dropping to 0: Undead Fortitude. */
                          Optional<RollResult> fortitude) implements Event {

        public AttackResolved {
            bonusDice = bonusDice == null ? Optional.empty() : bonusDice;
            fortitude = fortitude == null ? Optional.empty() : fortitude;
        }

        public AttackResolved(Instant at, String actorId, String targetId, RollResult attack,
                              Optional<RollResult> damage, int damageDealt, boolean hit,
                              boolean killed, Economy economy, DamageType damageType) {
            this(at, actorId, targetId, attack, damage, damageDealt, hit, killed, economy,
                    damageType, Optional.empty(), false, Optional.empty());
        }

        /** An action, in the attacker's own turn. Most callers, and every test written before M5. */
        public AttackResolved(Instant at, String actorId, String targetId, RollResult attack,
                              Optional<RollResult> damage, int damageDealt, boolean hit,
                              boolean killed) {
            this(at, actorId, targetId, attack, damage, damageDealt, hit, killed, Economy.ACTION,
                    DamageType.SLASHING);
        }
    }

    /**
     * Dash, Disengage or Dodge: the action spent and, for Dash, the squares gained. Disengage and
     * Dodge follow with their {@link EffectApplied}, so the effect has an instance id to end by.
     */
    record ActionTaken(Instant at, String actorId, TurnAction action, Economy economy,
                       int movementGained) implements Event {}

    /**
     * A class feature used (M5 phase 3a). Counted features lose a use. Second Wind is a bonus
     * action that heals {@code healed}; Action Surge gives the action back; Steady Aim is a bonus
     * action that leaves no movement, and its effects follow as {@link EffectApplied}.
     */
    record FeatureUsed(Instant at, String actorId, Feature feature, Optional<RollResult> roll,
                       int healed) implements Event {}

    /** An effect lands on a creature. M5 spec §15c P1-Q2. */
    record EffectApplied(Instant at, ActiveEffect effect) implements Event {}

    /**
     * An effect is gone: its duration ran out at a turn boundary, or its holder stood up. Carries
     * the holder and kind so a reader of the log need not look the instance up.
     */
    record EffectEnded(Instant at, String instanceId, String holderId, EffectKind kind)
            implements Event {}

    /**
     * A shove (SRD 5.2): the target saves, STR or DEX as it chooses, against
     * {@code 8 + STR + proficiency}. {@code succeeded} is the shover's: the target failed. A push
     * moves the target from {@code from} to {@code to}, which is the same square when it did not
     * move; knocking it down follows with an {@link EffectApplied} for {@code PRONE}. Forced
     * movement provokes nothing.
     */
    record Shoved(Instant at, String actorId, String targetId, ShoveMode mode, Ability saveAbility,
                  int dc, Optional<RollResult> save, boolean succeeded, int fromX, int fromY, int toX,
                  int toY) implements Event {}

    /**
     * A saving throw an effect asked for (M5 phase 2): a rider on a hit, or the end-of-turn save
     * of a "save ends" effect, which names it in {@code against}. Inert in the fold; what the
     * save decided follows as its own {@link EffectApplied} or {@link EffectEnded}. Carries the
     * roll so replay hands it back in the order the engine asked for it.
     */
    record SaveMade(Instant at, String saverId, String sourceId, Ability ability, int dc,
                    Optional<RollResult> save, boolean saved, Optional<String> against)
            implements Event {}

    /**
     * A spell, whole (M5 phase 3b): the slot and the action or bonus action it spent, and every
     * die it threw in the order it threw them, so a replay asks for them in that order.
     *
     * @param slotLevel 0 for a cantrip
     * @param rolls     attack then damage per throw that hit; a save then its damage; healing
     * @param hits      throws that landed (darts always do; a failed save counts one)
     * @param hpChange  what the target's hit points moved by: negative for harm, positive for
     *                  healing
     * @param killed    the target dropped
     */
    record SpellCast(Instant at, String actorId, String targetId, Spell spell, int slotLevel,
                     List<RollResult> rolls, int hits, int hpChange, boolean killed)
            implements Event {
        public SpellCast {
            rolls = rolls == null ? List.of() : List.copyOf(rolls);
        }
    }

    /**
     * An area spell, whole (M5 phase 3b): aimed at a square, every creature in its footprint
     * saved, one damage roll shared by all of them (SRD 5.2.1), half to those who saved.
     *
     * @param rolls each creature's save in the order {@code hits} lists them, then the damage,
     *              then any save against dropping
     */
    record AreaSpellCast(Instant at, String actorId, Spell spell, int slotLevel, int aimX,
                         int aimY, List<RollResult> rolls, List<AreaHit> hits)
            implements Event {
        public AreaSpellCast {
            rolls = rolls == null ? List.of() : List.copyOf(rolls);
            hits = hits == null ? List.of() : List.copyOf(hits);
        }
    }

    /**
     * A player's answer to a reaction prompt (M5 spec §5d): an input, inert in the fold like
     * {@code PlayerSaid}, recorded declines and all, so a replay can tell "declined" from "never
     * asked". A Shield taken follows as its own {@link SpellCast}.
     */
    record ReactionAnswered(Instant at, String reactorId, Spell spell, boolean taken)
            implements Event {}

    /**
     * The stances the enemy side plays this round (M5 spec §8, §5d): a decision the tools model
     * made, or the defaults played when it did not answer in time ({@code fromModel} false). A
     * replay reads it back and never asks a model. Replaces the round before's.
     */
    record StanceSet(Instant at, int round, java.util.List<StanceChoice> choices,
                     boolean fromModel) implements Event {
        public StanceSet {
            choices = choices == null ? java.util.List.of() : java.util.List.copyOf(choices);
        }
    }

    /**
     * A monster under {@link Stance#FLEE} leaves the fight through a door (M5 spec §14 Q8): it is
     * in {@code toRoomId} now, at {@code (x, y)}, and the ALERT tick that follows is its own event.
     */
    record Fled(Instant at, String entityId, String exitId, String toRoomId, int x, int y)
            implements Event {}

    /** Arcane Recovery on a rest: slots back, by level, and the feature's one use spent. */
    record SlotsRecovered(Instant at, String actorId, java.util.Map<Integer, Integer> slots)
            implements Event {
        public SlotsRecovered {
            slots = slots == null ? java.util.Map.of() : java.util.Map.copyOf(slots);
        }
    }

    /** Damage from an effect rather than an attack's own dice: a spider's poison (§4). */
    record EffectDamage(Instant at, String sourceId, String targetId, RollResult roll,
                        dm.model.DamageType damageType, int dealt, boolean killed)
            implements Event {}

    /** A recharge die at the start of a turn: a 5 or 6 gives {@code feature}'s use back. */
    record Recharged(Instant at, String actorId, Feature feature, RollResult roll,
                     boolean recharged) implements Event {}

    /** One creature an area spell caught. */
    record AreaHit(String targetId, boolean saved, int dealt, boolean killed) {}

    /** Off the ground, for half the creature's speed. Its {@link EffectEnded} follows. */
    record StoodUp(Instant at, String entityId, int movementSpent) implements Event {}

    /**
     * A grapple (SRD 5.2.1, an Unarmed Strike option): the target's STR or DEX save, whichever it
     * is better at, against DC 8 + the grappler's STR + proficiency. The action is spent; on a
     * failed save a {@code GRAPPLED} effect sourced by the grappler follows.
     */
    record Grappled(Instant at, String actorId, String targetId, Ability saveAbility, int dc,
                    Optional<RollResult> save, boolean succeeded) implements Event {}

    /**
     * A grappled creature's action to break free: an Athletics check, or a DEX check standing for
     * Acrobatics, against the grapple's DC. On success the {@code GRAPPLED} effect's
     * {@link EffectEnded} follows.
     */
    record GrappleEscaped(Instant at, String actorId, String grapplerId, int dc, RollResult check,
                          boolean escaped) implements Event {}

    /** The grappler lets go. Free; its {@link EffectEnded} follows. */
    record GrappleReleased(Instant at, String actorId, String targetId) implements Event {}

    /**
     * A grappled creature pulled along behind its grappler, into the square the grappler left.
     * Part of the grappler's move, which paid for it; replay re-derives it from that move.
     */
    record Dragged(Instant at, String entityId, String byId, int fromX, int fromY, int toX,
                   int toY) implements Event {}

    record CheckResolved(Instant at, String actorId, Optional<Skill> skill, int dc,
                         RollResult roll, Outcome outcome) implements Event {}

    record PropRevealed(Instant at, String roomId, String propId) implements Event {}

    /** The dress pass is not reproducible from the seed, so it is recorded. Spec Â§4b. */
    record RoomDressed(Instant at, String roomId, Dressing dressing) implements Event {}

    record CombatStarted(Instant at, List<Combatant> order,
                         List<RollResult> initiative) implements Event {}

    /** A new initiative roll inserts one combatant without resetting the fight. */
    record ReinforcementJoined(Instant at, Combatant combatant, RollResult initiative,
                               int index) implements Event {}

    record TurnAdvanced(Instant at, String activeId, int round) implements Event {}

    record CombatEnded(Instant at) implements Event {}

    record FactAsserted(Instant at, String id, String roomId, String text,
                        Anchor anchor) implements Event {}

    /**
     * A clock moved. {@code filled} is the resulting fill, not a delta â the fold does not
     * count. Spec Â§6g.
     */
    record ClockTicked(Instant at, ClockId clock, int filled) implements Event {}

    /**
     * A table spoke. Inert in the fold: the bundled events sit beside this one, never inside
     * it. The drawn id is the causal record. Spec Â§6g, ADR-0012.
     */
    record ConsequenceFired(Instant at, ClockId clock, ConsequenceId id) implements Event {}

    /** A room's fires moved, once. {@code from}/{@code to} so replay never re-reads the room file. */
    record RoomLightingChanged(Instant at, String roomId, LightingPreset from,
                               LightingPreset to) implements Event {}

    /** Starting consumable counts, emitted once from {@code GameEngine.start()}. Spec Â§5b. */
    record ConsumablesGranted(Instant at, java.util.Map<Consumable, Integer> counts)
            implements Event {}

    /**
     * A consumable spent. {@code remaining} is the count after spending, like
     * {@link ClockTicked#filled()}.
     */
    record ItemUsed(Instant at, String actorId, Consumable item, int remaining) implements Event {}

    /** A rest taken. {@code hpAfter} is the actor's hit points after healing, clamped to max. */
    record Rested(Instant at, String actorId, int hpAfter) implements Event {}

    /** The party took the site's objective. Spec Â§4c. */
    record ObjectiveTaken(Instant at, String roomId, String propId) implements Event {}

    /**
     * The party took a takeable that is not the site's objective. Same taken-set as
     * {@link ObjectiveTaken}; does not set {@code holdingObjective}. Spec Â§4c.
     */
    record PropTaken(Instant at, String roomId, String propId) implements Event {}

    /**
     * The delve ended. {@code throughExitId} is the way-out that was crossed, empty on
     * {@link Ending#PARTY_LOST}. Replay walks the same door. Spec Â§4.
     */
    record DelveEnded(Instant at, Ending ending, String throughExitId) implements Event {}

    /**
     * A glyph the narrator put on a square. {@code text} is prompt-only, like
     * {@link FactAsserted#text()}; the client is handed {@link MarkerView}.
     */
    record MarkerPlaced(Instant at, String id, String roomId, MarkerTag tag, int x, int y,
                        String text) implements Event {}

    /**
     * The player pointed at a marker. Inert in the fold: the fact is already in
     * {@link MarkerPlaced}; this is the click, so the next prompt knows which one.
     */
    record MarkerInspected(Instant at, String markerId) implements Event {}

    static NarrationLogged narration(String speakerId, String text) {
        return new NarrationLogged(Instant.now(), speakerId, text);
    }
}
