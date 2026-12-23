package dm.woodland;

import dm.generate.GenRandom;
import dm.region.*;
import dm.region.Geography.*;
import dm.region.Region.Purpose;
import dm.woodland.Atlas.*;
import java.util.*;

import static dm.woodland.Woodland.Place;
import static dm.woodland.Woodland.Place.*;
import static java.lang.Math.*;

/** One north-up raster for the complete region. Work in the basin's frame so a
 * reflected survey still joins the correct two banks at each crossing. */
final class RegionTerrain {
    private record Vec(double x,double z) {
        Vec plus(Vec v) { return new Vec(x+v.x,z+v.z); }
        Vec times(double k) { return new Vec(x*k,z*k); }
        double dot(Vec v) { return x*v.x+z*v.z; }
        double yaw() { return atan2(-x,-z); }
    }
    private static Vec centre(Hex hex) { return new Vec(hex.q()+hex.r()*.5,hex.r()*sqrt(3)/2); }

    private final Region region;
    private final int n,width,rows;
    private final Vec lake,side,up,near;
    private final double phase,ford;
    private final boolean broken,hasFord;
    private final int[] elevation;
    private final char[] ground;
    private final Map<Place,Integer> places=new EnumMap<>(Place.class);
    private final List<District> districts=new ArrayList<>();
    private final List<Atlas.Road> roads=new ArrayList<>(), hidden=new ArrayList<>();
    private final List<Integer> span=new ArrayList<>(), stones=new ArrayList<>(), cut=new ArrayList<>();
    private final BitSet paved=new BitSet();
    private final BitSet buildings=new BitSet();
    private final int start,fork,crest;
    private final Bank nearBank;

    static Woodland build(Region region,int size) {
        if (size!=64 && size!=96 && size!=128) throw new IllegalArgumentException("Invalid width");
        return new RegionTerrain(region,size).build();
    }

    private RegionTerrain(Region r,int size) {
        region=r;
        n=size;
        width=7*n+5;
        rows=2*(int)ceil((3*sqrt(3)/2+1/sqrt(3))*n)+5;
        ground=new char[width*rows];
        Arrays.fill(ground,'-');
        elevation=new int[ground.length];
        var opening=r.opening();
        lake=centre(opening.reservoir());
        side=centre(r.dam()).plus(lake.times(-.5)).times(2/sqrt(3));
        var bridge=r.roads().stream().filter(a->a.purpose()==Purpose.BRIDGE_ROAD).findFirst().orElseThrow().course();
        nearBank=bridge.get(1).bank();
        up=centre(bridge.get(1).hex()).plus(lake.times(-1));
        near=side.times(.5).plus(lake.times(-sqrt(3)/2));
        broken=r.land().link(bridge.get(1),bridge.get(2)).orElseThrow().kind()==Kind.BROKEN_BRIDGE;
        hasFord=r.land().links().stream().anyMatch(l->l.kind()==Kind.FORD);
        var rng=new GenRandom(r.seed()*7919);
        phase=rng.between(0,628)*.01;
        ford=rng.between(181,213)*.01;
        start=opening(opening.woods());
        crest=opening(opening.crest());
        fork=opening(opening.crossroads());
    }

    private int cell(Vec v) {
        return (rows/2+(int)round(n*v.z))*width+width/2+(int)round(n*v.x);
    }
    private int opening(Region.Point p) { return cell(lake.times(p.along()*.01).plus(side.times(-p.across()*.01))); }
    private int bank(double t,double d) { return cell(lake.plus(up.times(t)).plus(near.times(channel(t)+d))); }
    private double channel(double t) {
        double straight=min(1,max(0,abs(t-1)-.06)*6);
        return .047*sin(t*8+phase)*straight*pow(cos(t*PI),2);
    }
    private int anchor(Position p) {
        if (p.hex().equals(Hex.START)) return fork;
        var v=centre(p.hex());
        if (!p.hex().inside()) v=v.times(3.5/4);
        if (p.bank()!=Bank.WHOLE) v=v.plus(near.times(p.bank()==nearBank?.125:-.125));
        return cell(v);
    }

