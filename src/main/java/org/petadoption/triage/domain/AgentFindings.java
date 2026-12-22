package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.List;

/**
 * What the agent writes about the free text: the schema of its answer. Criteria are not here:
 * the rules own them. Neither is any decision.
 *
 * A schema does not stop a model from writing null or an empty text: such entries say nothing
 * and are dropped here, so nothing after this has to expect them.
 */
@JsonPropertyOrder({"summary", "attentionPoints", "interviewQuestions"})
public record AgentFindings(
        List<Statement> summary,
        List<AttentionPoint> attentionPoints,
        List<String> interviewQuestions) {

    public AgentFindings {
        summary = summary == null ? List.of() : summary.stream()
                .filter(statement -> statement != null && hasText(statement.text())).toList();
        attentionPoints = attentionPoints == null ? List.of() : attentionPoints.stream()
                .filter(point -> point != null && point.category() != null && hasText(point.text())).toList();
        interviewQuestions = interviewQuestions == null ? List.of() : interviewQuestions.stream()
                .filter(AgentFindings::hasText).toList();
    }

    /** Neither a summary nor a point of attention: for an application with free text, a failed reading. */
    public boolean saysNothing() {
        return summary.isEmpty() && attentionPoints.isEmpty();
    }

    private static boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}
