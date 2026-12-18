package dm.decide;

/**
 * The seam for a decision model: state and closed questions in, typed picks with a confidence
 * out, in a few hundred milliseconds. Not a {@link dm.ai.DmClient}: it writes no text and calls
 * no tools, so it cannot stand in for either DM model (ADR-0003). It picks; the server decides.
 */
public interface DecisionClient {

    /** One call. Blocking; the caller owns the deadline. */
    Decision decide(DecisionRequest request);

    /** The model id sent, for logs and reports. */
    String modelId();

    /** The call did not return a usable answer: transport, status, or an unreadable body. */
    final class DecisionFailed extends RuntimeException {
        public DecisionFailed(String message) {
            super(message);
        }
    }
}
