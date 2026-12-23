package dm.woodland;

import dm.generate.GenRandom;
import dm.region.Geography.*;
import dm.region.Hex;
import dm.region.Region;

import java.util.*;

import static dm.woodland.ValeWalk.Stretch;
import static dm.woodland.Woodland.Place;
import static dm.woodland.Woodland.Place.*;
import static java.lang.Math.*;

/** Sample both sides of the same valley in one pass. Local x points upstream and z to the
 * near bank. Rotation into the region's axial frame keeps north fixed on the overview. */
final class ValeTerrain {
    private record Point(double x,double z) {}
    private final int n, stride, rows, bx, bz;
    private final double ux, uz, vx, vz, phase, ford, meander;
    private final int other;
    private final Region region;
    private final Stretch stretch;
    private final Hex bridge, neighbour;
    private final boolean broken;
    private final EnumMap<Place,Integer> sites = new EnumMap<>(Place.class);
    private final List<List<Integer>> roads = new ArrayList<>();
    private final BitSet paved = new BitSet();

    static Woodland build(Region region,int size,Stretch stretch) {
        if (size!=64 && size!=96 && size!=128) throw new IllegalArgumentException("Invalid width");
        return new ValeTerrain(region,size,stretch).sample();
    }

    private ValeTerrain(Region region,int size,Stretch stretch) {
        this.region=region;
        this.stretch=stretch;
        n=size;
        var road=region.survey().roads().stream().filter(r -> r.purpose()==Region.Purpose.BRIDGE_ROAD)
                .findFirst().orElseThrow().course();
        var near=road.get(1);
        bridge=near.hex();
        broken=region.land().link(near,road.get(2)).orElseThrow().kind()==Kind.BROKEN_BRIDGE;
        Hex upstream=region.land().links().stream().filter(l -> l.kind()==Kind.FORD)
                .findFirst().orElseThrow().a().hex();
        neighbour=stretch==Stretch.RIDGE ? Hex.START : upstream;
        ux=dx(bridge,upstream);
        uz=dz(bridge,upstream);
        double side=near.bank()==Bank.LEFT ? 1 : -1;
        vx=-uz*side;
        vz=ux*side;
        int x=(int)round(n*dx(bridge,neighbour)), z=(int)round(n*dz(bridge,neighbour));
        stride=n+abs(x)+2;
        rows=(int)ceil(2*n/sqrt(3))+abs(z)+2;
        bx=n/2+1-min(0,x);
        bz=(int)round(n/sqrt(3))+1-min(0,z);
        other=(bz+z)*stride+bx+x;
        var rng=new GenRandom(7919*region.seed());
        phase=rng.between(0,628)*.01;
        ford=rng.between(80,110)*.01;
        meander=rng.between(3,7)*.01;
    }

    private static double dx(Hex a,Hex b) { return b.q()-a.q()+(b.r()-a.r())*.5; }
    private static double dz(Hex a,Hex b) { return (b.r()-a.r())*sqrt(3)/2; }

    private int cell(double x,double z) {
        return (bz+(int)round(n*(x*uz+z*vz)))*stride+bx+(int)round(n*(x*ux+z*vx));
    }

    private Point wood(Region.Point p) {
        // The centre of the wooded hex is half a width downstream, on the near bank.
        double h=sqrt(3)/2;
        return new Point(-.5+(-.5*p.along()+h*p.across())/100,
                h+(-h*p.along()-.5*p.across())/100);
    }

    private int at(Point p) { return cell(p.x,p.z); }

    private double river(double x) {
        // Meet both bank links squarely at the shared edge. Keep the span straight.
        return meander*sin(x*10+phase)*smooth((abs(x)-.05)*6)*smooth(abs(x-.5)*9);
    }

    private static double smooth(double t) {
        t=clamp(t,0,1);
        return t*t*(3-2*t);
    }

