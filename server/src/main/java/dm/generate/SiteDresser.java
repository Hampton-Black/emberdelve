package dm.generate;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dm.ai.DmClient;
import dm.content.RoomDefinition;
import dm.model.LightingPreset;
import dm.model.PropType;
import dm.model.Objective;
import dm.model.RoomRole;
import dm.wire.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

/**
 * Dresses a generated site before play (M1 spec §8): one site call for the name, the premise and
 * why the reliquary is here, then one call per room, all in parallel, each given the premise.
 *
 * <p>The generator has already decided that every secret, fire and danger exists and where; the
 * model writes the words for them and nothing else. An id it was not given is dropped, and a room
 * that comes back missing something it was asked for is called again.
 *
 * <p>Failure is a visible error, not a fallback (§8d): a call that fails twice throws, and the
 * site is not played. The undressed placeholder must never be read aloud.
 */
public final class SiteDresser {

    private static final Logger log = LoggerFactory.getLogger(SiteDresser.class);
    private static final int TRIES = 2;
    private static final ObjectMapper LENIENT =
            Json.MAPPER.copy().enable(JsonParser.Feature.ALLOW_COMMENTS);

    /** A dressing that could not be made. The boot or the restart fails with a toast. */
    public static final class DressFailed extends RuntimeException {
        public DressFailed(String message) {
            super(message);
        }
    }

    /** Everything the dress pass wrote for one site. */
    public record DressedSite(SiteDressing site, Map<String, Dressing> rooms) {
    }

    private final DmClient client;
    /** Tries that came back unusable, and ids the model was not given, over this dresser's life. */
    private final java.util.concurrent.atomic.AtomicInteger failedTries =
            new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger droppedIds =
            new java.util.concurrent.atomic.AtomicInteger();
    private final String sitePrompt;
    private final String roomPrompt;

    public SiteDresser(DmClient client, String sitePrompt, String roomPrompt) {
        this.client = client;
        this.sitePrompt = sitePrompt;
        this.roomPrompt = roomPrompt;
    }

    public DressedSite dress(SiteGenerator.GeneratedSite site) {
        var siteDressing = withRetries("the site", () -> parseSite(ask(sitePrompt, describeSite(site))));
        return dress(site, siteDressing);
    }

    /** Room dressing only needs the surveyed structure, never another run of the generator. */
    public interface Layout {
        List<RoomDefinition> rooms();
    }

    /** A place named by the regional history already has its premise. */
    public DressedSite dress(Layout site, SiteDressing siteDressing) {
        var rooms = new LinkedHashMap<String, Dressing>();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new LinkedHashMap<String, Future<Dressing>>();
            for (var room : site.rooms()) {
                futures.put(room.roomId(), pool.submit(() -> withRetries(room.roomId(),
                        () -> parseRoom(ask(roomPrompt, describeRoom(site, room, siteDressing)),
                                site, room, droppedIds::incrementAndGet))));
            }
            for (var entry : futures.entrySet()) {
                rooms.put(entry.getKey(), entry.getValue().get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DressFailed("dressing interrupted");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof DressFailed failed) {
                throw failed;
            }
            throw new DressFailed(String.valueOf(e.getCause()));
        }
        return new DressedSite(siteDressing, Map.copyOf(rooms));
    }

    private interface Attempt<T> {
        T run();
    }

    /** Tries that came back unparseable or missing something, since this dresser was made. */
    public int failedTries() {
        return failedTries.get();
    }

    /** Ids the model described that it was not given, dropped, since this dresser was made. */
    public int droppedIds() {
        return droppedIds.get();
    }

    private <T> T withRetries(String what, Attempt<T> attempt) {
        RuntimeException last = null;
        for (int i = 0; i < TRIES; i++) {
            try {
                return attempt.run();
            } catch (RuntimeException e) {
                log.warn("dress pass for {} failed (try {} of {}): {}", what, i + 1, TRIES,
                        e.toString());
                failedTries.incrementAndGet();
                last = e;
            }
        }
        throw new DressFailed("Could not dress " + what + ": "
                + (last == null ? "no reply" : last.getMessage()));
    }

