package dm.model;

/**
 * "Save ends": at the end of each of its turns the holder repeats the save, and a success ends the
 * effect. The numbers are resolved when the effect lands, so the fold never needs content.
 */
public record SaveEnds(Ability ability, int dc) {
}
