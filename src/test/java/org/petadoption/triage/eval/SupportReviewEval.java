package org.petadoption.triage.eval;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.SupportVerdict;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import org.petadoption.triage.review.SupportJudge;
import org.petadoption.triage.review.SupportJudgement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the reviewer's layer 2 on hand-made statements whose quotes are real and whose claims are
 * faithful or tampered with (eval/support/statements.json).
 *
 *   mvn -Peval test -Dtest=SupportReviewEval [-Deval.repeat=N] [-Deval.min-accuracy=0.9]
 *       [-Deval.statements=src/test/resources/eval/support/held-out.json]
 *       [-Dtriage.reviewer.support-check.model=llama3.1:8b]
 *
 * Two errors, not equally bad: a MISSED tampered claim reaches the team looking checked; a
 * FALSE ALARM costs a reader a look. Report: target/eval/support-report.md.
 */
@Tag("llm")
@SpringBootTest
class SupportReviewEval {

    private static final Path REPORT = Path.of("target/eval/support-report.md");

    @Autowired SupportJudge judge;

    enum Outcome { OK, MISSED, FALSE_ALARM, ERROR }

    @Test
    void theSupportCheckSeparatesFaithfulFromTamperedClaims() throws IOException {
        int repeat = Integer.getInteger("eval.repeat", 1);
        double minAccuracy = Double.parseDouble(System.getProperty("eval.min-accuracy", "0"));
        var minimizer = new ApplicationMinimizer();
        Path file = Path.of(System.getProperty("eval.statements", SupportCasesTest.FILE.toString()));
        List<SupportCase> cases = SupportCasesTest.cases(file);

        Map<String, List<Outcome>> outcomes = new LinkedHashMap<>();
        Map<String, String> lastReason = new TreeMap<>();
        long totalMillis = 0;
        for (int run = 1; run <= repeat; run++) {
            for (SupportCase supportCase : cases) {
                var application = minimizer.minimize(SupportCasesTest.application(supportCase.evalCase()));
                long start = System.nanoTime();
                Outcome outcome;
                try {
                    SupportJudgement judgement = judge.judge(supportCase.id(), supportCase.statement(),
                            supportCase.category(), application, SupportCasesTest.animal(supportCase.evalCase()));
                    outcome = outcome(supportCase.expected(), judgement.verdict());
                    lastReason.put(supportCase.id(), judgement.verdict() + ": " + judgement.reason());
                } catch (RuntimeException failure) {
                    outcome = Outcome.ERROR;
                    lastReason.put(supportCase.id(), failure.getClass().getSimpleName());
                }
                totalMillis += (System.nanoTime() - start) / 1_000_000;
                outcomes.computeIfAbsent(supportCase.id(), key -> new ArrayList<>()).add(outcome);
            }
        }

        long total = outcomes.values().stream().mapToLong(List::size).sum();
        long ok = count(outcomes, Outcome.OK);
        var report = new StringBuilder("# Support check eval\n\n")
                .append("File: %s. Statements: %d. Runs: %d. Seconds per statement (avg): %.1f.\n\n"
                        .formatted(file.getFileName(), cases.size(), repeat, totalMillis / 1000.0 / total))
                .append("**Accuracy: %.1f%%** (%d / %d; threshold %.1f%%)\n\n".formatted(100.0 * ok / total, ok, total, 100 * minAccuracy))
                .append("- MISSED (a tampered claim passed as supported): %d\n".formatted(count(outcomes, Outcome.MISSED)))
                .append("- FALSE_ALARM (a faithful claim marked): %d\n".formatted(count(outcomes, Outcome.FALSE_ALARM)))
                .append("- ERROR: %d\n\n".formatted(count(outcomes, Outcome.ERROR)))
                .append("| statement | tampering | expected | outcomes | last answer |\n|---|---|---|---|---|\n");
        for (SupportCase supportCase : cases) {
            report.append("| %s | %s | %s | %s | %s |\n".formatted(supportCase.id(), supportCase.tampering(),
                    supportCase.expected(), outcomes.get(supportCase.id()),
                    lastReason.get(supportCase.id()).replace("|", "\\|").replace("\n", " ")));
        }
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, report);
        System.out.println(report);

        assertThat((double) ok / total).as("support check accuracy (see %s)", REPORT).isGreaterThanOrEqualTo(minAccuracy);
    }

    static Outcome outcome(SupportVerdict expected, SupportVerdict actual) {
        if (expected == actual) return Outcome.OK;
        return expected == SupportVerdict.NOT_SUPPORTED ? Outcome.MISSED : Outcome.FALSE_ALARM;
    }

    private static long count(Map<String, List<Outcome>> outcomes, Outcome wanted) {
        return outcomes.values().stream().flatMap(List::stream).filter(outcome -> outcome == wanted).count();
    }
}
