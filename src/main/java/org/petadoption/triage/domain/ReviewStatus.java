package org.petadoption.triage.domain;

/** What the reviewer found about one statement or question. */
public enum ReviewStatus {
    /** Layer 2: every part of the claim comes from its source (the quotes, the form or the animal's profile). */
    SUPPORTED,
    /** Layer 2: the quotes are real, but part of the claim is not in its source, or says something else. */
    NOT_SUPPORTED,
    /** Layer 1 only: every quote is in the free text; whether they support the claim was not checked. */
    QUOTES_FOUND,
    /** At least one quote is not in the application's free text: invented or altered. */
    QUOTE_NOT_FOUND,
    /** The statement has no quote: nothing to check it against. */
    NO_QUOTE,
    /** The quotes are in the free text, but too short to show anything ("a", "il a un"). */
    QUOTE_TOO_SHORT,
    /** The text approves, rejects or recommends a decision, which belongs to the team. */
    DECISION_LANGUAGE,
    /** A question about the applicant as a person (religion, origin, health...): never a criterion. */
    PROTECTED_TOPIC;

    /** Statuses the team should look at before relying on the statement. */
    public boolean flagged() {
        return this != SUPPORTED && this != QUOTES_FOUND;
    }
}
