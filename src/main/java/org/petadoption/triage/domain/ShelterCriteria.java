package org.petadoption.triage.domain;

import java.util.List;

/**
 * What a shelter declares it checks. Only these criteria, plus the animal's own needs, may be
 * used: nothing about the applicant beyond them (age, origin, religion, family, health).
 */
public record ShelterCriteria(String shelterId, List<ShelterCriterion> criteria) {

    public ShelterCriteria {
        for (ShelterCriterion criterion : criteria) {
            if (criterion.type().fromAnimalProfile()) {
                throw new IllegalArgumentException(criterion.type()
                        + " comes from the animal's profile; it is not a shelter policy criterion");
            }
        }
    }
}
