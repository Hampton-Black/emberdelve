package dm.decide;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A decision model for tests: answers each request with whatever {@code answer} builds from it,
 * after {@code delayMs}, and keeps every request it was sent. No network, no key.
 */
final class ScriptedDecisionClient implements DecisionClient {

    private final Function<DecisionRequest, String> answer;
    private final long delayMs;
    final List<DecisionRequest> sent = new ArrayList<>();

    ScriptedDecisionClient(Function<DecisionRequest, String> answer, long delayMs) {
        this.answer = answer;
        this.delayMs = delayMs;
    }

    /** Every choice question answered with {@code option} at {@code confidence}. */
    static ScriptedDecisionClient everyChoice(String option, double confidence) {
        return new ScriptedDecisionClient(request -> {
            var body = dm.wire.Json.MAPPER.createObjectNode();
            body.put("model", "jev-test");
            var answers = body.putObject("answers");
            request.questions().forEach((key, q) -> {
                var a = answers.putObject(key);
                a.put("type", "choice");
                a.put("choice", option);
                a.put("confidence", confidence);
                a.putObject("probabilities").put(option, confidence);
            });
            body.putObject("usage").put("input_tokens", 300).put("output_tokens", 10);
            return body.toString();
        }, 0);
    }

    @Override
    public synchronized Decision decide(DecisionRequest request) {
        sent.add(request);
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return Decision.parse(answer.apply(request), delayMs);
    }

    @Override
    public String modelId() {
        return "jev-test";
    }
}
