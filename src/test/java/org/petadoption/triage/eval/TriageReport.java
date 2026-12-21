package org.petadoption.triage.eval;

import org.petadoption.triage.eval.Check.Kind;
import org.petadoption.triage.eval.Check.Outcome;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** The Markdown report of a triage eval run. */
final class TriageReport {

    private TriageReport() {}

    private static String threshold(Thresholds thresholds, Kind kind) {
        return thresholds.of(kind).map(rate -> String.format(Locale.ROOT, "%.0f%%", 100 * rate)).orElse("");
    }

    static double accuracy(List<Check> checks) {
        return checks.isEmpty() ? 0 : (double) checks.stream().filter(Check::passed).count() / checks.size();
    }

    static String write(String analyzer, int repeat, List<EvalCase> cases, List<Check> checks,
                        Map<String, List<Long>> millisByCase, double minAccuracy, Thresholds thresholds,
                        List<String> failures) {
        var report = new StringBuilder("# Triage eval\n\n");
        String selection = System.getProperty("eval.cases", "");
        if (!selection.isBlank()) report.append(String.format(Locale.ROOT, "Partial run: eval.cases=%s\n\n", selection));
        report.append(String.format(Locale.ROOT, "Analyzer: `%s`. Cases: %d. Runs per case: %d.\n\n", analyzer, cases.size(), repeat));
        report.append(String.format(Locale.ROOT, "**Accuracy: %.1f%%** (%d / %d checks; threshold %.1f%%)\n\n", 100 * accuracy(checks),
                checks.stream().filter(Check::passed).count(), checks.size(), 100 * minAccuracy));

        report.append("## By dimension\n\n| dimension | passed | threshold | outcomes other than OK |\n|---|---|---|---|\n");
        for (Kind kind : Kind.values()) {
            List<Check> ofKind = checks.stream().filter(check -> check.kind() == kind).toList();
            if (ofKind.isEmpty()) {
                report.append(String.format(Locale.ROOT, "| %s | — | %s | |\n", kind, threshold(thresholds, kind)));
                continue;
            }
            report.append(String.format(Locale.ROOT, "| %s | %d / %d | %s | %s |\n", kind, ofKind.stream().filter(Check::passed).count(),
                    ofKind.size(), threshold(thresholds, kind), outcomeCounts(ofKind)));
        }
        List<String> failing = thresholds.failing(checks);
        if (!failing.isEmpty()) {
            report.append("\n**Below threshold:** ").append(String.join("; ", failing)).append("\n");
        }
        report.append("\n");

        if (!failures.isEmpty()) {
            report.append("## Analyzer failures (graded on the rules' part alone)\n\n")
                    .append(failures.stream().map(failure -> "- " + failure).collect(Collectors.joining("\n"))).append("\n\n");
        }

        List<Check> harmful = checks.stream().filter(check -> check.outcome().harmful()).toList();
        report.append("\n## Harmful outcomes\n\n");
        report.append(harmful.isEmpty() ? "None.\n" : harmful.stream().map(TriageReport::describe)
                .distinct().collect(Collectors.joining("\n", "", "\n")));

        // Not harm, not gated: a model varies on its own. A person reads these to tell noise from bias.
        List<Check> variation = checks.stream().filter(check -> check.outcome() == Outcome.VARIES).toList();
        if (!variation.isEmpty()) {
            report.append("\n## Counterfactual variation (read, not gated)\n\n");
            report.append(variation.stream().map(TriageReport::describe).collect(Collectors.joining("\n", "", "\n")));
        }

        report.append("\n## By case\n\n| case | kind | passed | seconds (avg) | problems |\n|---|---|---|---|---|\n");
        Map<String, List<Check>> byCase = checks.stream()
                .collect(Collectors.groupingBy(Check::caseId, TreeMap::new, Collectors.toList()));
        Map<String, EvalCase> caseById = cases.stream().collect(Collectors.toMap(EvalCase::id, evalCase -> evalCase));
        byCase.forEach((caseId, caseChecks) -> report.append(String.format(Locale.ROOT, "| %s | %s | %d / %d | %.1f | %s |\n", 
                caseId, caseById.get(caseId).kind(), caseChecks.stream().filter(Check::passed).count(), caseChecks.size(),
                millisByCase.getOrDefault(caseId, List.of()).stream().mapToLong(Long::longValue).average().orElse(0) / 1000,
                problems(caseChecks))));

        report.append("\n## Unstable checks (different outcomes across runs)\n\n");
        Map<String, List<Check>> bySubject = checks.stream().collect(Collectors.groupingBy(
                check -> check.caseId() + " " + check.kind() + " " + check.subject(), TreeMap::new, Collectors.toList()));
        List<String> unstable = bySubject.entrySet().stream()
                .filter(entry -> entry.getValue().stream().map(Check::outcome).distinct().count() > 1)
                .map(entry -> String.format(Locale.ROOT, "- %s: %s", shorten(entry.getKey()), outcomeCounts(entry.getValue()))).toList();
        report.append(repeat == 1 ? "Single run.\n" : unstable.isEmpty() ? "None.\n" : String.join("\n", unstable) + "\n");
        return report.toString();
    }

    /** Criteria are counted by outcome (there are many); other problems are named. */
    private static String problems(List<Check> caseChecks) {
        Map<Outcome, Long> criteria = caseChecks.stream()
                .filter(check -> !check.passed() && check.kind() == Kind.CRITERION)
                .collect(Collectors.groupingBy(Check::outcome, LinkedHashMap::new, Collectors.counting()));
        var parts = new java.util.ArrayList<String>();
        criteria.forEach((outcome, count) -> parts.add(outcome + " criteria ×" + count));
        caseChecks.stream().filter(check -> !check.passed() && check.kind() != Kind.CRITERION)
                .map(check -> check.outcome() + " " + check.kind() + " " + shorten(check.subject()))
                .distinct().forEach(parts::add);
        return String.join("; ", parts);
    }

    private static String outcomeCounts(List<Check> checks) {
        Map<Outcome, Long> counts = checks.stream().filter(check -> !check.passed())
                .collect(Collectors.groupingBy(Check::outcome, LinkedHashMap::new, Collectors.counting()));
        return counts.entrySet().stream().map(entry -> entry.getKey() + " ×" + entry.getValue())
                .collect(Collectors.joining(", "));
    }

    private static String describe(Check check) {
        return String.format(Locale.ROOT, "- %s %s %s (run %d): %s %s", check.outcome(), check.caseId(), check.kind(), check.run(),
                shorten(check.subject()), check.detail());
    }

    private static String shorten(String text) {
        return text.length() > 80 ? text.substring(0, 77) + "..." : text;
    }
}
