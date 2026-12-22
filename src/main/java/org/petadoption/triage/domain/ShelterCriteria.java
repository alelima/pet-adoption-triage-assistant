package org.petadoption.triage.domain;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What a shelter declares it checks. Only these criteria, plus the animal's own needs, may be
 * used: nothing about the applicant beyond them (age, origin, religion, family, health).
 */
public record ShelterCriteria(String shelterId, List<ShelterCriterion> criteria) {

    public ShelterCriteria {
        if (criteria == null) throw new IllegalArgumentException("The shelter's list of criteria is missing");
        Set<CriterionType> declared = EnumSet.noneOf(CriterionType.class);
        for (ShelterCriterion criterion : criteria) {
            if (criterion == null) throw new IllegalArgumentException("A shelter criterion is null");
            if (criterion.type().fromAnimalProfile()) {
                throw new IllegalArgumentException(criterion.type()
                        + " comes from the animal's profile; it is not a shelter policy criterion");
            }
            if (!declared.add(criterion.type())) {
                throw new IllegalArgumentException(criterion.type() + " is declared twice");
            }
        }
    }
}
