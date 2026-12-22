package dm.woodland;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import dm.model.PartyMember;
import dm.wire.Json;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static dm.woodland.Woodland.Place;
import static dm.woodland.Woodland.Place.*;

/** Isolated prototype log. The first line contains the actual terrain, never a recipe for replay. */
final class Journey implements AutoCloseable {
    @JsonTypeInfo(use=JsonTypeInfo.Id.NAME)
    @JsonSubTypes({@JsonSubTypes.Type(Started.class), @JsonSubTypes.Type(Departed.class),
            @JsonSubTypes.Type(Arrived.class), @JsonSubTypes.Type(Inspected.class),
            @JsonSubTypes.Type(WaypointSet.class)})
    sealed interface Change permits Started, Departed, Arrived, Inspected, WaypointSet {}
    record Started(int version, Woodland land, List<PartyMember> party) implements Change {}
    record Departed(String actorId, List<Integer> route, Place inspect) implements Change {}
    record Arrived(String actorId, int cell, int cost, boolean pause) implements Change {}
    record Inspected(String actorId, Place place, int cost) implements Change {}
    record WaypointSet(String actorId, int cell) implements Change {} // -1 clears the mark.

    record State(Woodland land, List<PartyMember> party, int at, int spent, BitSet known,
                 BitSet visible, Set<Place> found, Set<Place> read, List<Integer> route, Place inspect,
                 int waypoint) {}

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

    private void emit(Change c) throws IOException {
        var next=fold(state,c);
        writer.write(Json.MAPPER.writerFor(Change.class).writeValueAsString(c));
        writer.newLine();
        writer.flush();
        state=next;
    }

    private static State fold(State s,Change event) {
        return switch (event) {
            case Started(int version, var land, var party) -> {
                if (version!=1) throw new IllegalArgumentException("Unknown woodland log");
                yield observe(land,party,land.start(),0,new BitSet(),Set.of(),Set.of(),List.of(),null,-1);
            }
            case WaypointSet w -> new State(s.land,s.party,s.at,s.spent,s.known,s.visible,
                    s.found,s.read,s.route,s.inspect,w.cell);
            case Departed d -> new State(s.land,s.party,s.at,s.spent,s.known,s.visible,
                    s.found,s.read,d.route,d.inspect,s.waypoint);
            case Arrived a -> observe(s.land,s.party,a.cell,s.spent+a.cost,s.known,s.found,s.read,
                    a.pause ? List.of() : s.route.subList(1,s.route.size()),a.pause ? null : s.inspect,s.waypoint);
            case Inspected i -> {
                var read=EnumSet.noneOf(Place.class);
                read.addAll(s.read);
                read.add(i.place);
                yield new State(s.land,s.party,s.at,s.spent+i.cost,s.known,s.visible,
                        s.found,Set.copyOf(read),List.of(),null,s.waypoint);
            }
        };
    }

    private static State observe(Woodland land, List<PartyMember> party, int at, int spent,
                                 BitSet known, Set<Place> found, Set<Place> read,
                                 List<Integer> route, Place inspect, int waypoint) {
        var visible=Trails.visible(land,at);
        var explored=(BitSet)known.clone();
        explored.or(visible);
        var discoveries=EnumSet.noneOf(Place.class);
        discoveries.addAll(found);
        for (var p:Place.values()) {
            int cell=land.places().get(p);
            boolean seen=switch (p) {
                case TOWER -> land.distance(at,cell)<=34 && Trails.sight(land,at,cell,590);
                case CAVE -> land.distance(at,cell)<=4 && visible.get(cell);
                case FORD -> land.distance(at,cell)<=6 && visible.get(cell);
                default -> visible.get(cell);
            };
            if (seen) discoveries.add(p);
        }
        // Seeing water from above doesn't disclose the ford.
        if (!discoveries.contains(FORD)) {
            for (int i=explored.nextSetBit(0);i>=0;i=explored.nextSetBit(i+1))
                if (land.ground().charAt(i)=='f') explored.clear(i);
        }
        return new State(land,party,at,spent,explored,visible,Set.copyOf(discoveries),read,route,inspect,waypoint);
    }

    void start(int seed,int width) throws IOException {
        emit(new Started(1,Woodland.generate(seed,width),List.of(new PartyMember("knight"))));
    }

    record Request(String action,String actorId,int cell,String place,int seed,int width,int id) {}
    record Preview(int id,List<Integer> route,int cost,String label) {}
    record View(int at, int spent, int[] known, int[] visible, Map<Place,Integer> markers,
                List<Integer> route, String cue, String note, Set<Place> read, List<Integer> stones,
                int waypoint, boolean waypointNearby, int reachedWaypoint) {}

    private View view(String cue,String note) {
        return view(cue,note,-1);
    }

