package org.petadoption.triage.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.petadoption.triage.analysis.AnalysisMarkdown;
import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.analysis.FallbackAnalyzer;
import org.petadoption.triage.analysis.RulesOnlyAnalyzer;
import org.petadoption.triage.agent.TriageAgent;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AnalysisWarning;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.CriterionStatus;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.rules.CriteriaEvaluator;
import org.petadoption.triage.audit.AuditLog;
import org.petadoption.triage.guardrail.InstructionSignals;
import org.petadoption.triage.review.EvidenceReviewer;
import org.petadoption.triage.rules.InterviewQuestions;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs the analyze command on the files in examples/, as the README tells a reader to. */
class TriageCommandTest {

    @TempDir static Path AUDIT;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Messages messages = Messages.forTag("fr-CA");
    private final TriageCommand command = new TriageCommand(
            new RulesOnlyAnalyzer(new CriteriaEvaluator(messages), new InterviewQuestions(messages),
                    new InstructionSignals(messages)), new EvidenceReviewer(),
            new AuditLog(AUDIT, "http://localhost:11434/v1", JsonMapper.builder().build()),
            new AnalysisMarkdown(messages),
            null /* the extractor needs a model: AnimalExtractionEval covers it */, json);

    // A configuration override (--name=value) is Spring's, not the command's: it is ignored here.
    @Test
    void analyzeWritesTheAnalysisAsJsonAndMarkdown(@TempDir Path out) throws Exception {
        command.run("analyze", "--application", "examples/application-claire.json",
                "--animal", "examples/animal-minou.json", "--criteria", "examples/criteria-refuge-a.json",
                "--out", out.toString(), "--triage.output-locale=fr-CA");

        Analysis analysis = json.readValue(out.resolve("n01-claire-minou.json").toFile(), Analysis.class);
        // Same statuses as the eval case n01: Minou's profile states no limit on hours alone.
        assertThat(analysis.criteria()).hasSize(9).filteredOn(result -> result.status() != CriterionStatus.MET)
                .extracting(result -> result.type().name() + "=" + result.status())
                .containsExactly("ANIMAL_HOURS_ALONE=NO_INFORMATION", "ANIMAL_EXPERIENCE=NOT_APPLICABLE");

        String markdown = Files.readString(out.resolve("n01-claire-minou.md"));
        assertThat(markdown).contains("# Candidature n01-claire-minou pour MINOU", "aucune décision",
                "| MINOU et les chiens | Respecté | Aucun chien à la maison |");
        assertThat(markdown).as("contact details stay out of the report")
                .doesNotContain("Claire Tremblay", "claire@example.org", "555-0142");
    }

    /** The agent is down: the team gets the rules' part, told that nobody read the text, and the audit says why. */
    @Test
    void whenTheAgentFailsTheReportHasTheRulesAndAWarning(@TempDir Path out, @TempDir Path audit) throws Exception {
        var rulesOnly = new RulesOnlyAnalyzer(new CriteriaEvaluator(messages), new InterviewQuestions(messages),
                new InstructionSignals(messages));
        ApplicationAnalyzer failing = new ApplicationAnalyzer() {
            @Override
            public String name() {
                return "agent";
            }

            @Override
            public Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria) {
                throw new TriageAgent.AgentFailure("The agent failed: TimeoutException");
            }
        };
        new TriageCommand(new FallbackAnalyzer(failing, rulesOnly), new EvidenceReviewer(),
                new AuditLog(audit, "http://localhost:11434/v1", json), new AnalysisMarkdown(messages), null, json)
                .run("analyze", "--application", "examples/application-claire.json", "--animal", "examples/animal-minou.json",
                        "--criteria", "examples/criteria-refuge-a.json", "--out", out.toString());

        Analysis analysis = json.readValue(out.resolve("n01-claire-minou.json").toFile(), Analysis.class);
        assertThat(analysis.warnings()).containsExactly(AnalysisWarning.FREE_TEXT_NOT_ANALYZED);
        assertThat(analysis.analyzer()).isEqualTo("rules-only");
        assertThat(analysis.criteria()).hasSize(9);
        assertThat(Files.readString(out.resolve("n01-claire-minou.md")))
                .contains("> **⚠ La lettre et les notes n'ont pas pu être analysées", "Le texte libre n'a pas été analysé")
                .doesNotContain("Aucun point d'attention");
        try (var records = Files.list(audit)) {
            assertThat(json.readTree(records.findFirst().orElseThrow().toFile()).get("agentFailure").asString())
                    .isEqualTo("The agent failed: TimeoutException");
        }
    }

    @Test
    void anApplicationForAnotherAnimalIsRefused(@TempDir Path out) {
        assertThatThrownBy(() -> command.run("analyze", "--application", "examples/application-claire.json",
                "--animal", "src/test/resources/eval/animals/rocky.json", "--criteria", "examples/criteria-refuge-a.json",
                "--out", out.toString()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("'minou'");
    }

    @Test
    void aMissingOrUnknownOptionShowsTheUsage() {
        assertThatThrownBy(() -> command.run("analyze", "--application", "examples/application-claire.json"))
                .hasMessageContaining("Missing --animal").hasMessageContaining(TriageCommand.USAGE);
        assertThatThrownBy(() -> command.run("analyze", "--approve", "yes"))
                .hasMessageContaining("Unexpected argument: --approve");
        assertThatThrownBy(() -> command.run("decide")).hasMessageContaining("Unknown command: decide");
        assertThatThrownBy(() -> command.run("prepare-animal", "--sheet", "minou le chat.txt"))
                .hasMessageContaining("The sheet's file name");
        assertThatThrownBy(() -> command.run("prepare-animal")).hasMessageContaining("Missing --sheet");
        assertThatThrownBy(() -> command.run("prepare-animal", "--application", "x.json"))
                .hasMessageContaining("Unexpected argument: --application");
    }
}
