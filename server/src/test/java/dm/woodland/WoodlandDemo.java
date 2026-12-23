package dm.woodland;

import dm.wire.Json;
import io.javalin.Javalin;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/** Dev-only loopback server and matching Godot scene. No campaign, model keys or live game port. */
public final class WoodlandDemo {
    public static void main(String[] args) throws Exception {
        boolean vale=Boolean.getBoolean("emberdelve.vale");
        boolean region=Boolean.getBoolean("emberdelve.region");
        var directory=Files.createDirectories(Path.of(region?"sessions/region":vale?"sessions/vale":"sessions/woodland"));
        var log=directory.resolve(UUID.randomUUID()+".jsonl");
        try (var journey=new Journey(log)) {
            if (region) journey.startRegion(6,96);
            else if (vale) journey.startVale(6,96,ValeWalk.Stretch.RIDGE);
            else journey.start(7,96);
            var server=Javalin.create();
            server.ws("/ws",ws->{
                ws.onConnect(ctx->{
                    // The child window owns this loopback server's lifetime, including time spent looking at M.
                    ctx.session.setIdleTimeout(Duration.ZERO);
                    ctx.send(Json.MAPPER.writeValueAsString(
                            Map.of("type","woodland","data",journey.initial())));
                    System.out.println("Godot connected to "+(region?"the region":vale?"The Drowned Vale":"The Borrowed Light"));
                });
                ws.onMessage(ctx->{
                    try {
                        var request=Json.MAPPER.readValue(ctx.message(),Journey.Request.class);
                        Object response;
                        synchronized (journey) { response=journey.act(request); }
                        ctx.send(Json.MAPPER.writeValueAsString(Map.of("type","woodland","data",response)));
                    } catch (Exception e) {
                        e.printStackTrace();
                        ctx.send(Json.MAPPER.writeValueAsString(Map.of("type","error","message",e.toString())));
                    }
                });
            });
            server.start("127.0.0.1",0);
            try {
                var mac="/Applications/Godot.app/Contents/MacOS/Godot";
                var binary=System.getenv().getOrDefault("GODOT",Files.isExecutable(Path.of(mac)) ? mac : "godot");
                var cmd=new ArrayList<>(List.of(binary,"--path","../godot","dev/woodland/woodland.tscn"));
                cmd.addAll(List.of(args));
                if (vale && cmd.contains("--exercise")) cmd.add("--vale");
                if (region && cmd.contains("--exercise")) cmd.add("--region");
                var builder=new ProcessBuilder(cmd).inheritIO();
                builder.environment().put("EMBERDELVE_SERVER","http://127.0.0.1:"+server.port());
                System.out.println("Prototype log: "+log);
                var process=builder.start();
                Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
                if (process.waitFor()!=0) throw new IllegalStateException("Godot exited with "+process.exitValue());
            } finally {
                server.stop();
            }
            var replay=Journey.replay(log);
            if (!journey.state().matches(replay)) throw new IllegalStateException("Prototype replay differed");
            System.out.printf("Replayed %d steps at %d, time %d, read %s%n",
                    replay.steps(),replay.at(),replay.spent(),replay.read());
        }
    }
}
