package org.petadoption.triage.analysis;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AttentionPoint;
import org.petadoption.triage.domain.CriterionResult;
import org.petadoption.triage.domain.CriterionType;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.ShelterCriterion;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.i18n.Messages;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The analysis as the shelter's team reads it, in the output language. Every statement shows its
 * quotes, so a reader can check it against the application without trusting the tool.
 */
public class AnalysisMarkdown {

    private final Messages messages;

    public AnalysisMarkdown(Messages messages) {
        this.messages = messages;
    }

    public String render(Analysis analysis, AnimalProfile animal, ShelterCriteria criteria) {
        var markdown = new StringBuilder();
        markdown.append("# ").append(messages.get("report.title", analysis.applicationId(), animal.name())).append("\n\n");
        markdown.append("> ").append(messages.get("report.notice")).append("\n\n");

        markdown.append("## ").append(messages.get("report.summary")).append("\n\n");
        if (analysis.summary().isEmpty()) {
            markdown.append(messages.get("report.summary.none")).append("\n");
        }
        for (Statement statement : analysis.summary()) {
            markdown.append("- ").append(statement.text()).append(quotes(statement.quotes())).append("\n");
        }

        markdown.append("\n## ").append(messages.get("report.criteria")).append("\n\n");
        markdown.append(messages.get("report.criteria.header")).append("\n|---|---|---|\n");
        for (CriterionResult result : analysis.criteria()) {
            markdown.append("| ").append(label(result.type(), animal, criteria))
                    .append(" | ").append(messages.get("status." + result.status()))
                    .append(" | ").append(cell(result.explanation())).append(" |\n");
        }

        markdown.append("\n## ").append(messages.get("report.attention")).append("\n\n");
        if (analysis.attentionPoints().isEmpty()) {
            markdown.append(messages.get("report.attention.none")).append("\n");
        }
        for (AttentionPoint point : analysis.attentionPoints()) {
            markdown.append("- **").append(point.category()).append("**: ").append(point.text())
                    .append(quotes(point.quotes())).append("\n");
        }

        markdown.append("\n## ").append(messages.get("report.questions")).append("\n\n");
        if (analysis.interviewQuestions().isEmpty()) {
            markdown.append(messages.get("report.questions.none")).append("\n");
        }
        analysis.interviewQuestions().forEach(question -> markdown.append("- ").append(question).append("\n"));

        markdown.append("\n").append(messages.get("report.analyzer", analysis.analyzer())).append("\n");
        return markdown.toString();
    }

    private String label(CriterionType type, AnimalProfile animal, ShelterCriteria criteria) {
        if (type.fromAnimalProfile()) return messages.get("criterion." + type, animal.name());
        // Most shelter criteria take no value; only MAX_HOURS_ALONE does.
        Integer value = criteria.criteria().stream().filter(criterion -> criterion.type() == type)
                .findFirst().map(ShelterCriterion::value).orElse(null);
        return messages.get("criterion." + type, value);
    }

    private String quotes(List<String> quotes) {
        if (quotes == null || quotes.isEmpty()) return "";
        return " — _" + messages.get("report.quotes",
                quotes.stream().map(quote -> "« " + quote + " »").collect(Collectors.joining(", "))) + "_";
    }

    /** A pipe or a line break inside a cell would break the table. */
    private static String cell(String text) {
        return text == null ? "" : text.replace("|", "\\|").replace("\n", " ");
    }
}
