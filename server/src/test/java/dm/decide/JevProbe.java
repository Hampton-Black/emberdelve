package dm.decide;

import com.fasterxml.jackson.databind.SerializationFeature;
import dm.ai.Config;
import dm.state.EventLog;
import dm.wire.Json;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * One request per Jev use, sent once, answers printed: the first thing to run with a key.
 * {@code cd server && ./gradlew jevProbe} ({@code --args='--print'} shows the requests and sends
 * nothing, no key needed). Each response is also written to {@code build/jev-probe/<use>.json},
 * where it can replace the hand-built fixtures in {@code src/test/resources/decide/}.
 */
public final class JevProbe {

    public static void main(String[] args) throws Exception {
        boolean printOnly = List.of(args).contains("--print");
        var pretty = Json.MAPPER.copy().enable(SerializationFeature.INDENT_OUTPUT);

        // One skeleton beside the fighter, one three squares off: attack and shove are legal.
        var fight = StanceQuestionsTest.twoSkeletons(new EventLog(), 6, 6, 7, 8);
        var requests = new LinkedHashMap<String, DecisionRequest>();
        requests.put("stances", StanceQuestions.request(fight.state(), fight.combat().view())
                .orElseThrow());
        requests.put("intent", IntentQuestions.request("I slam my shield into the nearer "
                + "skeleton and knock it flat", fight.state(), fight.combat().view(), "fighter"));
        requests.put("watch", WatchQuestions.request(new WatchQuestions.Watch("pine forest",
                "broken hills", "three wolves at a carcass", "wary, unwilling to give up the meat",
                List.of("ravens circling"), "", false, "the barrow's seal fails in two days")));
        requests.put("tone", ToneQuestions.request("Your heart pounds and you decide to run. "
                + "Roll a DC 15 Dexterity check to reach the door at square 4,7."));

        if (printOnly) {
            for (var e : requests.entrySet()) {
                System.out.println("## " + e.getKey());
                System.out.println(pretty.writeValueAsString(e.getValue().toJson("jev-latest")));
            }
            return;
        }
        var client = JevClient.from(Config.load(), Duration.ofSeconds(10)).orElseThrow(() ->
                new IllegalStateException("JEV_API_KEY is not set in .env (or use --print)"));
        var out = Path.of("build/jev-probe");
        Files.createDirectories(out);
        for (var e : requests.entrySet()) {
            System.out.println("## " + e.getKey());
            try {
                var d = client.decide(e.getValue());
                System.out.printf("%s answered in %d ms, %d input tokens%n", d.model(), d.millis(),
                        d.inputTokens());
                System.out.println(pretty.writeValueAsString(Json.MAPPER.readTree(d.body())
                        .path("answers")));
                Files.writeString(out.resolve(e.getKey() + ".json"), d.body());
            } catch (DecisionClient.DecisionFailed failed) {
                System.out.println("FAILED: " + failed.getMessage());
            }
        }
        System.out.println("Responses written to server/" + out);
    }

    private JevProbe() {
    }
}
