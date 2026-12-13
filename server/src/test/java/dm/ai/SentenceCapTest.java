package dm.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SentenceCapTest {

    private static String run(int max, List<String> deltas) {
        return run(1, max, deltas);
    }

    private static String run(int sentences, int max, List<String> deltas) {
        var out = new StringBuilder();
        var cap = new SentenceCap(sentences, max, out::append);
        deltas.forEach(cap::accept);
        return out.toString();
    }

    @Test
    @DisplayName("stops at the first sentence end, however the stream is split")
    void stopsAtASentenceEnd() {
        var text = "You hurry back through the passage, past the heap of bones by the wall. "
                + "The torch gutters. Somewhere ahead, water drips.";
        var whole = run(160, List.of(text));
        assertEquals("You hurry back through the passage, past the heap of bones by the wall.",
                whole);
        var split = run(160, List.of("You hurry back through the passage, past the heap ",
                "of bones by the wall", ". The torch ", "gutters."));
        assertEquals(whole, split);
    }

    @Test
    @DisplayName("a closing quotation mark stays with its sentence")
    void keepsTheQuote() {
        var text = "Vessk's bones lie where they fell, and the old carving reads \"Keep faith.\" "
                + "Then the dark again.";
        assertTrue(run(120, List.of(text)).endsWith("\"Keep faith.\""));
    }

    @Test
    @DisplayName("a sentence that never ends is cut at a word break by the cap")
    void runOnIsCutAtAWord() {
        var text = "you go on and on through the dark and the dust and the dripping and the "
                + "bones and the cold and the long stair and the silence that follows you";
        var cut = run(100, List.of(text));
        assertTrue(cut.length() <= 100, cut);
        assertFalse(cut.endsWith(" "));
        assertTrue(text.startsWith(cut));
    }

    @Test
    @DisplayName("two sentences when two are allowed")
    void twoSentences() {
        assertEquals("One thing. Then another.",
                run(2, 280, List.of("One thing. Then another. And a third.")));
    }

    @Test
    @DisplayName("no cap lets everything through")
    void noCap() {
        var text = "One. Two. Three. Four.";
        assertEquals(text, run(0, List.of(text)));
    }
}
