package dm;

import dm.model.Event;
import dm.model.NarrationSegment;
import dm.replay.ReplayRunner;
import dm.state.SessionWriter;
import dm.wire.Json;
import dm.wire.ServerMessage;
import dm.woodland.RegionHarness;
import dm.woodland.Walk;
import dm.woodland.WoodlandDemo;
import io.javalin.Javalin;
import io.javalin.websocket.WsContext;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** One local road fight. Use the combat socket's normal dispatcher, then the survey trial's view. */
public final class ClearingDemo {
    public static void main(String[] args) throws Exception {
        try (var writer = SessionWriter.open(Path.of("sessions"))) {
            var options = new ArrayList<>(List.of(args));
            var engine = RegionHarness.clearing(writer, options.remove("--camp"));
            var server = Javalin.create();
            var client = new AtomicReference<WsContext>();
            var combat = new WsHandler(engine, null, true, false, frame -> send(client.get(), frame));
            server.ws("/ws", ws -> {
                ws.onConnect(ctx -> {
                    if (!client.compareAndSet(null, ctx)) {
                        ctx.closeSession(4001, "Another client is already at this table.");
                        return;
                    }
                    ctx.session.setIdleTimeout(Duration.ZERO);
                    send(ctx, new ServerMessage.Hello(true, false, false));
                    if (engine.combat().isActive()) {
                        send(ctx, new ServerMessage.Scene(engine.scene()));
                        engine.log().events().reversed().stream().filter(Event.NarrationLogged.class::isInstance)
                                .map(Event.NarrationLogged.class::cast).findFirst()
                                .ifPresent(line -> send(ctx, new ServerMessage.Narration(
                                        new NarrationSegment(line.speakerId(), line.text()))));
                    } else survey(ctx, RegionHarness.afterFight(engine));
                });
                ws.onClose(ctx -> client.updateAndGet(c ->
                        c != null && c.sessionId().equals(ctx.sessionId()) ? null : c));
                ws.onMessage(ctx -> {
                    try {
                        var message = Json.MAPPER.readTree(ctx.message());
                        if (engine.combat().isActive()) {
                            if (message.has("action")) throw new IllegalArgumentException("Finish the fight first.");
                            combat.handleMessage(message);
                        } else if (message.has("action")) {
                            var request = Json.MAPPER.treeToValue(message, Walk.Request.class);
                            survey(ctx, switch (request.action()) {
                                case "return" -> RegionHarness.afterFight(engine);
                                default -> engine.road().act(request);
                            });
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                        send(ctx, new ServerMessage.Error(e.toString()));
                    }
                });
            });
            WoodlandDemo.play(server, "dev/clearing/clearing.tscn", options, writer.path());
            var replay = ReplayRunner.replay(writer.path());
            if (!replay.matched()) throw new IllegalStateException(replay.firstDivergence());
            System.out.printf("Clearing replay matched %d events%n", replay.compared());
        }
    }

    private static void survey(WsContext ctx, Object data) {
        send(ctx, Map.of("type", "woodland", "data", data));
    }

    private static void send(WsContext ctx, Object frame) {
        if (ctx != null) ctx.send(Json.MAPPER.valueToTree(frame).toString());
    }
}
