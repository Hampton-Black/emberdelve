package dm.woodland;

import dm.region.Region;
import dm.region.RegionRules;
import java.util.*;

import static dm.woodland.Woodland.Place;
import static dm.woodland.Woodland.Place.*;

/** The evidence chosen for this walk. Provenance stays in Started, never in the public chart. */
record ValeStories(Map<Place,Region.Sign> signs, Map<Place,Front> fronts, String sketch, String branch) {
    ValeStories {
        signs=Map.copyOf(signs);
        fronts=Map.copyOf(fronts);
    }

    // The first row is centred on origin. Each further row runs away from the approach.
    record Front(int origin,int dx,int dz,int halfWidth,int depth) {
        int back(int width) { return dx+dz*width; }
        int along(int width) { return dz-dx*width; }
        int cell(int width,int x,int row) { return origin+x*along(width)+row*back(width); }
    }

    enum Trace {
        PAWS("Paw prints","Wolf tracks","The two middle toes sit well ahead of the others. Wolves have been using this entrance."),
        ROOST("Black flecks","Bat roost","The pile under the lintel crumbles into bright fragments of beetle shells. Bats roost inside."),
        TEETH("Gnawed timber","Rat marks","Paired grooves run right through the wood. The rats here are enormous."),
        BOOTS("Small boot prints","Goblin tracks","A scrap of goblin leatherwork is caught in the hobnails."),
        STUDS("Hobnailed prints","Hobgoblin tracks","Studs in three ranks. The tread of a hobgoblin soldier."),
        BONES("Parallel scratches","Skeletal prints","Every toe left a point in the stone. A skeleton walked here."),
        DRAG("Dragging footprints","Zombie tracks","A strip of putrid flesh clings to a stone. A zombie dragged its foot here."),
        WEIGHT("Deep footprints","Crushed bone","The stone has cracked beneath something very heavy.");

        final String glimpse, identified, detail;
        Trace(String glimpse,String identified,String detail) {
            this.glimpse=glimpse; this.identified=identified; this.detail=detail;
        }
        static Trace of(Region.Sign sign) {
            return switch (sign.kind()) {
                case "wolf" -> PAWS;
                case "bat" -> ROOST;
                case "rat" -> TEETH;
                case "goblin" -> BOOTS;
                case "hobgoblin" -> STUDS;
                case "skeleton" -> BONES;
                case "zombie" -> DRAG;
                case "brute" -> WEIGHT;
                default -> throw new IllegalArgumentException("Unknown sign");
            };
        }
    }

    String label(Place p,Set<Place> read,boolean taken) {
        boolean studied=read.contains(p);
        if (signs.containsKey(p)) {
            var trace=Trace.of(signs.get(p));
            return studied ? trace.identified : trace.glimpse;
        }
        return switch (p) {
            case DOOR -> studied ? "Ancient Prison" : "Sealed doorway";
            case BUNDLE -> taken ? "Empty oilcloth" : studied ? "Torch and healing potion" : p.title;
            case NOTE -> studied ? "Rendezvous note" : p.title;
            case LEDGER -> studied ? "Salvage ledger" : p.title;
            case SHIFT -> studied ? "Miner’s shift slate" : p.title;
            default -> p.title;
        };
    }

    String glimpse(Place p) {
        if (signs.containsKey(p)) return signs.get(p).observation();
        return switch (p) {
            case LEDGER -> "Silver lies abandoned by a salt-stiff ledger.";
            case BELLS -> branch;
            case STEPS -> "A flight of steps is emerging from the silt.";
            case DOOR -> "A sealed doorway · The bar is on the outside.";
            default -> p.title;
        };
    }

    // Direction of the marks at our feet, rounded to an eighth turn. No destination or range.
    static double facing(Woodland land,Place mark,Place towards) {
        int a=land.places().get(mark),b=land.places().get(towards);
        double turn=Math.atan2(land.x(b)-land.x(a),land.z(b)-land.z(a));
        return Math.round(turn*4/Math.PI)*Math.PI/4;
    }

