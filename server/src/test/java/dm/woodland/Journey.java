package dm.woodland;

import dm.model.PartyMember;
import dm.content.ContentLoader;
import dm.region.RegionGenerator;
import dm.wire.Json;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Isolated prototype log. The first line contains the actual terrain, never a recipe for replay. */
final class Journey extends Walk implements AutoCloseable {
    private final BufferedWriter writer;
    private State state;

    Journey(Path log) throws IOException {
        writer=Files.newBufferedWriter(log, StandardOpenOption.CREATE_NEW);
    }
    public void close() throws IOException { writer.close(); }
    State state() { return state; }

    static State replay(Path file) throws IOException {
        State s=null;
        try (var reader=Files.newBufferedReader(file)) {
            for (String line;(line=reader.readLine())!=null;)
                s=fold(s,Json.MAPPER.readValue(line,Change.class));
        }
        return s;
    }

    @Override void emit(Change c) {
        try {
            var next = fold(state, c);
            writer.write(Json.MAPPER.writerFor(Change.class).writeValueAsString(c));
            writer.newLine();
            writer.flush();
            state = next;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void start(int seed,int width) {
        emit(new Started(1,Woodland.generate(seed,width),List.of(new PartyMember("knight"))));
    }

    void startVale(int seed,int width,ValeWalk.Stretch stretch) {
        var region=new RegionGenerator(new ContentLoader()).generate(seed);
        startVale(ValeTerrain.build(region,width,stretch));
    }

    void startVale(Woodland land) {
        emit(new Started(versionOf(land),land,List.of(new PartyMember("knight"))));
    }

    void startRegion(int seed,int width) {
        startVale(RegionTerrain.build(new RegionGenerator(new ContentLoader()).generate(seed),width));
    }

    @Override Object act(Request r) {
        if (!r.action().equals("reset")) return super.act(r);
        var s=state();
        if (s.land().region()!=null) startRegion(r.seed(),r.width());
        else if (s.land().vale()==null) start(r.seed(),r.width());
        else startVale(r.seed(),r.width(),r.place()==null || r.place().isEmpty()
                ? s.land().vale().stretch() : ValeWalk.Stretch.valueOf(r.place()));
        return initial();
    }
}
