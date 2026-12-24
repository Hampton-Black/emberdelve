package dm.model;

/**
 * A room's job in a site — M1 spec §4a. M4 §14 describes a site as rooms with jobs; this is
 * those jobs as a closed set, so {@code SiteRules} can check them and the dress pass can be told
 * what it is dressing.
 *
 * <p>The authored site has one room per role (crypt, gallery, chapel, undercroft, vault). A
 * generated site deals roles over a topology, so it may have two {@link #PASSAGE} rooms and no
 * {@link #DEPTH}.
 */
public enum RoomRole {
    /** Holds the way out. A fight here is the lid's: the model's decision. */
    ENTRANCE,
    /** Between the entrance and the objective. Something to find, maybe a wary mob. */
    PASSAGE,
    /** Holds this site's objective. Empty, or mobs in about one site in three. Never a brute. */
    OBJECTIVE,
    /** Beyond the objective. The mobs. */
    DEPTH,
    /** Deepest. The brute and the greed prize. */
    HOARD
}
