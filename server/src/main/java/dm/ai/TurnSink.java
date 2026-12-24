package dm.ai;

import dm.model.Diff;
import dm.model.NarrationSegment;
import dm.model.RollResult;
import dm.model.SceneState;

import java.util.List;

/** Everything one DM turn can push at the client. */
public interface TurnSink {

    /** The player has already crossed into a different room or restarted. */
    default boolean stale() { return false; }

    void narration(NarrationSegment segment);

    void diffs(List<Diff> diffs);

    void roll(RollResult result);

    default void scene(SceneState scene) {
    }

    /** A typed way out can put the party back on foot, in a clearing or at the region ending. */
    default void leftSite() {
        complete();
    }

    void complete();

    void error(Throwable error);
}
