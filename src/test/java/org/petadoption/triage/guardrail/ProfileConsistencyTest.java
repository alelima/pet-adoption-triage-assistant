package org.petadoption.triage.guardrail;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.*;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileConsistencyTest {

    private static AnimalProfile perle(Compatibility goodWithKids, Limit minKidsAge) {
        return new AnimalProfile("perle", "Perle", Species.CAT, Age.ofYears(12), AgeGroup.SENIOR, Size.UNKNOWN,
                EnergyLevel.LOW, goodWithKids, minKidsAge, Compatibility.NO, Compatibility.NO, Compatibility.YES,
                ExperienceNeed.UNKNOWN, Limit.UNKNOWN, List.of(), List.of(), List.of(), List.of(), "fr");
    }

    @Test
    void anAgeLimitContradictsNo() {
        // What the eval caught: NO would rule out a family with a 15-year-old.
        assertThat(ProfileConsistency.check(perle(Compatibility.NO, Limit.of(13))))
                .containsExactly("minKidsAge is from 13 but goodWithKids is NO: an age rule for children implies YES");
    }

    @Test
    void anAgeLimitWithUnknownIsReportedToo() {
        assertThat(ProfileConsistency.check(perle(Compatibility.UNKNOWN, Limit.UNLIMITED)))
                .containsExactly("minKidsAge is UNLIMITED but goodWithKids is UNKNOWN: an age rule for children implies YES");
    }

    @Test
    void consistentProfilesPass() {
        assertThat(ProfileConsistency.check(perle(Compatibility.YES, Limit.of(13)))).isEmpty();
        assertThat(ProfileConsistency.check(perle(Compatibility.NO, Limit.UNKNOWN))).isEmpty();
        assertThat(ProfileConsistency.check(perle(Compatibility.UNKNOWN, Limit.UNKNOWN))).isEmpty();
    }
}
