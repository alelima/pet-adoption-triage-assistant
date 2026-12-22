package org.petadoption.triage.domain;

/** Where a reviewed text sits in the analysis. */
public enum StatementPart {
    SUMMARY,
    ATTENTION_POINT,
    /** Only a question with a problem is reviewed: a question claims nothing, so it has no quote to check. */
    INTERVIEW_QUESTION
}