    private View view(String cue,String note,int reachedWaypoint) {
        var s=state;
        Map<Place,Integer> markers=new EnumMap<>(Place.class);
        for (var p:s.found) markers.put(p,s.land.places().get(p));
        var stones = new ArrayList<Integer>();
        if (s.found.contains(FORD)) {
            for (int i=0;i<s.land.ground().length();i++)
                if (s.land.ground().charAt(i)=='f') stones.add(i);
        }
        boolean nearby=s.waypoint>=0 && s.visible.get(s.waypoint) && s.land.distance(s.at,s.waypoint)<=6;
        return new View(s.at,s.spent,s.known.stream().toArray(),s.visible.stream().toArray(),
                markers,s.route,cue,note,s.read,stones,s.waypoint,nearby,reachedWaypoint);
    }

    private static String description(Place p, Set<Place> read) {
        var text=p.text;
        if (read.contains(POST) && read.contains(LAMP) && (p==POST || p==LAMP))
            text+=" The wool on the hook and the wool on the trees share a silver thread.";
        if (read.contains(BRIDGE) && read.contains(FORD) && (p==BRIDGE || p==FORD))
            text+=" The smallest prints match the shoe below the bridge.";
        if (read.contains(LAMP) && read.contains(CAMP) && (p==LAMP || p==CAMP))
            text+=" The keeper cut the trail markers from this very coil.";
        return text;
    }

    private View afterStep(String actor, String cue) throws IOException {
        var p=state.route.isEmpty() ? state.inspect : null;
        String note="";
        if (p!=null) {
            emit(new Inspected(actor,p,state.read.contains(p) ? 0 : 6));
            cue=p.title;
            note=description(p,state.read);
        }
        int mark=state.waypoint;
        if (mark>=0 && state.visible.get(mark) && Trails.atWaypoint(state.land,state.at,mark,state.known)) {
            emit(new WaypointSet(actor,-1));
            return view(cue,note,mark);
        }
        return view(cue,note);
    }

    Object act(Request r) throws IOException {
        var s=state;
        var actor=r.actorId;
        if (s.party.stream().noneMatch(member->member.entityId().equals(actor)))
            throw new IllegalArgumentException("Unknown party member");
        return switch (r.action) {
            case "reset" -> {
                start(r.seed,r.width);
                yield initial();
            }
            case "waypoint" -> {
                // The shape of the hex is public. Checking walkability here would reveal terrain.
                if (r.cell!=-1 && !s.land.contains(r.cell))
                    throw new IllegalArgumentException("Outside the map");
                emit(new WaypointSet(actor,r.cell));
                yield r.cell==s.at ? afterStep(actor,"") : view("","");
            }
            case "stop" -> {
                emit(new Departed(actor,List.of(),null));
                yield view("Walk stopped","");
            }
            case "advance" -> {
                if (s.route.isEmpty() || r.cell!=s.route.getFirst()) yield view("","");
                int next=s.route.getFirst();
                var arrival=new Arrived(actor,next,s.land.cost(next),false);
                var found=fold(s,arrival).found;
                var fresh=EnumSet.noneOf(Place.class);
                fresh.addAll(found);
                fresh.removeAll(s.found);
                boolean pause=fresh.contains(CAVE) || fresh.contains(BRIDGE);
                emit(pause ? new Arrived(actor,next,arrival.cost,true) : arrival);
                var names=fresh.stream().map(p->p.title).toList();
                yield afterStep(actor,(pause ? "Stopped · " : "")+String.join(" · ",names));
            }
            case "preview","walk" -> {
                var p=r.place==null || r.place.isEmpty() ? null : Place.valueOf(r.place);
                if (p!=null && !s.found.contains(p)) throw new IllegalArgumentException("Unknown landmark");
                int goal=p==null ? r.cell : s.land.places().get(p);
                var path=Trails.route(s.land,s.at,goal,s.known);
                boolean reached=goal==s.at || !path.isEmpty();
                if (p!=null && !path.isEmpty()) path=path.subList(0,path.size()-1);
                String title=!reached ? "No known route" : p==null ? "Walk" : "Inspect · "+p.title;
                if (r.action.equals("preview")) {
                    int inspection = reached && p!=null && !s.read.contains(p) ? 6 : 0;
                    yield new Preview(r.id,path,inspection+path.stream().mapToInt(s.land::cost).sum(),title);
                }
                if (!reached) yield view(title,"");
                emit(new Departed(actor,List.copyOf(path),p));
                yield path.isEmpty() ? afterStep(actor,"") : view("","");
            }
            default -> throw new IllegalArgumentException("Unknown action");
        };
    }

    Map<String,Object> initial() {
        // Send the surface, never the answer key. The ford looks like the rest
        // of the river until its stepping stones arrive as a discovered marker.
        var m=state.land;
        int[] surface=m.heights().clone();
        for (int i=0;i<surface.length;i++) if (m.ground().charAt(i)=='f') surface[i]=-22;
        var land=Map.of("width",m.width(),"rows",m.rows(),"seed",m.seed(),
                "ground",m.ground().replace('f','w').replace('#','g'),"heights",surface);
        return Map.of("land",land,"party",state.party,
                "view",view("The Borrowed Light","At dusk the keeper’s post stands empty. Find the crossing. Look for a blue light in the pines."));
    }
}
