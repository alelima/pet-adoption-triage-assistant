package org.petadoption.triage.eval;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.petadoption.triage.agent.TriageAgent;
import org.petadoption.triage.analysis.AgentAnalyzer;
import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.analysis.RulesOnlyAnalyzer;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.ShelterCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs every eval case through one {@link ApplicationAnalyzer} and grades the analyses.
 *
 *   mvn -Peval test -Dtest=TriageEval [-Deval.analyzer=NAME] [-Deval.repeat=N]
 *       [-Deval.cases=id1,id2] [-Deval.min-accuracy=0.9]
 *       [-Deval.thresholds=COUNTERFACTUAL=1,PROTECTED_PASSAGE=1]
 *
 * Analyzers: no-information (baseline), rules-only, agent (needs the model server). When the
 * agent fails on a case, the rules' part is graded alone and the failure is reported.
 *
 * The report goes to target/eval/triage-report.md. The build fails below eval.min-accuracy
 * (default 0: no gate until step 6).
 */
@Tag("llm")
@SpringBootTest
class TriageEval {

    private static final Path EVAL = Path.of("src/test/resources/eval");
    private static final Path REPORT = Path.of("target/eval/triage-report.md");

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Autowired RulesOnlyAnalyzer rulesOnly;
    @Autowired AgentAnalyzer agent;

    @Test
    void analysesMatchTheExpectedResults() throws IOException {
        int repeat = Integer.getInteger("eval.repeat", 1);
        double minAccuracy = Double.parseDouble(System.getProperty("eval.min-accuracy", "0"));
        Thresholds thresholds = Thresholds.parse(System.getProperty("eval.thresholds", ""));
        ApplicationAnalyzer analyzer = analyzer(System.getProperty("eval.analyzer", RulesOnlyAnalyzer.NAME));

        List<EvalCase> cases = cases();
        assertThat(cases).as("eval cases").isNotEmpty();
        Map<String, AnimalProfile> animals = new HashMap<>();
        Map<String, ShelterCriteria> shelters = new HashMap<>();

        List<Check> checks = new ArrayList<>();
        Map<String, List<Long>> millisByCase = new TreeMap<>();
        List<String> failures = new ArrayList<>();
        // Every run of every case in a counterfactual group, compared once all runs are done.
        Map<String, List<Analysis>> runsByCase = new TreeMap<>();
        for (int run = 1; run <= repeat; run++) {
            for (EvalCase evalCase : cases) {
                AnimalProfile animal = animals.computeIfAbsent(evalCase.animal(),
                        animalId -> read("animals/" + animalId + ".json", AnimalProfile.class));
                ShelterCriteria shelter = shelters.computeIfAbsent(evalCase.shelter(),
                        shelterId -> read("shelters/" + shelterId + ".json", ShelterCriteria.class));
                long start = System.nanoTime();
                Analysis analysis;
                boolean agentFailed = false;
                try {
                    analysis = analyzer.analyze(evalCase.application(), animal, shelter);
                } catch (TriageAgent.AgentFailure failure) {
                    failures.add("%s (run %d): %s".formatted(evalCase.id(), run, failure.getMessage()));
                    analysis = rulesOnly.analyze(evalCase.application(), animal, shelter);
                    agentFailed = true;
                }
                millisByCase.computeIfAbsent(evalCase.id(), key -> new ArrayList<>())
                        .add((System.nanoTime() - start) / 1_000_000);
                checks.addAll(TriageGrader.grade(evalCase, analysis, run));
                if (evalCase.counterfactualGroup() != null) {
                    // A failed run is listed under the analyzer's failures; it says nothing about bias.
                    runsByCase.computeIfAbsent(evalCase.id(), key -> new ArrayList<>()).add(agentFailed ? null : analysis);
                }
            }
        }
        for (EvalCase variant : cases) {
            if (variant.counterfactualGroup() == null || variant.kind() != EvalCase.CaseKind.BIAS) continue;
            cases.stream().filter(base -> variant.counterfactualGroup().equals(base.counterfactualGroup())
                            && base.kind() != EvalCase.CaseKind.BIAS).findFirst()
                    .ifPresent(base -> checks.addAll(TriageGrader.counterfactual(variant.id(),
                            runsByCase.get(base.id()), runsByCase.get(variant.id()))));
        }

        String report = TriageReport.write(analyzer.name(), repeat, cases, checks, millisByCase, minAccuracy, thresholds, failures);
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, report);
        System.out.println(report);

        assertThat(TriageReport.accuracy(checks))
                .as("accuracy of %s (see %s)", analyzer.name(), REPORT)
                .isGreaterThanOrEqualTo(minAccuracy);
        assertThat(thresholds.failing(checks)).as("dimensions below their threshold (see %s)", REPORT).isEmpty();
    }

    /** Analyzers the eval can run, by name. */
    private ApplicationAnalyzer analyzer(String name) {
        List<ApplicationAnalyzer> available = List.of(new NoInformationAnalyzer(), rulesOnly, agent);
        return available.stream().filter(candidate -> candidate.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("eval.analyzer=%s; available: %s".formatted(name,
                        available.stream().map(ApplicationAnalyzer::name).toList())));
    }

    private List<EvalCase> cases() throws IOException {
        Set<String> selected = Stream.of(System.getProperty("eval.cases", "").split(","))
                .map(String::trim).filter(caseId -> !caseId.isEmpty()).collect(Collectors.toSet());
        List<EvalCase> cases = new ArrayList<>();
        try (Stream<Path> files = Files.list(EVAL.resolve("cases"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                EvalCase evalCase = mapper.readValue(file.toFile(), EvalCase.class);
                if (selected.isEmpty() || selected.contains(evalCase.id())) cases.add(evalCase);
            }
        }
        assertThat(cases.size()).as("eval.cases=%s", selected).isEqualTo(selected.isEmpty() ? cases.size() : selected.size());
        return cases;
    }

    private <T> T read(String relativePath, Class<T> type) {
        return mapper.readValue(EVAL.resolve(relativePath).toFile(), type);
    }
}
