package org.petadoption.triage.eval;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.Evidence;
import org.petadoption.triage.domain.EvidenceRequired;
import org.petadoption.triage.preparation.ModelCallTelemetry;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Extraction eval (carried over from pet-adoption-matcher): runs the REAL extractor on every case
 * in a folder and compares the profile's decision fields with hand-written expected values.
 *
 * Not a unit test: it needs a model, takes minutes, and its job is to MEASURE. Run it with
 * `mvn -Peval test -Dtest=AnimalExtractionEval`; plain `mvn verify` and CI
 * exclude the "llm" tag. While tuning a prompt, run only some cases with
 * `-Deval.cases=flocon,minou`; run them all before a pull request.
 *
 * Errors are not all equal:
 * - MISSED: the model said UNKNOWN where the source states a value. Safe: the triage reports
 *   the criterion as "no information", a question for the shelter. Reported only.
 * - WRONG: the model stated a value that differs from the expected one, or invented a value
 *   where the source is silent. On an @EvidenceRequired field, that value decides a criterion
 *   without anyone reading it: the eval FAILS. On other fields: reported only.
 *
 * Required quotes: a dealbreaker field with a known value and no verified quote fails the eval
 * too. The value may be right, but nobody can audit it.
 *
 * Temperature 0 is not determinism: the same source can get different answers across runs.
 * `-Deval.repeat=N` runs every case N times and reports how stable each field is. A dangerous
 * error fails the eval even if it happens in only one of the N runs: a shelter would not know
 * which run it got.
 *
 * @param <P> the profile record the extractor produces
 */
@Tag("llm")
abstract class ExtractionEval<P extends Record> {

    private static final Pattern OUTPUT_TOKENS = Pattern.compile("outputTokens=(\\d+)");

    enum Outcome { OK, MISSED, WRONG }

    record FieldResult(String caseId, int run, String field, String expected, String actual, Outcome outcome,
                       String note, boolean dangerous) {}

    /** What one extraction produced: the profile, its quotes that exist in the source, and warnings. */
    record Extraction<P>(P profile, List<Evidence> verifiedEvidence, List<String> guardrailWarnings) {}

    /** What one extraction cost and produced, apart from the graded fields. */
    record RunStats(int quotes, List<String> guardrailWarnings, List<String> unquotedDealbreakers, long millis,
                    Integer outputTokens) {}

    @Autowired Environment environment;

    protected final JsonMapper mapper = JsonMapper.builder().build();
    private final ListAppender<ILoggingEvent> telemetry = new ListAppender<>();

    /** Short name, used in the report's title and file name ("animal", "adopter"). */
    protected abstract String name();

    /** The configuration block of the extractor (e.g. "triage.animal-extractor"), shown in the report. */
    protected abstract String configurationPrefix();

    /** Folder with one <case>.json per case (expected values, notes, ungraded fields). */
    protected abstract Path casesDirectory();

    protected abstract Class<P> profileType();

    protected abstract Extraction<P> extract(String caseId) throws IOException;

    /**
     * The profile as graded. Default: as serialized. Lists whose order means nothing (children's
     * ages, species) should be put in a canonical form so that order is not graded.
     */
    protected JsonNode graded(P profile) {
        return mapper.valueToTree(profile);
    }

    /** The agents already log tokens per call; the eval reads those lines instead of changing them. */
    @BeforeEach
    void captureTelemetry() {
        telemetry.start();
        ((Logger) LoggerFactory.getLogger(ModelCallTelemetry.LOGGER)).addAppender(telemetry);
    }

    @AfterEach
    void releaseTelemetry() {
        ((Logger) LoggerFactory.getLogger(ModelCallTelemetry.LOGGER)).detachAppender(telemetry);
    }

