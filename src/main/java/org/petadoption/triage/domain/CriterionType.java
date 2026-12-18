package org.petadoption.triage.domain;

/**
 * The criteria the rules can evaluate. Two families:
 * - shelter policy, declared per shelter in {@link ShelterCriteria};
 * - the animal's needs, always evaluated, from its {@link AnimalProfile}.
 */
public enum CriterionType {
    ADOPTER_IS_ADULT(false),
    LANDLORD_PERMISSION(false),
    /** Takes a value: the maximum hours alone per day the shelter accepts. */
    MAX_HOURS_ALONE(false),
    FENCED_YARD_REQUIRED_FOR_DOGS(false),

    ANIMAL_CHILDREN(true),
    ANIMAL_DOGS(true),
    ANIMAL_CATS(true),
    ANIMAL_HOUSING(true),
    ANIMAL_HOURS_ALONE(true),
    ANIMAL_EXPERIENCE(true);

    private final boolean fromAnimalProfile;

    CriterionType(boolean fromAnimalProfile) {
        this.fromAnimalProfile = fromAnimalProfile;
    }

    public boolean fromAnimalProfile() {
        return fromAnimalProfile;
    }
}
