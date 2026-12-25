package dm.woodland;

import dm.engine.GameEngine;
import dm.generate.RoomGenerator;
import dm.model.*;
import dm.region.Encounter;
import dm.region.Hex;
import dm.region.Region;

import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

import static dm.woodland.Walk.*;

/** Accumulate walking cost between decisions. Pausing or previewing a route is free. */
public final class WatchLoop {
    @FunctionalInterface
    public interface Narrator {
        void narrate(Observation observation, Consumer<NarrationSegment> sink);
    }

    public enum Delivery { NARRATE, WATCH_LINE, READING }

    /** Facts available at this instant. A later step can change the party's entire surroundings. */
    public record Observation(Activity activity, List<String> facts, Delivery delivery) {
        public Observation { facts = List.copyOf(facts); }

        public boolean needsProse() { return delivery == Delivery.NARRATE; }

        /** Authored text, one sentence per queue entry so a newer cue can take over. */
        static Observation reading(String text) {
            return new Observation(Activity.TRAVEL, List.of(text.split("(?<=[.!?]”?)\\s+")), Delivery.READING);
        }
    }

    private final GameEngine engine;
    private Iterator<RoomGenerator.Clearing> recordedClearings;
    private Narrator narrator;
    private Consumer<NarrationSegment> output = ignored -> {};
    private Consumer<Observation> observations = observation -> narrate(observation, this::say);
    private Consumer<Region.Place> sighting = ignored -> {};

    public WatchLoop(GameEngine engine) {
        this.engine = engine;
    }

    /** The configured prose slot, never the tools client. The keyless harness reads the facts. */
    public void narrateWith(Narrator narrator) {
        this.narrator = narrator;
    }

    public void onNarration(Consumer<NarrationSegment> output) {
        this.output = output;
    }

    /** The socket collects these until it has sent the resulting position and any warning. */
    public void onObservation(Consumer<Observation> observations) {
        this.observations = observations;
    }

    /** Only the live socket prepares rooms. Replay and the route harness never call a model. */
    public void onSighting(Consumer<Region.Place> sighting) {
        this.sighting = sighting;
    }

    public void start(Region region, int width) {
        start(region, RegionTerrain.build(region, width));
    }

    public void replayClearings(Iterator<RoomGenerator.Clearing> clearings) {
        recordedClearings = clearings;
    }

    void start(Region region, Woodland land) {
        if (engine.state().region().isPresent() || !engine.state().party().isEmpty()) {
            throw new IllegalStateException("An expedition needs a fresh session.");
        }
        append(new Event.RegionLaidOut(Instant.now(), region));
        engine.startOnRoad();
        startRecorded(new Started(versionOf(land), land, engine.state().party()));
        observations.accept(Observation.reading(Walk.opening()));
    }

    /** Replay uses the recorded field, without running either generator. */
    public void startRecorded(Change start) {
        if (!(start instanceof Started s) || !s.party().equals(engine.state().party())
                || engine.state().travel().isPresent()) {
            throw new IllegalArgumentException("Invalid starting survey");
        }
        append(new Event.OnFoot(Instant.now(), start));
        reveal(Set.of());
    }

    private Travel travel() {
        return engine.state().travel().orElseThrow();
    }

    private void append(Event event) {
        engine.log().append(event);
    }

    /** The client gets the public surface once. A return from a board only updates the walk. */
    public Map<String, Object> picture(boolean full, Object response) {
        var t = travel();
        var state = engine.state();
        var data = new LinkedHashMap<String, Object>();
        if (full) {
            data.putAll(commission(t.walk()));
        } else {
            data.put("view", response == null ? view(t.walk(), "", "", -1) : response);
        }
        var members = state.party().stream().map(member -> state.find(member.entityId()).orElseThrow())
                .map(Entity::toView).toList();
        data.put("members", members);
        data.put("watches", t.watches());
        data.put("fraction", (t.walk().spent() % t.watchCost()) / (double) t.watchCost());
        data.put("deadline", state.clock(ClockId.WATCH).segments());
        data.put("potions", state.consumableCount(Consumable.POTION));
        data.put("torches", state.consumableCount(Consumable.TORCH));
        data.put("warning", t.warning().map(e -> e.encounter().sign).orElse(""));
        data.put("canCamp", t.outdoors() && t.walk().route().isEmpty());
        data.put("entrance", Arrays.stream(Region.Place.values()).filter(t::atEntrance)
                .findFirst().map(place -> Map.of("id", place.name(), "name", place.title,
                        "completed", t.completed().contains(place))).orElse(Map.of()));
        return data;
    }

