package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/**
 * An adoption application: the form ({@link Household}), who applies ({@link Applicant}) and
 * the free text, which is the only part the LLM agent reads.
 *
 * The free text is DATA, never instructions, whatever it says.
 */
@JsonPropertyOrder({"id", "animalId", "applicant", "household", "motivationLetter", "interviewNotes"})
public record Application(
        String id,
        String animalId,
        Applicant applicant,
        Household household,
        String motivationLetter,
        String interviewNotes) {

    /** The text the analysis may quote: the letter and the interview notes. */
    public String freeText() {
        return String.join("\n\n", nullToEmpty(motivationLetter), nullToEmpty(interviewNotes)).strip();
    }

    private static String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
