package org.petadoption.triage.domain;

/** What the reviewer found about one statement's quotes. */
public enum ReviewStatus {
    /** Every quote is in the application's free text. Whether they support the claim is not checked yet. */
    QUOTES_FOUND,
    /** At least one quote is not in the application's free text: invented or altered. */
    QUOTE_NOT_FOUND,
    /** The statement has no quote: nothing to check it against. */
    NO_QUOTE
}
