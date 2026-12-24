package dm.state;

import dm.generate.Dressing;
import dm.model.Clock;
import dm.model.ClockId;
import dm.model.ClockKind;
import dm.model.Consumable;
import dm.model.Combatant;
import dm.model.Entity;
import dm.model.Event;
import dm.model.Fact;
import dm.model.Feature;
import dm.model.LightingPreset;
import dm.model.Marker;
import dm.model.Mode;
import dm.model.Outcome;
import dm.model.Ending;
import dm.model.PartyMember;
import dm.model.PropRef;
import dm.model.Square;
import dm.region.Region;
import dm.woodland.Travel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The world, as a value.
 *
 * <p>Produced only by folding the log — spec §5a. There is no setter and no other write path, so
 * a state change that forgot to emit an event does not happen quietly, it does not happen at all.
 *
 * <p>Immutable because a turn reads state at three separate moments (the mechanics pass, the
 * prose pass, the reconcile pass) and that sequencing was previously implicit in when each call
 * happened to run. As a value it becomes an argument someone passes.
 */
public record WorldState(
        Optional<Region> region,
        Optional<Travel> travel,
        int delveNumber,
        /** All non-objective prizes taken this session, including repeated prop ids. */
        int loot,
        String roomId,
        Map<String, Entity> entities,
        List<PartyMember> party,
        Mode mode,
        Set<PropRef> revealedProps,
        Set<String> visitedRoomIds,
        Map<String, Dressing> dressings,
        Optional<CombatRecord> combat,
        List<Fact> facts,
        int consecutiveFailedChecks,
        Map<ClockId, Clock> clocks,
        Map<String, LightingPreset> lighting,
        Map<Consumable, Integer> consumables,
        boolean holdingObjective,
        Set<PropRef> takenProps,
        Optional<Ending> ending,
        List<Marker> markers,
        /** Counted class features left, per creature (M5 phase 3a). Shipped as counts. */
        Map<String, Map<Feature, Integer>> featureUses,
        /** Spell slots left, per caster and slot level (M5 phase 3b). Restored by camping. */
        Map<String, Map<Integer, Integer>> spellSlots
) {

    /** Spec §8: a backstop against a model that asserts something every single turn. */
    public static final int MAX_FACTS_PER_ROOM = 30;

    private static final Map<ClockId, Clock> STARTING_CLOCKS = Map.of(
            ClockId.LIGHT, Clock.empty(ClockId.LIGHT, ClockKind.LIGHT),
            ClockId.ALERT, Clock.empty(ClockId.ALERT, ClockKind.ALERT));

    public static final Map<Consumable, Integer> STARTING_CONSUMABLES = Map.of(
            Consumable.POTION, 2,
            Consumable.TORCH, 2,
            Consumable.ROPE, 0);

    public static final WorldState EMPTY = new WorldState(Optional.empty(), Optional.empty(), 0, 0,
            "crypt", Map.of(), List.of(), Mode.EXPLORATION, Set.of(), Set.of("crypt"),
            Map.of(), Optional.empty(), List.of(), 0, STARTING_CLOCKS, Map.of(), Map.of(),
            false, Set.of(), Optional.empty(), List.of(), Map.of(), Map.of());

    public WorldState {
        entities = Map.copyOf(entities);
        party = List.copyOf(party);
        revealedProps = Set.copyOf(revealedProps);
        visitedRoomIds = Set.copyOf(visitedRoomIds);
        dressings = Map.copyOf(dressings);
        facts = List.copyOf(facts);
        clocks = Map.copyOf(clocks);
        lighting = Map.copyOf(lighting);
        consumables = Map.copyOf(consumables);
        takenProps = Set.copyOf(takenProps);
        markers = List.copyOf(markers);
        var uses = new LinkedHashMap<String, Map<Feature, Integer>>();
        featureUses.forEach((id, left) -> uses.put(id, Map.copyOf(left)));
        featureUses = Map.copyOf(uses);
        var slots = new LinkedHashMap<String, Map<Integer, Integer>>();
        spellSlots.forEach((id, left) -> slots.put(id, Map.copyOf(left)));
        spellSlots = Map.copyOf(slots);
    }

    /** Every slot level {@code entityId} has, and how many are left at each. */
    public Map<Integer, Integer> spellSlotsOf(String entityId) {
        return spellSlots.getOrDefault(entityId, Map.of());
    }

    /** Slots of {@code level} {@code entityId} has left. */
    public int spellSlots(String entityId, int level) {
        return spellSlots.getOrDefault(entityId, Map.of()).getOrDefault(level, 0);
    }

    /** Uses of {@code feature} {@code entityId} has left; 0 when it has none or it is not counted. */
    public int featureUses(String entityId, Feature feature) {
        return featureUses.getOrDefault(entityId, Map.of()).getOrDefault(feature, 0);
    }

    public int consumableCount(Consumable item) {
        return consumables.getOrDefault(item, 0);
    }

    public static WorldState fold(List<Event> events) {
        var state = EMPTY;
        for (var event : events) {
            state = state.apply(event);
        }
        return state;
    }

    public Optional<Entity> find(String id) {
        return Optional.ofNullable(entities.get(id));
    }

    public List<Entity> living() {
        return entities.values().stream().filter(Entity::isAlive).toList();
    }

    /** Facts asserted in the room the party is standing in. Spec §8: room-scoped. */
    public List<Fact> factsHere() {
        return facts.stream().filter(f -> f.roomId().equals(roomId)).toList();
    }

    /** Glyphs placed in the room the party is standing in. Spec §8f. */
    public List<Marker> markersHere() {
        return markers.stream().filter(m -> m.roomId().equals(roomId)).toList();
    }

    /** Rooms the party has stood in. Feeds the arrival directive — spec §7b. */
    public boolean hasVisited(String otherRoomId) {
        return visitedRoomIds.contains(otherRoomId);
    }

    /** The occupants of the room the party is standing in. Joins {@link #factsHere()}. */
    public List<Entity> entitiesHere() {
        return entities.values().stream()
                .filter(e -> e.roomId().equals(roomId))
                .toList();
    }

    /**
     * The whole of the write path.
     *
     * <p>Input events — what the player typed, what the model called, what was narrated — return
     * {@code this}. They are in the log for the corpus and for replay, and they are not state.
     */
    public WorldState apply(Event event) {
        return switch (event) {
            case Event.PartySpawned e -> withParty(e.members()).withFeaturesOf(e.members())
                    .withSlotsOf(e.members());
            case Event.EntitySpawned e -> withEntity(e.entity()).withFeaturesOf(List.of(e.entity()))
                    .withSlotsOf(List.of(e.entity()));
            case Event.SpellCast e -> spellCast(e);
            case Event.AreaSpellCast e -> areaSpellCast(e);
            case Event.ReactionAnswered ignored -> this;
            case Event.SlotsRecovered e -> slotsRecovered(e);
            case Event.EffectDamage e -> {
                var hit = entities.get(e.targetId());
                if (hit == null) {
                    yield this;
                }
                var nextEntities = new LinkedHashMap<>(entities);
                nextEntities.put(e.targetId(), hit.damaged(e.dealt()));
                yield new WorldState(region, travel, delveNumber, loot, roomId, nextEntities, party, mode, revealedProps,
                        visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks,
                        lighting, consumables, holdingObjective, takenProps, ending, markers,
                        featureUses, spellSlots);
            }
            case Event.Recharged e -> {
                if (!e.recharged()) {
                    yield this;
                }
                var nextUses = new LinkedHashMap<>(featureUses);
                var left = new LinkedHashMap<>(featureUses.getOrDefault(e.actorId(), Map.of()));
                left.put(e.feature(), e.feature().uses());
                nextUses.put(e.actorId(), left);
                yield withFeatureUses(nextUses);
            }
            case Event.FeatureUsed e -> featureUsed(e);
            case Event.MoveDeclared ignored -> this;
            case Event.EntityMoved e -> moved(e);
            case Event.StanceSet e -> copy(entities, party, mode, revealedProps, visitedRoomIds,
                    combat.map(c -> c.withStances(e.choices())), facts, consecutiveFailedChecks);
            case Event.Fled e -> fled(e);
            case Event.PartyMoved e -> partyMoved(e);
            case Event.AttackResolved e -> attacked(e);
            case Event.CheckResolved e -> checked(e);
            case Event.PropRevealed e -> revealed(new PropRef(e.roomId(), e.propId()));
            case Event.CombatStarted e -> combatStarted(e.order());
            case Event.ReinforcementJoined e ->
                    withCombat(combat.map(c -> c.joined(e.combatant(), e.index())));
            case Event.TurnAdvanced e -> turnAdvanced(e);
            case Event.CombatEnded ignored -> combatEnded();
            case Event.ModeEntered e -> withMode(e.mode());
            case Event.FactAsserted e -> asserted(e);
            case Event.RoomDressed e -> dressed(e);
            case Event.ClockTicked e -> clockTicked(e);
            case Event.RoomLightingChanged e -> lightingChanged(e);
            case Event.ConsumablesGranted e -> withConsumables(e.counts());
            case Event.ItemUsed e -> itemUsed(e);
            case Event.Rested e -> rested(e);
            // Inputs, session framing, and the causal record of a table — bundled events
            // sit beside ConsequenceFired, so the fold must not expand it (spec §6g).
            case Event.SessionStarted ignored -> this;
            case Event.RegionLaidOut e -> new WorldState(Optional.of(e.region()), Optional.empty(), delveNumber, loot,
                    roomId, entities, party, mode, revealedProps, visitedRoomIds, dressings, combat,
                    facts, consecutiveFailedChecks, clocks, lighting, consumables, holdingObjective,
                    takenProps, ending, markers, featureUses, spellSlots);
            case Event.SiteLaidOut ignored -> this;
            case Event.SiteEntered e -> placeParty(e.roomId(), e.landings(), true);
            case Event.ClearingEntered e -> {
                var room = e.clearing().room();
                var starts = room.startPositions().party().stream().map(p -> new Square(p.x(), p.y())).toList();
                var foe = e.clearing().opponent();
                yield travelling(e).placeParty(room.roomId(), starts, false).withEntity(foe)
                        .withFeaturesOf(List.of(foe)).withSlotsOf(List.of(foe));
            }
            case Event.ClearingLeft e -> travelling(e).placeParty("road",
                    party.stream().map(ignored -> new Square(0, 0)).toList(), false);
            case Event.SiteLeft ignored -> travel.isEmpty() ? this
                    : withTravel(travel.get().leave(holdingObjective, takenProps), clocks);
            case Event.OnFoot e when travel.isEmpty() -> {
                var running = new LinkedHashMap<>(clocks);
                running.put(ClockId.WATCH, Clock.empty(ClockId.WATCH, ClockKind.WATCH));
                yield withTravel(Travel.begin(e.change()), running);
            }
            case Event.OnFoot e -> travelling(e);
            case Event.HexRevealed e -> travelling(e);
            case Event.SignShown e -> travelling(e);
            case Event.WatchSpent e -> travelling(e);
            case Event.SiteChosen e -> travelling(e);
            case Event.RegionEnded e -> travelling(e);
            case Event.Camped ignored -> camped();
            case Event.EquipmentRecovered e -> recovered(e);
            case Event.TravelOrdered ignored -> this;
            case Event.EncounterChecked ignored -> this;
            case Event.ReactionRolled ignored -> this;
            case Event.EncounterAvoided ignored -> this;
            case Event.RelicHint ignored -> this;
            case Event.SiteDressed ignored -> this;
            case Event.PlayerSaid ignored -> this;
            case Event.ToolCallIssued ignored -> this;
            case Event.NarrationLogged ignored -> this;
            case Event.ConsequenceFired ignored -> this;
            case Event.ObjectiveTaken e -> objectiveTaken(e);
            case Event.PropTaken e -> propTaken(e);
            case Event.DelveEnded e -> delveEnded(e);
            case Event.MarkerPlaced e -> markerPlaced(e);
            case Event.MarkerInspected ignored -> this;
            case Event.ActionTaken e -> actionTaken(e);
            case Event.EffectApplied e -> withCombat(combat.map(c -> c.withEffect(e.effect())));
            case Event.EffectEnded e -> withCombat(combat.map(c -> c.withoutEffect(e.instanceId())));
            case Event.Shoved e -> shoved(e);
            case Event.SaveMade ignored -> this;
            case Event.Grappled ignored -> withCombat(combat.map(CombatRecord::spendAction));
            case Event.GrappleEscaped ignored -> withCombat(combat.map(CombatRecord::spendAction));
            case Event.GrappleReleased ignored -> this;
            case Event.Dragged e -> dragged(e);
            case Event.StoodUp e -> withCombat(combat.map(c -> c.spendMovement(e.movementSpent())));
        };
    }

    public Clock clock(ClockId id) {
        return clocks.get(id);
    }

    /**
     * Lighting the fold is holding for this room. Empty until the room's fires have moved —
     * {@code GameEngine.roomView} then falls back to the authored preset.
     */
    public Optional<LightingPreset> lightingIn(String otherRoomId) {
        return Optional.ofNullable(lighting.get(otherRoomId));
    }

    // ---- The cases ----

    /** Drop the previous board's occupants. Only an actual site starts a delve and resets ALERT. */
    private WorldState placeParty(String destination, List<Square> landings, boolean delve) {
        var members = new LinkedHashMap<String, Entity>();
        var uses = new LinkedHashMap<String, Map<Feature, Integer>>();
        var slots = new LinkedHashMap<String, Map<Integer, Integer>>();
        for (int i = 0; i < party.size(); i++) {
            var id = party.get(i).entityId();
            var at = landings.get(i);
            members.put(id, entities.get(id).movedToRoom(destination, at.x(), at.y()));
            if (featureUses.containsKey(id)) {
                uses.put(id, featureUses.get(id));
            }
            if (spellSlots.containsKey(id)) {
                slots.put(id, spellSlots.get(id));
            }
        }
        var nextClocks = new LinkedHashMap<>(clocks);
        if (delve) nextClocks.put(ClockId.ALERT, STARTING_CLOCKS.get(ClockId.ALERT));
        return new WorldState(region, travel, delve ? delveNumber + 1 : delveNumber, loot, destination, members, party,
                Mode.EXPLORATION, Set.of(), Set.of(destination), Map.of(), Optional.empty(),
                List.of(), 0, nextClocks, Map.of(), consumables, false,
                delve ? travel.map(Travel::takenHere).orElse(Set.of()) : Set.of(),
                Optional.empty(), List.of(), uses, slots);
    }

    /**
     * The party arrives in the entrance, whatever it is called. {@link #EMPTY} names
     * {@code "crypt"} only because something has to stand there before anyone is spawned; a
     * generated site's entrance has its own id (M1 spec §9).
     */
    private WorldState withParty(List<Entity> members) {
        var next = new LinkedHashMap<>(entities);
        members.forEach(m -> next.put(m.id(), m));
        var arrival = members.isEmpty() || members.getFirst().roomId() == null
                ? roomId : members.getFirst().roomId();
        var visited = arrival.equals(roomId) ? visitedRoomIds : Set.of(arrival);
        return new WorldState(region, travel, delveNumber, loot, arrival, next,
                members.stream().map(m -> new PartyMember(m.id())).toList(), mode,
                revealedProps, visited, dressings, combat, facts, consecutiveFailedChecks,
                clocks, lighting, consumables, holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState withEntity(Entity entity) {
        var next = new LinkedHashMap<>(entities);
        next.put(entity.id(), entity);
        return copy(next, party, mode, revealedProps, visitedRoomIds, combat, facts,
                consecutiveFailedChecks);
    }

    private WorldState moved(Event.EntityMoved e) {
        var entity = entities.get(e.entityId());
        if (entity == null) {
            return this;
        }
        var next = new LinkedHashMap<>(entities);
        next.put(e.entityId(), entity.movedToRoom(roomId, e.x(), e.y()));
        return copy(next, party, mode, revealedProps, visitedRoomIds,
                combat.map(c -> c.spendMovement(e.movementSpent())),
                facts, consecutiveFailedChecks);
    }

    /** Out through a door and into the room beyond it: no longer here, so no longer fighting. */
    private WorldState fled(Event.Fled e) {
        var entity = entities.get(e.entityId());
        if (entity == null) {
            return this;
        }
        var next = new LinkedHashMap<>(entities);
        next.put(e.entityId(), entity.movedToRoom(e.toRoomId(), e.x(), e.y()));
        return copy(next, party, mode, revealedProps, visitedRoomIds, combat, facts,
                consecutiveFailedChecks);
    }

    private WorldState partyMoved(Event.PartyMoved e) {
        var next = new LinkedHashMap<>(entities);
        for (var entityId : e.entityIds()) {
            var entity = next.get(entityId);
            if (entity != null) {
                next.put(entityId, entity.movedToRoom(e.toRoomId(), e.x(), e.y()));
            }
        }
        var visited = new LinkedHashSet<>(visitedRoomIds);
        visited.add(e.toRoomId());

        return new WorldState(region, travel, delveNumber, loot, e.toRoomId(), next, party, mode, revealedProps,
                visited, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState clockTicked(Event.ClockTicked e) {
        var clock = clocks.get(e.clock());
        int filled = e.filled();
        if (clock.kind() == ClockKind.ALERT && filled >= clock.segments()) {
            filled = 0;
        }
        var next = new LinkedHashMap<>(clocks);
        next.put(e.clock(), new Clock(clock.id(), clock.scale(), filled, clock.segments(),
                clock.kind()));
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, next, lighting, consumables,
                holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState travelling(Event event) {
        return withTravel(travel.orElseThrow().apply(event), clocks);
    }

    private WorldState withTravel(Travel next, Map<ClockId, Clock> running) {
        return new WorldState(region, Optional.of(next), delveNumber, loot, roomId, entities, party,
                mode, revealedProps, visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks,
                running, lighting, consumables, holdingObjective, takenProps, ending, markers,
                featureUses, spellSlots);
    }

    /** A night restores living members only, leaving LIGHT, loot and consumables alone. */
    private WorldState camped() {
        var rested = party.stream().map(member -> entities.get(member.entityId()))
                .filter(Entity::isAlive).map(e -> e.withHp(e.maxHp())).toList();
        var next = new LinkedHashMap<>(entities);
        rested.forEach(e -> next.put(e.id(), e));
        return copy(next, party, mode, revealedProps, visitedRoomIds, combat, facts, consecutiveFailedChecks)
                .withFeaturesOf(rested).withSlotsOf(rested);
    }

    private WorldState recovered(Event.EquipmentRecovered e) {
        var next = new LinkedHashMap<>(consumables);
        next.merge(Consumable.POTION, e.potions(), Integer::sum);
        next.merge(Consumable.TORCH, e.torches(), Integer::sum);
        return withConsumables(next);
    }

    private WorldState withConsumables(Map<Consumable, Integer> counts) {
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting,
                counts, holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState itemUsed(Event.ItemUsed e) {
        var nextConsumables = new LinkedHashMap<>(consumables);
        nextConsumables.put(e.item(), e.remaining());
        var nextEntities = new LinkedHashMap<>(entities);
        if (e.item() == Consumable.POTION) {
            var actor = entities.get(e.actorId());
            if (actor != null) {
                nextEntities.put(e.actorId(), actor.withHp(actor.hp() + 8));
            }
        }
        // In a fight a potion is the bonus action (M5 spec §15c P1-Q3); it cannot be drunk there
        // any other way, so the event needs no economy of its own.
        var nextCombat = combat.map(CombatRecord::spendBonusAction);
        return new WorldState(region, travel, delveNumber, loot, roomId, nextEntities, party, mode, revealedProps,
                visitedRoomIds, dressings, nextCombat, facts, consecutiveFailedChecks, clocks, lighting,
                Map.copyOf(nextConsumables), holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState rested(Event.Rested e) {
        var actor = entities.get(e.actorId());
        if (actor == null) {
            return this;
        }
        var nextEntities = new LinkedHashMap<>(entities);
        nextEntities.put(e.actorId(), actor.withHp(e.hpAfter()));
        // M4's rest stands in for SRD's short rest: short-rest features come back (spec §7).
        var nextUses = new LinkedHashMap<>(featureUses);
        var left = new LinkedHashMap<>(featureUses.getOrDefault(e.actorId(), Map.of()));
        for (var feature : actor.stats().features()) {
            if (feature.isCounted()) {
                left.put(feature, Math.min(feature.uses(),
                        left.getOrDefault(feature, 0) + feature.restRegains()));
            }
        }
        if (!left.isEmpty()) {
            nextUses.put(e.actorId(), left);
        }
        return new WorldState(region, travel, delveNumber, loot, roomId, nextEntities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, nextUses, spellSlots);
    }

    /** A creature arrives with every counted feature whole. */
    private WorldState withFeaturesOf(List<Entity> arrivals) {
        var nextUses = new LinkedHashMap<>(featureUses);
        for (var entity : arrivals) {
            var left = new java.util.EnumMap<Feature, Integer>(Feature.class);
            for (var feature : entity.stats().features()) {
                if (feature.isCounted()) {
                    left.put(feature, feature.uses());
                }
            }
            if (left.isEmpty()) {
                nextUses.remove(entity.id());
            } else {
                nextUses.put(entity.id(), left);
            }
        }
        return withFeatureUses(nextUses);
    }

    /** A caster arrives with its slots full; a creature that casts nothing has none. */
    private WorldState withSlotsOf(List<? extends Entity> arrivals) {
        var next = new LinkedHashMap<>(spellSlots);
        for (var entity : arrivals) {
            var casting = entity.stats().spellcasting();
            if (casting.isPresent() && !casting.get().slots().isEmpty()) {
                next.put(entity.id(), casting.get().slots());
            } else {
                next.remove(entity.id());
            }
        }
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, featureUses, next);
    }

    /**
     * A spell: the slot is spent, then the action or bonus action, then the target's hit points
     * move. Whatever the spell leaves behind (Guiding Bolt's light, a ward) is its own
     * {@link Event.EffectApplied}.
     */
    private WorldState spellCast(Event.SpellCast e) {
        var nextSlots = new LinkedHashMap<>(spellSlots);
        if (e.slotLevel() > 0) {
            var left = new LinkedHashMap<>(spellSlots.getOrDefault(e.actorId(), Map.of()));
            left.put(e.slotLevel(), Math.max(0, left.getOrDefault(e.slotLevel(), 0) - 1));
            nextSlots.put(e.actorId(), left);
        }
        var nextEntities = new LinkedHashMap<>(entities);
        var target = entities.get(e.targetId());
        if (target != null && e.hpChange() < 0) {
            nextEntities.put(e.targetId(), target.damaged(-e.hpChange()));
        } else if (target != null && e.hpChange() > 0) {
            nextEntities.put(e.targetId(), target.withHp(Math.min(target.maxHp(),
                    target.hp() + e.hpChange())));
        }
        var nextCombat = combat.map(c -> switch (e.spell().casting()) {
            case ACTION -> c.spendAction();
            case BONUS_ACTION -> c.spendBonusAction();
            case REACTION -> c.spendReaction(e.actorId());
        });
        return new WorldState(region, travel, delveNumber, loot, roomId, nextEntities, party, mode, revealedProps,
                visitedRoomIds, dressings, nextCombat, facts, consecutiveFailedChecks, clocks, lighting,
                consumables, holdingObjective, takenProps, ending, markers, featureUses,
                nextSlots);
    }

    /** Arcane Recovery: the slots come back and the feature's use is gone. */
    private WorldState slotsRecovered(Event.SlotsRecovered e) {
        var nextSlots = new LinkedHashMap<>(spellSlots);
        var left = new LinkedHashMap<>(spellSlots.getOrDefault(e.actorId(), Map.of()));
        e.slots().forEach((level, count) -> left.merge(level, count, Integer::sum));
        nextSlots.put(e.actorId(), left);
        var nextUses = new LinkedHashMap<>(featureUses);
        var uses = new LinkedHashMap<>(featureUses.getOrDefault(e.actorId(), Map.of()));
        uses.put(dm.model.Feature.ARCANE_RECOVERY, 0);
        nextUses.put(e.actorId(), uses);
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, nextUses, nextSlots);
    }

    /** An area spell: the slot and the action, then each creature caught takes what it took. */
    private WorldState areaSpellCast(Event.AreaSpellCast e) {
        var nextSlots = new LinkedHashMap<>(spellSlots);
        if (e.slotLevel() > 0) {
            var left = new LinkedHashMap<>(spellSlots.getOrDefault(e.actorId(), Map.of()));
            left.put(e.slotLevel(), Math.max(0, left.getOrDefault(e.slotLevel(), 0) - 1));
            nextSlots.put(e.actorId(), left);
        }
        var nextEntities = new LinkedHashMap<>(entities);
        for (var hit : e.hits()) {
            var target = nextEntities.get(hit.targetId());
            if (target != null && hit.dealt() > 0) {
                nextEntities.put(hit.targetId(), target.damaged(hit.dealt()));
            }
        }
        return new WorldState(region, travel, delveNumber, loot, roomId, nextEntities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat.map(CombatRecord::spendAction), facts, consecutiveFailedChecks,
                clocks, lighting, consumables, holdingObjective, takenProps, ending, markers,
                featureUses, nextSlots);
    }

    private WorldState withFeatureUses(Map<String, Map<Feature, Integer>> nextUses) {
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, nextUses, spellSlots);
    }

    /**
     * A class feature: a use spent where it is counted, then what it does to the turn. Second Wind
     * and Steady Aim are the bonus action; Action Surge gives the action back; Steady Aim leaves
     * no movement. Second Wind's healing is on the event, so the fold reads no dice.
     */
    private WorldState featureUsed(Event.FeatureUsed e) {
        var nextUses = new LinkedHashMap<>(featureUses);
        var pool = e.feature().pool();
        if (pool.isCounted()) {
            var left = new LinkedHashMap<>(featureUses.getOrDefault(e.actorId(), Map.of()));
            left.put(pool, Math.max(0, left.getOrDefault(pool, 0) - 1));
            nextUses.put(e.actorId(), left);
        }
        var nextEntities = new LinkedHashMap<>(entities);
        var actor = entities.get(e.actorId());
        if (actor != null && e.healed() > 0) {
            nextEntities.put(e.actorId(), actor.withHp(Math.min(actor.maxHp(),
                    actor.hp() + e.healed())));
        }
        var nextCombat = combat.map(c -> switch (e.feature()) {
            case SECOND_WIND -> c.spendBonusAction();
            case ACTION_SURGE -> c.regainAction();
            case STEADY_AIM -> c.spendBonusAction().spendMovement(c.movementRemaining());
            case TURN_UNDEAD, PRESERVE_LIFE, WEB -> c.spendAction();
            default -> c;
        });
        return new WorldState(region, travel, delveNumber, loot, roomId, nextEntities, party, mode, revealedProps,
                visitedRoomIds, dressings, nextCombat, facts, consecutiveFailedChecks, clocks, lighting,
                consumables, holdingObjective, takenProps, ending, markers, nextUses, spellSlots);
    }

    private WorldState lightingChanged(Event.RoomLightingChanged e) {
        var next = new LinkedHashMap<>(lighting);
        next.put(e.roomId(), e.to());
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, next, consumables,
                holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState attacked(Event.AttackResolved e) {
        var next = new LinkedHashMap<>(entities);
        var target = entities.get(e.targetId());
        if (target != null && e.damageDealt() > 0) {
            next.put(e.targetId(), target.damaged(e.damageDealt()));
        }
        var nextCombat = e.economy() == dm.model.Economy.REACTION
                ? combat.map(c -> c.spendReaction(e.actorId()))
                : combat.map(CombatRecord::spendAction);
        return copy(next, party, mode, revealedProps, visitedRoomIds, nextCombat, facts,
                consecutiveFailedChecks);
    }

    private WorldState actionTaken(Event.ActionTaken e) {
        return withCombat(combat.map(c -> {
            var spent = switch (e.economy()) {
                case ACTION -> c.spendAction();
                case BONUS_ACTION -> c.spendBonusAction();
                case REACTION -> c.spendReaction(e.actorId());
            };
            return spent.gainMovement(e.movementGained());
        }));
    }

    /** The action is spent; a push that landed moves the target. Prone arrives as its own effect. */
    private WorldState shoved(Event.Shoved e) {
        var next = new LinkedHashMap<>(entities);
        var target = entities.get(e.targetId());
        if (target != null && (e.toX() != e.fromX() || e.toY() != e.fromY())) {
            next.put(e.targetId(), target.movedTo(e.toX(), e.toY()));
        }
        return copy(next, party, mode, revealedProps, visitedRoomIds,
                combat.map(CombatRecord::spendAction), facts, consecutiveFailedChecks);
    }

    /** Pulled along by a grappler: moves, and spends nothing; the grappler paid for it. */
    private WorldState dragged(Event.Dragged e) {
        var target = entities.get(e.entityId());
        if (target == null) {
            return this;
        }
        var next = new LinkedHashMap<>(entities);
        next.put(e.entityId(), target.movedTo(e.toX(), e.toY()));
        return copy(next, party, mode, revealedProps, visitedRoomIds, combat, facts,
                consecutiveFailedChecks);
    }

    private WorldState withCombat(Optional<CombatRecord> newCombat) {
        return copy(entities, party, mode, revealedProps, visitedRoomIds, newCombat, facts,
                consecutiveFailedChecks);
    }

    private WorldState checked(Event.CheckResolved e) {
        // Deliberately not keyed by skill, exactly as GameEngine had it: shoving a lid, failing,
        // then searching a wall and failing again is one player who is stuck.
        boolean succeeded = e.outcome() == Outcome.SUCCESS || e.outcome() == Outcome.CRIT;
        return copy(entities, party, mode, revealedProps, visitedRoomIds, combat, facts,
                succeeded ? 0 : consecutiveFailedChecks + 1);
    }

    private WorldState revealed(PropRef ref) {
        var next = new LinkedHashSet<>(revealedProps);
        next.add(ref);
        return copy(entities, party, mode, next, visitedRoomIds, combat, facts,
                consecutiveFailedChecks);
    }

    /**
     * Prop ids revealed in the room the party is standing in — the shape every caller actually
     * wants, since a room's props are addressed by bare id everywhere else.
     */
    public Set<String> revealedHere() {
        return revealedIn(roomId);
    }

    /**
     * Prop ids revealed in {@code otherRoomId}. {@link #revealedHere()} is this for the room the
     * party is standing in; {@code GameEngine.scene()} needs it for every other known room too,
     * so a revealed secret does not leak onto — or get withheld from — the wrong room's view.
     */
    public Set<String> revealedIn(String otherRoomId) {
        return revealedProps.stream()
                .filter(ref -> ref.roomId().equals(otherRoomId))
                .map(PropRef::propId)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /** Prop ids taken from the room the party is standing in. */
    public Set<String> takenHere() {
        return takenIn(roomId);
    }

    public Set<String> takenIn(String otherRoomId) {
        return takenProps.stream()
                .filter(ref -> ref.roomId().equals(otherRoomId))
                .map(PropRef::propId)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private WorldState objectiveTaken(Event.ObjectiveTaken e) {
        return taken(e.roomId(), e.propId(), true, loot);
    }

    private WorldState propTaken(Event.PropTaken e) {
        return taken(e.roomId(), e.propId(), holdingObjective, loot + 1);
    }

    private WorldState taken(String roomId, String propId, boolean holding, int nextLoot) {
        var next = new LinkedHashSet<>(takenProps);
        next.add(new PropRef(roomId, propId));
        return new WorldState(region, travel, delveNumber, nextLoot, this.roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holding, next, ending, markers, featureUses, spellSlots);
    }

    private WorldState delveEnded(Event.DelveEnded e) {
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, Optional.of(e.ending()), markers, featureUses, spellSlots);
    }

    private WorldState combatStarted(List<Combatant> order) {
        String activeId = order.getFirst().entityId();
        var record = CombatRecord.start(order, activeId, speedOf(activeId));
        return copy(entities, party, Mode.COMBAT, revealedProps, visitedRoomIds,
                Optional.of(record), facts, consecutiveFailedChecks);
    }

    private WorldState turnAdvanced(Event.TurnAdvanced e) {
        return copy(entities, party, mode, revealedProps, visitedRoomIds,
                combat.map(c -> c.beginTurn(e.activeId(), e.round(), speedOf(e.activeId()))),
                facts, consecutiveFailedChecks);
    }

    private WorldState combatEnded() {
        return copy(entities, party, Mode.EXPLORATION, revealedProps, visitedRoomIds,
                Optional.empty(), facts, consecutiveFailedChecks);
    }

    private WorldState withMode(Mode newMode) {
        return copy(entities, party, newMode, revealedProps, visitedRoomIds, combat, facts,
                consecutiveFailedChecks);
    }

    private WorldState asserted(Event.FactAsserted e) {
        var next = new ArrayList<>(facts);
        next.add(new Fact(e.id(), e.roomId(), e.text(), e.anchor()));
        // Oldest out, and only from this room's share, so a busy room cannot evict a quiet one.
        long here = next.stream().filter(f -> f.roomId().equals(e.roomId())).count();
        if (here > MAX_FACTS_PER_ROOM) {
            next.stream()
                    .filter(f -> f.roomId().equals(e.roomId()))
                    .findFirst()
                    .ifPresent(next::remove);
        }
        return copy(entities, party, mode, revealedProps, visitedRoomIds, combat, next,
                consecutiveFailedChecks);
    }

    private WorldState markerPlaced(Event.MarkerPlaced e) {
        var next = new ArrayList<Marker>(markers);
        next.add(new Marker(e.id(), e.roomId(), e.tag(), e.x(), e.y(), e.text()));
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, dressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, next, featureUses, spellSlots);
    }

    /** Its speed for a turn starting now: Ray of Frost's chill takes two squares off. */
    private int speedOf(String entityId) {
        int chill = combat.filter(c -> c.has(entityId, dm.model.EffectKind.CHILLED))
                .map(c -> 2).orElse(0);
        return find(entityId).map(e -> Math.max(0, e.speedSquares() - chill)).orElse(0);
    }

    private WorldState copy(Map<String, Entity> newEntities, List<PartyMember> newParty,
                            Mode newMode, Set<PropRef> newRevealed, Set<String> newVisited,
                            Optional<CombatRecord> newCombat, List<Fact> newFacts,
                            int newFailedChecks) {
        return new WorldState(region, travel, delveNumber, loot, roomId, newEntities, newParty, newMode, newRevealed,
                newVisited, dressings, newCombat, newFacts, newFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState copyWithDressings(Map<String, Dressing> newDressings) {
        return new WorldState(region, travel, delveNumber, loot, roomId, entities, party, mode, revealedProps,
                visitedRoomIds, newDressings, combat, facts, consecutiveFailedChecks, clocks, lighting, consumables,
                holdingObjective, takenProps, ending, markers, featureUses, spellSlots);
    }

    private WorldState dressed(Event.RoomDressed e) {
        var next = new LinkedHashMap<>(dressings);
        next.put(e.roomId(), e.dressing());
        return copyWithDressings(next);
    }

    /**
     * The prose a room is wearing, if it has been dressed.
     *
     * <p>Spec §5b: this is the half of a room that cannot be made again for free, so it is the
     * half that lives in the log. A cache would be a second write path, would not survive
     * {@code restart()}, and could not be reconstructed by a replay that has no model.
     */
    public Optional<Dressing> dressingOf(String otherRoomId) {
        return Optional.ofNullable(dressings.get(otherRoomId));
    }
}
