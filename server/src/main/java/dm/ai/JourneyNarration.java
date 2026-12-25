package dm.ai;

import dm.model.NarrationSegment;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** One short sentence per road fact. Check it before it reaches the log or the voice. */
final class JourneyNarration implements Consumer<NarrationSegment> {
    // The same space as a quiet room return. Never read a cut-off word or a fragment.
    private static final int MAX_CHARS = 160;
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?…])\\s*");
    private static final Pattern COMMENTARY = Pattern.compile(
            "[<>\"“”{}:]|\\b(?:I|we|our|my|prompt|instructions?|constraints?|narrat(?:e|ion|or)|"
                    + "second person|party member|system|response|reasoning|analysis)\\b", Pattern.CASE_INSENSITIVE);
    // Match public words in the observation. In particular a sign names the prints,
    // not the creature, and a sealed doorway has no prison name yet.
    private static final Pattern SUBJECT = Pattern.compile(
            "\\b(?:abbey|mine|doorway|prison|bell|stone|watch|paw|boot|droppings|wolf|goblin|bat|trail)\\b");

    private final List<String> facts;
    private final Consumer<NarrationSegment> deliver;
    private int next;

    JourneyNarration(List<String> facts, Consumer<NarrationSegment> deliver) {
        this.facts = facts;
        this.deliver = deliver;
    }

    @Override public void accept(NarrationSegment segment) {
        // The parser can release several sentences together, or a final unpunctuated fragment.
        for (var sentence : SENTENCE_END.split(segment.text().strip())) {
            if (next == facts.size()) return;
            if (!segment.isNarrator() || sentence.length() > MAX_CHARS || COMMENTARY.matcher(sentence).find()
                    || !(sentence.endsWith(".") || sentence.endsWith("!"))) {
                finish();
                return;
            }
            // Skip introductory filler ("You are Corwin.") while the actual sighting streams.
            var required = subjects(facts.get(next));
            if (required.isEmpty() || !subjects(sentence).containsAll(required)) continue;
            deliver.accept(NarrationSegment.narrator(sentence));
            next++;
        }
    }

    private static Set<String> subjects(String text) {
        return SUBJECT.matcher(text.toLowerCase(Locale.ROOT)).results()
                .map(match -> match.group()).collect(Collectors.toSet());
    }

    /** Fill any gaps with the actual observations. Further tokens have no facts left. */
    void finish() {
        while (next < facts.size()) deliver.accept(NarrationSegment.narrator(facts.get(next++)));
    }
}