    private Woodland build() {
        for (var tile:region.land().tiles()) district(tile);
        river();
        for (var site:region.survey().sites()) {
            var p=site.place()==Region.Place.DROWNED_ABBEY?ABBEY:MINE;
            places.put(p,cell(centre(site.hex())));
        }
        places.put(CREST,crest);
        places.put(FORK,fork);
        places.put(SHORE,cell(lake.times(.405).plus(side.times(.022))));
        places.put(DAM,cell(centre(region.dam())));
        places.put(broken?BRIDGE:SPAN,bank(1,3.0/n));
        places.put(TOWER,bank(1.10,-.175));
        places.put(LAMP,bank(ford-.12,.095));
        places.put(CAMP,bank(1.55,.19));
        places.put(TRAIL,bank(1.29,.125));
        placeRoads();
        var fronts=placeStories();
        dress();
        // The bank must look the same with or without a crossing. Find a free
        // foothold after scattering rocks and trees instead of cutting a clearing.
        if (hasFord) beside(FORD,bank(ford,3.0/n));
        ridge();
        for (var front:fronts.values()) buildFront(front);
        sluicePool(fronts.get(DAM));
        grade();
        var stories=shoreEvidence(fronts);
        var known=new EnumMap<Place,Integer>(Place.class);
        for (var p:List.of(ABBEY,MINE)) known.put(p,places.get(p));
        var stream=new ArrayList<Integer>();
        for (int j=-n/2;j<=n/2;j+=3) stream.add(bank(1+j/(double)n,0));
        var chart=new Chart(n,List.copyOf(districts),List.copyOf(roads),Map.copyOf(known),List.copyOf(stream));
        var skyline=switch(region.opening().view()) {
            case BELL_TOWER -> ABBEY;
            case SLUICES -> DAM;
            case MILESTONES -> SHORE;
        };
        var focus=centre(region.opening().focus()).plus(side.times(region.opening().crest().across()*.01));
        var atlas=new Atlas(chart,List.copyOf(hidden),List.copyOf(span),List.copyOf(stones),
                List.copyOf(cut),region.choice().cue(),lake.yaw(),near.times(-1).yaw(),skyline,focus.yaw(),stories);
        var land=new Woodland((int)region.seed(),width,rows,start,elevation,new String(ground),
                Map.copyOf(places),null,atlas);
        stories.validate(region,land);
        return land;
    }

    private List<Integer> course(Purpose purpose) {
        return java.util.stream.Stream.concat(roads.stream(),hidden.stream())
                .filter(r->r.id().equals(purpose.name())).findFirst().orElseThrow().cells();
    }

    /** Lay the three stories along the journeys that gave rise to them. */
    private Map<Place,ValeStories.Front> placeStories() {
        var pilgrim=course(Purpose.PILGRIMAGE);
        var carts=course(Purpose.ORE_CARTS);
        beside(CHART,pilgrim.get(pilgrim.indexOf(fork)-10));
        beside(BELLS,pilgrim.get(pilgrim.indexOf(fork)+4));
        places.put(RUTS,carts.get(carts.size()-25));
        var fronts=new EnumMap<Place,ValeStories.Front>(Place.class);
        var dam=front(DAM,8,2);
        fronts.put(DAM,dam);
        beside(GAUGE,dam.cell(width,4,-1));
        var pit=front(MINE,2,3);
        fronts.put(MINE,pit);
        beside(NOTE,carts.get(carts.size()-12));
        places.put(MINE_SIGN,carts.get(carts.size()-5));
        beside(BUNDLE,pit.cell(width,-5,-2));
        beside(SHIFT,pit.cell(width,5,-2));
        var church=front(ABBEY,2,4);
        fronts.put(ABBEY,church);
        beside(ABBEY_SIGN,church.cell(width,-3,-3));
        beside(LEDGER,church.cell(width,4,-2));

        return fronts;
    }

