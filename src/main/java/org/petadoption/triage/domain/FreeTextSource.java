package org.petadoption.triage.domain;

/**
 * Who wrote a free text. It decides who "elle" and "il" are: in the letter, the applicant says
 * "je", so the third person is usually the animal; in the interview notes, it is the applicant.
 */
public enum FreeTextSource {
    MOTIVATION_LETTER,
    INTERVIEW_NOTES
}
