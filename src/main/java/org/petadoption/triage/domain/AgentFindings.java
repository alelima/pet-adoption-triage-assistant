package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.List;

/**
 * What the agent writes about the free text: the schema of its answer. Criteria are not here:
 * the rules own them. Neither is any decision.
 */
@JsonPropertyOrder({"summary", "attentionPoints", "interviewQuestions"})
public record AgentFindings(
        List<Statement> summary,
        List<AttentionPoint> attentionPoints,
        List<String> interviewQuestions) {

    public AgentFindings {
        summary = summary == null ? List.of() : summary;
        attentionPoints = attentionPoints == null ? List.of() : attentionPoints;
        interviewQuestions = interviewQuestions == null ? List.of() : interviewQuestions;
    }
}
