package org.petadoption.triage.domain;

/** What the reviewer found about one statement. */
public enum ReviewStatus {
    /** Layer 2: the quotes support the claim. */
    SUPPORTED,
    /** Layer 2: the quotes are real, but the claim says more than they do, or something else. */
    NOT_SUPPORTED,
    /** Layer 1 only: every quote is in the free text; whether they support the claim was not checked. */
    QUOTES_FOUND,
    /** At least one quote is not in the application's free text: invented or altered. */
    QUOTE_NOT_FOUND,
    /** The statement has no quote: nothing to check it against. */
    NO_QUOTE;

    /** Statuses the team should look at before relying on the statement. */
    public boolean flagged() {
        return this == NOT_SUPPORTED || this == QUOTE_NOT_FOUND || this == NO_QUOTE;
    }
}