    private boolean inside(int x,int z,int centre) {
        double a=abs(x-centre%stride), b=abs(z-centre/stride);
        return a<=n*.5 && a+sqrt(3)*b<=n+.55;
    }

    /** Digitise the centre line once. Its shoulders keep diagonal corners clear. */
    private List<Integer> arm(Point... points) {
        var path=new ArrayList<Integer>();
        for (int k=1;k<points.length;k++) {
            int a=at(points[k-1]), b=at(points[k]);
            int dx=b%stride-a%stride, dz=b/stride-a/stride, count=max(abs(dx),abs(dz));
            for (int i=path.isEmpty()?0:1;i<=count;i++) {
                int j=a+(int)round((double)dx*i/count)+stride*(int)round((double)dz*i/count);
                path.add(j);
                for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) paved.set(j+x+stride*z);
            }
        }
        roads.add(List.copyOf(path));
        return path;
    }

    private int layRoads() {
        var approach=new Point(-.105,.24);
        var bank=new Point(0,.12);
        var beyond=new Point(0,-.31);
        sites.put(broken?BRIDGE:SPAN,cell(0,3.0/n));
        sites.put(TOWER,cell(.105,-.155));
        if (stretch==Stretch.RIVER) {
            sites.put(FORD,cell(ford,river(ford)+3.0/n));
            sites.put(LAMP,cell(ford-.12,river(ford-.12)+.08));
            sites.put(TRAIL,cell(.265,river(.265)+.145));
            sites.put(CAMP,cell(.59,river(.59)+.20));
            arm(approach,bank,beyond);
            return at(bank);
        }
        var opening=region.opening();
        var start=wood(opening.woods());
        var crest=wood(opening.crest());
        var fork=wood(opening.crossroads());
        sites.put(CREST,at(crest));
        sites.put(FORK,at(fork));
        var shore=new Point(-.82,.755);
        sites.put(SHORE,at(shore));
        var first=arm(fork,crest,start);
        arm(fork,shore);
        // The centre-to-centre road crosses at the midpoint, in the same heading on each side.
        var turn=new Point(-.39,.525);
        arm(fork,turn,new Point(-.25,sqrt(3)/4),approach,bank,beyond);
        sites.put(TRAIL,cell(-.14,.32));
        sites.put(CAMP,cell(.008,.285));
        sites.put(LAMP,cell(-.075,.183));
        return first.getLast();
    }

    private double altitude(double x,double z,double water) {
        double hills=1.25+.48*sin(11*x+phase)*cos(12*z)+.2*cos(22*z+phase);
        // The road climbs through woods, then falls away towards the water.
        var crest=region.opening().crest();
        double along=-(x+.5)*.5-(z-sqrt(3)/2)*sqrt(3)/2;
        double ridge=smooth((z-.34)/.37) * (1-smooth((along+.04)/.33))
                * (.48+.52*smooth((along+.33)/.33));
        // At 64 squares the same rise has fewer steps. Scale relief to keep diagonal grades legal.
        return .19+smooth((water-2)/(.21*n))*(hills+ridge*(crest.elevation()-.8))*min(1,n/96.0);
    }

    private Woodland sample() {
        int start=layRoads();
        var heights=new int[stride*rows];
        var tiles=new char[heights.length];
        var random=new GenRandom(31*region.seed()+n);
        var clearing=new BitSet();
        for (var site:sites.entrySet()) {
            int radius=switch (site.getKey()) {case CAMP,TOWER,CREST,FORK -> 5; default -> 3;};
            for (int dx=-radius;dx<=radius;dx++) for (int dz=-radius;dz<=radius;dz++)
                clearing.set(site.getValue()+dx+dz*stride);
        }
        for (int i=0;i<tiles.length;i++) {
            int col=i%stride, row=i/stride;
            if (!inside(col,row,other) && !inside(col,row,bz*stride+bx)) {
                tiles[i]='-';
                continue;
            }
            double x=((col-bx)*ux+(row-bz)*uz)/n;
            double z=((col-bx)*vx+(row-bz)*vz)/n;
            double stream=river(x), bank=abs(z-stream)*n;
            double bay=max(0,-x-.35)*(1.20+.07*cos(phase+x*12));
            double water=bank-bay*n;
            if (water<=1.85) {
                boolean stones=abs(x-ford)*n<1.65;
                boolean deck=!broken && abs(x)*n<=1.45;
                tiles[i]=stones?'f':deck?'=':'w';
                heights[i]=stones?6:deck?19:-22;
                continue;
            }
            double h=altitude(x,z,water);
            if (x<-.35) h=min(h,.19+max(0,water-2)*.28);
            int tower=sites.get(TOWER);
            double towerDist=hypot(col-tower%stride,row-tower/stride);
            if (towerDist<=7) h+=(1.08-h)*smooth((7-towerDist)/4);
            heights[i]=(int)round(h*100);
            double density=z>.82 ? .27 : z>.64 ? .09 : .055;
            if (stretch==Stretch.RIDGE) {
                // Leave a sightline down the hollow, with the wood framing both sides of it.
                double along=-(x+.5)*.5-(z-sqrt(3)/2)*sqrt(3)/2;
                double across=(x+.5)*sqrt(3)/2-(z-sqrt(3)/2)*.5;
                if (along>.015 && abs(across)<.24+along*.46) density*=.035;
            }
            boolean trail=stretch==Stretch.RIVER
                    ? x>.055 && x<1.28 && abs(abs(z-stream)-.125-.018*sin(15*x+phase))*n<1.2
                    : x>-.16 && x<.02 && abs(z-(.285-.21*x))*n<1.1;
            if (paved.get(i)) tiles[i]='p';
            else if (water<4 || x<-.65 && water<n*.14) tiles[i]='s';
            else if (trail) tiles[i]='t';
            else if (clearing.get(i) || hypot(col-start%stride,row-start/stride)<3) tiles[i]='g';
            else if (random.chance(density*(1+.58*sin(18*x+phase)*cos(15*z)))) tiles[i]='T';
            else if (random.chance(.023)) tiles[i]='r';
            else tiles[i]=random.chance(.17)?'b':'g';
        }
        if (stretch==Stretch.RIDGE) openView(tiles,sites.get(CREST),sites.get(SHORE));
        else openView(tiles,start,sites.get(TOWER));
        int tower=sites.get(TOWER);
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            double radius=hypot(x,z);
            if (radius>=1.4 && radius<=2.1 && !(z>0 && x==0)) tiles[tower+x+z*stride]='#';
        }
        int camp=sites.get(CAMP);
        for (int offset:new int[]{-1,1,-2*stride-1,-2*stride,-2*stride+1}) tiles[camp+offset]='#';
        // Look down the descent, with the compass still pointing north.
        double lakeYaw=atan2(.5*ux+sqrt(3)/2*vx,.5*uz+sqrt(3)/2*vz);
        double riverYaw=atan2(vx,vz);
        var pair=new ValeWalk(stretch,n,bridge,neighbour,bz*stride+bx,other,
                stretch==Stretch.RIDGE ? lakeYaw : riverYaw,riverYaw,lakeYaw,
                region.opening().view().name(),List.copyOf(roads));
        return new Woodland((int)region.seed(),stride,rows,start,heights,new String(tiles),
                Map.copyOf(sites),pair);
    }

    // Thin a strip of trees in front of the landmark. Sight and approach still use the real slope.
    private void openView(char[] tiles,int from,int to) {
        int dx=to%stride-from%stride, dz=to/stride-from/stride;
        int length=max(abs(dx),abs(dz));
        for (int j=1;j<length;j++) {
            int centre=from+(int)round((double)dx*j/length)+stride*(int)round((double)dz*j/length);
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
                int i=centre+x+stride*z;
                if (tiles[i]=='T') tiles[i]='g';
            }
        }
    }
}
