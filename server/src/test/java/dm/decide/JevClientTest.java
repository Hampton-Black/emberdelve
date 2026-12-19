package dm.decide;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** The HTTP client against a local stand-in for {@code POST /v1/systemone}. No key, no network. */
class JevClientTest {

    private HttpServer server;

    private String serve(int status, String body, AtomicReference<String> auth,
                         AtomicReference<String> sent) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/systemone", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            sent.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            var bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/systemone";
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static DecisionRequest oneNoul() {
        return new DecisionRequest(dm.wire.Json.MAPPER.createObjectNode().put("t", "x"),
                Map.of("q", new Question.Noul("Is it?")));
    }

    @Test
    @DisplayName("posts the model and questions with a bearer key, and reads the answer")
    void roundTrip() throws Exception {
        var auth = new AtomicReference<String>();
        var sent = new AtomicReference<String>();
        String url = serve(200, "{\"model\":\"jev-1.14.0\",\"answers\":{\"q\":"
                + "{\"type\":\"noul\",\"noul\":0.9}},\"usage\":{\"input_tokens\":12}}", auth, sent);
        var client = new JevClient(url, "sk-test", "jev-latest", Duration.ofSeconds(2));
        var decision = client.decide(oneNoul());
        assertEquals("Bearer sk-test", auth.get());
        var body = dm.wire.Json.MAPPER.readTree(sent.get());
        assertEquals("jev-latest", body.path("model").asText());
        assertEquals("noul", body.path("questions").path("q").path("type").asText());
        assertEquals(0.9, decision.noul("q").orElseThrow().yes(), 1e-9);
        assertEquals("jev-1.14.0", decision.model());
    }

    @Test
    @DisplayName("a 422 fails with the API's detail and never the key")
    void validationError() throws Exception {
        String url = serve(422, "{\"detail\":[{\"loc\":[\"body\",\"questions\"],"
                + "\"msg\":\"field required\",\"type\":\"missing\"}]}",
                new AtomicReference<>(), new AtomicReference<>());
        var client = new JevClient(url, "sk-secret", "jev-latest", Duration.ofSeconds(2));
        var failed = assertThrows(DecisionClient.DecisionFailed.class,
                () -> client.decide(oneNoul()));
        assertTrue(failed.getMessage().contains("422"), failed.getMessage());
        assertTrue(failed.getMessage().contains("field required"), failed.getMessage());
        assertFalse(failed.getMessage().contains("sk-secret"));
    }

    @Test
    @DisplayName("nothing listening is a failed decision, not a hang")
    void unreachable() {
        var client = new JevClient("http://127.0.0.1:1/v1/systemone", "k", "jev-latest",
                Duration.ofSeconds(2));
        assertThrows(DecisionClient.DecisionFailed.class, () -> client.decide(oneNoul()));
    }
}
