package org.petadoption.triage.domain;

import java.util.List;
import java.util.stream.Stream;

/**
 * What the shelter's team receives. There is no decision field, on purpose: the system never
 * approves or rejects an application. A person does.
 *
 * @param analyzer which {@code ApplicationAnalyzer} produced it (to compare variants)
 */
public record Analysis(
        String applicationId,
        String animalId,
        List<Statement> summary,
        List<CriterionResult> criteria,
        List<AttentionPoint> attentionPoints,
        List<String> interviewQuestions,
        String analyzer) {

    /** A model can leave a list out; an absent list means "none", so it is stored as empty. */
    public Analysis {
        summary = summary == null ? List.of() : summary;
        criteria = criteria == null ? List.of() : criteria;
        attentionPoints = attentionPoints == null ? List.of() : attentionPoints;
        interviewQuestions = interviewQuestions == null ? List.of() : interviewQuestions;
    }

    /** Every claim that must be backed by a quote: the summary and the points of attention. */
    public List<Statement> statements() {
        return Stream.concat(summary.stream(),
                        attentionPoints.stream().map(point -> new Statement(point.text(), point.quotes())))
                .toList();
    }
}
