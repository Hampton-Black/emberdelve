package dm.decide;

import dm.model.Event;
import dm.model.Stance;
import dm.model.StanceChoice;
import dm.state.EventLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Jev asked about fights already played: {@code ./gradlew stanceTrial --args='--saved'}. For each
 * {@link Event.StanceSet} in a saved session the log is folded up to that event, which is the
 * board the tools model was asked about, and Jev is asked the same round. Nothing is played on, so
 * each round is its own question: this says what Jev would have picked then, not how the fight
 * would have gone after. The saved files are only read.
 *
 * <p>A session at an older schema is skipped, as everywhere (ADR-0002). So is one whose stances
 * Jev already chose: there is no tools model to compare with.
 */
public final class SavedStances {

    private static final Path REPORT = Path.of("../docs/evidence/jev-saved-games.md");
    private static final double[] FLOORS = {0.5, 0.3, 0.2, 0.0};
    private static final String PRESS = "press";

    /** One enemy round as saved: the question its board makes, and what was played. */
    record Round(String session, int round, DecisionRequest asked, Event.StanceSet played) {
    }

    /** One monster in one round: what was played, and Jev's raw pick before any floor. */
    record Pick(String session, int round, String kind, String health, String distance,
                boolean missed, String played, String jev, double confidence) {

        String jevAt(double floor) {
            return confidence < floor ? PRESS : jev;
        }
    }

    private SavedStances() {
    }

    /** The enemy rounds of one saved log, each with the board as it stood before it. */
    static List<Round> rounds(String session, List<Event> events) {
        var out = new ArrayList<Round>();
        var log = new EventLog();
        for (var event : events) {
            if (event instanceof Event.StanceSet set) {
                StanceQuestions.request(log.state())
                        .ifPresent(q -> out.add(new Round(session, set.round(), q, set)));
            }
            log.append(event);
        }
        return out;
    }

    static List<Pick> picks(Round round, Decision decision) {
        var played = new LinkedHashMap<String, String>();
        round.played().choices().forEach(c -> played.put(c.entityId(), name(c)));
        var out = new ArrayList<Pick>();
        for (var m : round.asked().state().path("monsters")) {
            String id = m.path("id").asText();
            var answer = decision.choice(StanceQuestions.KEY + id);
            out.add(new Pick(round.session(), round.round(), m.path("is").asText(),
                    m.path("health").asText(), m.path("nearest hero").asText(),
                    !round.played().fromModel(), played.getOrDefault(id, PRESS),
                    answer.map(Answer.Choice::choice).orElse(PRESS),
                    answer.map(Answer.Choice::confidence).orElse(0.0)));
        }
        return out;
    }

    private static String name(StanceChoice c) {
        return c.stance() == Stance.PROTECT ? "protect:" + c.protectId()
                : c.stance().name().toLowerCase(Locale.ROOT);
    }

    public static void run(Path dir, DecisionClient client, String args) throws IOException {
        List<Path> files;
        try (var found = Files.list(dir)) {
            files = found.filter(f -> f.toString().endsWith(".jsonl")).sorted().toList();
        }
        var rounds = new ArrayList<Round>();
        var models = new LinkedHashMap<String, Integer>();
        int oldSchema = 0;
        int byJev = 0;
        for (var file : files) {
            List<Event> events;
            try {
                events = EventLog.load(file).events();
            } catch (IllegalStateException | java.io.UncheckedIOException e) {
                oldSchema++;
                continue;
            }
            if (events.stream().anyMatch(e -> e instanceof Event.ToolCallIssued t
                    && t.name().equals(JevStances.LOGGED_NAME))) {
                byJev++;
                continue;
            }
            String name = file.getFileName().toString().replace(".jsonl", "");
            var found = rounds(name, events);
            if (!found.isEmpty()) {
                rounds.addAll(found);
                events.stream().filter(Event.SessionStarted.class::isInstance)
                        .map(e -> ((Event.SessionStarted) e).toolModel())
                        .forEach(m -> models.merge(m, 1, Integer::sum));
            }
        }

        var picks = new ArrayList<Pick>();
        var millis = new ArrayList<Long>();
        int failed = 0;
        for (var round : rounds) {
            try {
                var decision = client.decide(round.asked());
                millis.add(decision.millis());
                picks.addAll(picks(round, decision));
            } catch (DecisionClient.DecisionFailed e) {
                failed++;
                System.out.println("FAILED " + round.session() + " round " + round.round() + ": "
                        + e.getMessage());
            }
        }
        String report = report(args, client.modelId(), rounds.size(), failed, oldSchema, byJev,
                models, millis, picks);
        System.out.println(report);
        if (!args.contains("--fake-jev")) {
            Files.writeString(REPORT, report);
        }
    }