    private String ask(String prompt, String user) {
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var listener = new DmClient.DmListener() {
            @Override
            public void onTextDelta(String delta) {
            }

            @Override
            public void onError(Throwable error) {
                failure.set(error);
            }
        };
        var reply = client.streamTurn(List.of(DmClient.ChatMessage.system(prompt),
                DmClient.ChatMessage.user(user)), null, listener).text();
        // The client reports a timeout or an HTTP error here rather than throwing, and returns
        // whatever text it had. Say which, or the failure reads as a parse error.
        if (failure.get() != null) {
            throw new IllegalStateException("the call failed: " + failure.get().getMessage());
        }
        return reply;
    }

    // ---- What each call is told -----------------------------------------------------------

    /**
     * What a site is built on, drawn from its seed so the same seed always gets the same place.
     * Left to itself the dress model falls into one premise and one family of names for every
     * site: twenty seeds gave nineteen cults that sealed their dead, then, told to vary, eleven
     * salt merchants and moneylenders under flooded mills. Prompt text moves the rut; a draw
     * removes it.
     */
    static final List<String> SHAPES = List.of(
            "a family tomb under a manor that no longer stands",
            "a chapel cut for the men of a mine that flooded",
            "a plague pit walled over and consecrated after the fact",
            "a bandit's cache hidden in older catacombs",
            "a hermit's cell that pilgrims dug outward into a shrine",
            "a prison whose cells were sealed with the prisoners inside",
            "a guild's strongroom that became its members' grave",
            "a war grave dug in haste after a siege",
            "the undercroft of an abbey drowned when a river was dammed",
            "a crypt built into the pier of a bridge long since fallen",
            "a smugglers' cistern beneath a harbour town",
            "a giant's barrow reused by the dead who came after");

    static final List<String> SYLLABLES = List.of(
            "ash", "bel", "cor", "dun", "eth", "fal", "gar", "hesk", "ilm", "jor", "kel", "lom",
            "mar", "nev", "orl", "pell", "quil", "rath", "sev", "tor", "ulv", "vane", "wick", "yarn");

    record Draw(String shape, String first, String second) { }

    static Draw draw(long seed) {
        // SplittableRandom, not Random: Random's first draws from neighbouring small seeds are
        // correlated, and seeds 1-20 drew only three different first syllables.
        var random = new java.util.SplittableRandom(seed);
        var shape = SHAPES.get(random.nextInt(SHAPES.size()));
        var first = SYLLABLES.get(random.nextInt(SYLLABLES.size()));
        String second;
        do {
            second = SYLLABLES.get(random.nextInt(SYLLABLES.size()));
        } while (second.equals(first));
        return new Draw(shape, first, second);
    }

    static String describeSite(SiteGenerator.GeneratedSite site) {
        var draw = draw(site.seed());
        var sb = new StringBuilder("Build the place on this: ").append(draw.shape())
                .append(". Make the place's name from these sounds: ").append(draw.first())
                .append(", ").append(draw.second()).append(".\n\n");
        sb.append("The site has five rooms, entered from above.\n\n");
        var prize = Objective.of(site.rooms()).label;
        for (var room : site.rooms()) {
            sb.append("- ").append(roleLine(room.role(), prize));
            var kit = site.kits().get(room.roomId());
            sb.append(" Dressed from the ").append(kit).append(" kit.");
            sb.append(" Holds: ").append(occupantLine(room)).append(".\n");
        }
        return sb.toString();
    }

