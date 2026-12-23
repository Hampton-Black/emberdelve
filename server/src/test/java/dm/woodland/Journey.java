package dm.woodland;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import dm.model.PartyMember;
import dm.content.ContentLoader;
import dm.region.RegionGenerator;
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
    record Departed(String actorId, List<Integer> route, Place inspect, boolean following) implements Change {}
    record Arrived(String actorId, int cell, int cost, boolean pause) implements Change {}
    record Inspected(String actorId, Place place, int cost) implements Change {}
    record WaypointSet(String actorId, int cell) implements Change {} // -1 clears the mark.

    record State(Woodland land, List<PartyMember> party, int at, int spent, BitSet known,
                 BitSet visible, Set<Place> found, Set<Place> read, List<Integer> route, Place inspect,
                 int waypoint, int steps, boolean following,Set<Integer> passage) {
        BitSet paths() { return land.region()==null ? known : land.region().paths(this); }
        boolean matches(State other) {
            // The terrain contains a primitive height array. Compare its contents on replay.
            return Json.MAPPER.valueToTree(land).equals(Json.MAPPER.valueToTree(other.land))
                    && equals(new State(land,other.party,other.at,other.spent,other.known,other.visible,
                        other.found,other.read,other.route,other.inspect,other.waypoint,other.steps,other.following,other.passage));
        }
    }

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
                if (version!=(land.region()!=null?3:land.vale()==null?1:2)) throw new IllegalArgumentException("Unknown woodland log");
                yield observe(land,party,land.start(),0,new BitSet(),Set.of(),Set.of(),List.of(),null,-1,0,false,Set.of());
            }
            case WaypointSet w -> new State(s.land,s.party,s.at,s.spent,s.known,s.visible,
                    s.found,s.read,s.route,s.inspect,w.cell,s.steps,s.following,s.passage);
            case Departed d -> new State(s.land,s.party,s.at,s.spent,s.known,s.visible,
                    s.found,s.read,d.route,d.inspect,s.waypoint,s.steps,d.following,s.passage);
            case Arrived a -> observe(s.land,s.party,a.cell,s.spent+a.cost,s.known,s.found,s.read,
                    a.pause ? List.of() : s.route.subList(1,s.route.size()),a.pause ? null : s.inspect,s.waypoint,
                    s.steps+1,s.following && !a.pause && s.route.size()>1,s.passage);
            case Inspected i -> {
                var read=EnumSet.noneOf(Place.class);
                read.addAll(s.read);
                read.add(i.place);
                yield new State(s.land,s.party,s.at,s.spent+i.cost,s.known,s.visible,
                        s.found,Set.copyOf(read),List.of(),null,s.waypoint,s.steps,false,s.passage);
            }
        };
    }

    private static State observe(Woodland land, List<PartyMember> party, int at, int spent,
                                 BitSet known, Set<Place> found, Set<Place> read,
                                 List<Integer> route, Place inspect, int waypoint,int steps,boolean following,Set<Integer> passage) {
        var visible=Trails.visible(land,at);
        var explored=(BitSet)known.clone();
        explored.or(visible);
        var discoveries=EnumSet.noneOf(Place.class);
        discoveries.addAll(found);
        for (var p:land.places().keySet()) {
            int cell=land.places().get(p);
            boolean seen=switch (p) {
                case TOWER -> land.distance(at,cell)<=(land.vale()==null ? 34 : 48) && Trails.sight(land,at,cell,590);
                case CAVE -> land.distance(at,cell)<=4 && visible.get(cell);
                case FORD -> land.distance(at,cell)<=6 && visible.get(cell);
                case CREST -> land.distance(at,cell)<=7 && visible.get(cell);
                case SHORE -> visible.get(cell) || land.atCrest(at) && Trails.sight(land,at,cell,180);
                case ABBEY,DAM -> visible.get(cell) || land.region()!=null && land.atCrest(at)
                        && land.region().skyline()==p && Trails.sight(land,at,cell,p==ABBEY?1100:420);
                case BRIDGE,SPAN -> visible.get(cell) && (land.vale()==null && land.region()==null || land.distance(at,cell)<=10);
                case LAMP,TRAIL,CAMP -> visible.get(cell) && (land.vale()==null && land.region()==null || land.distance(at,cell)<=12);
                default -> visible.get(cell);
            };
            if (seen) discoveries.add(p);
        }
        // Seeing water from above doesn't disclose the ford.
        if (land.region()!=null) {
            var uncovered=new HashSet<>(passage);
            for (int i:land.region().cut()) {
                if (land.distance(at,i)<=2 && visible.get(i) && Trails.closeApproach(land,at,i)) uncovered.add(i);
            }
            passage=Set.copyOf(uncovered);
        } else for (int i=explored.nextSetBit(0);i>=0;i=explored.nextSetBit(i+1)) {
            char ground=land.ground().charAt(i);
            if (ground=='f' && !discoveries.contains(FORD) || ground=='=' && !discoveries.contains(SPAN))
                explored.clear(i);
        }
        return new State(land,party,at,spent,explored,visible,Set.copyOf(discoveries),read,route,inspect,
                waypoint,steps,following,passage);
    }

    void start(int seed,int width) throws IOException {
        emit(new Started(1,Woodland.generate(seed,width),List.of(new PartyMember("knight"))));
    }

    void startVale(int seed,int width,ValeWalk.Stretch stretch) throws IOException {
        var region=new RegionGenerator(new ContentLoader()).generate(seed);
        startVale(ValeTerrain.build(region,width,stretch));
    }

    void startVale(Woodland land) throws IOException {
        emit(new Started(land.region()==null?2:3,land,List.of(new PartyMember("knight"))));
    }

    void startRegion(int seed,int width) throws IOException {
        startVale(RegionTerrain.build(new RegionGenerator(new ContentLoader()).generate(seed),width));
    }

    record Request(String action,String actorId,int cell,String place,int seed,int width,int id) {}
    record Preview(int id,List<Integer> route,int cost,String label) {}
    record View(int at, int spent, int[] known, int[] visible, Map<Place,Integer> markers,
                List<Integer> route, String cue, String note, Set<Place> read, List<Integer> stones, List<Integer> planks,
                int waypoint, boolean waypointNearby, int reachedWaypoint, Map<Place,String> labels,
                Set<Place> nearby, boolean atCrest, boolean following, int steps,Set<Integer> passage,
                int[] explored) {}

    // Send the explored surface as sorted, half-open runs, including water either side of a ford.
    private static int[] runs(BitSet cells) {
        var bounds=new java.util.ArrayList<Integer>();
        for (int i=cells.nextSetBit(0);i>=0;i=cells.nextSetBit(i)) {
            bounds.add(i);
            i=cells.nextClearBit(i);
            bounds.add(i);
        }
        return bounds.stream().mapToInt(Integer::intValue).toArray();
    }

    private View view(String cue,String note) {
        return view(cue,note,-1);
    }

    private View view(String cue,String note,int reachedWaypoint) {
        var s=state;
        Map<Place,Integer> markers=new EnumMap<>(Place.class);
        Map<Place,String> labels=new EnumMap<>(Place.class);
        var close=EnumSet.noneOf(Place.class);
        for (var p:s.found) {
            int cell=s.land.places().get(p);
            markers.put(p,cell);
            labels.put(p,p.title);
            if (s.land.distance(cell,s.at)<=15 && s.visible.get(cell)) close.add(p);
        }
        var stones = new ArrayList<Integer>();
        var planks = new ArrayList<Integer>();
        // The surface remembers water uniformly. Gaps in the explored mask would betray a crossing.
        var surface=(BitSet)s.known.clone();
        var atlas=s.land.region();
        if (atlas!=null) {
            if (s.found.contains(FORD)) stones.addAll(atlas.stones());
            if (s.found.contains(SPAN)) planks.addAll(atlas.span());
        } else for (int i=0;i<s.land.ground().length();i++) {
            switch (s.land.ground().charAt(i)) {
                case 'w' -> { if (s.land.vale()!=null) surface.clear(i); }
                case 'f' -> { if (s.found.contains(FORD)) stones.add(i); }
                case '=' -> { if (s.found.contains(SPAN)) planks.add(i); }
            }
        }
        boolean nearby=s.waypoint>=0 && s.visible.get(s.waypoint) && s.land.distance(s.at,s.waypoint)<=6;
        return new View(s.at,s.spent,atlas==null?surface.stream().toArray():new int[0],s.visible.stream().toArray(),
                markers,s.route,cue,note,s.read,stones,planks,s.waypoint,nearby,reachedWaypoint,labels,close,
                s.land.atCrest(s.at),s.following,s.steps,s.passage,atlas==null?new int[0]:runs(surface));
    }

    private String description(Place p) {
        var read=state.read;
        var text=p.text;
        if (state.land.region()!=null && p==FORK) text=switch(state.land.region().cue()) {
            case SURVEY -> "The carving shows a pilgrim route by the dam and another road over the hills.";
            case SIGNPOST -> "One arrow bears a bell. A second points to the sluices, where the ridge trail begins.";
            case MILESTONES -> "Half-buried milestones lead along the shore. A pilgrim's bell is cut into every stone.";
        };
        if (p==TOWER && (state.land.vale()!=null || state.land.region()!=null) && !state.found.contains(BRIDGE))
            text="Blue thread marks a page in the log. The last entry reads, “Carry the light downstream.”";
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
            emit(new Inspected(actor,p,state.read.contains(p) || p==CREST ? 0 : 6));
            cue=p.title;
            note=description(p);
        }
        int mark=state.waypoint;
        if (mark>=0 && state.visible.get(mark) && Trails.atWaypoint(state.land,state.at,mark,state.paths())) {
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
                if (s.land.region()!=null) startRegion(r.seed,r.width);
                else if (s.land.vale()==null) start(r.seed,r.width);
                else startVale(r.seed,r.width,r.place==null || r.place.isEmpty()
                        ? s.land.vale().stretch() : ValeWalk.Stretch.valueOf(r.place));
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
                emit(new Departed(actor,List.of(),null,false));
                yield view("Walk stopped","");
            }
            case "advance" -> {
                if (s.route.isEmpty() || r.cell!=s.route.getFirst()) yield view("","");
                int next=s.route.getFirst();
                if (s.following && !Trails.legalStep(s.land,s.at,next)) {
                    emit(new Departed(actor,List.of(),null,false));
                    yield view("Stopped · The old road ends here","");
                }
                var arrival=new Arrived(actor,next,s.land.cost(next),false);
                var observed=fold(s,arrival);
                var fresh=EnumSet.noneOf(Place.class);
                fresh.addAll(observed.found);
                fresh.removeAll(s.found);
                var atlas=s.land.region();
                boolean fork=s.following && s.route.size()==1 && (atlas!=null ? atlas.junction(s.land,next)
                        : Objects.equals(s.land.places().get(FORK),next));
                boolean drowned=atlas!=null && s.following && s.route.size()>1 && atlas.knownBlock(observed,s.route.get(1));
                boolean pause=fresh.contains(CAVE) || fresh.contains(BRIDGE) || fork || drowned;
                emit(pause ? new Arrived(actor,next,arrival.cost,true) : arrival);
                var names=fresh.stream().map(p->p.title).toList();
                if (fork) yield afterStep(actor,"Crossroads · Shift-click a branch to continue");
                if (drowned) yield afterStep(actor,"Stopped · The old road disappears under water");
                if (atlas!=null && atlas.edge(next)) yield afterStep(actor,"The road continues beyond the Vale");
                yield afterStep(actor,(pause ? "Stopped · " : "")+String.join(" · ",names));
            }
            case "followPreview","follow" -> {
                if (s.land.region()!=null) {
                    var plan=s.land.region().plan(s,r.place,r.cell);
                    if (r.action.equals("followPreview")) yield new Preview(r.id,plan.cells(),plan.cost(),plan.label());
                    if (plan.cells().isEmpty()) yield view(plan.label(),"");
                    emit(new Departed(actor,plan.cells(),null,true));
                    yield view("","");
                }
                if (s.land.vale()==null) throw new IllegalArgumentException("No survey here");
                var course=s.land.vale().follow(s,r.cell);
                String label=course.isEmpty() ? "Point along a charted road"
                        : Objects.equals(s.land.places().get(FORK),course.getLast())
                            ? "Follow to crossroads" : "Follow road";
                if (r.action.equals("followPreview")) {
                    int cost=course.stream().mapToInt(i->s.land.ground().charAt(i)=='w'?2:s.land.cost(i)).sum();
                    yield new Preview(r.id,course,cost,label);
                }
                if (course.isEmpty()) yield view(label,"");
                emit(new Departed(actor,course,null,true));
                yield view("","");
            }
            case "preview","walk" -> {
                var p=r.place==null || r.place.isEmpty() ? null : Place.valueOf(r.place);
                if (p!=null && !s.found.contains(p)) throw new IllegalArgumentException("Unknown landmark");
                int goal=p==null ? r.cell : s.land.places().get(p);
                var path=Trails.route(s.land,s.at,goal,s.paths());
                boolean reached=goal==s.at || !path.isEmpty();
                if (p!=null && !path.isEmpty()) path=path.subList(0,path.size()-1);
                String title=!reached ? "No known route" : p==null ? "Walk" : "Inspect · "+p.title;
                if (r.action.equals("preview")) {
                    int inspection = reached && p!=null && p!=CREST && !s.read.contains(p) ? 6 : 0;
                    yield new Preview(r.id,path,inspection+path.stream().mapToInt(s.land::cost).sum(),title);
                }
                if (!reached) yield view(title,"");
                emit(new Departed(actor,List.copyOf(path),p,false));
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
        for (int i=0;i<surface.length;i++) if ("f=".indexOf(m.ground().charAt(i))>=0) surface[i]=-22;
        var land=new LinkedHashMap<String,Object>();
        land.put("width",m.width());
        land.put("rows",m.rows());
        land.put("seed",m.seed());
        land.put("size",m.scale());
        land.put("ground",m.ground().replace('f','w').replace('=','w').replace('#','g').replace('x','r'));
        land.put("heights",surface);
        if (m.region()!=null) {
            var atlas=m.region();
            land.put("stretch","REGION");
            land.put("heading",atlas.heading());
            land.put("lakeYaw",atlas.vistaYaw());
            land.put("riverYaw",atlas.riverYaw());
            land.put("chart",atlas.chart());
            return Map.of("land",land,"party",state.party,"view",view("The order’s commission",
                    "Reach the Drowned Abbey. The old survey on M also marks the abandoned mine. Hold Shift over the road to see where it leads."));
        }
        if (m.vale()!=null) {
            var v=m.vale();
            land.put("stretch",v.stretch());
            land.put("heading",v.heading());
            land.put("riverYaw",v.riverYaw());
            land.put("lakeYaw",v.lakeYaw());
            land.put("horizon",v.horizon());
            land.put("origin",v.other());
            String note=v.stretch()==ValeWalk.Stretch.RIDGE
                    ? "The order’s expedition has fallen silent. Follow the old road out of the woods. Hold Shift over the road to look ahead."
                    : "Mark the watchtower across the water on M. Look for blue wool along the bank.";
            return Map.of("land",land,"party",state.party,"view",view("The Drowned Vale",note));
        }
        return Map.of("land",land,"party",state.party,
                "view",view("The Borrowed Light","At dusk the keeper’s post stands empty. Find the crossing. Look for a blue light in the pines."));
    }
}
