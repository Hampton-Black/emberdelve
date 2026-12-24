package dm.woodland;

import java.util.*;

import static java.lang.Math.*;

final class Trails {
    private record Visit(int id, int score) {}

    private static boolean step(Woodland m, int a, int b, BitSet known) {
        return m.open(b) && approach(m,a,b,known);
    }

    // Check an adjacent square from walkable ground. Scenery can be approached but never entered.
    private static boolean approach(Woodland m, int a, int b, BitSet known) {
        if (!m.open(a) || !m.contains(b) || !known.get(b) || !m.withinStepHeight(a,b)) return false;
        if (m.x(a)==m.x(b) || m.z(a)==m.z(b)) return true;
        // A diagonal spends one step, but both sides of its corner must be traversable.
        int x = m.index(m.x(a),m.z(b)), z = m.index(m.x(b),m.z(a));
        return known.get(x) && known.get(z) && m.pass(a,x) && m.withinStepHeight(x,b)
                && m.pass(a,z) && m.withinStepHeight(z,b);
    }

    /** Recheck the real next square, even on a course taken from an old survey. */
    static boolean legalStep(Woodland m,int a,int b) {
        if (!m.pass(a,b) || m.distance(a,b)!=1) return false;
        int x=m.index(m.x(a),m.z(b)), z=m.index(m.x(b),m.z(a));
        return m.pass(a,x) && m.pass(x,b) && m.pass(a,z) && m.pass(z,b);
    }

    // The cut opens up as you look along it. No peeking through its side walls.
    static boolean closeApproach(Woodland m,int at,int cell) {
        if (at==cell || legalStep(m,at,cell)) return true;
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            int via=m.index(m.x(at)+dx,m.z(at)+dz);
            if (legalStep(m,at,via) && legalStep(m,via,cell)) return true;
        }
        return false;
    }

    static boolean atWaypoint(Woodland m, int at, int mark, BitSet known) {
        int distance=m.distance(at,mark);
        if (distance>2 || !known.get(mark) || m.ground().charAt(mark)=='w') return false;
        if (distance<=1 && approach(m,at,mark,known)) return true;
        // A two-square approach needs a real first step, even for a pin on a solid object.
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            int via=m.index(m.x(at)+dx,m.z(at)+dz);
            if (via!=at && via>=0 && m.distance(via,mark)==1 && step(m,at,via,known)
                    && approach(m,via,mark,known)) return true;
        }
        return false;
    }

    static BitSet reachable(Woodland m) {
        return reachable(m,true);
    }

    static BitSet reachable(Woodland m,boolean shortcuts) {
        var seen = new BitSet();
        var todo = new ArrayDeque<Integer>();
        todo.add(m.start());
        seen.set(m.start());
        while (!todo.isEmpty()) {
            int a=todo.remove();
            for (int b : new int[]{a-1,a+1,a-m.width(),a+m.width()}) {
                if (m.pass(a,b) && m.distance(a,b)==1 && !seen.get(b)
                        && (shortcuts || m.ground().charAt(b)!='x')) {
                    seen.set(b);
                    todo.add(b);
                }
            }
        }
        return seen;
    }

    static List<Integer> route(Woodland m, int start, int target, BitSet known) {
        if (!m.open(target) || !known.get(target)) return List.of();
        int[] costs = new int[m.ground().length()], prev = new int[costs.length];
        Arrays.fill(costs, Integer.MAX_VALUE);
        costs[start]=0;
        var queue = new PriorityQueue<>(Comparator.comparingInt(Visit::score).thenComparingInt(Visit::id));
        queue.add(new Visit(start,0));
        while (!queue.isEmpty()) {
            int a=queue.remove().id();
            if (a==target) {
                var path = new ArrayDeque<Integer>();
                for (int i=a;i!=start;i=prev[i]) path.addFirst(i);
                return List.copyOf(path);
            }
            for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                int b=m.index(m.x(a)+dx,m.z(a)+dz);
                if (!step(m,a,b,known)) continue;
                int cost=costs[a]+m.cost(b);
                if (cost>=costs[b]) continue;
                costs[b]=cost;
                prev[b]=a;
                queue.add(new Visit(b,cost+2*m.distance(b,target)));
            }
        }
        return List.of();
    }

    static BitSet visible(Woodland m,int at) {
        var view = new BitSet();
        int radius=12+min(13,m.heights()[at]/48);
        if (m.atCrest(at)) radius=m.scale();
        for (int x=-radius;x<=radius;x++) for (int z=-radius;z<=radius;z++) {
            int i=m.index(m.x(at)+x,m.z(at)+z);
            if (m.contains(i) && x*x+z*z<=radius*radius && sight(m,at,i,22)) view.set(i);
        }
        return view;
    }

    static boolean sight(Woodland m,int at,int target,int top) {
        int steps=m.distance(at,target), trees=0;
        double eye=m.heights()[at]+105, end=surface(m,target)+top;
        for (int j=1;j<steps;j++) {
            double t=(double)j/steps;
            int i=m.index((int)round(m.x(at)*(1-t)+m.x(target)*t),
                    (int)round(m.z(at)*(1-t)+m.z(target)*t));
            if (!m.contains(i)) return false;
            if (m.region()!=null && "rx".indexOf(m.ground().charAt(i))>=0 && steps>3
                    && surface(m,i)+180>eye*(1-t)+end*t) return false;
            double ray=eye*(1-t)+end*t;
            if (surface(m,i)>ray) return false;
            if (m.ground().charAt(i)=='T' && m.heights()[i]+310>ray && ++trees>=2) return false;
        }
        return true;
    }

    private static int surface(Woodland m,int i) {
        return (m.vale()!=null || m.region()!=null) && "f=".indexOf(m.ground().charAt(i))>=0 ? -22 : m.heights()[i];
    }
}
