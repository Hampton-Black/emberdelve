package dm.model;

/** One effect as the client sees it: who holds it and what it is. Enough to draw a prone pose. */
public record EffectView(String holderId, EffectKind kind) {
}
