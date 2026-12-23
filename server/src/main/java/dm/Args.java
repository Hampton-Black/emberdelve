package dm;

import java.nio.file.Path;
import java.util.Optional;

/**
 * The command line, parsed once.
 *
 * <p>A record rather than three scattered loops in {@code main} because {@code --port} is now
 * load-bearing: the Godot client derives every URL it uses from one setting, and a port the
 * server misreads is a client that attaches to nothing with no error worth reading.
 */
public record Args(boolean demoMode, int port, Long generateSeed, Optional<Path> replay,
                   Long dumpSeed, SiteKind site, Integer measureDress, Long dumpRegionSeed) {

    /**
     * What a delve is played on (M1 spec §9). Generated is the default since the M1 gate passed;
     * {@code --site authored} boots the authored five, the fixed point the fixtures replay in.
     */
    public enum SiteKind { AUTHORED, GENERATED }

    public Args(boolean demoMode, int port, Long generateSeed, Optional<Path> replay) {
        this(demoMode, port, generateSeed, replay, null);
    }

    public Args(boolean demoMode, int port, Long generateSeed, Optional<Path> replay,
                Long dumpSeed) {
        this(demoMode, port, generateSeed, replay, dumpSeed,
                generateSeed == null ? SiteKind.AUTHORED : SiteKind.GENERATED, null, null);
    }

    private static final int DEFAULT_PORT = 7070;

    public static Args parse(String[] args) {
        boolean demo = false;
        int port = DEFAULT_PORT;
        Long seed = null;
        Optional<Path> replay = Optional.empty();
        Long dump = null;
        Long dumpRegion = null;
        SiteKind site = null;
        Integer measure = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--demo" -> demo = true;
                case "--port" -> {
                    port = Integer.parseInt(value(args, i, "--port"));
                    i++;
                }
                case "--generate" -> {
                    seed = Long.parseLong(value(args, i, "--generate"));
                    i++;
                }
                case "--dump" -> {
                    dump = Long.parseLong(value(args, i, "--dump"));
                    i++;
                }
                case "--dump-region" -> {
                    dumpRegion = Long.parseLong(value(args, i, "--dump-region"));
                    i++;
                }
                case "--site" -> {
                    site = switch (value(args, i, "--site")) {
                        case "authored" -> SiteKind.AUTHORED;
                        case "generated" -> SiteKind.GENERATED;
                        default -> throw new IllegalArgumentException(
                                "--site is authored or generated, not " + args[i + 1]);
                    };
                    i++;
                }
                case "--measure-dress" -> {
                    measure = Integer.parseInt(value(args, i, "--measure-dress"));
                    i++;
                }
                case "--replay" -> {
                    replay = Optional.of(Path.of(value(args, i, "--replay")));
                    i++;
                }
                default -> { }
            }
        }

        if (seed != null && site == SiteKind.AUTHORED) {
            throw new IllegalArgumentException("--generate pins a generated site; "
                    + "it cannot be combined with --site authored");
        }
        if (site == null) {
            site = SiteKind.GENERATED;
        }
        return new Args(demo, port, seed, replay, dump, site, measure, dumpRegion);
    }

    private static String value(String[] args, int at, String flag) {
        if (at + 1 >= args.length) {
            throw new IllegalArgumentException(flag + " needs a value");
        }
        return args[at + 1];
    }
}
