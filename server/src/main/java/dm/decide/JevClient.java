package dm.decide;

import dm.ai.Config;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Jev, TypeSafe's decision model, over its System One API: {@code POST /v1/systemone} with a
 * bearer key. Read from docs.typesafe.ai/api on 2026-12-18; nothing here has been run against the
 * live endpoint yet. {@code JEV_URL} points it at a gateway that speaks the same body instead
 * (OpenRouter's {@code https://openrouter.ai/api/v1/systemone} with an OpenRouter key and model
 * {@code typesafe/jev-1.14}).
 *
 * <p>The key is read from config and never logged; an error names the status and the API's
 * {@code detail}, nothing else.
 */
public final class JevClient implements DecisionClient {

    public static final String DEFAULT_URL = "https://api.typesafe.ai/v1/systemone";
    public static final String DEFAULT_MODEL = "jev-latest";

    private final HttpClient http;
    private final URI url;
    private final String key;
    private final String model;
    private final Duration timeout;

    public JevClient(String url, String key, String model, Duration timeout) {
        this.url = URI.create(url);
        this.key = key;
        this.model = model;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    /**
     * From {@code JEV_API_KEY}, {@code JEV_MODEL} and {@code JEV_URL}; empty with no key.
     * {@code timeout} is the HTTP limit; the caller's deadline is usually tighter.
     */
    public static Optional<JevClient> from(Config config, Duration timeout) {
        return config.get("JEV_API_KEY").map(key -> new JevClient(
                config.get("JEV_URL", DEFAULT_URL), key,
                config.get("JEV_MODEL", DEFAULT_MODEL), timeout));
    }

    @Override
    public Decision decide(DecisionRequest request) {
        String body = request.toJson(model).toString();
        var call = HttpRequest.newBuilder(url)
                .timeout(timeout)
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        long began = System.nanoTime();
        HttpResponse<String> response;
        try {
            response = http.send(call, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new DecisionFailed("jev unreachable: " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " " + e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DecisionFailed("jev call interrupted");
        }
        long millis = (System.nanoTime() - began) / 1_000_000;
        if (response.statusCode() != 200) {
            throw new DecisionFailed("jev answered " + response.statusCode() + ": "
                    + detail(response.body()));
        }
        return Decision.parse(response.body(), millis);
    }

    /** The API puts the reason under {@code detail} (a string, or a list for a 422). */
    static String detail(String body) {
        try {
            var detail = dm.wire.Json.MAPPER.readTree(body).path("detail");
            if (detail.isMissingNode()) {
                return truncate(body);
            }
            return truncate(detail.isTextual() ? detail.asText() : detail.toString());
        } catch (IOException e) {
            return truncate(body);
        }
    }

    private static String truncate(String text) {
        return text.length() > 300 ? text.substring(0, 300) + "…" : text;
    }

    @Override
    public String modelId() {
        return model;
    }
}
