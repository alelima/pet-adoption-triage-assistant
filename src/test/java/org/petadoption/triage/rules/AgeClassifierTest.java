package org.petadoption.triage.rules;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.Age;
import org.petadoption.triage.domain.AgeGroup;
import org.petadoption.triage.domain.Species;

import static org.assertj.core.api.Assertions.assertThat;

class AgeClassifierTest {

    @Test
    void minouAtAboutSevenYearsIsAnAdultCat() {
        // The regression that motivated moving this to code: "environ 7 ans" came out as UNKNOWN.
        assertThat(AgeClassifier.classify(Species.CAT, Age.ofYears(7))).isEqualTo(AgeGroup.ADULT);
    }

    @Test
    void thresholdsDifferBySpecies() {
        assertThat(AgeClassifier.classify(Species.CAT, Age.ofYears(9))).isEqualTo(AgeGroup.ADULT);
        assertThat(AgeClassifier.classify(Species.DOG, Age.ofYears(9))).isEqualTo(AgeGroup.SENIOR);
    }

    @Test
    void boundariesAreExclusiveUpperLimits() {
        assertThat(AgeClassifier.classify(Species.DOG, Age.ofMonths(5))).isEqualTo(AgeGroup.BABY);
        assertThat(AgeClassifier.classify(Species.DOG, Age.ofMonths(6))).isEqualTo(AgeGroup.YOUNG);
        assertThat(AgeClassifier.classify(Species.DOG, Age.ofMonths(23))).isEqualTo(AgeGroup.YOUNG);
        assertThat(AgeClassifier.classify(Species.DOG, Age.ofYears(2))).isEqualTo(AgeGroup.ADULT);
        assertThat(AgeClassifier.classify(Species.CAT, Age.ofYears(11))).isEqualTo(AgeGroup.SENIOR);
    }

    @Test
    void unknownAgeOrSpeciesWithoutThresholdsStaysUnknown() {
        assertThat(AgeClassifier.classify(Species.CAT, Age.UNKNOWN)).isEqualTo(AgeGroup.UNKNOWN);
        assertThat(AgeClassifier.classify(Species.RABBIT, Age.ofYears(3))).isEqualTo(AgeGroup.UNKNOWN);
        assertThat(AgeClassifier.classify(null, Age.ofYears(3))).isEqualTo(AgeGroup.UNKNOWN);
    }
}