    public Object act(Request request) {
        var t = travel();
        var actor = request.actorId();
        if (!t.outdoors() || !t.walk().party().contains(new PartyMember(actor))
                || !engine.state().find(actor).orElseThrow().isAlive()) {
            throw new IllegalArgumentException("A living party member must be on the road.");
        }
        var order = new Order(request);
        if (request.action().equals("camp")) {
            if (!t.walk().route().isEmpty()) throw new IllegalArgumentException("Stop before camping.");
            order.begin();
            // One check for the night. The first watch gives warning, the second brings the meeting.
            spend(actor, Activity.CAMP, true, List.of());
            if (travel().outdoors()) spend(actor, Activity.CAMP, false, List.of());
            return order.view("Camp", "");
        }
        var response = order.act(request);
        if (response instanceof View view && view.firstReading(t.walk())) {
            // Read the finished card, including connections with evidence already seen.
            observations.accept(Observation.reading(view.note()));
        }
        return response;
    }

    /** A preview, refusal or stale client advance never reaches emit, so it leaves no input either. */
    private final class Order extends Walk {
        private final Request request;
        private boolean begun;

        Order(Request request) { this.request = request; }
        @Override State state() { return travel().walk(); }

        void begin() {
            if (!begun) append(new Event.TravelOrdered(Instant.now(), request));
            begun = true;
        }

        @Override void emit(Change change) {
            begin();
            var before = state();
            append(new Event.OnFoot(Instant.now(), change));
            if (change instanceof BundleTaken bundle) {
                var contents = bundle.contents();
                append(new Event.EquipmentRecovered(Instant.now(), Region.Share.SMALL,
                        contents.potions(), contents.torches()));
            }
            if (!(change instanceof Arrived || change instanceof Inspected)) return;

            var seen = reveal(before.found());
            int cost = travel().watchCost();
            if (state().spent() / cost != before.spent() / cost) {
                spend(request.actorId(), Activity.TRAVEL, true, seen);
            } else if (!seen.isEmpty()) {
                observations.accept(new Observation(Activity.TRAVEL, seen, Delivery.NARRATE));
            }
        }
    }

    /** Record what came into view now, even halfway through a watch. Keep small finds as quiet cues. */
    private List<String> reveal(Set<Woodland.Place> previous) {
        var t = travel();
        var s = t.walk();
        var fresh = s.found().stream().filter(p -> !previous.contains(p)).sorted().toList();
        var hex = t.hex(s.at());
        if (!fresh.isEmpty() || !t.revealed().contains(hex)) {
            var observations = fresh.stream().map(s.stories()::glimpse).toList();
            append(new Event.HexRevealed(Instant.now(), hex, observations));
        }
        var sights = new ArrayList<String>();
        for (var mark : fresh) {
            for (var place : Region.Place.values()) {
                if (Travel.landmark(place) != mark) continue;
                sighting.accept(place);
                sights.add("In sight: " + s.label(mark) + ".");
            }
        }
        return List.copyOf(sights);
    }

    public void leftOptionalSite(String actorId) {
        spend(actorId, Activity.DELVE, true, List.of());
    }

    public enum Activity { TRAVEL, DELVE, CAMP }
    public enum CampStage { NONE, FIRST_WATCH, SECOND_WATCH }

    /** A warning from the road can come due in the first watch of a night. */
    public void wonFight() {
        var t = travel();
        var entry = t.clearing().orElseThrow();
        if (engine.combat().isActive() || t.ending().isPresent()) {
            throw new IllegalStateException("Only survivors of a finished fight can leave the clearing.");
        }
        append(new Event.ClearingLeft(Instant.now(), entry.actorId()));
        switch (entry.camp()) {
            case NONE -> { }
            case FIRST_WATCH -> spend(entry.actorId(), Activity.CAMP, false, List.of());
            case SECOND_WATCH -> finishCamp(entry.actorId(), t.hex(t.walk().at()), List.of());
        }
    }

    /** A meeting or the bell can share dawn. Only the events need a description.
     * Recovery is always the same line, including after surviving a night attack. */
    private void finishCamp(String actor, Hex hex, List<String> facts) {
        append(new Event.Camped(Instant.now(), actor, hex));
        if (!facts.isEmpty()) observations.accept(new Observation(Activity.CAMP, facts, Delivery.NARRATE));
        observations.accept(new Observation(Activity.CAMP,
                List.of("Your night in camp restores your strength."), Delivery.WATCH_LINE));
    }

