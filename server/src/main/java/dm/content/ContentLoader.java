package dm.content;

import dm.wire.Json;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * Loads git-versioned content from the classpath at boot. Content is never in a database.
 *
 * <p>A missing or malformed content file is fatal — M0 has no error recovery
 * (shortcut #13), and a game with no room is not a game.
 */
public final class ContentLoader {

    private final java.util.function.UnaryOperator<EntityDefinition> entities;

    public ContentLoader() {
        this(java.util.function.UnaryOperator.identity());
    }

    private ContentLoader(java.util.function.UnaryOperator<EntityDefinition> entities) {
        this.entities = entities;
    }

    /**
     * The same content with every class feature stripped. For the rules tests written against a
     * hero with none (phases 1 and 2): Remarkable Athlete's initiative advantage spends a second
     * die, which shifts every scripted fight. Features are tested on their own.
     */
    public static ContentLoader featureless() {
        return new ContentLoader(EntityDefinition::withoutFeatures);
    }

    public RoomDefinition room(String roomId) {
        return read("/content/rooms/" + roomId + ".json", RoomDefinition.class);
    }

    public KitDefinition kit(String kitId) {
        return read("/content/kits/" + kitId + ".json", KitDefinition.class);
    }

    public EntityDefinition entity(String kind) {
        return entities.apply(read("/content/entities/" + kind + ".json", EntityDefinition.class));
    }

    public String prompt(String name) {
        try (InputStream in = open("/prompts/" + name + ".md")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read prompt: " + name, e);
        }
    }

    private <T> T read(String path, Class<T> type) {
        try (InputStream in = open(path)) {
            return Json.MAPPER.readValue(in, type);
        } catch (IOException e) {
            throw new UncheckedIOException("Malformed content file: " + path, e);
        }
    }

    private InputStream open(String path) {
        InputStream in = ContentLoader.class.getResourceAsStream(path);
        if (in == null) {
            throw new IllegalStateException("Missing content file: " + path);
        }
        return in;
    }
}
