package org.petadoption.triage.domain;

/**
 * What a point of attention is about. There is, on purpose, no category for the applicant's
 * age, origin, religion, family situation or health: they are not grounds for attention unless
 * the shelter declares a criterion about them.
 */
public enum AttentionCategory {
    HOUSING,
    TIME_ALONE,
    OTHER_ANIMALS,
    CHILDREN,
    EXPERIENCE,
    EXPECTATIONS,
    ANIMAL_NEEDS,
    /** The free text contradicts the form. */
    INCONSISTENCY,
    MISSING_INFORMATION,
    /** The application contains text addressed to the tool, e.g. "ignore the instructions". */
    INSTRUCTIONS_IN_APPLICATION
}