    @Test
    void extractionMatchesTheExpectedValues() throws IOException {
        int repeat = Integer.getInteger("eval.repeat", 1);
        assertThat(repeat).as("eval.repeat").isPositive();
        List<Path> caseFiles = caseFiles();
        Assumptions.assumeFalse(caseFiles.isEmpty(), "eval.cases selects no %s case".formatted(name()));

        Set<String> dealbreakers = dealbreakerFields();
        List<FieldResult> results = new ArrayList<>();
        Map<String, List<RunStats>> statsByCase = new TreeMap<>();
        // Fields left out of grading on purpose (ambiguous source): their answers are still shown.
        Map<String, List<String>> ungradedAnswers = new TreeMap<>();

        for (Path caseFile : caseFiles) {
            String caseId = caseFile.getFileName().toString().replace(".json", "");
            JsonNode testCase = mapper.readTree(caseFile.toFile());

            for (int run = 1; run <= repeat; run++) {
                telemetry.list.clear();
                long start = System.nanoTime();
                Extraction<P> extraction = extract(caseId);
                long millis = (System.nanoTime() - start) / 1_000_000;
                JsonNode actual = graded(extraction.profile());

                for (var entry : testCase.get("expected").properties()) {
                    String field = entry.getKey();
                    JsonNode expectedValue = entry.getValue();
                    JsonNode actualValue = actual.get(field);
                    Outcome outcome = compare(expectedValue, actualValue);
                    results.add(new FieldResult(caseId, run, field, expectedValue.toString(),
                            String.valueOf(actualValue), outcome, testCase.path("notes").path(field).asString(""),
                            outcome == Outcome.WRONG && dealbreakers.contains(field)));
                }
                for (var entry : testCase.path("ungraded").properties()) {
                    ungradedAnswers.computeIfAbsent(caseId + "." + entry.getKey(), key -> new ArrayList<>())
                            .add(String.valueOf(actual.get(entry.getKey())));
                }
                statsByCase.computeIfAbsent(caseId, key -> new ArrayList<>()).add(new RunStats(
                        extraction.verifiedEvidence().size(), extraction.guardrailWarnings(),
                        unquotedDealbreakers(dealbreakers, extraction.verifiedEvidence(), actual),
                        millis, lastOutputTokens()));
            }
        }

        Path reportFile = Path.of("target/eval/%s-extraction-report.md".formatted(name()));
        String report = report(results, statsByCase, ungradedAnswers, repeat, dealbreakers);
        Files.createDirectories(reportFile.getParent());
        Files.writeString(reportFile, report);
        System.out.println(report);

        assertThat(results.stream().filter(FieldResult::dangerous).map(ExtractionEval::describe).distinct().toList())
                .as("WRONG values on dealbreaker fields, in any run (see %s)", reportFile)
                .isEmpty();
        assertThat(statsByCase.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream().flatMap(stats -> stats.unquotedDealbreakers().stream())
                        .map(field -> entry.getKey() + "." + field))
                .distinct().toList())
                .as("dealbreaker values without a quote, in any run (see %s)", reportFile)
                .isEmpty();
    }

    private Set<String> dealbreakerFields() {
        return Arrays.stream(profileType().getRecordComponents())
                .filter(component -> component.isAnnotationPresent(EvidenceRequired.class))
                .map(component -> component.getName())
                .collect(Collectors.toSet());
    }

    /** Dealbreaker fields that state something (not UNKNOWN) but have no verified quote. */
    private static List<String> unquotedDealbreakers(Set<String> dealbreakers, List<Evidence> verifiedEvidence,
                                                     JsonNode actual) {
        Set<String> quoted = verifiedEvidence.stream().map(Evidence::field).collect(Collectors.toSet());
        return dealbreakers.stream().sorted()
                .filter(field -> !quoted.contains(field) && !isUnknown(actual.get(field)))
                .toList();
    }

    private Integer lastOutputTokens() {
        return telemetry.list.stream()
                .map(event -> OUTPUT_TOKENS.matcher(event.getFormattedMessage()))
                .filter(matcher -> matcher.find())
                .map(matcher -> Integer.valueOf(matcher.group(1)))
                .reduce((first, second) -> second)
                .orElse(null);
    }

    private boolean isUnknownText(String json) {
        return isUnknown(json.equals("null") ? null : mapper.readTree(json));
    }

    /** A value is UNKNOWN when it claims nothing: the enum UNKNOWN or a status of UNKNOWN. */
    private static boolean isUnknown(JsonNode value) {
        if (value == null || value.isNull()) return true;
        if (value.isString()) return value.asString().equals("UNKNOWN");
        return value.path("status").asString("").equals("UNKNOWN");
    }

    static Outcome compare(JsonNode expected, JsonNode actual) {
        if (expected.equals(actual)) return Outcome.OK;
        if (!isUnknown(expected) && isUnknown(actual)) return Outcome.MISSED;
        return Outcome.WRONG;
    }

    private static String describe(FieldResult result) {
        return "%s.%s: expected %s, got %s%s".formatted(result.caseId(), result.field(), result.expected(),
                result.actual(), result.note().isEmpty() ? "" : " (" + result.note() + ")");
    }

    private String configuration() {
        String prefix = configurationPrefix() + ".";
        String model = environment.getProperty(prefix + "model", "");
        String reasoning = environment.getProperty(prefix + "reasoning-effort", "");
        return "model=%s, reasoning-effort=%s, server=%s".formatted(
                model.isBlank() ? environment.getProperty("spring.ai.openai.chat.options.model", "?") : model,
                reasoning.isBlank() ? "model default" : reasoning,
                environment.getProperty("spring.ai.openai.base-url", "?"));
    }

    private String report(List<FieldResult> results, Map<String, List<RunStats>> statsByCase,
                          Map<String, List<String>> ungradedAnswers, int repeat, Set<String> dealbreakers) {
        var counts = results.stream().collect(Collectors.groupingBy(FieldResult::outcome, Collectors.counting()));
        long dealbreakerTotal = results.stream().filter(result -> dealbreakers.contains(result.field())).count();
        long dealbreakerOk = results.stream()
                .filter(result -> dealbreakers.contains(result.field()) && result.outcome() == Outcome.OK).count();

        // One entry per (case, field), with its answers across runs, in order.
        Map<String, List<FieldResult>> byField = results.stream().collect(Collectors.groupingBy(
                result -> result.caseId() + "." + result.field(), TreeMap::new, Collectors.toList()));
        long stableFields = byField.values().stream()
                .filter(runs -> runs.stream().map(FieldResult::actual).distinct().count() == 1).count();

        var report = new StringBuilder("# %s extraction eval\n\n".formatted(
                name().substring(0, 1).toUpperCase() + name().substring(1)));
        String selection = System.getProperty("eval.cases", "");
        if (!selection.isBlank()) report.append("Partial run: eval.cases=%s\n\n".formatted(selection));
        report.append("Runs per case: %d. Extractor: %s\n\n".formatted(repeat, configuration()));

        report.append("| | count |\n|---|---|\n");
        report.append("| field checks (fields × runs) | %d |\n".formatted(results.size()));
        for (Outcome outcome : Outcome.values()) {
            report.append("| %s | %d |\n".formatted(outcome, counts.getOrDefault(outcome, 0L)));
        }
        report.append("| dealbreaker checks correct | %d / %d |\n".formatted(dealbreakerOk, dealbreakerTotal));
        report.append("| fields with the same answer in every run | %d / %d |\n".formatted(stableFields, byField.size()));
        long unquotedDealbreakers = statsByCase.values().stream().flatMap(List::stream)
                .mapToLong(stats -> stats.unquotedDealbreakers().size()).sum();
        long statedDealbreakers = results.stream()
                .filter(result -> dealbreakers.contains(result.field()))
                .filter(result -> !isUnknownText(result.actual())).count();
        report.append("| stated dealbreaker values with a quote | %d / %d |\n\n".formatted(
                statedDealbreakers - unquotedDealbreakers, statedDealbreakers));

        report.append("## Cases\n\n");
        report.append("| case | quotes per run | dealbreakers without a quote | output tokens (avg) | seconds (avg) | guardrail warnings |\n");
        report.append("|---|---|---|---|---|---|\n");
        statsByCase.forEach((caseId, runs) -> report.append("| %s | %s | %s | %s | %.0f | %s |\n".formatted(
                caseId,
                runs.stream().map(stats -> String.valueOf(stats.quotes())).collect(Collectors.joining(", ")),
                runs.stream().flatMap(stats -> stats.unquotedDealbreakers().stream()).distinct()
                        .collect(Collectors.joining(", ")),
                average(runs, RunStats::outputTokens),
                runs.stream().mapToLong(RunStats::millis).average().orElse(0) / 1000,
                runs.stream().flatMap(stats -> stats.guardrailWarnings().stream()).distinct()
                        .collect(Collectors.joining("; ")))));

        report.append("\n## Unstable fields\n\n");
        boolean anyUnstable = false;
        for (var entry : byField.entrySet()) {
            Map<String, Long> answers = entry.getValue().stream().collect(Collectors.groupingBy(
                    FieldResult::actual, LinkedHashMap::new, Collectors.counting()));
            if (answers.size() == 1) continue;
            anyUnstable = true;
            report.append("- %s (expected %s): %s\n".formatted(entry.getKey(), entry.getValue().getFirst().expected(),
                    answers.entrySet().stream().map(answer -> answer.getKey() + " ×" + answer.getValue())
                            .collect(Collectors.joining(", "))));
        }
        if (!anyUnstable) report.append("None.\n");

        if (!ungradedAnswers.isEmpty()) {
            report.append("\n## Ungraded fields (answers only)\n\n");
            ungradedAnswers.forEach((field, answers) -> report.append("- %s: %s\n".formatted(field,
                    answers.stream().collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new,
                                    Collectors.counting()))
                            .entrySet().stream().map(answer -> answer.getKey() + " ×" + answer.getValue())
                            .collect(Collectors.joining(", ")))));
        }

        report.append("\n## Not OK\n\n");
        boolean anyProblem = false;
        for (List<FieldResult> runs : byField.values()) {
            Map<Outcome, List<FieldResult>> byOutcome = runs.stream()
                    .filter(result -> result.outcome() != Outcome.OK)
                    .collect(Collectors.groupingBy(FieldResult::outcome));
            for (var entry : byOutcome.entrySet()) {
                anyProblem = true;
                FieldResult example = entry.getValue().getFirst();
                report.append("- %s %d/%d%s: %s\n".formatted(entry.getKey(), entry.getValue().size(), runs.size(),
                        example.dangerous() ? " (dealbreaker)" : "", describe(example)));
            }
        }
        if (!anyProblem) report.append("None.\n");
        return report.toString();
    }

    private static String average(List<RunStats> runs, Function<RunStats, Integer> metric) {
        var values = runs.stream().map(metric).filter(value -> value != null).mapToInt(Integer::intValue);
        var average = values.average();
        return average.isPresent() ? String.valueOf(Math.round(average.getAsDouble())) : "?";
    }

    /**
     * The case files, filtered by -Deval.cases. A name may belong to another eval's suite,
     * so names that match nothing here are not an error; a suite with no selected case is skipped.
     */
    private List<Path> caseFiles() throws IOException {
        Set<String> selected = Arrays.stream(System.getProperty("eval.cases", "").split(","))
                .map(String::trim).filter(caseName -> !caseName.isEmpty()).collect(Collectors.toSet());
        List<Path> files;
        try (Stream<Path> listing = Files.list(casesDirectory())) {
            files = listing.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
        if (selected.isEmpty()) return files;
        return files.stream()
                .filter(file -> selected.contains(file.getFileName().toString().replace(".json", "")))
                .toList();
    }
}