    // Use an existing gap on the silt. A clearing on the opening map would betray the door.
    private ValeStories shoreEvidence(Map<Place,ValeStories.Front> fronts) {
        var prison=region.site(Region.Place.ANCIENT_PRISON);
        var shore=centre(prison.entrance().hex());
        var wet=region.land().tiles().stream().filter(t->t.terrain()==Terrain.DEEP_WATER
                && t.hex().distance(prison.entrance().hex())==1).findFirst().orElseThrow();
        var slope=centre(wet.hex()).plus(shore.times(-1));
        int door=beside(DOOR,cell(shore.plus(slope.times(.32))));
        beside(STEPS,cell(shore.plus(slope.times(.32-9.0/n))));
        beside(HATCH_SIGN,cell(shore.plus(slope.times(.32-3.0/n))));
        var sketch="A mason’s sketch marks stairs "+bearing(places.get(DAM),door)+" of here, below the old waterline.";
        var signs=Map.of(MINE_SIGN,region.site(Region.Place.ABANDONED_MINE).sign(),
                ABBEY_SIGN,region.site(Region.Place.DROWNED_ABBEY).sign(),HATCH_SIGN,prison.sign());
        var cue=region.choice();
        boolean ridge=cue.fork().hex().equals(region.dam());
        var branch=switch (cue.cue()) {
            case SURVEY -> ridge ? "The survey shows a shore road and a high road splitting at the dam."
                    : "Two routes on the survey. One via the sluices, one via the bridge.";
            case SIGNPOST -> ridge ? "Two arms point to the dam. Beyond it, one arrow climbs and one follows the water."
                    : "A carved bell points towards the sluices. A second arm points to the bridge.";
            case MILESTONES -> ridge ? "Carved bells lead to the dam. A second way skirts the ridge above it."
                    : "Beyond the turn to the bridge, a line of bell stones leads off towards the dam.";
        };
        return new ValeStories(signs,fronts,sketch,branch);
    }

    private String bearing(int a,int b) {
        double angle=atan2(b%width-a%width,a/width-b/width);
        return List.of("north","northeast","east","southeast","south","southwest","west","northwest")
                .get(floorMod(round(angle*4/PI),8));
    }

