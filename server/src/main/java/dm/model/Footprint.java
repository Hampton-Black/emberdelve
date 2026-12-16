package dm.model;

import java.util.List;

/**
 * Where an area spell can be aimed, and the squares it would cover from there (M5 spec §10a):
 * the server's answer to the client picking an area spell. Read-only; never in the log.
 */
public record Footprint(Square aim, List<Square> squares) {
    public Footprint {
        squares = squares == null ? List.of() : List.copyOf(squares);
    }
}
