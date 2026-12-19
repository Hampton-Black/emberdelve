package dm.decide;

import dm.engine.GameEngine;
import dm.model.Event;
import dm.model.Phase;
import dm.model.StanceChoice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The stance pass answered by a decision model instead of the tools model ({@code DM_STANCES=jev},
 * a trial: see {@code docs/specs/2026-12-18-jev-decision-trial-design.md}). Same contract as
 * {@code DmService.chooseStances}: a list to play, or empty and every monster plays its role.
 *
 * <p>The call is logged as a {@code ToolCallIssued} in phase {@code STANCE}, named
 * {@value #LOGGED_NAME}, with the response body (every pick, its confidence and the probability of
 * every option) as its arguments. What is played is the caller's {@code StanceSet}, so a replay
 * reads the picks back and never calls Jev: no schema change.
 */
public final class JevStances {

    public static final String LOGGED_NAME = "jev.stances";

    private static final Logger log = LoggerFactory.getLogger(JevStances.class);
    private static final ExecutorService CALLS = Executors.newVirtualThreadPerTaskExecutor();

    private final DecisionClient client;
    private final double minConfidence;

    public JevStances(DecisionClient client, double minConfidence) {
        this.client = client;
        this.minConfidence = minConfidence;
    }

    public String modelId() {
        return client.modelId();
    }

    /** One round's picks, or empty on a miss. Logs the call either way it answered. */
    public Optional<List<StanceChoice>> choose(GameEngine engine, Duration deadline) {
        return chooseDetailed(engine, deadline).flatMap(Outcome::played);
    }

    /**
     * What one call came to, for the trial's report as much as for play: the decision (empty on a
     * miss), how it read, and why it missed if it did.
     */
    public record Outcome(Optional<Decision> decision, Optional<StanceQuestions.Reading> reading,
                          String miss, long millis) {

        /** The choices to play, empty when nothing usable came back. */
        public Optional<List<StanceChoice>> played() {
            return reading.map(StanceQuestions.Reading::choices).filter(c -> !c.isEmpty());
        }
    }

    public Optional<Outcome> chooseDetailed(GameEngine engine, Duration deadline) {
        if (!engine.combat().isActive()) {
            return Optional.empty();
        }
        var asked = StanceQuestions.request(engine.state(), engine.combat().view());
        if (asked.isEmpty()) {
            return Optional.empty();
        }
        long began = System.nanoTime();
        Decision decision;
        try {
            decision = CompletableFuture.supplyAsync(() -> client.decide(asked.get()), CALLS)
                    .get(deadline.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            log.info("JEV STANCE missed the {}ms deadline; role defaults", deadline.toMillis());
            return Optional.of(miss("deadline", began));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.of(miss("interrupted", began));
        } catch (Exception e) {
            var cause = e.getCause() == null ? e : e.getCause();
            log.warn("JEV STANCE call failed; role defaults: {}", cause.getMessage());
            return Optional.of(miss("failed: " + cause.getMessage(), began));
        }
        var reading = StanceQuestions.read(decision, asked.get(), minConfidence);
        boolean accepted = !reading.choices().isEmpty();
        String message = String.format(java.util.Locale.ROOT,
                "%s %dms, %d of %d picked, lowest confidence %.2f, floor %.2f%s",
                decision.model(), decision.millis(), reading.choices().size(),
                asked.get().questions().size(), reading.minConfidence(), minConfidence,
                reading.unreadable().isEmpty() ? "" : ", unreadable " + reading.unreadable());
        engine.log().append(new Event.ToolCallIssued(Instant.now(), Phase.STANCE, LOGGED_NAME,
                decision.body(), accepted, message));
        log.info("JEV STANCE {}", message);
        return Optional.of(new Outcome(Optional.of(decision), Optional.of(reading), "",
                (System.nanoTime() - began) / 1_000_000));
    }

    private static Outcome miss(String why, long began) {
        return new Outcome(Optional.empty(), Optional.empty(), why,
                (System.nanoTime() - began) / 1_000_000);
    }
}
