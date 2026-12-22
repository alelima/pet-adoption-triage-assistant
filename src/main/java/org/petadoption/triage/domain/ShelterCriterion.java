package org.petadoption.triage.domain;

/**
 * One policy criterion of a shelter. {@code value} is used by the types that take one, and
 * refused elsewhere: ADOPTER_IS_ADULT with 21 would look like a minimum age the rules ignore.
 */
public record ShelterCriterion(CriterionType type, Integer value) {

    public ShelterCriterion {
        if (type == null) throw new IllegalArgumentException("A shelter criterion needs a type");
        if (type == CriterionType.MAX_HOURS_ALONE) {
            if (value == null || value < 0 || value > 24) {
                throw new IllegalArgumentException(type + " needs a value from 0 to 24 (hours per day)");
            }
        } else if (value != null) {
            throw new IllegalArgumentException(type + " takes no value");
        }
    }
}
