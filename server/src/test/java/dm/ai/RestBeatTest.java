package dm.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Arcane Recovery is said on the rest that brings it (playtest 2026-12-16). */
class RestBeatTest {

    @Test
    @DisplayName("recovered slots are said in words, the highest level first")
    void slotWords() {
        assertEquals("a level 2 spell slot", DmService.slotWords(Map.of(2, 1)));
        assertEquals("two level 1 spell slots", DmService.slotWords(Map.of(1, 2)));
        assertEquals("a level 2 spell slot and a level 1 spell slot",
                DmService.slotWords(Map.of(1, 1, 2, 1)));
    }
}