    /** Matches are symmetric. A site sighting or a route never counts as reading its evidence. */
    private record Match(Place a, Place b, String detail) {}
    private static final List<Match> MATCHES=List.of(
            new Match(CHART,SHORE,"The seventh stone on the plate is missing. Its road runs straight into the lake."),
            new Match(NOTE,DAM,"The three signatures on the post match the chalk initials at the wheel."),
            new Match(LEDGER,DAM,"The stretcher at the wheel fits the lid missing from the abbey’s silver crate."),
            new Match(SHIFT,LEDGER,"Pell was safe above ground when they heard his voice. Hearing Nell leaves her fate uncertain."),
            new Match(MINE,GAUGE,"The gallery roof on the drawing is level with the brass line. The dam was built to drown the breach."),
            new Match(DOOR,MINE,"The split in the seal follows the ore seam on the miners’ drawing."),
            new Match(STEPS,DAM,"These are the twin grooves on the sluice keeper’s sketch."),
            new Match(PRINTS,IVY,"The crook marks the first turn of this passage."));

    String inspect(Place p,Set<Place> read,boolean taken) {
        if (signs.containsKey(p)) {
            var sign=signs.get(p);
            return sign.observation()+" "+Trace.of(sign).detail+" The threshold is as far as you can go.";
        }
        String text=switch (p) {
            case ABBEY -> "A candle burns behind the grille. A scrap of silver wrapping reads “Leave it. I can hear Nell.” A ledger lies outside. The doors stay shut.";
            case MINE -> "White stripes lead down beside a painted torch and a bundle of bandages. On the mine section a new ore cut splits an older wall. The roof of the gallery bears a brass flood mark. The way in ends here for now.";
            case DAM -> "On the wheel, three chalk initials and a turn for each name. A silver crate lid serves as a stretcher. “Open another foot. We heard them calling.” "+sketch;
            case SHORE -> "Stone VI. The next stones vanish under water. A fresh strip of pale mud lies below the old tide stain.";
            case DOOR -> "The outer bar bears a gaoler’s seal older than the dam. A pick has split it where a vein of ore runs through the stone. Carved below, “It speaks with the voices of those you love.” The door holds.";
            case BUNDLE -> taken ? "Only the wrapper is left. Nell’s note points to the larger cache below the white stripes." : p.text;
            case FORK,BELLS -> branch;
            default -> p.text;
        };
        for (var match:MATCHES) {
            if (p==match.a && read.contains(match.b) || p==match.b && read.contains(match.a))
                text+=" "+match.detail;
        }
        return text;
    }

    // Independent leads, all usable without rolls or a visit inside a site.
    private static final List<Set<Place>> LEADS=List.of(Set.of(CHART,SHORE),Set.of(DAM,LEDGER),
            Set.of(MINE,DOOR),Set.of(SHIFT,DOOR),Set.of(MINE,GAUGE),Set.of(DAM,STEPS),Set.of(BUNDLE,MINE));

    void validate(Region region, Woodland land) {
        RegionRules.validate(region);
        var visibleWays=Trails.reachable(land,false);
        for (var lead:LEADS) {
            if (lead.stream().map(land.places()::get).filter(Objects::nonNull).distinct().filter(visibleWays::get).count()<2)
                throw new IllegalStateException("Missing independent evidence "+lead);
        }
        for (var entry:land.places().entrySet())
            if (!visibleWays.get(entry.getValue()))
                throw new IllegalStateException("Unreachable "+entry+" ("+land.ground().charAt(entry.getValue())+")");
        for (var front:fronts.values())
            if (!visibleWays.get(front.cell(land.width(),0,-1)))
                throw new IllegalStateException("Unreachable entrance "+front);
        var atlas=land.region();
        // Real roads must still clear the walls. The pre-flood road and broken span can end in water.
        var roads=new ArrayList<>(atlas.chart().roads());
        roads.addAll(atlas.uncharted());
        for (var road:roads) {
            var cells=road.cells();
            for (int j=1;j<cells.size();j++) {
                int a=cells.get(j-1),b=cells.get(j);
                if (Trails.legalStep(land,a,b)) continue;
                if (road.id().equals("TRADE") && (land.ground().charAt(a)=='w' || land.ground().charAt(b)=='w')) continue;
                if (road.id().equals("BRIDGE_ROAD") && land.places().containsKey(BRIDGE)
                        && land.distance(b,land.places().get(BRIDGE))<9) continue;
                throw new IllegalStateException("Story blocked "+road.id()+" at "+a+" to "+b);
            }
        }
    }
}
