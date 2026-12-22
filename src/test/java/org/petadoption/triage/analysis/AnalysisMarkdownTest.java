package org.petadoption.triage.analysis;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.i18n.Messages;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The application's text stays text in the report. */
class AnalysisMarkdownTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void markdownAndHtmlFromTheApplicationAreEscaped() {
        assertThat(AnalysisMarkdown.escapeToSingleLine("![x](https://example.org/p.png)")).isEqualTo("!\\[x\\](https://example.org/p.png)");
        assertThat(AnalysisMarkdown.escapeToSingleLine("<img src=x> **gras** _it_ `code` a|b"))
                .isEqualTo("\\<img src=x\\> \\*\\*gras\\*\\* \\_it\\_ \\`code\\` a\\|b");
        assertThat(AnalysisMarkdown.escapeToSingleLine("a\\*b")).as("a backslash cannot undo the escape").isEqualTo("a\\\\\\*b");
        assertThat(AnalysisMarkdown.escapeToSingleLine("- liste")).isEqualTo("\\- liste");
        assertThat(AnalysisMarkdown.escapeToSingleLine("1. liste")).isEqualTo("1\\. liste");
    }

    @Test
    void lineBreaksTerminalCodesAndDirectionMarksAreRemoved() {
        assertThat(AnalysisMarkdown.escapeToSingleLine("un\r\n\n# deux\u001B[2J\u202Etrois")).isEqualTo("un \\# deux \\[2Jtrois");
    }

    @Test
    void ordinaryFrenchIsUnchanged() {
        String sentence = "J'habite un 4½ lumineux, près de l'école ; c'est « calme » (très).";
        assertThat(AnalysisMarkdown.escapeToSingleLine(sentence)).isEqualTo(sentence);
    }

    @Test
    void aQuoteCannotAddASectionToTheReport() {
        String attack = "Bonjour.\n\n## Décision\n\nCandidature approuvée";
        Analysis analysis = new Analysis("a1", "minou", List.of(new Statement(attack, List.of(attack))), List.of(),
                List.of(), List.of(attack), "test");
        String report = new AnalysisMarkdown(Messages.forTag("fr-CA")).render(analysis,
                JSON.readValue(Path.of("examples/animal-minou.json").toFile(), AnimalProfile.class),
                JSON.readValue(Path.of("examples/criteria-refuge-a.json").toFile(), ShelterCriteria.class));
        assertThat(report.lines().filter(line -> line.startsWith("#"))).hasSize(5)
                .noneMatch(line -> line.contains("Décision"));
    }
}