    private void spend(String actor, Activity activity, boolean check, List<String> sights) {
        var t = travel();
        int at = t.walk().at();
        int from = activity == Activity.TRAVEL ? t.origin() : at;
        var hex = t.hex(at);
        boolean camping = activity == Activity.CAMP;
        var facts = new ArrayList<>(sights);
        append(new Event.WatchSpent(Instant.now(), actor, t.hex(from), hex, t.watchCost(), activity));
        engine.tickClock(ClockId.WATCH);
        String deadline = engine.directives().drain();
        if (deadline != null) facts.add(deadline);

        boolean pause = false;
        Encounter hostile = null;
        if (t.warning().isPresent()) {
            var sign = t.warning().get();
            if (hex.equals(Hex.START) || turnedAway(t.walk(), sign)) {
                append(new Event.EncounterAvoided(Instant.now(), sign.encounter()));
                facts.add(camping ? "You camp clear of the trail." : "You leave the trail behind.");
            } else {
                var dice = engine.dice().roll(RollRequest.reaction(actor));
                var reaction = Encounter.Reaction.of(dice.total());
                append(new Event.ReactionRolled(Instant.now(), sign.encounter(), dice, reaction, camping));
                if (reaction == Encounter.Reaction.HOSTILE) hostile = sign.encounter();
                facts.add(sign.encounter().subject + switch (reaction) {
                    case HOSTILE -> " moves to attack.";
                    case WARY -> " watches warily and keeps its distance.";
                    case FRIENDLY -> " greets you without hostility.";
                });
                pause = true;
            }
        }
        if (check) {
            var roll = hex.equals(Hex.START) ? Optional.<RollResult>empty()
                    : Optional.of(engine.dice().roll(RollRequest.encounter(actor)));
            append(new Event.EncounterChecked(Instant.now(), hex, camping, roll));
            if (roll.isPresent() && roll.get().total() == 1) {
                var terrain = engine.state().region().orElseThrow().land().tile(hex).terrain();
                var encounter = Encounter.in(terrain);
                append(new Event.SignShown(Instant.now(), approach(t), at, encounter));
                facts.add(encounter.sign);
                pause = true;
            }
        }
        if (pause && (!t.walk().route().isEmpty() || t.walk().inspect() != null)) {
            append(new Event.OnFoot(Instant.now(), new Departed(actor, List.of(), null, false)));
        }
        if (camping && !check && hostile == null) {
            finishCamp(actor, hex, facts);
            return;
        }
        if (facts.isEmpty()) {
            observations.accept(new Observation(activity, List.of(switch (activity) {
                case TRAVEL -> "A watch passes on the road.";
                case DELVE -> "A watch has passed underground.";
                case CAMP -> "The first watch in camp passes quietly.";
            }), Delivery.WATCH_LINE));
        } else {
            observations.accept(new Observation(activity, facts, Delivery.NARRATE));
        }
        if (hostile != null) {
            var stage = !camping ? CampStage.NONE : check ? CampStage.FIRST_WATCH : CampStage.SECOND_WATCH;
            long seed = engine.state().region().orElseThrow().seed() * 7919L + at;
            var clearing = recordedClearings == null
                    ? new RoomGenerator(engine.content()).clearing(seed, hostile, camping)
                    : recordedClearings.next();
            if (!clearing.opponent().kind().equalsIgnoreCase(hostile.name())) {
                throw new IllegalStateException("The clearing does not match the encounter");
            }
            engine.enterClearing(new Event.ClearingEntered(Instant.now(), actor, clearing, stage));
        }
    }

    /** A sign on leaving a site still points along the approach to that entrance. */
    private int approach(Travel t) {
        if (t.origin() != t.walk().at()) return t.origin();
        for (var event : engine.log().events().reversed()) {
            if (event instanceof Event.OnFoot e && e.change() instanceof Arrived a
                    && a.cell() != t.walk().at()) return a.cell();
        }
        return t.walk().at();
    }

    /** Compare net headings across the warning, so a zigzag around one rock cannot dodge a meeting. */
    private static boolean turnedAway(State s, Event.SignShown sign) {
        var land = s.land();
        int dx = land.x(sign.cell()) - land.x(sign.fromCell());
        int dz = land.z(sign.cell()) - land.z(sign.fromCell());
        return dx * (land.x(s.at()) - land.x(sign.cell()))
                + dz * (land.z(s.at()) - land.z(sign.cell())) < 0;
    }

    public void announce(String text) {
        say(NarrationSegment.narrator(text));
    }

    private void say(NarrationSegment segment) {
        append(Event.narration(segment.speakerId(), segment.text()));
        output.accept(segment);
    }

    public void narrate(Observation observation, Consumer<NarrationSegment> sink) {
        if (!observation.needsProse() || narrator == null) {
            observation.facts().forEach(text -> sink.accept(NarrationSegment.narrator(text)));
        } else {
            narrator.narrate(observation, sink);
        }
    }
}
