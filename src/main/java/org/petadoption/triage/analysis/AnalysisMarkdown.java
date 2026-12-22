package org.petadoption.triage.analysis;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AnalysisWarning;
import org.petadoption.triage.domain.AttentionPoint;
import org.petadoption.triage.domain.CriterionResult;
import org.petadoption.triage.domain.CriterionType;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.ShelterCriterion;
import org.petadoption.triage.domain.ReviewStatus;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.domain.StatementPart;
import org.petadoption.triage.domain.StatementReview;
import org.petadoption.triage.i18n.Messages;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The analysis as the shelter's team reads it, in the output language. Every statement shows its
 * quotes, so a reader can check it against the application without trusting the tool.
 *
 * Whatever comes from the application, the animal's profile or the model goes through {@link #escapeToSingleLine}:
 * a letter with a heading, a link or an image stays text, and cannot change how the report looks
 * or make a viewer load a remote address.
 */
public class AnalysisMarkdown {

    private final Messages messages;

    public AnalysisMarkdown(Messages messages) {
        this.messages = messages;
    }

    public String render(Analysis analysis, AnimalProfile animal, ShelterCriteria criteria) {
        return render(analysis, animal, criteria, 0);
    }

    /** @param personalDetailsRemoved how many details about the person were replaced before the model read the text */
    public String render(Analysis analysis, AnimalProfile animal, ShelterCriteria criteria, int personalDetailsRemoved) {
        var markdown = new StringBuilder();
        markdown.append("# ").append(messages.get("report.title", escapeToSingleLine(analysis.applicationId()), escapeToSingleLine(animal.name()))).append("\n\n");
        markdown.append("> ").append(messages.get("report.notice")).append("\n\n");
        for (AnalysisWarning warning : analysis.warnings()) {
            markdown.append("> **⚠ ").append(messages.get("warning." + warning)).append("**\n\n");
        }

        markdown.append("## ").append(messages.get("report.summary")).append("\n\n");
        if (analysis.summary().isEmpty()) {
            markdown.append(messages.get("report.summary.none")).append("\n");
        }
        for (int index = 0; index < analysis.summary().size(); index++) {
            Statement statement = analysis.summary().get(index);
            markdown.append("- ").append(escapeToSingleLine(statement.text())).append(quotes(statement.quotes()))
                    .append(flag(analysis, StatementPart.SUMMARY, index)).append("\n");
        }

        markdown.append("\n## ").append(messages.get("report.criteria")).append("\n\n");
        markdown.append(messages.get("report.criteria.header")).append("\n|---|---|---|\n");
        for (CriterionResult result : analysis.criteria()) {
            markdown.append("| ").append(label(result.type(), animal, criteria))
                    .append(" | ").append(messages.get("status." + result.status()))
                    .append(" | ").append(escapeToSingleLine(result.explanation())).append(" |\n");
        }

        markdown.append("\n## ").append(messages.get("report.attention")).append("\n\n");
        if (analysis.attentionPoints().isEmpty()) {
            markdown.append(messages.get(analysis.warnings().contains(AnalysisWarning.FREE_TEXT_NOT_ANALYZED)
                    ? "report.attention.not-analyzed" : "report.attention.none")).append("\n");
        }
        for (int index = 0; index < analysis.attentionPoints().size(); index++) {
            AttentionPoint point = analysis.attentionPoints().get(index);
            markdown.append("- **").append(point.category()).append("**: ").append(escapeToSingleLine(point.text()))
                    .append(quotes(point.quotes())).append(flag(analysis, StatementPart.ATTENTION_POINT, index)).append("\n");
        }

        markdown.append("\n## ").append(messages.get("report.questions")).append("\n\n");
        if (analysis.interviewQuestions().isEmpty()) {
            markdown.append(messages.get("report.questions.none")).append("\n");
        }
        for (int index = 0; index < analysis.interviewQuestions().size(); index++) {
            markdown.append("- ").append(escapeToSingleLine(analysis.interviewQuestions().get(index)))
                    .append(flag(analysis, StatementPart.INTERVIEW_QUESTION, index)).append("\n");
        }

        // The questions are marked above; the count is about statements.
        List<StatementReview> statements = analysis.review().stream()
                .filter(review -> review.part() != StatementPart.INTERVIEW_QUESTION).toList();
        if (!statements.isEmpty()) {
            int total = statements.size();
            long flagged = statements.stream().filter(review -> review.status().flagged()).count();
            long quotesOnly = statements.stream().filter(review -> review.status() == ReviewStatus.QUOTES_FOUND).count();
            markdown.append("\n").append(flagged == 0 ? messages.get("report.review.all", total)
                    : messages.get("report.review", total - flagged, total));
            if (quotesOnly > 0) markdown.append(" ").append(messages.get("report.review.quotes-only", quotesOnly));
            markdown.append("\n");
        }
        if (personalDetailsRemoved > 0) {
            markdown.append("\n").append(messages.get("report.personal-details", personalDetailsRemoved)).append("\n");
        }
        markdown.append("\n").append(messages.get("report.analyzer", analysis.analyzer())).append("\n");
        return markdown.toString();
    }

    /** A warning after a statement the reviewer could not check against the application. */
    private String flag(Analysis analysis, StatementPart part, int index) {
        return analysis.review().stream().filter(review -> review.part() == part && review.index() == index)
                .filter(review -> review.status().flagged()).findFirst()
                .map(review -> " **⚠ " + messages.get("review." + review.status()) + "**"
                        + (review.reason() == null ? "" : " " + escapeToSingleLine(review.reason()))).orElse("");
    }

    private String label(CriterionType type, AnimalProfile animal, ShelterCriteria criteria) {
        if (type.fromAnimalProfile()) return messages.get("criterion." + type, escapeToSingleLine(animal.name()));
        // Most shelter criteria take no value; only MAX_HOURS_ALONE does.
        Integer value = criteria.criteria().stream().filter(criterion -> criterion.type() == type)
                .findFirst().map(ShelterCriterion::value).orElse(null);
        return messages.get("criterion." + type, value);
    }

    private String quotes(List<String> quotes) {
        if (quotes == null || quotes.isEmpty()) return "";
        return " — _" + messages.get("report.quotes",
                quotes.stream().map(quote -> "« " + escapeToSingleLine(quote) + " »").collect(Collectors.joining(", "))) + "_";
    }

    /**
     * Someone else's text, on one line, with the characters Markdown and HTML act on escaped. Control
     * characters go too, since the report is also printed to a terminal, and so do the marks that
     * reverse the direction of the text, which can make a sentence read differently than it is.
     */
    static String escapeToSingleLine(String raw) {
        if (raw == null) return "";
        String line = raw.replaceAll("[\\u202A-\\u202E\\u2066-\\u2069]", "").replaceAll("[\\s\\p{Cntrl}\\u2028\\u2029]+", " ").strip();
        return line.replaceAll("[\\\\`*_<>\\[\\]|~#]", "\\\\$0")
                // At the start of a list item, these would open another list.
                .replaceFirst("^([-+])", "\\\\$1").replaceFirst("^(\\d+)([.)])", "$1\\\\$2");
    }
}
