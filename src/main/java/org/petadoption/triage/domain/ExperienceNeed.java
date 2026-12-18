package org.petadoption.triage.domain;

/**
 * What the animal profile asks of the adopter's experience. REQUIRED and PREFERRED are kept
 * apart because only a requirement rules a pair out; a preference becomes a question.
 */
public enum ExperienceNeed { REQUIRED, PREFERRED, NOT_NEEDED, UNKNOWN }