    private int beside(Place p,int preferred) {
        for (int r=0;r<12;r++) for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            int i=preferred+x+z*width;
            if (max(abs(x),abs(z))!=r || "-w^#f=xrT".indexOf(ground[i])>=0 || paved.get(i) || buildings.get(i)) continue;
            if (places.values().stream().noneMatch(j->abs(i%width-j%width)<3 && abs(i/width-j/width)<3)) {
                places.put(p,i);
                return i;
            }
        }
        throw new IllegalStateException("No approach for "+p);
    }

    /** Place solid stone beside the road. The server and Godot share this footprint. */
    private ValeStories.Front front(Place place,int halfWidth,int depth) {
        int at=places.get(place);
        // Prefer the face seen from the woods. The approach and the road still have to fit.
        var directions=List.of(width,-width,1,-1).stream()
                .sorted(Comparator.comparingDouble((Integer b)->lake.dot(new Vec(b%width,b/width))).reversed()).toList();
        for (int back:directions) for (int gap=3;gap<=7;gap++) {
            for (int shift=0;shift<=halfWidth;shift++) for (int sign:new int[]{1,-1}) {
                int dx=back%width,dz=back/width;
                int origin=at+gap*back+shift*sign*(dz-dx*width);
                var f=new ValeStories.Front(origin,dx,dz,halfWidth,depth);
                if (!fits(f)) continue;
                for (int x=-halfWidth;x<=halfWidth;x++) for (int row=0;row<depth;row++)
                    buildings.set(f.cell(width,x,row));
                return f;
            }
        }
        throw new IllegalStateException("No room beside "+place);
    }

    private boolean fits(ValeStories.Front f) {
        for (int x=-f.halfWidth();x<=f.halfWidth();x++) for (int row=-2;row<f.depth();row++) {
            int i=f.cell(width,x,row);
            if (!inside(i) || "w^f=".indexOf(ground[i])>=0 || places.containsValue(i)
                    || row>=0 && paved.get(i)) return false;
        }
        return true;
    }

    private void buildFront(ValeStories.Front f) {
        for (int x=-f.halfWidth();x<=f.halfWidth();x++) for (int row=-2;row<f.depth();row++) {
            int i=f.cell(width,x,row);
            if (row>=0) ground[i]='#';
            else if (ground[i]!='p') ground[i]='g';
        }
    }

    // Water stands behind the sluices. Leave the verge of each approach intact.
    private void sluicePool(ValeStories.Front dam) {
        for (int x=-dam.halfWidth()+1;x<dam.halfWidth();x++) {
            int depth=dam.depth()+12-x*x/6;
            for (int row=dam.depth();row<depth;row++) {
                int i=dam.cell(width,x,row);
                if ("gTbrs".indexOf(ground[i])<0 || places.containsValue(i)
                        || paved.get(i-width) || paved.get(i+width) || paved.get(i+1) || paved.get(i-1)) break;
                ground[i]='w';
                elevation[i]=-22;
            }
        }
    }

    private void district(Tile tile) {
        int centre=cell(centre(tile.hex()));
        var mapped=region.survey().local().stream().filter(t->t.hex().equals(tile.hex())).findFirst();
        districts.add(new District(tile.hex(),centre,mapped.map(t->t.terrain().name()).orElse("")));
        int radius=(int)ceil(n/sqrt(3));
        for (int dz=-radius;dz<=radius;dz++) for (int dx=-n/2;dx<=n/2;dx++) {
            if (abs(dx)+sqrt(3)*abs(dz)>n+1) continue;
            int i=centre+dx+dz*width;
            var v=new Vec((i%width-width/2)/(double)n,(i/width-rows/2)/(double)n);
            double local=clamp(1-hypot(dx,dz)*2/n,0,1);
            double h=2.1+.61*sin(v.x*13+phase)*cos(v.z*10)+.25*cos(v.x*22+v.z*8);
            h+=(tile.elevation()-2)*local;
            double along=v.dot(lake), across=v.dot(side);
            if (abs(along)<.5 && abs(across)<.6) {
                double rise=clamp((along+.41)/.40,0,1);
                double fall=clamp((.32-along)/.32,0,1);
                h+=(region.opening().crest().elevation()-3)*rise*fall*clamp((.55-abs(across))*4,0,1);
            }
            ground[i]=switch (tile.terrain()) {
                case MOUNTAIN -> '^';
                case DEEP_WATER -> 'w';
                case EXPOSED_SHORE -> 's';
                case WOODS -> 'W';
                default -> 'g';
            };
            elevation[i]=ground[i]=='w'?-22:(int)round(100*h);
        }
    }

    private void river() {
        for (int i=0;i<ground.length;i++) {
            if (ground[i]=='-') continue;
            var v=new Vec((i%width-width/2)/(double)n-lake.x,(i/width-rows/2)/(double)n-lake.z);
            double t=v.dot(up), offset=v.dot(near);
            double d=abs(offset-channel(t))*n;
            if (t<.32) continue;
            if (d<=2.15) {
                boolean deck=abs(t-1)*n<=1.6, fordHere=hasFord && abs(t-ford)*n<=1.65;
                if (deck) span.add(i);
                if (fordHere) stones.add(i);
                ground[i]=fordHere?'f':deck && !broken?'=':'w';
                // The shape of the bank cannot betray the state of a crossing.
                elevation[i]=-22;
            } else if (ground[i]!='w' && ground[i]!='^') {
                if (d<4.25) ground[i]='s';
                else if (t>.94 && t<2.22 && abs(d-n*.125)<1.25) ground[i]='t';
            }
        }
    }

    private boolean inside(int i) { return i>=0 && i<ground.length && ground[i]!='-'; }

    private void line(List<Integer> path,int a,int b) {
        int dx=b%width-a%width,dz=b/width-a/width;
        int steps=max(abs(dx),abs(dz));
        for (int j=0;j<=steps;j++) {
            int i=a+(int)round((double)j*dx/max(1,steps))+width*(int)round((double)j*dz/max(1,steps));
            if (!path.isEmpty() && path.getLast()==i) continue;
            if (!inside(i)) break;
            path.add(i);
        }
    }

    private void placeRoads() {
        for (var road:region.roads()) {
            var points=new ArrayList<Integer>(List.of(start,crest,fork));
            String name=switch (road.purpose()) {
                case TRADE -> "Old trade road";
                case HIGH_ROAD -> "High road";
                case ORE_CARTS -> "Mine cart track";
                case BRIDGE_ROAD -> "Bridge road";
                case PILGRIMAGE -> "Pilgrim road";
            };
            boolean surveyed=region.survey().roads().contains(road);
            if (road.purpose()==Purpose.TRADE) {
                var outward=new ArrayList<Integer>(List.of(start));
                for (var p:road.course().reversed()) {
                    if (centre(p.hex()).dot(lake)<-.5) outward.add(anchor(p));
                }
                road("PASS","Valley pass",outward,true,true);
            }
            for (var p:road.course()) {
                if (p.hex().equals(Hex.START)) continue;
                if (road.purpose()==Purpose.TRADE && centre(p.hex()).dot(lake)<0) continue;
                points.add(anchor(p));
            }
            road(road.purpose().name(),name,points,surveyed,road.purpose()==Purpose.TRADE);
        }
    }

    private void road(String id,String name,List<Integer> points,boolean surveyed,boolean through) {
        var path=new ArrayList<Integer>();
        for (int j=1;j<points.size();j++) line(path,points.get(j-1),points.get(j));
        for (int i:path) for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) paved.set(i+dx+dz*width);
        (surveyed?roads:hidden).add(new Atlas.Road(id,name,List.copyOf(path),through));
    }

    private void dress() {
        var rng=new GenRandom(region.seed()*31+n);
        var clearing=new BitSet();
        for (var place:places.entrySet()) {
            for (int dx=-4;dx<=4;dx++) for (int dz=-4;dz<=4;dz++) clearing.set(place.getValue()+dx+dz*width);
        }
        for (int i=0;i<ground.length;i++) {
            char tile=ground[i];
            if ("-wf=^".indexOf(tile)>=0) continue;
            if (paved.get(i)) { ground[i]='p';continue; }
            if (tile=='t') continue;
            var v=new Vec((i%width-width/2)/(double)n,(i/width-rows/2)/(double)n);
            double along=v.dot(lake), across=abs(v.dot(side));
            boolean clearingView=along>0 && along<.65 && across<.26+along*.38;
            double density=tile=='W'?.19:tile=='s'?.012:.041;
            if (tile=='W') ground[i]='g';
            double trees=rng.between(0,9999)*.0001;
            if (clearing.get(i) || clearingView) continue;
            density*=1+.6*cos(19*v.x+phase)*sin(17*v.z);
            if (trees<density) ground[i]='T';
            else if (trees<density+.018) ground[i]='r';
            else if (tile!='s' && trees>.81) ground[i]='b';
        }
        int tower=places.get(TOWER);
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            double radius=hypot(x,z);
            if (radius>=1.4 && radius<=2.1 && !(z>0 && x==0)) ground[tower+x+z*width]='#';
        }
    }

    /** A rock band closes the secret link on the near bank. A winding cut can be approached
     * from either end. Its unrevealed cells look exactly like the surrounding rocks. */
    private void ridge() {
        Vec middle=lake.times(.5).plus(up);
        for (int x=-10;x<=10;x++) for (int z=-n/3;z<=n/3;z++) {
            int i=cell(middle.plus(lake.times(x/(double)n)).plus(side.times(z/(double)n)));
            for (int d:new int[]{0,1,width}) if (!paved.get(i+d) && "wf=".indexOf(ground[i+d])<0) ground[i+d]='r';
        }
        boolean passage=region.land().links().stream().anyMatch(l->l.kind()==Kind.HIDDEN_CUT);
        // Both faces of the ridge must look the same from a distance, even with no passage.
        // Keep loose rocks outside the ridge from turning the printed trail into part of the cut.
        for (int j=12;j<=16;j++) for (int sideStep:new int[]{-1,1}) {
            int i=cell(middle.plus(lake.times(j*sideStep/(double)n)));
            for (int delta:new int[]{0,1,-1,width,-width})
                if ("rTb".indexOf(ground[i+delta])>=0) ground[i+delta]='g';
            if (passage && sideStep<0 && j==12) places.put(IVY,i);
            if (passage && sideStep<0 && j==16) places.put(PRINTS,i);
        }
        var path=new ArrayList<Integer>();
        int bend=region.seed()%2==0?6:-6;
        int last=-1;
        for (var p:new int[][]{{-14,0},{-5,0},{-5,bend},{5,bend},{5,0},{14,0}}) {
            int next=cell(middle.plus(lake.times(p[0]/(double)n)).plus(side.times(p[1]/(double)n)));
            if (last>=0) line(path,last,next);
            last=next;
        }
        int prev=path.getFirst();
        for (int i:path) {
            if (i%width!=prev%width && i/width!=prev/width) clearCut(i%width+prev/width*width);
            clearCut(i);
            prev=i;
        }
        if (!passage) {
            for (int i:cut) ground[i]='r';
            cut.clear();
        }
    }
    private void clearCut(int i) {
        if (ground[i]=='r') { ground[i]='x';cut.add(i); }
        else if (!paved.get(i)) ground[i]='g';
    }

    /** Lower steep shoulders towards water. Two cardinal passes cap a diagonal at 60 cm. */
    private void grade() {
        for (int i=width+1;i<ground.length;i++) if (inside(i))
            elevation[i]=min(elevation[i],30+min(elevation[i-1],elevation[i-width]));
        for (int i=ground.length-width-2;i>=0;i--) if (inside(i))
            elevation[i]=min(elevation[i],30+min(elevation[i+1],elevation[i+width]));
        if (!broken) for (int i:span) elevation[i]=18;
        for (int i:stones) elevation[i]=6;
    }
}
