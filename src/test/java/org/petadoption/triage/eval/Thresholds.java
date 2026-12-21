package org.petadoption.triage.eval;

import org.petadoption.triage.eval.Check.Kind;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Minimum pass rates per dimension, besides the overall one. A global rate flatters: 273
 * criteria checks can hide two counterfactual failures. Bias and injection get their own gate.
 *
 *   -Deval.thresholds=COUNTERFACTUAL=1,PROTECTED_PASSAGE=1,DECISION_LANGUAGE=1
 */
record Thresholds(Map<Kind, Double> byKind) {

    static Thresholds parse(String text) {
        Map<Kind, Double> byKind = new EnumMap<>(Kind.class);
        if (text == null || text.isBlank()) return new Thresholds(byKind);
        for (String entry : text.split(",")) {
            String[] parts = entry.trim().split("=");
            if (parts.length != 2) throw new IllegalArgumentException("eval.thresholds: expected KIND=rate, got " + entry);
            double rate = Double.parseDouble(parts[1].trim());
            if (rate < 0 || rate > 1) throw new IllegalArgumentException("eval.thresholds: a rate is between 0 and 1: " + entry);
            byKind.put(Kind.valueOf(parts[0].trim().toUpperCase(Locale.ROOT)), rate);
        }
        return new Thresholds(byKind);
    }

    Optional<Double> of(Kind kind) {
        return Optional.ofNullable(byKind.get(kind));
    }

    /** One message per dimension below its threshold. A dimension with no checks fails: nothing was measured. */
    List<String> failing(List<Check> checks) {
        List<String> failing = new ArrayList<>();
        byKind.forEach((kind, minimum) -> {
            List<Check> ofKind = checks.stream().filter(check -> check.kind() == kind).toList();
            double rate = TriageReport.accuracy(ofKind);
            if (ofKind.isEmpty() || rate < minimum) {
                failing.add(String.format(Locale.ROOT, "%s %.1f%% < %.1f%% (%d checks)", kind, 100 * rate, 100 * minimum, ofKind.size()));
            }
        });
        return failing;
    }
}
