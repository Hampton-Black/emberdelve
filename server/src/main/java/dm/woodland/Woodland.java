package dm.woodland;

import dm.generate.GenRandom;

import java.util.*;

import static java.lang.Math.*;

/** A continuous field of point-up hexes. Row-major cells, centimetres, one world unit per square. */
record Woodland(int seed, int width, int rows, int start, int[] heights, String ground,
                Map<Place, Integer> places, ValeWalk vale, Atlas region) {
    Woodland(int seed, int width, int rows, int start, int[] heights, String ground,
             Map<Place, Integer> places) {
        this(seed,width,rows,start,heights,ground,places,null,null);
    }

    Woodland(int seed, int width, int rows, int start, int[] heights, String ground,
             Map<Place, Integer> places, ValeWalk vale) {
        this(seed,width,rows,start,heights,ground,places,vale,null);
    }

    int scale() { return region!=null ? region.chart().size() : vale==null ? width : vale.size(); }
    boolean atCrest(int at) { return region!=null ? distance(at,places.get(Place.CREST))<=5
            : vale!=null && vale.atCrest(this,at); }

    enum Place {
        POST("Empty hook", "A strip of blue wool hangs from the hook. The knot points away from the road."),
        LAMP("Blue lantern", "A blue lamp swings in the pines. Knots of wool lead down to the water."),
        BRIDGE("Broken bridge", "The flood tore a span away. A child's wooden shoe turns slowly in the eddy."),
        FORD("Shepherd’s ford", "White stones mark a shallow crossing. Two sets of boots flank a row of small bare footprints."),
        CAMP("Keeper’s camp", "Cold ashes. A coil of blue wool lies beside a little bag of unused bridge nails."),
        TOWER("Watchtower", "A logbook lies open. The last entry reads, “No crossing at the bridge. Carry the light downstream.”"),
        CAVE("Hidden entrance", "Boot prints disappear beneath the ridge. A second lantern hangs inside, cold and empty."),
        CREST("Take in the view", "The trees give way to the flooded valley."),
        FORK("Old crossroads", "A carved bell points down the bridge road. The other arm follows the old trade road towards the water."),
        TRAIL("Cart tracks", "One wheel has split the turf. Someone pushed a loaded cart off the road here."),
        SPAN("Stone bridge", "Fresh planks span the old abutments. The keeper has been at work."),
        SHORE("Half-buried milestone", "A line of stones vanishes into the water. One still bears the mark of the order."),
        DAM("Vale dam", "Shuttered sluices hold the valley water back. Two roads leave the old works."),
        ABBEY("Drowned Abbey", "In the silence beyond the bell tower, a candle burns."),
        MINE("Abandoned Mine", "Iron wheels have worn two deep grooves into the last stretch of the cart road."),
        CHART("Brass survey plate","Under a date older than the dam, the valley road runs past seven numbered stones to the abbey. A ferry toll is scratched out."),
        RUTS("Twin wheel ruts","Slivers of blue ore glitter in the grooves. The deeper rut runs downhill, under the weight of loaded carts."),
        NOTE("Paper on a post","“Nell, leave your mark below ours if you get back. We’re trying the dam again at first light.” Three names. A clean space below them and a stub of charcoal."),
        BUNDLE("Oilcloth bundle","A dry torch and a healing potion. Under the flap, in Nell’s hand, “Left enough up here to get you home. The rest is below. Follow the white marks.”"),
        LEDGER("Salt-stiff book","Weights of silver fill the first pages. The last hand presses through the paper. “Leave the silver. Both ropes to the dam. We heard Nell again. Another foot and they can crawl out.”"),
        GAUGE("Brass water gauge","The lake is a hand below the brass line. “Ring the abbey bell if the level falls below this mark. Keep the breached workings drowned.”"),
        SHIFT("Split slate","Two entries in one hand. “Second bell. Pell called for help below our new cut. Third bell. Pell came from the wash house. We stood listening to him beg us to dig.”"),
        STEPS("Silted steps","Wet shells cling to the top tread. Paired grooves run down the steps and continue across the newly exposed silt."),
        DOOR("Sealed doorway","A barred stair descends under the stone. Miners have chipped through the older seal from this side."),
        ABBEY_SIGN("Marks by the abbey",""), MINE_SIGN("Marks by the mine",""), HATCH_SIGN("Marks on the steps",""),
        PRINTS("Boot prints","A trail of muddy heels ends at the ivy. Above it a shepherd has cut a crook and a winding line through the ridge."),
        IVY("Trailing ivy","You lift the ivy. Worn footholds lead into a cleft, turning out of sight."),
        BELLS("Carved bells","Small pilgrim bells are cut into the stones along this branch. The worn faces point towards the water.");

        final String title, text;
        Place(String title, String text) { this.title = title; this.text = text; }
    }

    int x(int i) { return i % width; }
    int z(int i) { return i / width; }
    int index(int x, int z) { return x < 0 || z < 0 || x >= width || z >= rows ? -1 : z * width + x; }
    int distance(int a, int b) { return max(abs(x(a) - x(b)), abs(z(a) - z(b))); }
    boolean contains(int i) { return i >= 0 && i < ground.length() && ground.charAt(i) != '-'; }
    boolean open(int i) { return contains(i) && "wrT#^".indexOf(ground.charAt(i)) < 0; }

    // Prototype travel units. A straight road crossing spends one watch at every width.
    int cost(int i) {
        return switch (ground.charAt(i)) {
            case 'p', '=' -> 2;
            case 'f', 'b' -> 4;
            default -> 3;
        };
    }

    boolean withinStepHeight(int a, int b) { return abs(heights[a] - heights[b]) <= 62; }

    boolean pass(int a, int b) { return open(a) && open(b) && withinStepHeight(a,b); }

    static Woodland generate(int seed, int width) {
        if (width != 64 && width != 96 && width != 128) throw new IllegalArgumentException("Invalid width");
        for (int attempt = 0; attempt < 32; attempt++) {
            var map = new Landscape(width, new GenRandom(7919L * seed + attempt)).build(seed);
            var visited = Trails.reachable(map);
            if (map.places.values().stream().allMatch(visited::get)) return map;
        }
        throw new IllegalStateException("No connected woodland for seed " + seed);
    }

    /** Lay out the features in fractions of the width before drawing any individual tree. */
    private static final class Landscape {
        final int n, rows;
        final GenRandom random;
        final double phase, bend, swing, slope, ridge, forest;
        final int side, ford, tower, high, camp;
        final Map<Place, Integer> sites = new EnumMap<>(Place.class);

        Landscape(int n, GenRandom random) {
            this.n = n;
            this.rows = (int) round(2 * n / sqrt(3));
            this.random = random;
            phase = random.between(0, 628) * .01;
            bend = random.between(3, 9) * .01;
            swing = random.between(6, 14) * .01;
            slope = random.between(-13, 13) * .01;
            ridge = random.between(260, 470) * .01;
            forest = random.between(9, 18) * .01;
            side = random.chance(.5) ? 1 : -1;
            ford = n/2 + side * random.between(n/5, n/3);
            tower = n/2 + (random.chance(.5) ? 1 : -1) * random.between(n/7, n/4);
            high = rows/2 - random.between(n/4, n/3);
            camp = n/2 - side * random.between(n/7, n/4);
        }

        int river(int x) {
            double u = (x - n * .5) / n;
            return rows/2 + (int) round(n * (slope * u + bend * sin(u * 9 + phase)));
        }

        int road(int z) {
            double t = (z - rows * .5) / n;
            return n/2 + (int) round(n * swing * sin(12*t + phase) * min(1, abs(t)*4)
                    * min(1, (0.58 - abs(t))*6));
        }

        int at(int x, int z) { return z*n+x; }

        static double smooth(double t) {
            t = clamp(t, 0, 1);
            return t*t*(3-2*t);
        }

        double elevation(int x, int z, int bank) {
            double u = (double)x/n, v = (double)z/n;
            double hills = 1.6 + .84*sin(u*13 + phase)*cos(v*16) + .5*sin(21*v+7*u+phase);
            // Widen the southern side of the cliff into a walkable approach.
            double dx = x - tower, dz = z - high;
            double ramp = smooth((dz - abs(dx)*1.4) / (n*.075));
            double lip = smooth((n*.115 - hypot(dx,dz) + ramp*n*.08) / (1.8 + ramp*n*.14));
            double rise = ridge*lip;
            double valley = smooth((abs(bank)-2) / (n*.14));
            return .18 + valley * (hills + rise);
        }

        Woodland build(int seed) {
            int startZ = rows/2 + (int)(n*.36);
            int postZ = rows/2 + n/5;
            int lampX = (ford*2 + n/2)/3;
            int lampZ = max(river(lampX)+6, postZ-n/14);
            sites.put(Place.POST, at(road(postZ)+side*2,postZ));
            sites.put(Place.LAMP, at(lampX,lampZ));
            sites.put(Place.BRIDGE, at(n/2,river(n/2)+3));
            sites.put(Place.FORD, at(ford,river(ford)+2));
            sites.put(Place.CAMP, at(camp,startZ-n/16));
            sites.put(Place.TOWER, at(tower,high));
            int caveX = tower + (tower<n/2 ? 1 : -1) * (int)ceil(.125*n);
            sites.put(Place.CAVE, at(caveX,high));
            var heights = new int[n*rows];
            var tiles = new char[n*rows];
            int start = at(road(startZ),startZ);
            for (int i=0; i<tiles.length; i++) {
                int x=i%n, z=i/n;
                if (abs(x+.5-n*.5) + sqrt(3)*abs(z+.5-rows*.5) > n) {
                    tiles[i]='-';
                    continue;
                }
                int bank = z - river(x);
                double y = elevation(x,z,bank);
                heights[i]=(int)round(100*y);
                if (abs(bank)<=1) {
                    tiles[i] = abs(x-ford)<=1 ? 'f' : 'w';
                    heights[i]=tiles[i]=='f' ? 6 : -22;
                    continue;
                }
                boolean path = abs(x-road(z))<=1 || (abs(bank)<6 && abs(x-n/2)<=1);
                boolean clearing = false;
                for (var entry : sites.entrySet()) {
                    int j = entry.getValue();
                    double d = hypot(x-j%n,z-j/n);
                    int radius = switch (entry.getKey()) {
                        case CAMP, TOWER -> 4;
                        default -> 2;
                    };
                    if (d<=radius) clearing=true;
                    if (d<=radius && (entry.getKey()==Place.CAMP || entry.getKey()==Place.TOWER)) {
                        double level = elevation(j%n,j/n,j/n-river(j%n));
                        heights[i]=(int)round(100*(level+(y-level)*smooth((d-1.6)/2.4)));
                    }
                }
                // A narrow, winding spur to the lamp and along the bank to the ford.
                double along = (double)(x-road(postZ))/(ford-road(postZ));
                if (along>0 && along<1) {
                    double track = along<.65 ? postZ+(lampZ-postZ)*along/.65
                            : lampZ+(river(ford)+2-lampZ)*(along-.65)/.35;
                    if (abs(z-max(river(x)+2,track+sin(along*10)))<.85) path=true;
                }
                double trees = forest * (1 + .65*sin(.27*x+phase)*cos(.32*z));
                if (path) tiles[i]='p';
                else if (clearing || hypot(x-start%n,z-startZ)<4) tiles[i]='g';
                else if (random.chance(trees)) tiles[i]='T';
                else if (random.chance(.033)) tiles[i]='r';
                else tiles[i]=random.chance(.16) ? 'b' : 'g';
            }
            // Keep each inspection square outside the solid scenery. The watchtower
            // has an open south doorway and the cart sits west of the campsite.
            int centre=sites.get(Place.TOWER);
            for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) {
                double radius=hypot(dx,dz);
                if (radius>=1.4 && radius<=2.1 && !(dz>0 && dx==0))
                    tiles[centre+dx+dz*n]='#';
            }
            int fire=sites.get(Place.CAMP);
            for (int offset:new int[]{-1,1,-2*n-1,-2*n,-2*n+1}) tiles[fire+offset]='#';
            int entrance=sites.get(Place.CAVE);
            for (int offset:new int[]{-1,1,-n-1,-n,-n+1}) tiles[entrance+offset]='#';
            return new Woodland(seed,n,rows,start,heights,new String(tiles),Map.copyOf(sites));
        }
    }
}
