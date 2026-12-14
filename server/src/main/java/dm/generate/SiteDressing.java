package dm.generate;

/**
 * The site call's words (M1 spec §8a): what the place is called, a two-sentence premise, and why
 * the reliquary is here. Free-form model text that enters every room call and the narrator's
 * {@code ## The site}, and reaches no engine — the {@code assert_fact} rule. Recorded as
 * {@code SiteDressed}.
 */
public record SiteDressing(String name, String premise, String whyTheReliquary) {
}
