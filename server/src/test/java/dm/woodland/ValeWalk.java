package dm.woodland;

import dm.region.Hex;
import java.util.*;

import static dm.woodland.Woodland.Place.*;
import static java.lang.Math.*;

/** Two neighbouring hexes in one north-up raster. Charted arms run outwards from a junction.
 * The survey describes the old span even in a valley where it has since fallen. */
record ValeWalk(Stretch stretch, int size, Hex bridgeHex, Hex neighbour, int centre, int other,
                double heading, double riverYaw, double lakeYaw, String horizon,
                List<List<Integer>> roads) {
    enum Stretch { RIDGE, RIVER }

    Hex hex(Woodland m, int cell) {
        return squared(m,cell,other) < squared(m,cell,centre) ? neighbour : bridgeHex;
    }

    private static int squared(Woodland m, int a, int b) {
        int x=m.x(a)-m.x(b), z=m.z(a)-m.z(b);
        return x*x+z*z;
    }

    private record OnRoad(List<Integer> arm, int index, int distance) {}

    private OnRoad closest(Woodland m,int at) {
        OnRoad best=null;
        for (var arm:roads) {
            for (int i=0;i<arm.size();i++) {
                int d=squared(m,at,arm.get(i));
                if (best==null || d<best.distance) best=new OnRoad(arm,i,d);
            }
        }
        return best;
    }

    /** Only a Shift-click on an arm selects it. A pin never enters this calculation. */
    List<Integer> follow(Journey.State s,int target) {
        var m=s.land();
        if (!m.contains(target)) return List.of();
        var aim=closest(m,target);
        if (aim.distance>4) return List.of();
        var here=closest(m,s.at());
        var path=new ArrayList<Integer>();
        int join=here.arm.get(here.index);
        if (join!=s.at()) {
            path.addAll(Trails.route(m,s.at(),join,s.known()));
            if (path.isEmpty()) return List.of();
        }
        if (here.arm==aim.arm && aim.index>=here.index) {
            path.addAll(here.arm.subList(here.index+1,here.arm.size()));
        } else {
            path.addAll(here.arm.subList(0,here.index).reversed());
            if (here.arm!=aim.arm && aim.index>0) path.addAll(aim.arm.subList(1,aim.arm.size()));
        }
        if (s.found().contains(BRIDGE)) {
            // Never use an uncharted ford to complete an order to follow the bridge road.
            for (int i=0;i<path.size();i++) {
                if (!m.open(path.get(i))) return List.copyOf(path.subList(0,i));
            }
        }
        return List.copyOf(path);
    }

    boolean atCrest(Woodland m,int at) {
        return stretch==Stretch.RIDGE && m.distance(at,m.places().get(CREST))<=4;
    }
}
