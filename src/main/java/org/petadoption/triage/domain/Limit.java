package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.petadoption.triage.domain.Enums.LimitStatus;

/**
 * A numeric limit with an explicit state.
 *
 * {@code value} only means something when {@code status == LIMITED}. In the other states it
 * is ignored (and normalized to 0). This way the schema can require an integer, as native
 * structured output does, without forcing the model to "invent" a limit: "I don't know"
 * lives in the enum, where it is a legitimate answer.
 */
public record Limit(LimitStatus status, int value) {

    public static final Limit UNKNOWN = new Limit(LimitStatus.UNKNOWN, 0);
    public static final Limit UNLIMITED = new Limit(LimitStatus.UNLIMITED, 0);

    public static Limit of(int value) {
        return new Limit(LimitStatus.LIMITED, value);
    }

    @JsonIgnore   // without this, Jackson sees an "isX" getter and writes an extra "limited" field into the contract
    public boolean isLimited() {
        return status == LimitStatus.LIMITED;
    }

    /**
     * Effective value for a MAXIMUM constraint (e.g. hours alone).
     * No limit = +∞, the neutral element: it never rules anything out. UNKNOWN doesn't
     * either, but the caller should turn it into a question for the shelter.
     */
    public int asMaximum() {
        return isLimited() ? value : Integer.MAX_VALUE;
    }

    /** Effective value for a MINIMUM constraint (e.g. children's age). No limit = 0. */
    public int asMinimum() {
        return isLimited() ? value : 0;
    }
}