    static String report(String args, String model, int rounds, int failed, int unreadable,
                         int byJev, Map<String, Integer> models, List<Long> millis,
                         List<Pick> picks) {
        var answered = picks.stream().filter(p -> !p.missed()).toList();
        var sorted = millis.stream().sorted().toList();
        var out = new StringBuilder();
        out.append("# Jev on saved games\n\n");
        out.append(String.format(Locale.ROOT, "Generated by `cd server && ./gradlew stanceTrial "
                        + "--args='%s'` on %s. %d enemy rounds asked of %s, %d failed; %d "
                        + "monster-rounds. Sessions by tools model: %s. Skipped: %d unreadable or "
                        + "at an older schema, %d already played on Jev.\n\n", args,
                LocalDate.now(), rounds, model, failed, picks.size(), models, unreadable, byJev));
        out.append("Each round is asked alone, on the board as saved. Jev sees the board in words; "
                + "the tools model also saw the story so far.\n\n");
        if (!sorted.isEmpty()) {
            out.append(String.format(Locale.ROOT, "Latency: median %d ms, slowest %d ms.\n\n",
                    sorted.get(sorted.size() / 2), sorted.getLast()));
        }
        out.append("## At each confidence floor\n\n");
        out.append(String.format(Locale.ROOT, "Over the %d monster-rounds the tools model "
                + "answered. It played something other than press in %d.\n\n", answered.size(),
                answered.stream().filter(p -> !p.played().equals(PRESS)).count()));
        out.append("| Floor | Same as played | Jev not press | Both not press | "
                + "Only the tools model | Only Jev |\n|---|---|---|---|---|---|\n");
        for (double f : FLOORS) {
            long same = answered.stream().filter(p -> p.jevAt(f).equals(p.played())).count();
            long jev = answered.stream().filter(p -> !p.jevAt(f).equals(PRESS)).count();
            long both = answered.stream().filter(p -> !p.jevAt(f).equals(PRESS)
                    && !p.played().equals(PRESS)).count();
            long tools = answered.stream().filter(p -> !p.played().equals(PRESS)).count();
            out.append(String.format(Locale.ROOT, "| %.1f | %d of %d | %d | %d | %d | %d |\n", f,
                    same, answered.size(), jev, both, tools - both, jev - both));
        }
        out.append("\n## Every round where either was not press\n\n");
        out.append("Jev's raw pick, before any floor.\n\n");
        out.append("| Session | Round | Monster | Health | Nearest hero | Played | Jev | "
                + "Confidence |\n|---|---|---|---|---|---|---|---|\n");
        picks.stream().filter(p -> !p.played().equals(PRESS) || !p.jev().equals(PRESS))
                .forEach(p -> out.append(String.format(Locale.ROOT,
                        "| %s | %d | %s | %s | %s | %s | %s | %.2f |\n", p.session(), p.round(),
                        p.kind(), p.health(), p.distance(),
                        p.missed() ? "press (missed)" : p.played(), p.jev(), p.confidence())));
        return out.toString();
    }
}
