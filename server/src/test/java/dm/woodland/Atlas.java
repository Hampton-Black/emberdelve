package dm.woodland;

import dm.region.Hex;
import dm.region.Region.Cue;

import java.util.*;

import static dm.woodland.Woodland.Place;
import static dm.woodland.Woodland.Place.*;

/** The old survey is safe to send at boot. Today's channel, stones, cut and uncharted roads
 * stay in the recorded field. Observation and route previews read the same knowledge. */
record Atlas(Chart chart, List<Road> uncharted, List<Integer> span, List<Integer> stones,
             List<Integer> cut, Cue cue, double heading, double riverYaw, Place skyline, double vistaYaw,
             ValeStories stories) {
    record District(Hex hex, int centre, String terrain) {}
    record Road(String id,String name,List<Integer> cells,boolean through) {}
    record Chart(int size, List<District> districts, List<Road> roads, Map<Place,Integer> sites,
                 List<Integer> river) {}
    record Plan(List<Integer> cells, String label, int cost) {}

    BitSet paths(Journey.State s) {
        var known=(BitSet)s.known().clone();
        if (!s.found().contains(SPAN)) span.forEach(known::clear);
        if (!s.found().contains(FORD)) stones.forEach(known::clear);
        for (int cell:cut) if (!s.passage().contains(cell)) known.clear(cell);
        return known;
    }

    boolean knownBlock(Journey.State s,int cell) {
        return s.land().ground().charAt(cell)=='w'
                && (span.contains(cell) ? s.found().contains(BRIDGE) : s.known().get(cell));
    }

    private static Plan empty(String reason) { return new Plan(List.of(),reason,0); }

    private static int price(Woodland m,List<Integer> path) {
        return path.stream().mapToInt(m::cost).sum();
    }

    private static int nearest(Woodland m,List<Integer> cells,int target) {
        int best=0, distance=Integer.MAX_VALUE;
        for (int j=0;j<cells.size();j++) {
            int cell=cells.get(j);
            int dx=m.x(cell)-m.x(target), dz=m.z(cell)-m.z(target);
            int d=dx*dx+dz*dz;
            if (d<distance) { best=j;distance=d; }
        }
        return best;
    }

    /** A road absent from the survey can still be followed as far as it has been seen. */
    private List<Road> onFoot(BitSet known) {
        var available=new ArrayList<>(chart.roads);
        for (var road:uncharted) {
            int start=0;
            for (int j=0;j<=road.cells.size();j++) {
                if (j<road.cells.size() && known.get(road.cells.get(j))) continue;
                if (j-start>1) available.add(new Road("","Visible track",road.cells.subList(start,j),false));
                start=j+1;
            }
        }
        return available;
    }

    /** Follow the indicated road until the next decision, or choose a whole surveyed
     * course on M. The pin and the real condition of unseen ground never choose an arm. */
    Plan plan(Journey.State s,String choice,int target) {
        var m=s.land();
        var known=paths(s);
        if ("RETRACE".equals(choice)) {
            var path=Trails.route(m,s.at(),target,known);
            return path.isEmpty()?empty("No explored route to this spot"):new Plan(path,"Retrace",price(m,path));
        }
        boolean explicit=choice!=null && !choice.isEmpty();
        Road selected=null;
        int aim=-1,best=Integer.MAX_VALUE;
        if (!explicit && !m.contains(target)) return empty("Point along a surveyed road");
        for (var road:explicit?chart.roads:onFoot(known)) {
            if (explicit) {
                if (road.id.equals(choice)) { selected=road;break; }
            } else {
                int index=nearest(m,road.cells,target), cell=road.cells.get(index);
                int d=m.distance(target,cell);
                if (d<best && d<=2) { selected=road;aim=index;best=d; }
            }
        }
        if (selected==null) return empty("Point along a surveyed road");
        var cells=selected.cells;
        int join=nearest(m,cells,s.at());
        int step=explicit || aim>join ? 1 : -1;
        if (!explicit && join==aim && s.at()==cells.get(join)) return empty("Point farther along the road");
        var path=new ArrayList<Integer>();
        if (s.at()!=cells.get(join)) {
            path.addAll(Trails.route(m,s.at(),cells.get(join),known));
            if (path.isEmpty()) return empty("Reach this road on foot first");
        }
        int cost=price(m,path);
        String label=selected.name;
        for (int j=join+step;j>=0 && j<cells.size();j+=step) {
            int i=cells.get(j);
            if (knownBlock(s,i)) { label="Road ends at water";break; }
            path.add(i);
            // The old map promises road even where today's lake has taken it.
            cost+=2;
            if (!explicit && (j-aim)*step>=0 && junction(m,i)) {
                label="Follow to fork";
                break;
            }
        }
        return path.isEmpty()?empty("No onward road here"):new Plan(List.copyOf(path),label,cost);
    }

    boolean junction(Woodland m,int cell) {
        return Objects.equals(m.places().get(FORK),cell) || Objects.equals(m.places().get(DAM),cell)
                || cell==m.start();
    }

    boolean edge(int cell) {
        return chart.roads.stream().anyMatch(r->r.through && r.cells.getLast()==cell);
    }
}
