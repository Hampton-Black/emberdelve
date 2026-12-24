package dm;

import dm.engine.GameEngine;
import dm.engine.Site;
import dm.generate.SiteDresser;
import dm.generate.SiteDressing;
import dm.model.Event;
import dm.model.PartyMember;
import dm.region.Region;
import dm.region.RegionGenerator;
import dm.wire.ServerMessage;

import java.time.Instant;
import java.util.function.LongSupplier;

/** Inputs to a fresh expedition. All progress, including the current board, lives in the log. */
record Expedition(LongSupplier seeds, SiteDresser dresser, String toolModel, String proseModel) {
    void begin(GameEngine engine, String pregen) {
        engine.usePregen(pregen.isBlank() ? "fighter" : pregen);
        var region = new RegionGenerator(engine.content()).generate(seeds.getAsLong());
        engine.log().append(new Event.SessionStarted(Instant.now(), Event.SCHEMA_VERSION,
                region.seed(), toolModel, proseModel));
        engine.road().start(region, 96);
    }

    void enter(GameEngine engine, String actor, Region.Place place) {
        var state = engine.state();
        var travel = state.travel().orElseThrow();
        // Reject a stale or forged request before making any dress calls.
        if (!travel.atEntrance(place) || !state.party().contains(new PartyMember(actor))) {
            throw new IllegalArgumentException("The party cannot enter this site here.");
        }
        var region = state.region().orElseThrow();
        var surveyed = region.site(place);
        var rooms = surveyed.toRooms();
        if (dresser == null) {
            engine.enterFromRoad(actor, place, Site.undressed(rooms));
            return;
        }
        var premise = switch (place) {
            case DROWNED_ABBEY -> region.lore().abbey();
            case ABANDONED_MINE, ANCIENT_PRISON -> new SiteDressing(place.title,
                    region.lore().premises().stream().filter(p -> p.place() == place)
                            .findFirst().orElseThrow().objective(), "");
        };
        var words = dresser.dress(surveyed::rooms, premise);
        engine.enterFromRoad(actor, place, Site.dressed(rooms, words.site(), words.rooms()));
    }

    static ServerMessage.RegionOver report(GameEngine engine) {
        var state = engine.state();
        var t = state.travel().orElseThrow();
        return new ServerMessage.RegionOver(t.ending().orElseThrow(),
                t.completed().stream().sorted().map(p -> p.title).toList(), state.loot(), t.watches());
    }
}