    static String describeRoom(Layout site, RoomDefinition room,
                               SiteDressing siteDressing) {
        var sb = new StringBuilder();
        sb.append("The site: ").append(siteDressing.name()).append(". ")
                .append(siteDressing.premise()).append(' ')
                .append(siteDressing.whyTheReliquary()).append("\n\n");
        sb.append("This room's job: ").append(roleLine(room.role(), Objective.of(site.rooms()).label)).append("\n\n");
        WhiteMarks.in(site.rooms(), room).ifPresent(mark -> sb.append("Fixed detail on ")
                .append(mark.propId()).append(". ").append(mark.description())
                .append(" The engine describes the paint. Leave it and its meaning out of your prose and danger signs.\n\n"));
        sb.append("The room is ").append(room.width()).append(" by ").append(room.height())
                .append(" squares. The floor is ")
                .append(room.floorType().name().toLowerCase().replace('_', ' '))
                .append(", the walls are ").append(room.wallType().name().toLowerCase())
                .append(", and it is ").append(room.lighting().name().toLowerCase())
                .append(".\n");
        if (room.lighting() == LightingPreset.DARK) {
            sb.append("No fire burns here: any brazier or sconce in this room is cold and dead.\n");
        }
        sb.append("\n");

        sb.append("Objects in it, by id — describe these and only these:\n");
        for (var prop : room.props()) {
            if (prop.hidden()) {
                continue;
            }
            sb.append("- ").append(prop.id()).append(" (").append(prop.type().name().toLowerCase());
            if (!prop.appearance().isBlank()) {
                sb.append(", ").append(prop.appearance().replace('_', ' '));
            }
            sb.append(") at ").append(prop.x()).append(",").append(prop.y());
            if (prop.actions().contains("take")) {
                sb.append(" — can be taken");
            }
            if (prop.type() == PropType.DOOR) {
                sb.append(" — a doorway, open");
            }
            sb.append("\n");
        }

        var secrets = room.props().stream()
                .filter(RoomDefinition.PropDefinition::hidden)
                .filter(p -> !room.isHeld(p))
                .toList();
        sb.append("\nHidden, for \"secrets\":\n");
        for (var secret : secrets) {
            sb.append("- ").append(secret.id()).append(" (a wall alcove) at ").append(secret.x())
                    .append(",").append(secret.y()).append(", beside ").append(secret.host());
            var held = room.heldIn(secret.id());
            if (held.isEmpty()) {
                sb.append(", holding nothing");
            }
            for (var item : held) {
                sb.append(", holding ").append(item.id()).append(" (")
                        .append(item.appearance().replace('_', ' '))
                        .append(") — can be taken; describe it under \"props\"");
            }
            sb.append("\n");
        }

        if (room.fires() != null) {
            sb.append("\nThe room has wall torches burning. Write \"fires\": how they burn, and "
                    + "how the room is once they have all gone out at once.\n");
        } else {
            sb.append("\nNo wall torches here: leave \"fires\" out.\n");
        }

        var dangers = dangers(site, room);
        if (dangers.isEmpty()) {
            sb.append("\nNo door here has danger behind it: leave \"signs\" out.\n");
        } else {
            sb.append("\nDoors with danger behind them, for \"signs\":\n");
            dangers.forEach((exitId, danger) -> sb.append("- ").append(exitId).append(": ")
                    .append(danger == Danger.BRUTE ? "something large and heavy"
                            : "something that moves, no bigger than a man")
                    .append("\n"));
        }
        return sb.toString();
    }

    /** The doors of this room with something behind them, and what. */
    public static Map<String, Danger> dangers(Layout site, RoomDefinition room) {
        var out = new LinkedHashMap<String, Danger>();
        for (var exit : room.exits()) {
            if (exit.wayOut()) {
                continue;
            }
            var danger = Danger.of(site.rooms().stream()
                    .filter(r -> r.roomId().equals(exit.toRoomId())).findFirst().orElseThrow());
            if (danger != Danger.NOTHING) {
                out.put(exit.id(), danger);
            }
        }
        return out;
    }

