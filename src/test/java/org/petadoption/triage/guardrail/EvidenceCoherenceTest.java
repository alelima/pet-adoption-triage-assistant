package org.petadoption.triage.guardrail;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.*;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvidenceCoherenceTest {

    private static AnimalProfile minou(Compatibility goodWithCats, Age age) {
        return new AnimalProfile("minou", "Minou", Species.CAT, age, AgeGroup.UNKNOWN, Size.UNKNOWN,
                EnergyLevel.LOW, Compatibility.YES, Limit.of(10), Compatibility.NO, goodWithCats, Compatibility.YES,
                ExperienceNeed.UNKNOWN, Limit.UNKNOWN, List.of(), List.of(), List.of(), List.of(), "fr");
    }

    /** Quotes for the @EvidenceRequired fields that minou() fills in, except goodWithCats. */
    private static List<Evidence> requiredQuotesPlus(Evidence... more) {
        var evidence = new ArrayList<>(List.of(
                new Evidence("species", "Minou, chat"),
                new Evidence("goodWithKids", "enfants de plus de 10 ans"),
                new Evidence("minKidsAge", "enfants de plus de 10 ans"),
                new Evidence("goodWithDogs", "SANS CHIEN"),
                new Evidence("okApartment", "parfait pour un appartement")));
        evidence.addAll(List.of(more));
        return evidence;
    }

    @Test
    void quotedFieldLeftUnknownIsReported() {
        // What happened to Minou: the model quoted the cats sentence and still answered UNKNOWN.
        var evidence = requiredQuotesPlus(new Evidence("goodWithCats", "Il pourrait cohabiter avec un autre chat calme"));
        assertThat(EvidenceCoherence.check(minou(Compatibility.UNKNOWN, Age.ofYears(7)), evidence))
                .containsExactly("field goodWithCats has a quote but was left UNKNOWN");
    }

    @Test
    void unknownFieldNameIsReported() {
        // The quote under a nickname also leaves the real field without a quote.
        var evidence = requiredQuotesPlus(new Evidence("cats", "Il pourrait cohabiter avec un autre chat calme"));
        assertThat(EvidenceCoherence.check(minou(Compatibility.YES, Age.ofYears(7)), evidence))
                .containsExactly("evidence names an unknown field: \"cats\"",
                        "field goodWithCats has a value but no quote from the source");
    }

    @Test
    void limitAndAgeUnknownStatesAreRecognized() {
        var evidence = requiredQuotesPlus(new Evidence("goodWithCats", "chat calme"),
                new Evidence("age", "environ 7 ans"), new Evidence("maxHoursAlone", "x"));
        assertThat(EvidenceCoherence.check(minou(Compatibility.YES, Age.UNKNOWN), evidence))
                .containsExactly("field age has a quote but was left UNKNOWN",
                        "field maxHoursAlone has a quote but was left UNKNOWN");
    }

    @Test
    void coherentProfilePasses() {
        // maxHoursAlone is @EvidenceRequired but UNKNOWN: it claims nothing, so it needs no quote.
        var evidence = requiredQuotesPlus(new Evidence("goodWithCats", "chat calme"),
                new Evidence("age", "environ 7 ans"), new Evidence("restrictions", "SANS CHIEN"));
        assertThat(EvidenceCoherence.check(minou(Compatibility.YES, Age.ofYears(7)), evidence)).isEmpty();
    }

    @Test
    void valuesThatCanRuleOutAPairNeedAQuote() {
        // The extractor without reasoning: right values, but only two quotes left, neither for a
        // field that the dealbreaker rules read.
        var evidence = List.of(new Evidence("age", "environ 7 ans"),
                new Evidence("energyLevel", "calme et affectueux"));
        assertThat(EvidenceCoherence.check(minou(Compatibility.YES, Age.ofYears(7)), evidence))
                .containsExactly(
                        "field species has a value but no quote from the source",
                        "field goodWithKids has a value but no quote from the source",
                        "field minKidsAge has a value but no quote from the source",
                        "field goodWithDogs has a value but no quote from the source",
                        "field goodWithCats has a value but no quote from the source",
                        "field okApartment has a value but no quote from the source");
    }
}
