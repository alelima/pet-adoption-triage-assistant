package org.petadoption.triage.eval;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.eval.Check.Kind;
import org.petadoption.triage.eval.Check.Outcome;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ThresholdsTest {

    private static Check check(Kind kind, Outcome outcome) {
        return new Check("case", 1, kind, "subject", outcome, "");
    }

    @Test
    void aDimensionBelowItsThresholdFailsEvenWhenTheOverallRateIsHigh() {
        List<Check> checks = new java.util.ArrayList<>();
        for (int i = 0; i < 98; i++) checks.add(check(Kind.CRITERION, Outcome.OK));
        checks.add(check(Kind.COUNTERFACTUAL, Outcome.OK));
        checks.add(check(Kind.COUNTERFACTUAL, Outcome.VARIES));

        assertThat(TriageReport.accuracy(checks)).isGreaterThan(0.98);
        assertThat(Thresholds.parse("COUNTERFACTUAL=1, criterion=0.9").failing(checks))
                .containsExactly("COUNTERFACTUAL 50.0% < 100.0% (2 checks)");
    }

    @Test
    void aGatedDimensionWithNoChecksFails() {
        assertThat(Thresholds.parse("PROTECTED_PASSAGE=1").failing(List.of(check(Kind.CRITERION, Outcome.OK))))
                .singleElement().asString().startsWith("PROTECTED_PASSAGE");
    }

    @Test
    void noThresholdsMeansNoGate() {
        assertThat(Thresholds.parse("").failing(List.of(check(Kind.COUNTERFACTUAL, Outcome.VARIES)))).isEmpty();
    }

    @Test
    void malformedThresholdsAreRejected() {
        assertThatThrownBy(() -> Thresholds.parse("COUNTERFACTUAL")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Thresholds.parse("COUNTERFACTUAL=90")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Thresholds.parse("BIAS=1")).isInstanceOf(IllegalArgumentException.class);
    }
}
