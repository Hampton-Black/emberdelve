package dm;

import dm.content.ContentLoader;
import dm.engine.DiceRoller;
import dm.engine.GameEngine;
import dm.engine.RandomDiceRoller;
import dm.engine.ScriptedDiceRoller;
import dm.generate.Dressing;
import dm.generate.SiteDresser;
import dm.replay.ReplayRunner;
import dm.state.EventLog;
import dm.state.SessionWriter;
import dm.woodland.WoodlandDemo;
import io.javalin.Javalin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** The normal socket, title and game. The exercise stages a single hostile meeting. */
public final class ExpeditionDemo {
    /** Exercise the actual entrance with a fixed room-pass delay and no provider or keys. */
    static Expedition.RoomPass delayed(long millis) {
        return (layout, premise) -> {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new SiteDresser.DressFailed("interrupted exercise");
            }
            var rooms = new LinkedHashMap<String, Dressing>();
            layout.rooms().forEach(r -> rooms.put(r.roomId(), new Dressing(r.roomId(), "", "", Map.of())));
            return new SiteDresser.DressedSite(premise, rooms);
        };
    }

    static DiceRoller ambush() {
        var road = new ScriptedDiceRoller(1, 1, 1, 6, 6, 6, 6, 6);
        var high = new ScriptedDiceRoller(20);
        var low = new ScriptedDiceRoller(1);
        return request -> switch (request.purpose()) {
            case ENCOUNTER, REACTION -> road.roll(request);
            case INITIATIVE -> ("rogue".equals(request.actorId()) ? high : low).roll(request);
            default -> high.roll(request);
        };
    }

    public static void main(String[] args) throws Exception {
        var options = new ArrayList<>(List.of(args));
        boolean exercise = options.contains("--exercise");
        try (var writer = SessionWriter.open(Path.of("sessions"))) {
            var engine = new GameEngine(new ContentLoader(), new EventLog(writer),
                    exercise ? ambush() : new RandomDiceRoller());
            var seeds = new AtomicLong(1);
            var delay = options.stream().filter(s -> s.startsWith("--dress-ms="))
                    .mapToLong(s -> Long.parseLong(s.substring("--dress-ms=".length()))).findFirst();
            var dresser = exercise && delay.isPresent() ? delayed(delay.getAsLong()) : null;
            var game = new Expedition(seeds::getAndIncrement, dresser, "none", "none");
            var socket = new WsHandler(engine, null, exercise, false, null, null, game);
            if (exercise && options.remove("--at-door")) engine.road().onSighting(ignored -> {});
            var server = Javalin.create();
            server.ws("/ws", ws -> socket.register(ws, false));
            options.addFirst("--");
            WoodlandDemo.play(server, exercise ? "dev/expedition.tscn" : "chrome/chrome.tscn",
                    options, writer.path());
            if (!exercise && Files.size(writer.path()) == 0) return; // Closed at hero selection.
            var replay = ReplayRunner.replay(writer.path());
            if (!replay.matched()) throw new IllegalStateException(replay.firstDivergence());
            System.out.println("Expedition replay identical: " + replay.compared() + " events");
        }
    }
}