    private static String roleLine(RoomRole role, String objective) {
        return switch (role) {
            case ENTRANCE -> "the entrance, where the stair comes down and the way out is.";
            case PASSAGE -> "a passage between the entrance and the " + objective + "'s room.";
            case OBJECTIVE -> "the room that holds the " + objective + ".";
            case DEPTH -> "a room deeper in than the " + objective + ".";
            case HOARD -> "the deepest room, where gold is kept and something guards it.";
        };
    }

    private static String occupantLine(RoomDefinition room) {
        if (room.occupants().isEmpty()) {
            return "nothing that moves";
        }
        var brute = room.occupants().stream().anyMatch(o -> o.kind().equals("brute"));
        return brute ? "one large skeleton" : Theme.describe(room.occupants());
    }

    // ---- What comes back ------------------------------------------------------------------

    private static JsonNode json(String reply) {
        String text = reply == null ? "" : reply.strip()
                .replaceAll("^```(?:json)?\\s*", "")
                .replaceAll("```$", "")
                .strip();
        try {
            return LENIENT.readTree(text);
        } catch (Exception e) {
            // The tail says whether the reply was cut off or simply was not JSON.
            String tail = text.length() > 80 ? "…" + text.substring(text.length() - 80) : text;
            throw new IllegalArgumentException("unparseable JSON (" + text.length()
                    + " chars, ends \"" + tail.replace('\n', ' ') + "\")");
        }
    }

    private static String required(JsonNode node, String field) {
        var value = node.path(field).asText("");
        if (value.isBlank()) {
            throw new IllegalArgumentException("missing \"" + field + "\"");
        }
        return value.strip();
    }

    static SiteDressing parseSite(String reply) {
        var node = json(reply);
        return new SiteDressing(required(node, "name"), required(node, "premise"),
                required(node, "whyTheReliquary"));
    }

    static Dressing parseRoom(String reply, Layout site,
                              RoomDefinition room) {
        return parseRoom(reply, site, room, () -> { });
    }

    static Dressing parseRoom(String reply, Layout site,
                              RoomDefinition room, Runnable onDropped) {
        var node = json(reply);
        var known = room.props().stream()
                .map(RoomDefinition.PropDefinition::id)
                .collect(Collectors.toSet());

        var descriptions = new LinkedHashMap<String, String>();
        var props = node.path("props");
        props.fieldNames().forEachRemaining(id -> {
            if (id.isBlank()) {
                return;
            }
            if (known.contains(id)) {
                if (!props.get(id).asText("").isBlank()) {
                    descriptions.put(id, props.get(id).asText().strip());
                }
            } else {
                onDropped.run();
                log.warn("dress pass described an id it was not given, dropped: {}", id);
            }
        });

        var hints = new LinkedHashMap<String, String>();
        var secrets = node.path("secrets");
        for (var secret : room.props().stream()
                .filter(RoomDefinition.PropDefinition::hidden)
                .filter(p -> !room.isHeld(p))
                .toList()) {
            var entry = secrets.path(secret.id());
            hints.put(secret.id(), required(entry, "revealHint"));
            descriptions.put(secret.id(), required(entry, "description"));
        }

        String lit = null;
        String moved = null;
        if (room.fires() != null) {
            lit = required(node.path("fires"), "lit");
            moved = required(node.path("fires"), "moved");
        }

        var signs = new LinkedHashMap<String, String>();
        for (var exitId : dangers(site, room).keySet()) {
            var sign = node.path("signs").path(exitId).asText("");
            if (sign.isBlank()) {
                throw new IllegalArgumentException("missing a sign for " + exitId);
            }
            signs.put(exitId, sign.strip());
        }

        var theDoor = node.path("theDoor").asText("");
        return new Dressing(required(node, "name"), required(node, "overview"),
                required(node, "sensory"), descriptions, hints, lit, moved,
                theDoor.isBlank() ? DEFAULT_DOOR : theDoor.strip(), signs);
    }

    /** What every generated room's doors are, when the dress pass says nothing better. */
    static final String DEFAULT_DOOR = "Every door here is open. None is locked, barred or stuck.";
}
