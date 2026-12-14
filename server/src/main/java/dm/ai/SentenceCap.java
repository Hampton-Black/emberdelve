package dm.ai;

import java.util.function.Consumer;

/**
 * Lets streamed narration through until it has said enough, then stops at a sentence end.
 *
 * <p>Length is the one thing a prompt does not hold: M0 measured a brevity rule making narration
 * longer, and the 2026-12-13 playtest heard "a sentence or two" come back as 411-457 characters on
 * every return crossing. So a return's length is decided here, in code. Text past the cut is
 * dropped before the parser sees it, so it is never spoken, logged or kept in the history.
 */
final class SentenceCap {

    /** A sentence ends at one of these, followed by a space, a quote or the end of the text. */
    private static final String ENDS = ".!?";

    private final int maxSentences;
    private final int maxChars;
    private int sentences;
    private int scanned;
    private final Consumer<String> downstream;
    private final StringBuilder seen = new StringBuilder();
    private boolean closed;

    /** {@code maxChars} of zero or less lets everything through. */
    SentenceCap(int maxSentences, int maxChars, Consumer<String> downstream) {
        this.maxSentences = maxSentences;
        this.maxChars = maxChars;
        this.downstream = downstream;
    }

    void accept(String delta) {
        if (closed || delta.isEmpty()) {
            return;
        }
        if (maxChars <= 0) {
            downstream.accept(delta);
            return;
        }
        int from = seen.length();
        seen.append(delta);
        int cut = cutAt(from);
        if (cut < 0) {
            downstream.accept(delta);
            return;
        }
        closed = true;
        if (cut > from) {
            downstream.accept(seen.substring(from, cut));
        }
    }

    /** Whether the cap stopped the narration short. */
    boolean cut() {
        return closed;
    }

    /**
     * Where to stop, or -1 to keep going: just after the {@code maxSentences}th sentence end, or
     * at the last word break before {@code maxChars} once that is passed.
     */
    private int cutAt(int from) {
        for (int i = scanned; i < seen.length(); i++) {
            if (ENDS.indexOf(seen.charAt(i)) < 0) {
                scanned = i + 1;
                continue;
            }
            int end = i + 1;
            // Keep a closing quotation mark with its sentence.
            while (end < seen.length() && "\"'”’".indexOf(seen.charAt(end)) >= 0) {
                end++;
            }
            // A sentence end is followed by whitespace; at the edge of a delta, wait and see.
            if (end >= seen.length()) {
                break;
            }
            scanned = end;
            if (Character.isWhitespace(seen.charAt(end)) && ++sentences >= maxSentences) {
                return Math.max(from, end);
            }
        }
        if (seen.length() >= maxChars) {
            int space = seen.lastIndexOf(" ", maxChars);
            return Math.max(from, space > maxChars / 2 ? space : maxChars);
        }
        return -1;
    }
}
