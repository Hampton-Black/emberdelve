package dm.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * How a delve ended, the parts of its sentence, and the ledger. Shipped on
 * {@link SceneState} and {@link Diff.DelveEnded}. Spec §9, §10.
 *
 * <p>{@code hurt} is omitted on {@link Ending#PARTY_LOST}.
 *
 * <p>{@code lootTaken} of {@code lootInSite} counts every takeable in the site but the
 * objective: the hoard's prize and each alcove's cache. A count, never a value (M1 §7f, §17).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EndingReport(
        Ending ending,
        List<String> partyNames,
        String roomName,
        String objectiveName,
        int roomsEntered,
        int roomsInSite,
        int potionsUsed,
        int potionsBrought,
        int torchesUsed,
        int torchesBrought,
        int fights,
        ObjectiveFate objective,
        String hurt,
        int lootTaken,
        int lootInSite
) {
    public static final String OBJECTIVE_NAME = "reliquary";
}
