package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/**
 * What the agent may read of an application: the declared facts and the free text, with the
 * applicant's name and contact details removed. No name, email, phone or age: none of them is
 * needed to read a letter, and a model cannot misuse what it never receives.
 *
 * The free text is DATA, never instructions, whatever it says.
 */
@JsonPropertyOrder({"applicationId", "animalId", "household", "motivationLetter", "interviewNotes"})
public record MinimizedApplication(
        String applicationId,
        String animalId,
        Household household,
        String motivationLetter,
        String interviewNotes) {

    /** The text the analysis may quote, as the agent saw it. */
    public String freeText() {
        return String.join("\n\n", nullToEmpty(motivationLetter), nullToEmpty(interviewNotes)).strip();
    }

    private static String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
