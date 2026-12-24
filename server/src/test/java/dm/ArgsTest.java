package dm;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArgsTest {

    @Test
    void dumpRegionTakesASeedIndependentlyOfTheSite() {
        var args = Args.parse(new String[]{"--dump-region", "-71"});
        assertEquals(-71L, args.dumpRegionSeed());
        assertNull(args.generateSeed());
        assertNull(args.dumpSeed());
        assertThrows(IllegalArgumentException.class, () -> Args.parse(new String[]{"--dump-region"}));
    }

    @Test
    void defaultsToSevenThousandSeventyAndRealDice() {
        var args = Args.parse(new String[] {});
        assertEquals(7070, args.port());
        assertFalse(args.demoMode());
        assertNull(args.generateSeed());
    }

    @Test
    void readsEveryFlag() {
        var args = Args.parse(new String[] {"--demo", "--port", "7171", "--generate", "7"});
        assertTrue(args.demoMode());
        assertEquals(7171, args.port());
        assertEquals(7L, args.generateSeed());
    }

    @Test
    void aPortWithNoNumberAfterItIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> Args.parse(new String[] {"--port"}));
    }

    @Test
    void aPortThatIsNotANumberIsAnError() {
        assertThrows(IllegalArgumentException.class,
                () -> Args.parse(new String[] {"--port", "seven"}));
    }

    @Test
    @DisplayName("--replay takes a path")
    void parsesReplay() {
        var args = Args.parse(new String[]{"--replay", "sessions/a.jsonl"});
        assertEquals(Path.of("sessions/a.jsonl"), args.replay().orElseThrow());
    }

    @Test
    @DisplayName("a normal game starts in the Vale, including with demo dice")
    void regionByDefault() {
        var plain = Args.parse(new String[] {});
        assertEquals(Args.SiteKind.REGION, plain.site());
        assertEquals(Args.SiteKind.REGION, Args.parse(new String[]{"--demo"}).site());
        assertNull(plain.generateSeed());
    }

    @Test
    @DisplayName("--site generated draws a site per delve; --generate pins one")
    void siteFlags() {
        var drawn = Args.parse(new String[] {"--site", "generated"});
        assertEquals(Args.SiteKind.GENERATED, drawn.site());
        assertNull(drawn.generateSeed());

        var pinned = Args.parse(new String[] {"--generate", "7"});
        assertEquals(Args.SiteKind.GENERATED, pinned.site());
        assertEquals(7L, pinned.generateSeed());

        assertEquals(Args.SiteKind.AUTHORED,
                Args.parse(new String[] {"--site", "authored"}).site());
    }

    @Test
    @DisplayName("a pinned seed on the authored site, or an unknown site, is an error")
    void badSiteFlags() {
        assertThrows(IllegalArgumentException.class,
                () -> Args.parse(new String[] {"--site", "authored", "--generate", "7"}));
        assertThrows(IllegalArgumentException.class,
                () -> Args.parse(new String[] {"--site", "procedural"}));
    }

    @Test
    @DisplayName("--measure-dress takes a count")
    void measureDress() {
        assertEquals(20, Args.parse(new String[] {"--measure-dress", "20"}).measureDress());
    }
}
