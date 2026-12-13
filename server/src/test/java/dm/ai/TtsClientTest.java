package dm.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * No network. Only the voice choice is under test, which is the part that fails silently:
 * a wrong voice is not an error anywhere, it is a skeleton that sounds like the narrator.
 */
class TtsClientTest {

    private static final Map<String, String> KINDS = Map.of(
            "skeleton", "skeleton",
            "skeleton-1", "skeleton",
            "skeleton-2", "skeleton",
            "brute", "brute",
            "fighter", "fighter");

    private TtsClient client() {
        UnaryOperator<String> kindOf = id -> KINDS.getOrDefault(id, "narrator");
        return new TtsClient("key", "narrator-voice", "skeleton-voice", kindOf);
    }

    @Test
    @DisplayName("every skeleton gets the skeleton voice, whatever its id")
    void allSkeletonsShareAVoice() {
        assertEquals("skeleton-voice", client().voiceFor("skeleton"));
        assertEquals("skeleton-voice", client().voiceFor("skeleton-1"),
                "a dungeon with two skeletons gives them distinct ids and one voice");
        assertEquals("skeleton-voice", client().voiceFor("skeleton-2"));
        assertEquals("skeleton-voice", client().voiceFor("brute"),
                "the brute shares the hostile voice; a third voice is not this ticket");
    }

    @Test
    @DisplayName("the fighter and the narrator share the narrator's voice")
    void everythingElseIsTheNarrator() {
        assertEquals("narrator-voice", client().voiceFor("fighter"));
        assertEquals("narrator-voice", client().voiceFor("narrator"));
        assertEquals("narrator-voice", client().voiceFor("nobody-in-particular"));
    }
}
