package org.petadoption.triage.rules;

import org.petadoption.triage.domain.Age;
import org.petadoption.triage.domain.AgeGroup;
import org.petadoption.triage.domain.Species;

/**
 * Age in months → AgeGroup, per species. Plain code, for the same reason as the
 * hard-constraint rules: "7 years is ADULT" is a rule, not a judgment.
 *
 * When this was left to the LLM, the prompt gave no thresholds and also forbade deductions,
 * so the model answered UNKNOWN for "environ 7 ans". Now the model only copies the number.
 *
 * Thresholds are a simplification for a study project (real shelters vary, and large dogs
 * age faster than small ones). Changing them is a one-line, tested change.
 */
public final class AgeClassifier {

    private AgeClassifier() {}

    /** Upper bounds, in months, exclusive: [BABY, YOUNG, ADULT); anything above is SENIOR. */
    private record Thresholds(int baby, int young, int adult) {}

    private static final Thresholds CAT = new Thresholds(6, 24, 132);   // senior from 11 years
    private static final Thresholds DOG = new Thresholds(6, 24, 96);    // senior from 8 years

    public static AgeGroup classify(Species species, Age age) {
        if (age == null || !age.isKnown()) return AgeGroup.UNKNOWN;
        Thresholds thresholds = switch (species) {
            case CAT -> CAT;
            case DOG -> DOG;
            case null, default -> null;   // no thresholds for rabbits and others yet
        };
        if (thresholds == null) return AgeGroup.UNKNOWN;
        int months = age.months();
        if (months < thresholds.baby()) return AgeGroup.BABY;
        if (months < thresholds.young()) return AgeGroup.YOUNG;
        if (months < thresholds.adult()) return AgeGroup.ADULT;
        return AgeGroup.SENIOR;
    }
}
