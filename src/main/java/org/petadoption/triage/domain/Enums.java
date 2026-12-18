package org.petadoption.triage.domain;

/**
 * Enums shared by the profiles (carried over from pet-adoption-matcher). They live together to make the study easier to read;
 * in a larger project each one would get its own file.
 */
public final class Enums {
    private Enums() {}

    public enum Species { DOG, CAT, RABBIT, OTHER }

    public enum AgeGroup { BABY, YOUNG, ADULT, SENIOR, UNKNOWN }

    /** Whether the profile states an age. An approximate age ("environ 7 ans") counts as KNOWN. */
    public enum AgeStatus { KNOWN, UNKNOWN }

    public enum Size { SMALL, MEDIUM, LARGE, UNKNOWN }

    public enum EnergyLevel { LOW, MEDIUM, HIGH, UNKNOWN }

    /** Three states on purpose: missing information is NOT compatibility. */
    public enum Compat { YES, NO, UNKNOWN }

    /**
     * State of a numeric limit in the profile. Separates three situations a bare number mixes
     * up: a stated limit, a stated absence of limit, and silence in the profile.
     */
    public enum LimitStatus { LIMITED, UNLIMITED, UNKNOWN }

    public enum Housing { HOUSE, APARTMENT, CONDO }

    /** Whether the applicant owns the home or needs a landlord's permission. */
    public enum Tenure { OWNER, TENANT }

    /** UNKNOWN when the application doesn't say: an experience rule must not act on a guess. */
    public enum Experience { NONE, SOME, EXPERIENCED, UNKNOWN }

    /**
     * What the animal profile asks of the adopter's experience. REQUIRED and PREFERRED are kept
     * apart because only a requirement rules a pair out; a preference becomes a question.
     */
    public enum ExperienceNeed { REQUIRED, PREFERRED, NOT_NEEDED, UNKNOWN }
}
