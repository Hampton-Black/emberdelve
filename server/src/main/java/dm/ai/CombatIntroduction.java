package dm.ai;

import dm.generate.Theme;
import dm.model.Entity;
import dm.model.NarrationSegment;
import dm.state.WorldState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One short threat before initiative. Keep the rest of the arrival in the journal, including
 * signs. A word cut can leave a fragment or remove the only mention of the enemy.
 */
public final class CombatIntroduction implements Consumer<NarrationSegment> {
    private static final Logger log = LoggerFactory.getLogger(CombatIntroduction.class);
    // About six seconds at the pace of Isolde's three enemy-first introductions.
    static final int MAX_CHARS = 96;
    private static final Pattern SENTENCE = Pattern.compile(
            "(?:^|(?<=[.!?]))\\s*+([^.!?…\"“”]{1," + (MAX_CHARS - 1) + "}[.!?])(?=\\s|$)");

    private final Pattern threat;
    private final String summary;
    private final BiConsumer<NarrationSegment, Boolean> deliver;
    private boolean spoken;

    public CombatIntroduction(WorldState state, BiConsumer<NarrationSegment, Boolean> deliver) {
        this.deliver = deliver;
        var foes = state.combat().orElseThrow().order().stream()
                .filter(c -> !c.isPlayerControlled())
                .map(c -> state.find(c.entityId()).orElseThrow())
                .filter(Entity::isAlive).filter(e -> e.roomId().equals(state.roomId())).toList();
        var terms = new ArrayList<String>();
        var counts = new LinkedHashMap<String, Integer>();
        for (var foe : foes) {
            String kind = foe.kind();
            counts.merge(kind, 1, Integer::sum);
            terms.add(foe.name());
            terms.add(kind);
            terms.add(Theme.noun(kind, 2));
            if (kind.equals("bat") || kind.equals("rat")) terms.add(kind + "s");
            if (kind.equals("brute")) terms.add("golem");
        }
        threat = Pattern.compile(terms.stream().map(Pattern::quote)
                .collect(Collectors.joining("|", "\\b(?:", ")\\b")), Pattern.CASE_INSENSITIVE);
        var groups = counts.entrySet().stream()
                .map(e -> group(e.getKey(), e.getValue())).toList();
        summary = "You face " + String.join(" and ", groups) + ".";
    }

    private static String group(String kind, int count) {
        String noun = Theme.noun(kind, count);
        if (kind.equals("brute")) noun = count == 1 ? "skeleton golem" : "skeleton golems";
        String amount = switch (count) {
            case 1 -> "aeiou".indexOf(noun.charAt(0)) >= 0 ? "an" : "a";
            case 2 -> "two";
            case 3 -> "three";
            default -> Integer.toString(count);
        };
        return amount + " " + noun;
    }

    @Override public void accept(NarrationSegment line) {
        if (!spoken && line.isNarrator()) {
            // A single provider delta can give the parser several complete sentences.
            var sentences = SENTENCE.matcher(line.text());
            while (sentences.find()) {
                String text = sentences.group(1);
                if (!threat.matcher(text).find()) continue;
                journal(line.text().substring(0, sentences.start()));
                speak(text, "sentence");
                journal(line.text().substring(sentences.end()));
                return;
            }
        }
        deliver.accept(line, true);
    }

    private void journal(String text) {
        if (!text.isBlank()) deliver.accept(NarrationSegment.narrator(text), true);
    }

    private void speak(String text, String source) {
        spoken = true;
        log.info("COMBAT INTRO  {} chars  {}", text.length(), source);
        deliver.accept(NarrationSegment.narrator(text), false);
    }

    /** Even a paragraph entirely about scenery must leave the player knowing what they face. */
    public void finish() {
        if (!spoken) speak(summary, "roster");
    }
}
